#!/usr/bin/env bash
# Ep 74 · the test, a start that works, and a start that refuses.
cd "$(dirname "$0")"

echo "== 1. The test: one context per setting, each refused for a reason"
./mvnw -q test || exit 1

echo
echo "== 2. Start with the defaults (adapter=console)"
./mvnw -q spring-boot:run

echo
echo "== 3. Start against the real Resend API with a key but no redirect address"
./mvnw -q spring-boot:run \
  -Dspring-boot.run.arguments="--shopcentral.mail.adapter=resend --shopcentral.mail.resend.api-key=re_123" 2>&1 \
  | sed -n '/APPLICATION FAILED TO START/,/^Action:/p'
echo "(the application stopped before doing anything: that is the point)"
