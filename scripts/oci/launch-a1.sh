#!/usr/bin/env bash
# Thử tạo VM Always Free (VM.Standard.A1.Flex) cho tới khi home region còn chỗ,
# và thử nâng size VM đã có khi chỗ trống xuất hiện.
#
# Lỗi "Out of host capacity" là thiếu chỗ thật của region; Oracle nói có thể mất
# vài ngày mới có thêm chỗ. Script này gọi API LaunchInstance lặp lại theo chu kỳ
# để bắt đúng lúc có chỗ, thay vì phải bấm tay trong Console.
#
# Capacity được Oracle tính theo từng fault domain, nên script thử lần lượt cả 3
# fault domain (thay vì để OCI tự chọn một cái hay bị đầy) và nhiều size khác
# nhau: yêu cầu càng nhỏ càng dễ có host còn chỗ.
#
# Gọi LaunchInstance quá dày thì bị Oracle chặn (429 TooManyRequests). Khi bị
# chặn, script chuyển sang mỗi vòng một lần gọi, luân phiên qua các tổ hợp
# (size, fault domain), và tự tìm nhịp gọi nhanh nhất còn được chấp nhận: thử
# nhịp ngắn hơn, bị chặn thì quay lại nhịp cũ; nếu cả nhịp cũ cũng bị chặn thì
# nhân đôi (tối đa 1 giờ).
#
# Cần có OCI CLI và API key:
#   uv tool install oci-cli            (hoặc: pip install oci-cli)
#   oci setup config                   (tạo ~/.oci/config từ API key)
#
# Cách dùng:
#   scripts/oci/launch-a1.sh check                  xem hạn mức A1 còn lại ở từng AD
#   scripts/oci/launch-a1.sh launch [tuỳ chọn]      thử tạo VM mới
#   scripts/oci/launch-a1.sh launch --dry-run       xem kế hoạch, không gọi API tạo
#   scripts/oci/launch-a1.sh resize [tuỳ chọn]      thử nâng size VM đã tạo
#
# Giới hạn Always Free của A1 là TỔNG 2 OCPU / 12 GB cho cả tenancy, nên có thể
# lấy 2 VM 1 OCPU / 6 GB thay vì resize: sau khi có VM đầu, chạy lại với
# `launch --force --sizes "1:6"` để lấy VM thứ hai.
#
# Tuỳ chọn:
#   --subnet-id OCID       subnet public để đặt VM (mặc định: tự dùng subnet duy nhất trong tenancy)
#   --ad TÊN               availability domain, dùng nhiều lần được (mặc định: thử tất cả)
#   --fault-domain TÊN     FAULT-DOMAIN-1/2/3, dùng nhiều lần được (mặc định: thử cả 3)
#   --image-id OCID        ảnh ARM (mặc định: Canonical Ubuntu mới nhất tương thích A1)
#   --os-version PHIÊNBẢN  phiên bản Ubuntu, mặc định 24.04
#   --sizes "2:12 1:6"     các size OCPU:GB thử theo thứ tự trong mỗi vòng
#                          (launch mặc định "2:12 2:8 1:6 1:4"; giới hạn free là 2 OCPU / 12 GB)
#   --ocpus N              size mong muốn của resize, mặc định 2
#   --memory-gbs N         dung lượng mong muốn của resize, mặc định 12
#   --instance-id OCID     VM cần resize (mặc định: đọc từ lần launch thành công gần nhất)
#   --name TÊN             tên hiển thị của VM, mặc định void
#   --ssh-key FILE         file public key để SSH, mặc định ~/.ssh/id_ed25519.pub
#   --boot-gbs N           dung lượng ổ, mặc định 50 (Always Free cho tối đa 200 GB)
#   --interval GIÂY        thời gian nghỉ giữa các vòng, mặc định 60
#   --max-rounds N         dừng sau N vòng, mặc định 0 (không giới hạn)
#   --notify URL|TOPIC     gửi thông báo qua ntfy khi tạo được VM hoặc khi script dừng,
#                          ví dụ: --notify ntfy.sh/ten-topic-bi-mat (hoặc đặt biến NTFY_TOPIC)
#   --force                bỏ qua cảnh báo khi tenancy đã có VM A1
#   --dry-run              chỉ in kế hoạch
#   --profile TÊN          profile trong ~/.oci/config, mặc định DEFAULT

