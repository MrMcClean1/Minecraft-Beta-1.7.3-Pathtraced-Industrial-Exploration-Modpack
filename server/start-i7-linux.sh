#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Tuned for i7-3820 + 16 GB DDR3 RAM (Linux) running the 37-mod Beta 1.7.3 Babric modpack at 20 TPS.
# Leaves ~10 GB RAM free for OS + Ollama on GTX 1060 6GB VRAM.
[ -f minecraft_server.jar ] || ./get-server-files.sh
JAVA=${JAVA:-java}
"$JAVA" -cp "mods/*" com.mrmcclean.eebalance.packmods.PackMods mods config/packmods.properties || true

exec "$JAVA" \
  -Xms4G -Xmx6G \
  -XX:+UseG1GC \
  -XX:+ParallelRefProcEnabled \
  -XX:MaxGCPauseMillis=25 \
  -XX:+UnlockExperimentalVMOptions \
  -XX:+DisableExplicitGC \
  -XX:G1NewSizePercent=30 \
  -XX:G1MaxNewSizePercent=40 \
  -XX:G1HeapRegionSize=8M \
  -XX:G1ReservePercent=20 \
  -cp "libraries/*:minecraft_server.jar" \
  -Dfabric.gameJarPath=minecraft_server.jar \
  -Dmixin.ignoreRequired=true \
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
