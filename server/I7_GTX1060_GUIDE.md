# Dual-Server Guide: i7-3820 + GTX 1060 6GB + 16 GB DDR3

This machine can host the full 37-mod Beta 1.7.3 modpack at locked 20 TPS **and** serve GPU-accelerated AI bot inference over LAN at the same time.

## 1. Beta 1.7.3 37-Mod Server (4-6 GB RAM)
- Copy your backed-up Pi world (`world/`) and `betapt-server/` folder onto the i7-3820 server.
- Recommended `server.properties` overrides for the i7-3820:
  - `view-distance=10`
  - `lighting-budget-ms=15`
  - `nct-leaf-drops=false`
  - `timber-tropicraft-trees=true`
- Launch:
  - Linux: `./start-i7-linux.sh`
  - Windows: `.\start-i7-windows.ps1`

## 2. Ollama GPU Bot Server on GTX 1060 6GB
The GTX 1060 6GB fits `qwen2.5:3b` / `minecraft-qwen` (4B Q4_K_M, ~2.8 GB VRAM) completely in GPU memory with 3+ GB VRAM headroom, offloading AI bot inference from your gaming PC.

- **Linux (systemd override):**
  ```bash
  sudo mkdir -p /etc/systemd/system/ollama.service.d
  printf '[Service]\nEnvironment="OLLAMA_HOST=0.0.0.0:11434"\nEnvironment="OLLAMA_KEEP_ALIVE=30m"\nEnvironment="OLLAMA_NUM_PARALLEL=2"\n' | sudo tee /etc/systemd/system/ollama.service.d/override.conf
  sudo systemctl daemon-reload && sudo systemctl restart ollama
  ```
- **Windows (PowerShell):**
  ```powershell
  [Environment]::SetEnvironmentVariable("OLLAMA_HOST", "0.0.0.0:11434", "User")
  [Environment]::SetEnvironmentVariable("OLLAMA_KEEP_ALIVE", "30m", "User")
  [Environment]::SetEnvironmentVariable("OLLAMA_NUM_PARALLEL", "2", "User")
  ```
- On your gaming PC, point your AI bot config endpoint to `http://<i7-server-ip>:11434`.

## 3. Raspberry Pi 4 Role
With the heavy 37-mod Beta 1.7.3 server moved to the i7-3820, your Raspberry Pi 4 runs the lightweight Alpha `a0.2.1` Ornithe server (`alphapt/server/start-pi.sh`) in ~120-250 MB RAM at locked 20 TPS.