set -uo pipefail

SHAPE="VM.Standard.A1.Flex"
MAX_FREE_OCPUS=2
MAX_FREE_GBS=12

SUBNET_ID=""
IMAGE_ID=""
OS_VERSION="24.04"
SIZES="2:12 2:8 1:6 1:4"
OCPUS=2
MEMORY_GBS=12
INSTANCE_ID=""
NAME="void"
SSH_KEY=""
BOOT_GB=50
INTERVAL=60
MAX_ROUNDS=0
PROFILE="${OCI_PROFILE:-DEFAULT}"
NOTIFY="${NTFY_TOPIC:-}"
FORCE=0
DRY_RUN=0
ADS=()
FDS=()

SAVED_FILE="${HOME}/.oci/a1-last-launch.json"
LOCK_FILE="${HOME}/.oci/a1-launch.lock"

usage() {
    sed -n '/^# Cần có OCI CLI/,/^#   --profile/p' "$0" | sed 's/^# \{0,1\}//'
}

log() {
    printf '%s  %s\n' "$(date '+%Y-%m-%d %H:%M:%S')" "$*"
}

die() {
    log "LỖI: $*" >&2
    exit 1
}

# Gửi thông báo qua ntfy (nếu có cấu hình). Không bao giờ làm script dừng.
notify() {
    [ -n "$NOTIFY" ] || return 0
    local url="$NOTIFY"
    case "$url" in
        http://* | https://*) ;;
        *) url="https://$url" ;;
    esac
    curl -fsS -m 15 -H "Title: OCI A1" -d "$1" "$url" >/dev/null 2>&1 ||
        log "  (không gửi được thông báo tới $url)" >&2
    return 0
}

# ---------------------------------------------------------------- OCI CLI ----

TMP_DIR=$(mktemp -d)
trap 'rm -rf "$TMP_DIR"' EXIT
OUT="$TMP_DIR/out"
ERR="$TMP_DIR/err"

# Chạy lệnh CLI: stdout vào $OUT, stderr vào $ERR, trả về mã thoát của lệnh.
# --no-retry để chính script này quyết định lúc thử lại.
run_oci() {
    oci --profile "$PROFILE" --no-retry --connection-timeout 20 --read-timeout 60 "$@" >"$OUT" 2>"$ERR"
}

# In giá trị chuỗi của một key JSON từ output mặc định (mỗi key một dòng) của CLI.
json_values() {
    grep -oE "\"$1\": *\"[^\"]*\"" | sed -E "s/^\"$1\": *\"(.*)\"$/\1/"
}

# In giá trị số của một key JSON.
json_number() {
    grep -oE "\"$1\": *[0-9.]+" | sed -E "s/^\"$1\": *//"
}

# Phân loại lỗi của CLI:
#   capacity   = hết chỗ, thử lại sau
#   throttled  = bị giới hạn tốc độ, nghỉ lâu hơn
#   retry      = lỗi tạm thời (mạng, timeout)
#   quota      = đã dùng hết hạn mức A1 free, dừng
#   fatal      = lỗi cấu hình/xác thực, dừng
#   unknown    = không nhận dạng được
classify() {
    local text
    text="$(tr '[:upper:]' '[:lower:]' <"$1") $(tr '[:upper:]' '[:lower:]' <"$2")"
    case "$text" in
        *"out of host capacity"* | *"out of capacity"*) echo capacity ;;
        *"limitexceeded"* | *"service limits were exceeded"*) echo quota ;;
        *"toomanyrequests"* | *"throttl"*) echo throttled ;;
        *"notauthenticated"* | *"notauthorized"* | *"invalidparameter"* | *"unable to parse"* | *"not found"* | *"config file"*)
            echo fatal ;;
        *"timed out"* | *"timeout"* | *"connection"* | *"serviceunavailable"*) echo retry ;;
        *) echo unknown ;;
    esac
}

