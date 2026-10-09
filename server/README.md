# Beta PT modpack server (Raspberry Pi)

Beta 1.7.3 + Babric (Fabric Loader 0.19.5) + StationAPI, The Aether, BuildCraft (StationAPI port, with NyaLib and
UniWrench), Better World Options, Apron, RedPower and EE Balance (the pack's own mod: it carries the pack's fixes,
including the one that stops BuildCraft crashing a brand new world). Tested starting, generating a new world and a
full modpack client joining, on Linux with Java 21 (port 25565, offline mode, like your other server).

Apron is a patched copy (apron-3.5.0-betapt.jar, made by betapt/scripts/modpack/patch-apron.py --server):
the original crashes at start.

No server versions exist for IndustrialCraft 2, Equivalent Exchange or Twilight Forest on Beta 1.7.3 Babric, so
those are single-player only (a modpack client with them still joins: they just aren't on the server). Better Nether Beta is left out everywhere: it doesn't work with the
current StationAPI.

## On the Pi

1. Java 21 (the Aether's accessory library needs it):
   `sudo apt install openjdk-21-jre-headless`  (or Eclipse Temurin 21 for ARM64), then `java -version`.
2. Copy this whole folder to the Pi, for example `scp -r server pi@YOUR_SERVER_IP:~/betapt-server`
   (or unpack BetaPT-server.tar.gz there: `tar -xzf BetaPT-server.tar.gz`).
3. `cd ~/betapt-server && chmod +x start.sh && ./start.sh`
   Memory: `MEMORY=2G ./start.sh` (default 1536M, fine on a 4 GB Pi next to the other server).
4. Connect from the "Beta PT Modpack" instance to `YOUR_SERVER_IP:25565`.

To keep it running after you log out, run it in `screen`/`tmux`, or as a systemd service with
`ExecStart=/home/pi/betapt-server/start.sh` and `WorkingDirectory=/home/pi/betapt-server`.
