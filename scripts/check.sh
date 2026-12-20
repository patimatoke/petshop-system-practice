#!/usr/bin/env bash
set -u

cd "$(dirname "${BASH_SOURCE[0]}")/.." || exit 1
base="${BASE_URL:-http://127.0.0.1:8080}"
base="${base%/}"

ok=0
fail=0

for service in buyers pet-product-orders notify; do
    if code="$(curl -s --max-time 8 -o /dev/null -w '%{http_code}' \
        "$base/health/$service")" && [[ "$code" == "200" ]]; then
        printf '[OK] %s отвечает %s\n' "$service" "$code"
        ((ok += 1))
    else
        printf '[FAIL] %s отвечает %s\n' "$service" "${code:-нет соединения}"
        ((fail += 1))
    fi
done

if logs="$(docker compose logs --no-color 2>&1)"; then
    errors="$(grep -c ' ERROR ' <<< "$logs")"
    printf 'Строк с ERROR в логах: %s\n' "$errors"
else
    printf '[FAIL] Не удалось прочитать логи Docker Compose\n'
    ((fail += 1))
fi

printf 'Итого: OK=%d, FAIL=%d\n' "$ok" "$fail"
((fail == 0))