error_brief() {
    # CLI in cảnh báo trước, ServiceError (có "code" và "message") in sau nên lấy phần đó.
    local brief
    brief=$(grep -E '^[[:space:]]*"code":|^[[:space:]]*"message":' "$ERR" | sed -E 's/^[[:space:]]+//; s/,$//' | tr '\n' ' ')
    if [ -n "$brief" ]; then
        echo "$brief" | cut -c1-400
    else
        tr '\n' ' ' <"$ERR" | tail -c 400
    fi
}

# ------------------------------------------------------------- thu thập ----

# Đọc tenancy OCID và danh sách availability domain.
discover_base() {
    log "Đang đọc thông tin tenancy (profile $PROFILE) ..."
    run_oci iam availability-domain list --output json ||
        die "Không gọi được API. Kiểm tra ~/.oci/config và API key. Chi tiết: $(error_brief)"

    TENANCY_ID=$(json_values compartment-id <"$OUT" | grep '^ocid1\.tenancy\.' | head -1)
    [ -n "$TENANCY_ID" ] || die "Không đọc được tenancy OCID từ output của CLI."

    if [ ${#ADS[@]} -eq 0 ]; then
        while IFS= read -r ad; do
            [ -n "$ad" ] && ADS+=("$ad")
        done < <(json_values name <"$OUT")
    fi
    [ ${#ADS[@]} -gt 0 ] || die "Không có availability domain nào để thử. Truyền --ad TÊN."
}

# Hạn mức A1 còn lại ở từng AD. Chỉ cảnh báo, không dừng: nếu hạn mức bằng 0 thì
# thử lại bao lâu cũng không tạo được, và đó là lỗi hạn mức chứ không phải hết chỗ.
check_limits() {
    local ad lim val total_cores=0 got=0
    for ad in "${ADS[@]}"; do
        for lim in standard-a1-core-count standard-a1-memory-count; do
            if run_oci limits resource-availability get --service-name compute \
                --limit-name "$lim" --availability-domain "$ad" \
                --compartment-id "$TENANCY_ID" --output json; then
                val=$(json_number available <"$OUT" | head -1)
                log "Hạn mức $lim tại $ad: còn ${val:-?}"
                if [ "$lim" = standard-a1-core-count ] && [ -n "$val" ]; then
                    got=1
                    total_cores=$((total_cores + ${val%%.*}))
                fi
            else
                log "Không đọc được hạn mức $lim tại $ad (bỏ qua): $(error_brief)"
            fi
        done
    done
    if [ "$got" -eq 1 ] && [ "$total_cores" -eq 0 ]; then
        log "CẢNH BÁO: hạn mức A1 còn 0 OCPU ở mọi AD. Nếu đã có VM A1 thì đây là bình thường;"
        log "         nếu chưa có thì lỗi sẽ là LimitExceeded chứ không phải hết chỗ, hãy liên hệ Oracle."
    fi
}

discover() {
    local subnet_ids existing

    discover_base
    check_limits

    if [ -z "$IMAGE_ID" ]; then
        run_oci compute image list --compartment-id "$TENANCY_ID" \
            --operating-system "Canonical Ubuntu" --operating-system-version "$OS_VERSION" \
            --shape "$SHAPE" --sort-by TIMECREATED --sort-order DESC --output json ||
            die "Không lấy được danh sách ảnh. Chi tiết: $(error_brief)"
        IMAGE_ID=$(grep -oE '"ocid1\.image\.[^"]*' "$OUT" | head -1 | tr -d '"')
        IMAGE_NAME=$(json_values display-name <"$OUT" | head -1)
        [ -n "$IMAGE_ID" ] || die "Không tìm thấy ảnh Canonical Ubuntu $OS_VERSION cho shape $SHAPE. Truyền --image-id."
    fi

    if [ -z "$SUBNET_ID" ]; then
        run_oci network subnet list --compartment-id "$TENANCY_ID" --lifecycle-state AVAILABLE --all --output json ||
            die "Không lấy được danh sách subnet. Chi tiết: $(error_brief)"
        mapfile -t subnet_ids < <(grep -oE '"ocid1\.subnet\.[^"]*' "$OUT" | tr -d '"' | awk '!seen[$0]++')
        if [ "${#subnet_ids[@]}" -ne 1 ]; then
            die "Trong tenancy có ${#subnet_ids[@]} subnet ($(IFS=,; echo "${subnet_ids[*]}")). Hãy truyền --subnet-id OCID của subnet public."
        fi
        SUBNET_ID="${subnet_ids[0]}"
    fi

    run_oci compute instance list --compartment-id "$TENANCY_ID" --all --output json ||
        die "Không lấy được danh sách instance. Chi tiết: $(error_brief)"
    existing=$(grep -c "\"shape\": \"$SHAPE\"" "$OUT")
    if [ "$existing" -gt 0 ] && [ "$FORCE" -eq 0 ]; then
        die "Tenancy đã có $existing VM $SHAPE. Dùng 'resize' để nâng size, hoặc --force nếu thực sự muốn tạo thêm (ví dụ VM thứ hai với --sizes \"1:6\")."
    fi
}

print_plan() {
    local ad
    if [ "$ACTION" = "launch" ]; then
        log "Tenancy:            $TENANCY_ID"
        for ad in "${ADS[@]}"; do
            log "Availability domain: $ad"
        done
        log "Fault domain:       $(echo "${FDS[*]}" | tr ' ' ',')"
        log "Ảnh:                ${IMAGE_NAME:-?} ($IMAGE_ID)"
        log "Subnet:             $SUBNET_ID"
        log "Ổ:                  $BOOT_GB GB"
        log "SSH key:            $SSH_KEY"
        log "Các size thử:       $(echo "$SIZES" | tr ' ' ',')  (ưu tiên size đứng trước)"
    else
        log "VM cần resize:      $INSTANCE_ID"
        log "Size mong muốn:     $OCPUS OCPU / $MEMORY_GBS GB"
    fi
    log "Chu kỳ:             mỗi $INTERVAL giây, --max-rounds=$MAX_ROUNDS (0 = không giới hạn)"
    if [ -n "$NOTIFY" ]; then
        log "Thông báo:          $NOTIFY"
    else
        log "Thông báo:          tắt (dùng --notify ntfy.sh/TOPIC để bật)"
    fi
}

wait_for_public_ip() {
    local ip i
    for i in $(seq 1 36); do
        if run_oci compute instance list-vnics --instance-id "$1" \
            --query 'data[?"public-ip" != `null`]."public-ip" | [0]' --raw-output; then
            ip=$(tr -d '[:space:]' <"$OUT")
            case "$ip" in
                "" | null) ;;
                *)
                    log "IP public: $ip"
                    log "SSH: ssh ubuntu@$ip   (đợi 1-2 phút cho VM khởi động xong)"
                    log "Lưu ý: giữ CPU/RAM của VM trên 20% nếu không muốn bị Oracle coi là nhàn rỗi và thu hồi."
                    notify "IP public của VM: $ip (ssh ubuntu@$ip)"
                    return 0
                    ;;
            esac
        fi
        sleep 5
    done
    log "Chưa lấy được IP public sau 3 phút. Xem trong Console → Compute → Instances."
    notify "VM đã tạo nhưng chưa lấy được IP public sau 3 phút, xem trong Console."
}

# ---------------------------------------------------------------- vòng lặp ----

try_launch() {
    local ad="$1" fd="$2" ocpus="$3" mem="$4"
    if run_oci compute instance launch \
        --availability-domain "$ad" --fault-domain "$fd" \
        --compartment-id "$TENANCY_ID" --subnet-id "$SUBNET_ID" \
        --image-id "$IMAGE_ID" --shape "$SHAPE" \
        --shape-config "{\"ocpus\":$ocpus,\"memoryInGBs\":$mem}" \
        --display-name "$NAME" --ssh-authorized-keys-file "$SSH_KEY" \
        --boot-volume-size-in-gbs "$BOOT_GB" --assign-public-ip true --output json; then
        return 0
    fi
    RESULT=$(classify "$ERR" "$OUT")
    return 1
}

# VM vừa được tạo: lưu kết quả và chờ IP public.
report_created() {
    local ad="$1" fd="$2" ocpus="$3" mem="$4" instance_id
    instance_id=$(grep -oE '"ocid1\.instance\.[^"]*' "$OUT" | head -1 | tr -d '"')
    cp "$OUT" "$SAVED_FILE"
    log "ĐÃ TẠO ĐƯỢC VM: $ad / $fd, $ocpus OCPU / $mem GB"
    log "Instance id: $instance_id  (chi tiết lưu ở $SAVED_FILE)"
    notify "ĐÃ TẠO ĐƯỢC VM A1: $ocpus OCPU / $mem GB ($ad / $fd)"
    wait_for_public_ip "$instance_id"
}

# Nhịp ngắn hơn để thử, hoặc thất bại nếu không còn khoảng đáng kể (5 giây)
# giữa nhịp đang dùng và nhịp ngắn nhất đã bị chặn: lần đầu chia đôi nhịp đang
# dùng, sau đó lấy trung điểm. Chỉ gọi từ launch_loop.
next_probe_gap() {
    local probe=$(( gap / 2 ))
    [ "$bad_gap" -gt 0 ] && probe=$((( gap + bad_gap ) / 2 ))
    [ "$probe" -ge "$INTERVAL" ] || probe=$INTERVAL
    [ $(( gap - probe )) -ge 5 ] || return 1
    echo "$probe"
}

# Một lần gọi không bị chặn. Chỉ gọi từ launch_loop khi đang tiết kiệm lượt
# gọi. Chưa từng bị chặn khi thử thì thử nhịp ngắn hơn ngay; sau đó cứ 4 lần
# gọi hợp lệ ở cùng một nhịp thì thử lại.
accepted() {
    good_gap=$gap
    probing=0
    n_ok=$((n_ok + 1))
    [ "$n_ok" -ge 4 ] || [ "$bad_gap" -eq 0 ] || return 0
    n_ok=0
    probe=$(next_probe_gap) || return 0
    gap=$probe
    probing=1
}

# Phản ứng theo loại lỗi của lần gọi vừa rồi (RESULT).
# Trả về 0 nếu được gọi tiếp, mã khác nếu phải dừng. Chỉ gọi từ launch_loop.
handle_result() {
    local ad="$1" fd="$2" ocpus="$3" mem="$4"
    case "$RESULT" in
        capacity)
            unknown_streak=0
            log "  ${ad##*:}/${fd#FAULT-DOMAIN-}  $ocpus OCPU/$mem GB  → hết chỗ (lần gọi thứ $calls)"
            ;;
        throttled)
            unknown_streak=0
            n_ok=0
            if [ "$probing" -eq 1 ]; then
                # Chỉ nhịp ngắn hơn bị chặn: nhịp cũ vẫn dùng được, quay lại nhịp đó.
                bad_gap=$gap
                gap=$good_gap
                probing=0
                log "  Bị giới hạn tốc độ API ($(error_brief))"
                log "  Nhịp $bad_gap giây bị chặn, quay lại nhịp $gap giây."
            else
                # Cả nhịp đang dùng cũng bị chặn: lùi gấp đôi, tối đa 1 giờ.
                gap=$(( gap > 0 ? gap * 2 : INTERVAL * 5 ))
                [ "$gap" -le 3600 ] || gap=3600
                good_gap=0
                log "  Bị giới hạn tốc độ API ($(error_brief)), nghỉ $gap giây."
            fi
            ;;
        retry)
            unknown_streak=0
            log "  Lỗi tạm thời: $(error_brief)"
            ;;
        quota)
            log "Tenancy đã dùng hết hạn mức A1 free ($MAX_FREE_OCPUS OCPU / $MAX_FREE_GBS GB). Dừng."
            return 3
            ;;
        fatal)
            log "Lỗi cấu hình hoặc xác thực, thử lại cũng không được. Dừng." >&2
            cat "$ERR" >&2
            return 4
            ;;
        unknown)
            unknown_streak=$((unknown_streak + 1))
            if [ "$unknown_streak" -ge 5 ]; then
                log "5 lỗi không nhận dạng được liên tiếp. Dừng." >&2
                cat "$ERR" >&2
                return 5
            fi
            [ "$unknown_streak" -eq 1 ] && {
                log "  Lỗi không nhận dạng được (thử thêm tới 5 lần): $(error_brief)" >&2
            }
            ;;
    esac
    return 0
}

