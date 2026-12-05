#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"

# Tuned for i7-3820 + 16 GB DDR3 RAM running the full 37-mod Beta 1.7.3 modpack at 20 TPS.
# Leaves ~10 GB RAM free for OS + Ollama (GTX 1060 6GB VRAM) + optional Alpha server.
# Adjust server.properties: view-distance=10, lighting-budget-ms=15, timber-tropicraft-trees=true.
JAR="${1:-fabric-server-launch.jar}"
exec java \
  -Xms4G -Xmx6G \
  -XX:+UseG1GC \
  -XX:+ParallelRefProcEnabled \
  -XX:MaxGCPauseMillis=30 \
  -XX:+UnlockExperimentalVMOptions \
  -XX:+DisableExplicitGC \
  -XX:G1NewSizePercent=30 \
  -XX:G1MaxNewSizePercent=40 \
  -XX:G1HeapRegionSize=8M \
  -XX:G1ReservePercent=20 \
  -jar "$JAR" nogui
