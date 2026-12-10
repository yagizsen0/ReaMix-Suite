#!/usr/bin/env bash
set -euo pipefail

echo "========================================================================"
echo "  ReaMix Remote - Google Play Upload Keystore Generator (macOS/Linux)"
echo "========================================================================"
echo ""

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
KEYSTORE_DIR="${REPO_ROOT}/keystore"
KEYSTORE_FILE="${KEYSTORE_DIR}/reamix-upload-key.jks"
PROPS_FILE="${REPO_ROOT}/keystore.properties"
KEY_ALIAS="reamix_upload"

if ! command -v keytool >/dev/null 2>&1; then
  echo "[ERROR] keytool not found on PATH. Install JDK 17+ and try again."
  exit 1
fi

if [[ -f "${KEYSTORE_FILE}" ]]; then
  echo "[WARNING] Keystore already exists at: ${KEYSTORE_FILE}"
  read -r -p "Overwrite existing keystore? Only do this BEFORE your first Play Store upload! (y/N): " OVERWRITE
  if [[ ! "${OVERWRITE}" =~ ^[Yy]$ ]]; then
    echo "Aborted. Existing keystore was NOT modified."
    exit 0
  fi
  rm -f "${KEYSTORE_FILE}"
fi

mkdir -p "${KEYSTORE_DIR}"

read -r -s -p "Keystore password (min 6 chars): " STORE_PASS
echo ""
if [[ ${#STORE_PASS} -lt 6 ]]; then
  echo "[ERROR] Password must be at least 6 characters."
  exit 1
fi

read -r -s -p "Key password (press Enter to reuse keystore password): " KEY_PASS
echo ""
if [[ -z "${KEY_PASS}" ]]; then
  KEY_PASS="${STORE_PASS}"
fi

echo "[INFO] Generating RSA 2048-bit upload keystore (valid 10000 days, alias ${KEY_ALIAS})..."
keytool -genkeypair \
  -v \
  -keystore "${KEYSTORE_FILE}" \
  -storetype JKS \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -alias "${KEY_ALIAS}" \
  -storepass "${STORE_PASS}" \
  -keypass "${KEY_PASS}" \
  -dname "CN=Biberzahi Records, OU=ReaMix Audio, O=Biberzahi Records, L=Istanbul, ST=Istanbul, C=TR"

cat > "${PROPS_FILE}" <<EOF
# Local Google Play release signing credentials (GITIGNORED - NEVER COMMIT)
storeFile=keystore/reamix-upload-key.jks
storePassword=${STORE_PASS}
keyAlias=${KEY_ALIAS}
keyPassword=${KEY_PASS}
EOF
chmod 600 "${PROPS_FILE}" "${KEYSTORE_FILE}"

echo ""
echo "========================================================================"
echo "[SUCCESS] Release upload keystore and keystore.properties created!"
echo "  Keystore : ${KEYSTORE_FILE}"
echo "  Config   : ${PROPS_FILE}"
echo "  Alias    : ${KEY_ALIAS}"
echo ""
echo "CRITICAL BACKUP INSTRUCTIONS:"
echo "  1. Store ${KEYSTORE_FILE} and its passwords in an encrypted backup."
echo "  2. NEVER commit keystore.properties or *.jks to Git (already gitignored)."
echo "  3. Build your signed Google Play App Bundle:"
echo "       ./gradlew bundleRelease"
echo "========================================================================"