# Chế độ thường: mỗi vòng thử mọi tổ hợp (AD, size, fault domain), size ưu tiên
# đứng trước và được thử ở cả 3 fault domain trước khi sang size nhỏ hơn.
#
# Khi bị Oracle chặn (429), chuyển sang chế độ tiết kiệm: mỗi vòng một lần gọi,
# luân phiên qua các tổ hợp, nghỉ `gap` giây. `good_gap` là nhịp gần nhất được
# chấp nhận, `bad_gap` là nhịp ngắn nhất bị chặn khi thử, `probing` báo rằng
# lần gọi sắp tới là một lần thử.
launch_loop() {
    local round=0 calls=0 unknown_streak=0 gap=0 good_gap=0 bad_gap=0 n_ok=0 probing=0 probe=0 rc
    local tight=0 tight_i=0
    local ad fd size ocpus mem combos=()
    for ad in "${ADS[@]}"; do
        for size in $SIZES; do
            for fd in "${FDS[@]}"; do
                combos+=("$ad"$'\t'"$fd"$'\t'"$size")
            done
        done
    done
    RESULT=""
    while :; do
        round=$((round + 1))
        if [ "$tight" -eq 1 ]; then
            IFS=$'\t' read -r ad fd size <<<"${combos[$((tight_i % ${#combos[@]}))]}"
            tight_i=$((tight_i + 1))
            ocpus="${size%%:*}"
            mem="${size##*:}"
            calls=$((calls + 1))
            if try_launch "$ad" "$fd" "$ocpus" "$mem"; then
                report_created "$ad" "$fd" "$ocpus" "$mem"
                return 0
            fi
            handle_result "$ad" "$fd" "$ocpus" "$mem"
            rc=$?
            [ "$rc" -eq 0 ] || return "$rc"
        else
            for ad in "${ADS[@]}"; do
                for size in $SIZES; do
                    ocpus="${size%%:*}"
                    mem="${size##*:}"
                    for fd in "${FDS[@]}"; do
                        calls=$((calls + 1))
                        if try_launch "$ad" "$fd" "$ocpus" "$mem"; then
                            report_created "$ad" "$fd" "$ocpus" "$mem"
                            return 0
                        fi
                        handle_result "$ad" "$fd" "$ocpus" "$mem"
                        rc=$?
                        [ "$rc" -eq 0 ] || return "$rc"
                        # Bị chặn là cả tenant bị chặn: bỏ qua phần còn lại của vòng này.
                        [ "$RESULT" = throttled ] && break 3
                        sleep 2
                    done
                done
            done
        fi
        if [ "$MAX_ROUNDS" -gt 0 ] && [ "$round" -ge "$MAX_ROUNDS" ]; then
            log "Đã thử $round vòng ($calls lần gọi) mà vẫn chưa có chỗ. Dừng theo --max-rounds."
            return 2
        fi
        if [ "$RESULT" = throttled ]; then
            tight=1
            sleep "$gap"
        elif [ "$tight" -eq 1 ]; then
            accepted
            sleep "$gap"
        else
            sleep "$INTERVAL"
        fi
    done
}

