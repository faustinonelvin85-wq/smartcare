@echo off
setlocal
title SmartCare - Load Demo Data (500 patients)

echo.
echo ==========================================
echo   LOAD DEMO DATA into SmartCare
echo   500 patients + 150 doctors/nurses
echo   + ~600 appointments (fictional demo data)
echo.
echo Press ENTER to continue, or close this window to cancel.
echo ==========================================
pause

set "PROJ=%~dp0"
cd /d "%PROJ%"
set "LOG=%PROJ%smartcare-log.txt"
set "SQL=%PROJ%database\seed_demo_500.sql"

if not exist "%SQL%" (
    echo [ERROR] database\seed_demo_500.sql not found!
    echo [ERROR] seed file missing>> "%LOG%"
    pause
    exit /b 1
)

echo.
echo [1/3] Checking MySQL80 service...
sc query MySQL80 >nul 2>&1
if errorlevel 1 (
    echo [ERROR] MySQL80 service NOT FOUND. Install/finish MySQL Server 8.0 first.
    pause
    exit /b 1
)
net start MySQL80 >> "%LOG%" 2>&1
echo [OK] MySQL80 running (or already running).

echo.
echo [2/3] Looking for mysql command-line client...

set "MYSQL="

if exist "C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe" set "MYSQL=C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe"
if exist "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe" set "MYSQL=C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe"
if exist "C:\Program Files\MySQL\MySQL Server 9.0\bin\mysql.exe" set "MYSQL=C:\Program Files\MySQL\MySQL Server 9.0\bin\mysql.exe"
if defined MYSQL goto HAVE_MYSQL

for /f "delims=" %%D in ('dir /b /ad "C:\Program Files\MySQL\MySQL Server *" 2^>nul') do (
    if exist "C:\Program Files\MySQL\%%D\bin\mysql.exe" set "MYSQL=C:\Program Files\MySQL\%%D\bin\mysql.exe"
)
if defined MYSQL goto HAVE_MYSQL

where mysql >nul 2>&1
if not errorlevel 1 (
    set "MYSQL=mysql"
    goto HAVE_MYSQL
)

echo.
echo [ERROR] mysql.exe not found.
echo         Server-only install may not include the client.
echo         Easiest fix: in MySQL Workbench open this file and Execute:
echo           %SQL%
echo         File -^> Open SQL Script -^> select the file -^> lightning icon.
pause
exit /b 1

:HAVE_MYSQL
echo [OK] Using: %MYSQL%

echo.
echo [3/3] Loading demo data... this takes a few seconds.
echo       You will be asked for the MySQL ROOT password.
echo       (it is the password you set during MySQL install)
echo.

"%MYSQL%" -u root -p < "%SQL%"
set "EC=%ERRORLEVEL%"

if not "%EC%"=="0" (
    echo.
    echo [ERROR] Import failed with code %EC%.
    echo         Most common cause: wrong root password, or database
    echo         smartcare_db does not exist yet.
    echo         Fix: run SmartCare once (START_HERE.bat) so tables are
    echo         created, OR execute database\smartcare_db.sql in Workbench,
    echo         then try again. The full log is in smartcare-log.txt
    echo [ERROR] demo import failed code %EC%>> "%LOG%"
    pause
    exit /b 1
)

echo.
echo ==========================================
echo   DONE! Demo data loaded.
echo   Now double-click START_HERE.bat and login:
echo     admin / admin123
echo   You should see 500 patients in Reports.
echo ==========================================
echo [%DATE% %TIME%] demo data loaded OK>> "%LOG%"
pause
exit /b 0
