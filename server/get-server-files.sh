#!/usr/bin/env bash
# Downloads what can't be re-shared: Mojang's Beta 1.7.3 server jar (from BetaCraft's archive, checked against
# Mojang's original) and RedPower's server files (Internet Archive). start.sh runs this when they're missing.
set -e
cd "$(dirname "$0")"
if [ ! -f minecraft_server.jar ]; then
  curl -fL -o minecraft_server.jar https://files.betacraft.uk/server-archive/beta/b1.7.3.jar
  echo '2f90dc1cb5ca7e9d71786801b307390a67fcf954  minecraft_server.jar' | sha1sum -c -
fi
mkdir -p mods
[ -f 'mods/RedPowerCore-Server-1.7.1_b173.zip' ] || curl -fL -o 'mods/RedPowerCore-Server-1.7.1_b173.zip' 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/RedPowerCore-Server-1.7.1_b173.zip'
[ -f 'mods/RedPowerLogic-Server-1.7.1_b173.zip' ] || curl -fL -o 'mods/RedPowerLogic-Server-1.7.1_b173.zip' 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/RedPowerLogic-Server-1.7.1_b173.zip'
[ -f 'mods/RedPowerLighting-Server-1.7.1_b173.zip' ] || curl -fL -o 'mods/RedPowerLighting-Server-1.7.1_b173.zip' 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/RedPowerLighting-Server-1.7.1_b173.zip'
[ -f 'mods/RedPowerWiring-Server-1.7.1_b173.zip' ] || curl -fL -o 'mods/RedPowerWiring-Server-1.7.1_b173.zip' 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/RedPowerWiring-Server-1.7.1_b173.zip'
[ -f 'mods/RedPowerArray-Server-1.7.1_b173.zip' ] || curl -fL -o 'mods/RedPowerArray-Server-1.7.1_b173.zip' 'https://archive.org/download/minecraftbeta1.7.3modarchive/Minecraft%20Beta%201.7.3%20Mod%20Archive.zip/RedPowerArray-Server-1.7.1_b173.zip'