resolve_instance() {
    [ -n "$INSTANCE_ID" ] && return 0
    [ -f "$SAVED_FILE" ] || die "Thiếu --instance-id (và không có file $SAVED_FILE)."
    INSTANCE_ID=$(grep -oE '"ocid1\.instance\.[^"]*' "$SAVED_FILE" | head -1 | tr -d '"')
    [ -n "$INSTANCE_ID" ] || die "Không đọc được instance id từ $SAVED_FILE. Truyền --instance-id."
}

resize_loop() {
    local round=0
    while :; do
        round=$((round + 1))
        if run_oci compute instance update --instance-id "$INSTANCE_ID" --shape "$SHAPE" \
            --shape-config "{\"ocpus\":$OCPUS,\"memoryInGBs\":$MEMORY_GBS}" --force --output json; then
            log "ĐÃ GỬI YÊU CẦU NÂNG SIZE THÀNH CÔNG. VM có thể khởi động lại trong vài phút."
            notify "Đã gửi yêu cầu nâng size VM lên $OCPUS OCPU / $MEMORY_GBS GB."
            return 0
        fi
        case "$(classify "$ERR" "$OUT")" in
            capacity)
                log "  $INSTANCE_ID  $OCPUS OCPU/$MEMORY_GBS GB  → hết chỗ (vòng $round)"
                ;;
            retry) log "  Lỗi tạm thời: $(error_brief)" ;;
            throttled)
                log "  Bị giới hạn tốc độ API, nghỉ $((INTERVAL * 5)) giây."
                sleep $((INTERVAL * 5))
                ;;
            quota)
                log "Vượt hạn mức A1 free ($MAX_FREE_OCPUS OCPU / $MAX_FREE_GBS GB). Dừng."
                return 3
                ;;
            *)
                log "Lỗi, dừng." >&2
                cat "$ERR" >&2
                return 4
                ;;
        esac
        if [ "$MAX_ROUNDS" -gt 0 ] && [ "$round" -ge "$MAX_ROUNDS" ]; then
            log "Đã thử $round vòng mà vẫn chưa có chỗ. Dừng theo --max-rounds."
            return 2
        fi
        sleep "$INTERVAL"
    done
}

