#!/usr/bin/env bash
# Beta PT modpack server: Beta 1.7.3 + Babric (Fabric Loader) + the mods in mods/. Needs Java 21.
cd "$(dirname "$0")"
[ -f minecraft_server.jar ] || ./get-server-files.sh
JAVA=${JAVA:-java}
exec "$JAVA" -Xms512M -Xmx${MEMORY:-1536M} -cp "libraries/*:minecraft_server.jar" \
  -Dfabric.gameJarPath=minecraft_server.jar -Dmixin.ignoreRequired=true net.fabricmc.loader.impl.launch.knot.KnotServer nogui
