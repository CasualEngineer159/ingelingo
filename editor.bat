@echo off
python "%~dp0tools\content-editor\server.py" %*
if errorlevel 1 (
    echo.
    echo Server skoncil s chybou. Zkontroluj, ze je nainstalovany Python 3.
    exit /b %errorlevel%
)
