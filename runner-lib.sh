# Sourced by runner.sh (build job) and sign-job.sh (signing job): talking to the Life OS runner API.
# Requires: LIFEOS_URL BUILD_ID AUTH (the bearer value for this job) LOG
[[ "$BUILD_ID" =~ ^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$ ]] || { echo "Invalid build id"; exit 1; }
API="${LIFEOS_URL%/}/api/apk-builds/runner"
SECRETS=("$AUTH")
call() { curl -fsS --proto '=https' --connect-timeout 30 --max-time 60 --retry 3 -X POST "$API" -H "Authorization: Bearer $AUTH" -H "Content-Type: application/json" --data-binary @-; }
# Like call, but keeps Life OS's error message (for example "Not enough storage space ...").
ask() { curl -sS --proto '=https' --connect-timeout 30 --max-time 60 --retry 3 -X POST "$API" -H "Authorization: Bearer $AUTH" -H "Content-Type: application/json" --data-binary @-; }
# Streaming redaction of secrets, signed storage parameters (including hyphens like X-Amz-Security-Token), and Bearer headers.
scrub() {
  python3 -c '
import re, sys
secrets = [s for s in sys.argv[1:] if s]
pat = re.compile(r"(?i)((?:X-Amz-[A-Za-z0-9-]+|Signature|AWSAccessKeyId|GoogleAccessId|sig)=)[^&\s\"\x27<>]+|(Authorization:\s*Bearer\s+)[^\s\"\x27<>]+")
def repl(m):
    return (m.group(1) or m.group(2)) + "***"
for line in sys.stdin.buffer:
    text = line.decode("utf-8", "replace")
    for s in secrets:
        if s in text:
            text = text.replace(s, "***")
    text = pat.sub(repl, text)
    sys.stdout.write(text)
' "${SECRETS[@]}"
}