# ------------------------------------------------------------------ chính ----

ACTION="${1:-}"
[ $# -gt 0 ] && shift
case "$ACTION" in
    launch | resize | check) ;;
    -h | --help | help)
        usage
        exit 0
        ;;
    *)
        usage >&2
        exit 1
        ;;
esac

while [ $# -gt 0 ]; do
    case "$1" in
        --subnet-id) SUBNET_ID="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --ad) ADS+=("${2:?Thiếu giá trị cho $1}"); shift 2 ;;
        --fault-domain) FDS+=("${2:?Thiếu giá trị cho $1}"); shift 2 ;;
        --image-id) IMAGE_ID="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --os-version) OS_VERSION="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --sizes) SIZES="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --ocpus) OCPUS="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --memory-gbs) MEMORY_GBS="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --instance-id) INSTANCE_ID="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --name) NAME="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --ssh-key) SSH_KEY="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --boot-gbs) BOOT_GB="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --interval) INTERVAL="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --max-rounds) MAX_ROUNDS="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --notify) NOTIFY="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --profile) PROFILE="${2:?Thiếu giá trị cho $1}"; shift 2 ;;
        --force) FORCE=1; shift ;;
        --dry-run) DRY_RUN=1; shift ;;
        *)
            echo "Tuỳ chọn không hợp lệ: $1" >&2
            usage >&2
            exit 1
            ;;
    esac
