#!/usr/bin/env bash
# Kiểm thử vòng lặp của launch-a1.sh bằng OCI CLI giả (không gọi API thật, chạy tức thì).
#   scripts/oci/test-launch-a1.sh [đường-dẫn-đến-launch-a1.sh]
set -uo pipefail

SCRIPT="${1:-$(dirname "$(readlink -f "$0")")/launch-a1.sh}"
D=$(mktemp -d)
trap 'rm -rf "$D"' EXIT
export PZ_MOCK_DIR="$D" # thư mục dùng chung giữa bộ test và CLI giả
PASS=0
FAIL=0
ok() { PASS=$((PASS + 1)); }
bad() { FAIL=$((FAIL + 1)); echo "  ✗ $*"; }
check() {
    local label=$1 want=$2 got=$3
    if [ "$want" = "$got" ]; then ok; else bad "$label: muốn [$want], được [$got]"; fi
}

mkdir -p "$D/bin" "$D/home/.ssh" "$D/home/.oci"
echo "ssh-ed25519 AAAA test" >"$D/home/.ssh/id_ed25519.pub"

# CLI giả: các lệnh liệt kê trả về dữ liệu cố định. Mỗi lần "instance launch" chọn
# phản hồi theo một trong hai cách:
#   - có file $D/limit: mô phỏng Oracle, chặn khi hai lần gọi hợp lệ cách nhau
#     dưới LIMIT giây (tính theo đồng hồ giả $D/clock);
#   - không có: lấy phản hồi kế tiếp trong file $D/seq (cap, thr, quota, fatal, unk, ok).
cat >"$D/bin/oci" <<'EOF'
#!/usr/bin/env bash
D=$PZ_MOCK_DIR
case "$*" in
  *"availability-domain list"*)
    echo '[{"compartment-id":"ocid1.tenancy.oc1..aaaaaaaat","id":"ocid1.availabilitydomain.oc1..ad1","name":"TEST-REGION-1-AD-1"}]' ;;
  *"compute image list"*)
    echo '[{"display-name":"Canonical-Ubuntu-24.04-aarch64-test","id":"ocid1.image.oc1..aaaaaaaai"}]' ;;
  *"network subnet list"*)
    echo '[{"display-name":"void-subnet","id":"ocid1.subnet.oc1..aaaaaaaas"}]' ;;
  *"compute instance list --compartment-id"*)
    echo "" ;;
  *"compute instance launch"*)
    idx=$(cat "$D/i" 2>/dev/null || echo 0)
    echo $((idx + 1)) >"$D/i"
    o="?" ad="?"
    [[ "$*" =~ \"ocpus\":([0-9]+), ]] && o="${BASH_REMATCH[1]}"
    prev=""
    for a in "$@"; do
      [ "$prev" = "--availability-domain" ] && ad="${a#TEST-REGION-1-}"
      [ "$prev" = "--display-name" ] && echo "$a" >>"$D/names"
      prev="$a"
    done
    if [ -f "$D/limit" ]; then
      now=$(cat "$D/clock")
      last=$(cat "$D/lastok" 2>/dev/null || echo -999999)
      if [ $((now - last)) -lt "$(cat "$D/limit")" ]; then
        r=thr
      else
        r=cap
        echo "$now" >"$D/lastok"
      fi
    else
      r=$(sed -n "$((idx + 1))p" "$D/seq")
    fi
    echo "$((idx + 1)):$r:$o:$ad" >>"$D/calls"
    case "$r" in
      cap) echo 'ServiceError: {"code": "InternalError", "message": "Out of host capacity."}' >&2; exit 1 ;;
      thr) echo 'ServiceError: {"code": "TooManyRequests", "message": "Too many requests for the tenant"}' >&2; exit 1 ;;
      quota) echo 'ServiceError: {"code": "LimitExceeded", "message": "The following service limits were exceeded: standard-a1-core-count."}' >&2; exit 1 ;;
      fatal) echo 'ServiceError: {"code": "NotAuthenticated", "message": "The required information to complete authentication was not provided."}' >&2; exit 1 ;;
      unk) echo 'ServiceError: {"code": "SomethingElse", "message": "boom"}' >&2; exit 1 ;;
      ok) echo '{"data": {"id": "ocid1.instance.oc1..aaaaaaaainst1", "display-name": "void", "shape": "VM.Standard.A1.Flex"}}' ;;
      *) echo "mock: hết kịch bản" >&2; exit 99 ;;
    esac ;;
  *"instance list-vnics"*) echo '"203.0.113.7"' ;;
  *) echo "mock: lệnh không biết: $*" >&2; exit 99 ;;
