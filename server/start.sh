#!/usr/bin/env bash
# Beta PT modpack server: Beta 1.7.3 + Babric (Fabric Loader) + the mods in mods/. Needs Java 21.
cd "$(dirname "$0")"
[ -f minecraft_server.jar ] || ./get-server-files.sh
JAVA=${JAVA:-java}
# Pack Mods: switch the pack's mods on and off as config/packmods.properties says (preset All Mods, Adventure or Science,
# and mods switched away from it), before the server loads them; players who join are told, to match it
"$JAVA" -cp "mods/*" com.mrmcclean.eebalance.packmods.PackMods mods config/packmods.properties || true
exec "$JAVA" \
  -Xms512M -Xmx${MEMORY:-1536M} \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=25 \
  -XX:+ParallelRefProcEnabled \
  -XX:+DisableExplicitGC \
  -XX:+UnlockExperimentalVMOptions \
  -XX:G1NewSizePercent=20 \
  -XX:G1MaxNewSizePercent=40 \
  -cp "libraries/*:minecraft_server.jar" \
  -Dfabric.gameJarPath=minecraft_server.jar -Dmixin.ignoreRequired=true \
  net.fabricmc.loader.impl.launch.knot.KnotServer nogui
