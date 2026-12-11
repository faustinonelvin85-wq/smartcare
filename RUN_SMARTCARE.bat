@echo off
setlocal

echo.
echo ==========================================
echo   Smart Care V1.0 - RHU Queue System
echo ==========================================
echo.

set "PROJDIR=%~dp0"
cd /d "%PROJDIR%"

echo Project folder: %PROJDIR%

if not exist "vendor\jre17\bin\java.exe" (
    echo.
    echo [ERROR] vendor\jre17\bin\java.exe not found!
    echo         Please re-download the full bundle (must include vendor/jre17).
    echo.
    pause
    exit /b 1
)

echo Using bundled Java 17 at vendor\jre17

if not exist "target\smartcare-rhu-1.0-SNAPSHOT.jar" (
    echo.
    echo [ERROR] target\smartcare-rhu-1.0-SNAPSHOT.jar not found!
    echo         Did you extract the full build bundle?
    echo.
    pause
    exit /b 1
)

set "DBPROPS=smartcare-db.properties"
set "DBPROPS_EXAMPLE=smartcare-db.properties.example"

if not exist "%DBPROPS%" (
    echo [INFO] smartcare-db.properties not found. Creating default...
    if exist "%DBPROPS_EXAMPLE%" (
        copy "%DBPROPS_EXAMPLE%" "%DBPROPS%" >nul 2>&1
    ) else (
        > "%DBPROPS%" (
            echo db.host=localhost
            echo db.port=3306
            echo db.name=smartcare_db
            echo db.user=smartcare_app
            echo db.password=smartcare_app_pw
            echo db.autoCreateDatabase=true
            echo db.params=connectTimeout=5000&socketTimeout=60000&characterEncoding=UTF-8&sslMode=PREFERRED
        )
    )
    echo [INFO] Created default smartcare-db.properties
    echo      Edit it if your MySQL user/password differ.
) else (
    echo [INFO] smartcare-db.properties already present.
)

echo.
echo Checking MySQL status...
net start MySQL80 >nul 2>&1
if errorlevel 1 (
    echo [WARNING] Could not start MySQL80 service automatically.
    echo           Please open services.msc and start MySQL80 manually,
    echo           or start it via MySQL Workbench (Server > Startup/Shutdown).
    echo.
    echo Press ENTER to try launching anyway...
    pause
) else (
    echo [OK] MySQL80 service started.
)

echo.
echo Launching Smart Care V1.0...
echo Use Ctrl+C in the window below to stop the system.
echo.
set "JAVA_HOME=vendor\jre17"
set "PATH=%JAVA_HOME%\bin;%PATH%"
rem Demo mode ON: first run on an empty database auto-loads 500 patients. Remove the -D... flag for real clinic use.
"%JAVA_HOME%\bin\java.exe" -Dsmartcare.demoData=true -jar "target\smartcare-rhu-1.0-SNAPSHOT.jar"

:end
echo.
pause