esac
EOF
chmod +x "$D/bin/oci"

# sleep thật được thay bằng ghi log và tăng đồng hồ giả để kịch bản chạy tức thì.
sleep() {
    echo "$*" >>"$SLEEP_LOG"
    echo $(( $(cat "$CLOCK") + $1 )) >"$CLOCK"
}
export -f sleep
export SLEEP_LOG="$D/sleeps" CLOCK="$D/clock"

# scenario TÊN INTERVAL [tuỳ chọn thêm của script] -- CÁC PHẢN HỒI
# (hoặc: LIMIT=giây để dùng chế độ mô phỏng Oracle, khi đó không cần phản hồi)
scenario() {
    local name=$1 interval=$2
    shift 2
    local extra=()
    while [ "${1:-}" != "--" ]; do extra+=("$1"); shift; done
    shift
    echo 0 >"$D/i"
    : >"$D/calls"
    : >"$D/sleeps"
    echo 0 >"$D/clock"
    rm -f "$D/limit" "$D/lastok" "$D/names" "$D/home/.oci/a1-last-launch.json"
    [ -z "${LIMIT:-}" ] || echo "$LIMIT" >"$D/limit"
    printf '%s\n' "$@" >"$D/seq"
    HOME="$D/home" PATH="$D/bin:$PATH" bash "$SCRIPT" launch --interval "$interval" "${extra[@]}" >"$D/out" 2>&1
    echo "$?" >"$D/exit"
    echo "[$name] ${LIMIT:+Oracle giả: giới hạn $LIMIT giây; }tuỳ chọn: ${extra[*]:-<không>}"
}
sleeps() { paste -sd' ' "$D/sleeps"; }
calls() { paste -sd' ' "$D/calls"; }
ncalls() { wc -l <"$D/calls"; }
count() { grep -c ":$1:" "$D/calls"; } # số lần gọi có loại phản hồi cho trước
last_sleeps() { tail -n "$1" "$D/sleeps" | paste -sd' ' -; }
saved_ok() { grep -q 'ocid1\.instance\.' "$D/home/.oci/a1-last-launch.json" 2>/dev/null && echo yes || echo no; }
A1=":AD-1"

# ---- chưa từng bị chặn: mỗi vòng thử hết các size ----
scenario "H: hết chỗ thì thử size tiếp theo" 30 -- cap cap cap ok
check "H exit" 0 "$(cat "$D/exit")"
check "H các lần gọi" "1:cap:2$A1 2:cap:1$A1 3:cap:2$A1 4:ok:1$A1" "$(calls)"
check "H các lần nghỉ" "2 2 30 2" "$(sleeps)"
check "H tên VM mặc định" "void" "$(sort -u "$D/names" | paste -sd, -)"

scenario "G: 2 vòng hết chỗ thì dừng theo --max-rounds" 30 --max-rounds 2 -- cap cap
check "G exit" 2 "$(cat "$D/exit")"
check "G số lần gọi" 4 "$(ncalls)"
check "G các lần nghỉ" "2 2 30 2 2" "$(sleeps)"

scenario "Q: hết hạn mức thì dừng (mã 3)" 30 -- quota
check "Q exit" 3 "$(cat "$D/exit")"
check "Q số lần gọi" 1 "$(ncalls)"

scenario "FA: lỗi cấu hình thì dừng (mã 4)" 30 -- fatal
check "FA exit" 4 "$(cat "$D/exit")"

