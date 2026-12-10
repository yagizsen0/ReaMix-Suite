#!/usr/bin/env sh
# ReaMix Remote - USB Low-Latency Mode (ADB Reverse) for macOS / Linux
# Make executable once: chmod +x Start_ReaMix_USB.sh
# Usage: ./Start_ReaMix_USB.sh [port]   (default port: 8080)

PORT="${1:-8080}"

echo "========================================================"
echo "  ReaMix Remote - USB Low-Latency Mode (ADB Reverse)"
echo "========================================================"
echo ""

if ! command -v adb >/dev/null 2>&1; then
  echo "[ERROR] Android Platform-Tools (adb) was not found in PATH."
  echo ""
  echo "Download Android SDK Platform-Tools from:"
  echo "  https://developer.android.com/tools/releases/platform-tools"
  echo ""
  echo "Or install via Homebrew (macOS):  brew install android-platform-tools"
  echo "Or install via apt (Linux):       sudo apt install adb"
  exit 1
fi

echo "Checking connected Android USB devices..."
DEVICES_OUT=$(adb devices)
if ! printf "%s\n" "$DEVICES_OUT" | grep -q "[[:space:]]device$"; then
  echo ""
  echo "[ERROR] No authorized Android device detected over USB."
  echo "Please ensure:"
  echo "  1. Your Android device is connected with a data-capable USB cable."
  echo "  2. USB Debugging is enabled in Developer Options."
  echo "  3. You accepted the 'Allow USB Debugging' prompt on your device."
  echo ""
  printf "%s\n" "$DEVICES_OUT"
  exit 1
fi

echo "Creating USB reverse tunnel for REAPER WebRC port ${PORT}..."
if ! adb reverse "tcp:${PORT}" "tcp:${PORT}"; then
  echo "[ERROR] Failed to create adb reverse tunnel on port ${PORT}."
  exit 1
fi

echo ""
echo "Active USB reverse tunnels:"
adb reverse --list
echo ""
printf "\033[0;32m[SUCCESS] ReaMix USB tunnel is active on tcp:%s <-> 127.0.0.1:%s!\033[0m\n" "$PORT" "$PORT"
echo ""
echo "Open ReaMix Remote on your Android device and select:"
echo "  USB (ADB Reverse) on Port ${PORT}"
