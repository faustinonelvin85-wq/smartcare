#!/bin/bash
# Smart Care V1.0 - macOS launcher (Intel or Apple Silicon)
# Uses the JAR in target/ with the Mac's own JDK 17+; the bundled Windows JRE is not used.

cd "$(dirname "$0")" || exit 1

echo
echo "=========================================="
echo "  Smart Care V1.0 - START HERE (macOS)"
echo "=========================================="
echo

pause_exit() {
    echo
    read -r -p "Press Enter to close this window..." _
    exit "${1:-1}"
}

# --- Java 17+ ---------------------------------------------------------------
if ! command -v java >/dev/null 2>&1; then
    echo "[ERROR] Java is not installed (or not on PATH)."
    echo "        Install JDK 17 for macOS from:"
    echo "          https://adoptium.net/temurin/releases/?version=17"
    echo "        or with Homebrew:"
    echo "          brew install --cask temurin@17"
    pause_exit 1
fi

JAVA_VERSION=$(java -version 2>&1 | awk -F '"' 'NR==1{print $2}')
JAVA_MAJOR=$(echo "$JAVA_VERSION" | cut -d. -f1)
if [ "$JAVA_MAJOR" -lt 17 ] 2>/dev/null; then
    echo "[ERROR] Java 17 or newer is required (found $JAVA_VERSION)."
    echo "        Install JDK 17:  brew install --cask temurin@17"
    pause_exit 1
fi
echo "[OK] Java $JAVA_VERSION"

# --- Application JAR --------------------------------------------------------
if [ ! -f "target/smartcare-rhu-1.0-SNAPSHOT.jar" ]; then
    echo "[ERROR] target/smartcare-rhu-1.0-SNAPSHOT.jar not found."
    echo "        The ZIP was not fully extracted. Extract all files and try again."
    pause_exit 1
fi
echo "[OK] SmartCare JAR found."

# --- MySQL check ------------------------------------------------------------
if ! nc -z 127.0.0.1 3306 >/dev/null 2>&1; then
    echo
    echo "[WARNING] Nothing is listening on localhost:3306."
    echo "          Install / start MySQL Server 8 with Homebrew:"
    echo "            brew install mysql"
    echo "            brew services start mysql"
    echo "          The app will still open and show a database dialog."
fi

# --- Database settings ------------------------------------------------------
if [ ! -f "smartcare-db.properties" ]; then
    cp "smartcare-db.properties.example" "smartcare-db.properties"
    echo
    echo "=========================================================="
    echo "  FIRST RUN: set your MySQL username and password."
    echo
    echo "  TextEdit will open smartcare-db.properties."
    echo "  Change these two lines and save with Cmd+S:"
    echo "      db.user=root"
    echo "      db.password=YOUR_MYSQL_PASSWORD"
    echo
    echo "  Then return here and press Enter."
    echo "=========================================================="
    open -e "smartcare-db.properties"
    read -r -p "Press Enter after saving the file..." _
fi

if grep -q "CHANGE_ME" "smartcare-db.properties" 2>/dev/null; then
    echo
    echo "[WARNING] smartcare-db.properties still contains CHANGE_ME."
    echo "          Edit db.user and db.password, save, then press Enter."
    open -e "smartcare-db.properties"
    read -r -p "Press Enter after saving the file..." _
fi

# --- Launch -----------------------------------------------------------------
echo
echo "--- Launching Smart Care ---"
echo "Login: admin / admin123  (you MUST change the password on first login)"
echo
java -jar "target/smartcare-rhu-1.0-SNAPSHOT.jar"
CODE=$?

echo
echo "SmartCare exited with code $CODE."
if [ "$CODE" -ne 0 ]; then
    echo "If the login window did not appear, read the message above."
    echo "Full guide: docs/MYSQL_SETUP_GUIDE.md"
fi
pause_exit "$CODE"
