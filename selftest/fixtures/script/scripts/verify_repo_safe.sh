#!/usr/bin/env bash
set -euo pipefail
PROJECT_DIR="$(cd "$(dirname "$0")/.." && pwd)"
cd "$PROJECT_DIR"

if find . -type f \( -iname '*.jks' -o -iname '*.keystore' -o -iname '*.p12' -o -iname '*.pfx' \) -print -quit | grep -q .; then
  echo "FAIL: private signing file found in public source." >&2
  exit 1
fi
[[ ! -d signing ]] || { echo "FAIL: signing directory must not be public." >&2; exit 1; }
if rg -n --hidden --glob '!scripts/verify_repo_safe.sh' \
  '(^|[[:space:]])(STORE_PASSWORD|KEY_PASSWORD)="[^$][^"]*"|SIGNING_(STORE|KEY)_PASSWORD=[[:alnum:]_ -]+|--(ks|key)-pass[[:space:]]+"pass:[^$]' .; then
  echo "FAIL: embedded signing password found in public source." >&2
  exit 1
fi
if rg -n --hidden 'BEGIN (RSA |EC |OPENSSH )?PRIVATE KEY' .; then
  echo "FAIL: private key material found in public source." >&2
  exit 1
fi
printf 'PASS: repository contains no keystore or embedded signing password\n'
