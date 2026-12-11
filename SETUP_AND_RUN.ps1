#Requires -Version 5.1
# NOTE: No #Requires -RunAsAdministrator — that caused the script to exit
# instantly and silently when PowerShell was not elevated. This script
# handles non-admin MySQL start attempts gracefully instead.

<#
.SYNOPSIS
    Smart Care V1.0 - One Click Setup and Run (PowerShell)
.NOTES
    This script:
      1. Checks and starts MySQL80 service
      2. Verifies database connectivity (port 3306)
      3. Launches SmartCare using bundled Java 17 (no manual Java install needed)
    If MySQL is not installed, the script tells you what to do.
#>

param(
    [switch]$NoPause
)

$ErrorActionPreference = 'Continue'

# Log everything to smartcare-log.txt next to this script (so errors never vanish)
$LogFile = Join-Path $PSScriptRoot "smartcare-log.txt"
try { Start-Transcript -Path $LogFile -Append | Out-Null } catch {}

# Never let this window vanish without a pause at the end (unless -NoPause)
function Pause-Exit {
    param([int]$Code = 0)
    try { Stop-Transcript | Out-Null } catch {}
    if (-not $NoPause) {
        Write-Host "`nPress Enter to close this window..." -ForegroundColor Yellow
        try { [void](Read-Host) } catch {}
    }
    exit $Code
}

$ProjectRoot = $PSScriptRoot
if ($null -eq $ProjectRoot -or $ProjectRoot -eq '') { $ProjectRoot = Get-Location | Select-Object -ExpandProperty Path }
if ($null -eq $ProjectRoot -or $ProjectRoot -eq '') { $ProjectRoot = "." }
Set-Location $ProjectRoot

function Write-Color([string]$msg, [ConsoleColor]$color = 'White') { Write-Host $msg -ForegroundColor $color }

Write-Color "`n==========================================" 'Cyan'
Write-Color "  Smart Care V1.0 - Setup and Run" 'Cyan'
Write-Color "==========================================`n" 'Cyan'
Write-Color "Project root: $ProjectRoot" 'Gray'

# --- Check bundled Java ---
$javaExe = Join-Path $ProjectRoot "vendor\jre17\bin\java.exe"
if (-not (Test-Path $javaExe)) {
    Write-Color "[ERROR] Bundled Java 17 not found at vendor\jre17\bin\java.exe" 'Red'
    Write-Color "        The bundle is incomplete. Please make sure vendor/jre17 is present." 'Yellow'
    Pause-Exit 1
}
Write-Color "[OK] Bundled Java 17 found." 'Green'

# --- Check JAR ---
$jarPath = Join-Path $ProjectRoot "target\smartcare-rhu-1.0-SNAPSHOT.jar"
if (-not (Test-Path $jarPath)) {
    Write-Color "[ERROR] JAR not found: target\smartcare-rhu-1.0-SNAPSHOT.jar" 'Red'
    Write-Color "        Please extract the full build bundle." 'Yellow'
    Pause-Exit 1
}
Write-Color "[OK] SmartCare JAR found." 'Green'

# --- Check lib ---
$libJar = Join-Path $ProjectRoot "target\lib\mysql-connector-j-8.4.0.jar"
if (-not (Test-Path $libJar)) {
    Write-Color "[WARNING] MySQL driver not found in target\lib" 'Yellow'
} else {
    Write-Color "[OK] MySQL driver present in target\lib" 'Green'
}

# --- Check smartcare-db.properties ---
$propsPath = Join-Path $ProjectRoot "smartcare-db.properties"
if (-not (Test-Path $propsPath)) {
    Write-Color "[INFO] Creating smartcare-db.properties from defaults..." 'Yellow'
    @"
db.host=localhost
db.port=3306
db.name=smartcare_db
db.user=smartcare_app
db.password=smartcare_app_pw
db.autoCreateDatabase=true
db.params=connectTimeout=5000&socketTimeout=60000&characterEncoding=UTF-8&sslMode=PREFERRED
"@ | Out-File -FilePath $propsPath -Encoding utf8
    Write-Color "[INFO] Edit smartcare-db.properties if your MySQL password differs." 'Yellow'
} else {
    Write-Color "[OK] smartcare-db.properties present." 'Green'
}

# --- MySQL service check ---

Write-Color "`n--- MySQL Service ---" 'Cyan'

$mysqlService = Get-Service -Name "MySQL80" -ErrorAction SilentlyContinue
if ($null -eq $mysqlService) {
    $mysqlService = Get-Service | Where-Object { $_.Name -like "*MySQL*" -or $_.DisplayName -like "*MySQL*" } | Select-Object -First 1
    if ($null -ne $mysqlService) {
        Write-Color "[INFO] Found MySQL service (not named MySQL80): $($mysqlService.Name) [$($mysqlService.DisplayName)]" 'Yellow'
    }
}

if ($null -eq $mysqlService) {
    Write-Color "[ERROR] No MySQL service found on this PC!" 'Red'
    Write-Color "        MySQL Server 8.0 is NOT installed, or is not registered as a Windows service." 'Yellow'
    Write-Color "        Please install it from https://dev.mysql.com/downloads/mysql/ and then re-run this script." 'Yellow'
    Write-Color "" 'White'
    Write-Color "        If you already installed MySQL Workbench but not the Server, install:" 'Yellow'
    Write-Color "        https://dev.mysql.com/downloads/installer/" 'Cyan'
    Pause-Exit 2
}

Write-Color "Service: $($mysqlService.Name) - Status: $($mysqlService.Status)" 'White'

if ($mysqlService.Status -ne 'Running') {
    Write-Color "[INFO] MySQL is not running. Starting it now..." 'Yellow'
    try {
        Start-Service -Name $mysqlService.Name -ErrorAction Stop
        Write-Color "[OK] MySQL started." 'Green'
    } catch {
        Write-Color "[ERROR] Failed to start MySQL: $_" 'Red'
        Write-Color "        Try running PowerShell as Administrator, or start it via services.msc." 'Yellow'
        Pause-Exit 3
    }
    Start-Sleep -Seconds 2
} else {
    Write-Color "[OK] MySQL is already running." 'Green'
}

# --- Port check ---
Write-Color "`n--- Port 3306 ---" 'Cyan'
$tcp = Test-NetConnection -ComputerName "localhost" -Port 3306 -WarningAction SilentlyContinue
if ($tcp.TcpTestSucceeded) {
    Write-Color "[OK] Port 3306 is reachable (MySQL listening)." 'Green'
} else {
    Write-Color "[WARNING] Port 3306 is NOT reachable yet. MySQL may still be starting, or uses a different port." 'Yellow'
    Write-Color "          The SmartCare app will report the exact error; you can retry from its dialog." 'Yellow'
}

# --- Launch ---
Write-Color "`n--- Launching Smart Care ---" 'Cyan'
Write-Color "If the login window appears, sign in with admin / admin123" 'White'
Write-Color "and you MUST change the password at first login.`n" 'White'

$env:JAVA_HOME = Join-Path $ProjectRoot "vendor\jre17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

Write-Color "Running: $javaExe -jar `"$jarPath`"" 'Gray'
Write-Color "Stop the system with Ctrl+C in this window.`n" 'Gray'

& $javaExe -jar $jarPath
$exitCode = $LASTEXITCODE
Write-Color "`nSmartCare exited with code $exitCode" 'Gray'
if ($exitCode -ne 0) {
    Write-Color "The error above is also saved in smartcare-log.txt in this folder." 'Yellow'
}

Pause-Exit $exitCode
