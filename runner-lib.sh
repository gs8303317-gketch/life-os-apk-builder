# Sourced by runner.sh (build job) and sign-job.sh (signing job): talking to the Life OS runner API.
# Requires: LIFEOS_URL BUILD_ID AUTH (the bearer value for this job) LOG
[[ "$BUILD_ID" =~ ^[0-9a-f-]{36}$ ]] || { echo "Invalid build id"; exit 1; }
API="${LIFEOS_URL%/}/api/apk-builds/runner"
SECRETS=("$AUTH")
call() { curl -fsS --retry 3 -X POST "$API" -H "Authorization: Bearer $AUTH" -H "Content-Type: application/json" --data-binary @-; }
# Like call, but keeps Life OS's error message (for example "Not enough storage space ...").
ask() { curl -sS --retry 3 -X POST "$API" -H "Authorization: Bearer $AUTH" -H "Content-Type: application/json" --data-binary @-; }
# Removes secrets and storage link signatures from text.
scrub() { local t s; t="$(cat)"; for s in "${SECRETS[@]}"; do [[ -n "$s" ]] && t="${t//"$s"/***}"; done; printf '%s' "$t" | sed -E 's#(X-Amz-[A-Za-z]+=)[^& ]+#\1***#g'; }