scenario "U: 5 lỗi lạ liên tiếp thì dừng (mã 5)" 30 -- unk unk unk unk unk
check "U exit" 5 "$(cat "$D/exit")"
check "U số lần gọi" 5 "$(ncalls)"

# ---- bị chặn 429 ----
scenario "D: hết chỗ → 429 → vòng sau gọi lại size đầu" 30 -- cap thr ok
check "D exit" 0 "$(cat "$D/exit")"
check "D số lần gọi" 3 "$(ncalls)"
check "D các lần nghỉ" "2 150" "$(sleeps)"
check "D vòng sau gọi size đầu" "1:cap:2$A1 2:thr:1$A1 3:ok:2$A1" "$(calls)"

scenario "A: hết chỗ → 429 → hết chỗ → thành công" 30 -- cap thr cap ok
check "A exit" 0 "$(cat "$D/exit")"
check "A số lần gọi" 4 "$(ncalls)"
check "A các lần nghỉ" "2 150 75" "$(sleeps)"
check "A log 429 có mã lỗi" 1 "$(grep -c 'Bị giới hạn tốc độ API (.*"code": "TooManyRequests".*nghỉ 150 giây' "$D/out")"
check "A tạo thành công" 1 "$(grep -c 'ĐÃ TẠO ĐƯỢC VM' "$D/out")"
check "A lưu kết quả" yes "$(saved_ok)"

scenario "B: 429 liên tiếp ở nhịp đang dùng thì lùi gấp đôi" 30 -- thr thr thr ok
check "B exit" 0 "$(cat "$D/exit")"
check "B số lần gọi" 4 "$(ncalls)"
check "B các lần nghỉ" "150 300 600" "$(sleeps)"
check "B log nghỉ 150,300,600" "3" "$(grep -cE 'nghỉ (150|300|600) giây' "$D/out")"

scenario "C: thử nhịp ngắn hơn mà bị chặn thì quay lại nhịp cũ" 30 -- thr cap thr ok
check "C exit" 0 "$(cat "$D/exit")"
check "C các lần nghỉ" "150 75 150" "$(sleeps)"
check "C log quay lại nhịp cũ" 1 "$(grep -c 'Nhịp 75 giây bị chặn, quay lại nhịp 150 giây' "$D/out")"
check "C không lùi gấp đôi" 0 "$(grep -c 'nghỉ 300 giây' "$D/out")"

scenario "E: trần 1 giờ" 30 -- thr thr thr thr thr thr thr ok
check "E exit" 0 "$(cat "$D/exit")"
check "E các lần nghỉ" "150 300 600 1200 2400 3600 3600" "$(sleeps)"

scenario "F: chu kỳ 120 giây" 120 -- thr thr thr thr thr ok
check "F các lần nghỉ" "600 1200 2400 3600 3600" "$(sleeps)"

# ---- chế độ tiết kiệm: sau 429 mỗi vòng một lần gọi, luân phiên size ----
scenario "T1: sau 429 luân phiên size và thử nhịp ngắn dần" 30 -- cap cap thr cap cap cap ok
check "T1 exit" 0 "$(cat "$D/exit")"
check "T1 các lần gọi" "1:cap:2$A1 2:cap:1$A1 3:thr:2$A1 4:cap:2$A1 5:cap:1$A1 6:cap:2$A1 7:ok:1$A1" "$(calls)"
check "T1 các lần nghỉ" "2 2 30 150 75 37 30" "$(sleeps)"

scenario "T2: bị chặn khi thử thì về nhịp cũ, đợi 4 lần hợp lệ mới thử lại" 30 -- cap thr cap thr cap ok
check "T2 exit" 0 "$(cat "$D/exit")"
check "T2 các lần gọi" "1:cap:2$A1 2:thr:1$A1 3:cap:2$A1 4:thr:1$A1 5:cap:2$A1 6:ok:1$A1" "$(calls)"
check "T2 các lần nghỉ" "2 150 75 150 150" "$(sleeps)"

