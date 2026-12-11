@echo off
setlocal

title SmartCare - START HERE

echo.
echo ==========================================
echo   Smart Care V1.0 - START HERE
echo ==========================================
echo.
echo This window will NOT disappear.
echo The full log is saved in smartcare-log.txt
echo ==========================================
echo.

set "PROJ=%~dp0"
cd /d "%PROJ%"
set "LOG=%PROJ%smartcare-log.txt"

echo [%DATE% %TIME%] START_HERE run >> "%LOG%"
echo Project: %PROJ%>> "%LOG%"

rem --- bundled Java ---
if not exist "vendor\jre17\bin\java.exe" (
    echo [ERROR] vendor\jre17\bin\java.exe not found.
    echo [ERROR] vendor\jre17\bin\java.exe not found.>> "%LOG%"
    echo         The download is incomplete. Extract the ZIP again and keep all folders.
    goto END_FAIL
)
echo [OK] Bundled Java 17 found.

rem --- JAR ---
if not exist "target\smartcare-rhu-1.0-SNAPSHOT.jar" (
    echo [ERROR] target\smartcare-rhu-1.0-SNAPSHOT.jar not found.
    echo [ERROR] JAR not found.>> "%LOG%"
    echo         The download is incomplete. Extract the ZIP again and keep all folders.
    goto END_FAIL
)
echo [OK] SmartCare JAR found.

rem --- MySQL service: is it installed at all? ---
echo.
echo Checking MySQL service...
sc query MySQL80 >nul 2>&1
if errorlevel 1 (
    echo.
    echo [WARNING] MySQL80 service NOT FOUND on this PC.
    echo         Install MySQL Server 8.0 first: https://dev.mysql.com/downloads/installer/
    echo         MySQL Workbench alone is NOT enough - you need the Server.
    echo         The app will still start, but it cannot save data without MySQL.
    echo [WARNING] MySQL80 service not found.>> "%LOG%"
) else (
    echo [OK] MySQL80 service exists. Trying to start it...
    net start MySQL80 >> "%LOG%" 2>&1
    if errorlevel 1 (
        echo [WARNING] Could not start MySQL80 from here ^(needs Administrator^).
        echo           Open services.msc, find MySQL80, right-click -^> Start,
        echo           then run START_HERE.bat again.
        echo [WARNING] net start MySQL80 failed.>> "%LOG%"
    ) else (
        echo [OK] MySQL80 started.
    )
)

rem --- db properties ---
if not exist "smartcare-db.properties" (
    if exist "smartcare-db.properties.example" (
        copy /Y "smartcare-db.properties.example" "smartcare-db.properties" >nul
        echo.
        echo ==========================================================
        echo   FIRST RUN: set your MySQL username and password.
        echo.
        echo   Notepad will now open smartcare-db.properties.
        echo   Change these two lines and save with Ctrl+S:
        echo       db.user=root
        echo       db.password=YOUR_MYSQL_PASSWORD
        echo.
        echo   Close Notepad, then press any key here to continue.
        echo ==========================================================
        echo.
        start "" notepad "smartcare-db.properties"
        pause
    )
)

findstr /C:"CHANGE_ME" "smartcare-db.properties" >nul 2>&1
if not errorlevel 1 (
    echo.
    echo [WARNING] smartcare-db.properties still contains CHANGE_ME.
    echo           Edit db.user and db.password to match your MySQL account,
    echo           save the file, then press any key to continue.
    start "" notepad "smartcare-db.properties"
    pause
)

echo.
echo --- Launching Smart Care ---
echo Login: admin / admin123  ^(you MUST change password on first login^)
echo Everything is also logged in: smartcare-log.txt
echo.
echo [%TIME%] launching java...>> "%LOG%"
set "JAVA_HOME=%PROJ%vendor\jre17"
set "PATH=%JAVA_HOME%\bin;%PATH%"
rem Demo mode ON: first run on an empty database auto-loads 500 patients. Remove the -D... flag for real clinic use.
"%JAVA_HOME%\bin\java.exe" -Dsmartcare.demoData=true -jar "target\smartcare-rhu-1.0-SNAPSHOT.jar" >> "%LOG%" 2>&1
set "EC=%ERRORLEVEL%"
echo Java exited with code %EC%.
echo [%TIME%] java exited code %EC%>> "%LOG%"

if not "%EC%"=="0" (
    echo.
    echo [ERROR] SmartCare exited with code %EC% - see output below and in smartcare-log.txt
    echo.
    type "%LOG%"
    goto END_FAIL
)

echo.
echo SmartCare closed normally.
goto END_OK

:END_FAIL
echo.
echo ==========================================
echo   FAILED - window stays open on purpose.
echo   Screenshot this window OR open
echo   smartcare-log.txt and send its contents.
echo   Full setup guide: docs\MYSQL_SETUP_GUIDE.md
echo ==========================================
pause
exit /b 1

:END_OK
pause
exit /b 0
