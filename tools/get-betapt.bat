@echo off
rem Double-click: downloads (first time) or updates (after that) both Beta PT repos on your PC, and builds nothing.
rem Everything goes in C:\MinecraftBetaRaytracing (change ROOT in get-betapt.ps1 to put it elsewhere).
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0get-betapt.ps1" %*
pause
