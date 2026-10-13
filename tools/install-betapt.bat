@echo off
rem Double-click: makes the modpack's client into a zip you can import in Prism Launcher (Add Instance, Import).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0install-betapt.ps1" %*
pause