scenario "T3: hai availability domain thì luân phiên qua cả 4 cặp" 30 --ad AD1 --ad AD2 -- thr cap cap cap cap ok
check "T3 exit" 0 "$(cat "$D/exit")"
check "T3 các lần gọi" "1:thr:2:AD1 2:cap:2:AD1 3:cap:1:AD1 4:cap:2:AD2 5:cap:1:AD2 6:ok:2:AD1" "$(calls)"

scenario "T4: một size duy nhất ở chế độ tiết kiệm" 30 --sizes "1:6" -- thr cap ok
check "T4 exit" 0 "$(cat "$D/exit")"
check "T4 các lần gọi" "1:thr:1$A1 2:cap:1$A1 3:ok:1$A1" "$(calls)"
check "T4 các lần nghỉ" "150 75" "$(sleeps)"

scenario "T5: lỗi tạm thời cũng tính là một lần gọi hợp lệ" 30 -- thr cap unk cap ok
check "T5 exit" 0 "$(cat "$D/exit")"
check "T5 các lần nghỉ" "150 75 37 30" "$(sleeps)"

scenario "T6: chế độ tiết kiệm với --max-rounds vẫn dừng đúng" 30 --max-rounds 3 -- thr cap cap
check "T6 exit" 2 "$(cat "$D/exit")"
check "T6 số lần gọi" 3 "$(ncalls)"

# thr, cap, thr, cap×8, thr, cap×8, thr, cap×8, ok
s=(thr cap thr)
for i in 1 2 3 4 5 6 7 8; do s+=(cap); done
s+=(thr)
for i in 1 2 3 4 5 6 7 8; do s+=(cap); done
s+=(thr)
for i in 1 2 3 4 5 6 7 8; do s+=(cap); done
s+=(ok)
scenario "T7: chia đôi có nhớ để tiến sát giới hạn rồi dừng thử" 30 -- "${s[@]}"
check "T7 exit" 0 "$(cat "$D/exit")"
check "T7 số lần gọi" 30 "$(ncalls)"
check "T7 các lần nghỉ" "150 75 150 150 150 150 112 112 112 112 93 112 112 112 112 102 102 102 102 97 102 102 102 102 102 102 102 102 102" "$(sleeps)"
check "T7 các lần bị chặn khi thử" "3" "$(grep -c 'giây bị chặn, quay lại' "$D/out")"
check "T7 nhịp cuối" "102" "$(tail -n 1 "$D/sleeps")"

scenario "T8: nhịp đang dùng cũng bị chặn thì lùi gấp đôi rồi tìm lại" 30 -- thr cap thr cap thr cap cap cap cap cap cap cap cap ok
check "T8 exit" 0 "$(cat "$D/exit")"
check "T8 số lần gọi" 14 "$(ncalls)"
check "T8 các lần nghỉ" "150 75 150 150 300 300 300 300 187 187 187 187 131" "$(sleeps)"
check "T8 log lùi gấp đôi" 1 "$(grep -c 'nghỉ 300 giây' "$D/out")"

# ---- mô phỏng Oracle: chặn khi hai lần gọi hợp lệ cách nhau dưới LIMIT giây ----
LIMIT=100
scenario "T9: Oracle chỉ nhận cách nhau ≥100 giây" 60 --max-rounds 60 --
check "T9 exit" 2 "$(cat "$D/exit")"
check "T9 số lần gọi hợp lệ" 57 "$(count cap)"
check "T9 số lần bị chặn" 4 "$(count thr)"
check "T9 10 lần nghỉ cuối đều là 102 giây" "102 102 102 102 102 102 102 102 102 102" "$(last_sleeps 10)"

LIMIT=130
scenario "T10: Oracle chỉ nhận cách nhau ≥130 giây" 60 --max-rounds 40 --
check "T10 exit" 2 "$(cat "$D/exit")"
check "T10 số lần gọi hợp lệ" 36 "$(count cap)"
check "T10 số lần bị chặn" 5 "$(count thr)"
check "T10 10 lần nghỉ cuối đều là 131 giây" "131 131 131 131 131 131 131 131 131 131" "$(last_sleeps 10)"

echo
echo "Kết quả: $PASS đạt, $FAIL lỗi"
[ "$FAIL" -eq 0 ]