done

command -v oci >/dev/null 2>&1 ||
    die "Chưa có OCI CLI. Cài bằng: uv tool install oci-cli  (hoặc: pip install oci-cli)"
if [ -n "$NOTIFY" ]; then
    command -v curl >/dev/null 2>&1 || die "--notify cần curl."
fi

[[ "$INTERVAL" =~ ^[0-9]+$ ]] && [ "$INTERVAL" -ge 30 ] || die "--interval phải là số giây từ 30 trở lên."
[[ "$MAX_ROUNDS" =~ ^[0-9]+$ ]] || die "--max-rounds phải là số nguyên không âm."

# Giới hạn của Always Free: vượt quá là bị tính tiền (hoặc bị từ chối với tài khoản free).
if [ "$ACTION" = "launch" ]; then
    if [ -z "$SSH_KEY" ]; then
        SSH_KEY="$HOME/.ssh/id_ed25519.pub"
        [ -f "$SSH_KEY" ] || SSH_KEY="$HOME/.ssh/id_rsa.pub"
    fi
    [ -f "$SSH_KEY" ] || die "Không tìm thấy public key tại $SSH_KEY. Tạo bằng: ssh-keygen -t ed25519"

    [ -n "$SIZES" ] || die "--sizes không được rỗng."
    for size in $SIZES; do
        [[ "$size" =~ ^[1-9][0-9]*:[1-9][0-9]*$ ]] || die "Sai định dạng size '$size' (phải là OCPU:GB, ví dụ 2:12)."
        [ "${size%%:*}" -le "$MAX_FREE_OCPUS" ] && [ "${size##*:}" -le "$MAX_FREE_GBS" ] ||
            die "Size '$size' vượt hạn mức Always Free ($MAX_FREE_OCPUS OCPU / $MAX_FREE_GBS GB)."
    done

    [ ${#FDS[@]} -gt 0 ] || FDS=(FAULT-DOMAIN-1 FAULT-DOMAIN-2 FAULT-DOMAIN-3)
    for fd in "${FDS[@]}"; do
        [[ "$fd" =~ ^FAULT-DOMAIN-[1-3]$ ]] || die "Sai fault domain '$fd' (phải là FAULT-DOMAIN-1, FAULT-DOMAIN-2 hoặc FAULT-DOMAIN-3)."
    done
elif [ "$ACTION" = "resize" ]; then
    [ "$OCPUS" -le "$MAX_FREE_OCPUS" ] 2>/dev/null || die "--ocpus vượt hạn mức Always Free."
    [ "$MEMORY_GBS" -le "$MAX_FREE_GBS" ] 2>/dev/null || die "--memory-gbs vượt hạn mức Always Free."
fi

TENANCY_ID=""
IMAGE_NAME=""
RESULT=""
case "$ACTION" in
    launch) discover ;;
    resize) resolve_instance ;;
    check)
        discover_base
        check_limits
        exit 0
        ;;
esac
print_plan

if [ "$DRY_RUN" -eq 1 ]; then
    log "Dry-run: dừng ở đây, không gọi API tạo/đổi VM."
    exit 0
fi

# Hai tiến trình cùng gọi API chỉ làm bị chặn (429) nhanh hơn, không tăng cơ hội.
if command -v flock >/dev/null 2>&1; then
    mkdir -p "$(dirname "$LOCK_FILE")"
    exec 9>"$LOCK_FILE"
    flock -n 9 || die "Đã có một tiến trình launch-a1.sh khác đang chạy (khoá: $LOCK_FILE)."
fi

if [ "$ACTION" = "launch" ]; then
    log "Bắt đầu thử tạo. Để script chạy nền; Ctrl+C để dừng."
    launch_loop
else
    log "Bắt đầu thử nâng size. Ctrl+C để dừng."
    resize_loop
fi
rc=$?
[ "$rc" -eq 0 ] || notify "Script launch-a1.sh đã dừng (mã $rc), chưa tạo được VM. Xem log."
exit "$rc"