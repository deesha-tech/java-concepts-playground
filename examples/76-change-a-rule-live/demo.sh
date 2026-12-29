#!/usr/bin/env bash
# Ep 76 · change a rule in Git, refresh, and the running order service enforces it. No restart.
set -euo pipefail
cd "$(dirname "$0")"

KEY=shopcentral.feature-flags.max-quantity-per-line
WORK="$PWD/target/demo"
REPO="$WORK/config-repo"
ORDER=http://127.0.0.1:8083

step() { printf '\n== %s\n' "$*"; }
max_quantity() { curl -s "$ORDER/api/config/feature-flags" | sed -E 's/.*"maxQuantityPerLine":([0-9]+).*/\1/'; }
wait_for() {  # url, name
  for _ in $(seq 1 90); do
    curl -s -o /dev/null "$1" && return 0
    sleep 1
  done
  echo "$2 did not start; see $WORK/$2.log" >&2
  exit 1
}

PIDS=()
cleanup() { for pid in "${PIDS[@]:-}"; do [ -n "$pid" ] && kill "$pid" 2>/dev/null || true; done; }
trap cleanup EXIT

step "Build the config server and the order service"
./mvnw -q -B -DskipTests package

step "Make a Git repository from config-repo/ (max-quantity-per-line=10)"
rm -rf "$WORK" && mkdir -p "$REPO"
cp config-repo/*.properties "$REPO/"
git -C "$REPO" init -q -b main
git -C "$REPO" add .
git -C "$REPO" -c user.name=ops -c user.email=ops@shopcentral.test commit -q -m "ShopCentral configuration"
git -C "$REPO" log --oneline

step "Start the config server (8888) on that repository, then the order service (8083)"
CONFIG_GIT_URI="file://$REPO" java -jar config-server/target/config-server-0.1.0.jar > "$WORK/config-server.log" 2>&1 &
PIDS+=($!)
wait_for http://127.0.0.1:8888/actuator/health config-server
java -jar order-service/target/order-service-0.1.0.jar > "$WORK/order-service.log" 2>&1 &
PIDS+=($!)
wait_for "$ORDER/actuator/health" order-service
echo "GET /api/config/feature-flags -> maxQuantityPerLine $(max_quantity)"

step "Commit max-quantity-per-line=7 to the configuration repository"
sed -i.bak "s/^$KEY=.*/$KEY=7/" "$REPO/order-service.properties" && rm "$REPO/order-service.properties.bak"
git -C "$REPO" -c user.name=ops -c user.email=ops@shopcentral.test commit -q -am "Max 7 units per line"
git -C "$REPO" log --oneline -1
echo "GET /api/config/feature-flags -> maxQuantityPerLine $(max_quantity)   (the service read its settings at start)"

step "POST /actuator/refresh on the order service"
echo "-> $(curl -s -X POST "$ORDER/actuator/refresh")   (the keys whose value changed)"
echo "GET /api/config/feature-flags -> maxQuantityPerLine $(max_quantity)"

step "The rule is in force: add 8 units of TEA-ASM-250G to a cart line"
curl -s -w '\n-> HTTP %{http_code}\n' -X POST "$ORDER/api/cart/line-items" \
  -H 'Content-Type: application/json' -d '{"sku":"TEA-ASM-250G","quantity":8}'
echo "and 7 units:"
curl -s -w '\n-> HTTP %{http_code}\n' -X POST "$ORDER/api/cart/line-items" \
  -H 'Content-Type: application/json' -d '{"sku":"TEA-ASM-250G","quantity":7}'

step "Done. Both processes stop now; nothing was restarted along the way."
