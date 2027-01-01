#!/data/data/com.termux/files/usr/bin/bash
set -euo pipefail
SERVICE="app/src/main/java/com/nexus/adguard/vpn/AdGuardVpnService.kt"
UI="app/src/main/java/com/nexus/adguard/MainActivity.kt"
python - <<'PY'
from pathlib import Path
p = Path("app/src/main/java/com/nexus/adguard/vpn/AdGuardVpnService.kt")
s = p.read_text()
old = "packet.data.copyOf(packet.length)"
new = "packet.data.copyOf(packet.length).takeIf { DnsWire.isResponseTo(query, it) }"
if old not in s:
    raise SystemExit("Expected upstream response line not found; service file unchanged.")
p.write_text(s.replace(old, new, 1))

p = Path("app/src/main/java/com/nexus/adguard/MainActivity.kt")
s = p.read_text()
s2 = s.replace('"APP VERSION", "0.9.0"', '"APP VERSION", "0.9.2"', 1)
if s2 == s and '"APP VERSION", "0.9.2"' not in s:
    raise SystemExit("Could not find app version label; update it manually to 0.9.2.")
p.write_text(s2)
PY
