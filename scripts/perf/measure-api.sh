#!/usr/bin/env bash
# Đo latency của một API bằng curl.
#
# Cách dùng:
#   bash scripts/perf/measure-api.sh 'http://localhost:8082/public/pets?page=0&size=8' 100
#
# Tham số:
#   $1 = URL (bắt buộc)
#   $2 = số request (mặc định 100)
#   $3 = file output (mặc định /tmp/petzone_times.txt)

set -euo pipefail

URL="${1:?Cách dùng: $0 '<URL>' [số_request] [file_output]}"
COUNT="${2:-100}"
OUT="${3:-/tmp/petzone_times.txt}"

echo "URL: $URL"
echo "Số request: $COUNT"
echo "Đang đo..."

: > "$OUT"
for _ in $(seq 1 "$COUNT"); do
  curl -s -o /dev/null -w '%{http_code} %{time_total}\n' "$URL" >> "$OUT"
done

# Tách status code và thời gian
awk '{print $2}' "$OUT" > "${OUT}.times"
awk '{print $1}' "$OUT" | sort -u | tr '\n' ' ' | sed 's/^/HTTP status: /;s/$/\n/'

awk '{s+=$1} END {printf "avg  = %.3f s\n", s/NR}' "${OUT}.times"
sort -n "${OUT}.times" | awk '
  {a[NR]=$1}
  END {
    printf "min  = %.3f s\n", a[1];
    printf "p50  = %.3f s\n", a[int(NR*0.50)];
    printf "p95  = %.3f s\n", a[int(NR*0.95)];
    printf "p99  = %.3f s\n", a[int(NR*0.99)];
    printf "max  = %.3f s\n", a[NR];
  }'

echo "Chi tiết: $OUT"
