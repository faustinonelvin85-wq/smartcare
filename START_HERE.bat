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
    goto END_FAIL
)
echo [OK] Bundled Java 17 found.

rem --- JAR ---
if not exist "target\smartcare-rhu-1.0-SNAPSHOT.jar" (
    echo [ERROR] target\smartcare-rhu-1.0-SNAPSHOT.jar not found.
    echo [ERROR] JAR not found.>> "%LOG%"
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
    echo         MySQL Server is not installed yet, or install did not finish.
    echo         The application will still run, but without database functionality.
    echo [WARNING] MySQL80 service not found.>> "%LOG%"
) else (
    echo [OK] MySQL80 service exists. Trying to start it...
    net start MySQL80 >> "%LOG%" 2>&1
    if errorlevel 1 (
        echo [WARNING] Could not start MySQL80 from here ^(needs Administrator^).
        echo           If the app says "MySQL not running", open services.msc,
        echo           find MySQL80, right-click -^> Start. Then run this again.
        echo [WARNING] net start MySQL80 failed.>> "%LOG%"
    ) else (
        echo [OK] MySQL80 started.
    )
)

rem --- db properties ---
if not exist "smartcare-db.properties" (
    if exist "smartcare-db.properties.example" (
        copy /Y "smartcare-db.properties.example" "smartcare-db.properties" >nul
        echo [INFO] Created smartcare-db.properties from .example - check user/password inside it.
    )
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
echo ==========================================
pause
exit /b 1

:END_OK
pause
exit /b 0