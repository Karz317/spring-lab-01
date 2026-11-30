@echo off
rem Double-click: builds the catalogue, reactive-demo and lab12, then records the lab13 evidence.
chcp 65001 >nul
powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0run-lab13.ps1" %*
pause
