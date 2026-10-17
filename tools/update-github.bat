@echo off
rem Double-click: pushes both Beta PT repos and updates the GitHub descriptions and issues (needs git and gh).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0update-github.ps1" %*
pause
