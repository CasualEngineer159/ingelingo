@echo off
cd /d "%~dp0"
python server.py
if errorlevel 1 (
    echo.
    echo Server skoncil s chybou. Zkontroluj, ze je nainstalovany Python 3.
    pause
)
