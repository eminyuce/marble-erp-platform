#!/usr/bin/env bash
# ==============================================================================
# Özerler Mermer ERP — One-time host updater installer (run over SSH as root)
#
# Sets up the socketless host-side deployment watcher on the Linux server:
#   1. Creates /opt/marble-erp/deploy-trigger (owned by UID/GID 1001:1001)
#   2. Creates /opt/marble-erp/logs and /opt/marble-erp/scripts
#   3. Copies ops/systemd/rollout.sh -> /usr/local/sbin/marble-erp-host-rollout
#   4. Copies scripts/ensure_secrets.sh -> /opt/marble-erp/scripts/ensure_secrets.sh
#   5. Runs ensure_secrets.sh so totp_encryption_key.txt and other secrets exist
#      with UID/GID 1001:1001 and mode 400 before switching to the socketless image
#   6. Installs and enables marble-erp-updater.path + marble-erp-updater.service
#
# Usage:
#   sudo ./ops/systemd/install-host-updater.sh
# ==============================================================================

set -euo pipefail

if [ "$(id -u)" -ne 0 ]; then
    echo "[HATA] Bu kurulum betiği root yetkisiyle çalıştırılmalıdır (sudo $0)." >&2
    exit 1
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"

STACK_DIR="${MARBLE_HOST_STACK_DIR:-/opt/marble-erp}"
TRIGGER_DIR="${MARBLE_DEPLOY_TRIGGER_DIR:-${STACK_DIR}/deploy-trigger}"
LOG_DIR="${MARBLE_HOST_LOG_DIR:-${STACK_DIR}/logs}"
SECRETS_DIR="${SECRETS_DIR:-${STACK_DIR}/secrets}"
APP_UID="${APP_UID:-1001}"
APP_GID="${APP_GID:-1001}"

for cmd in systemctl docker; do
    if ! command -v "$cmd" >/dev/null 2>&1; then
        echo "[HATA] Gerekli komut bulunamadı: ${cmd}" >&2
        exit 1
    fi
done

if ! docker compose version >/dev/null 2>&1; then
    echo "[HATA] Docker Compose v2 eklentisi bulunamadı (docker compose version başarısız)." >&2
    exit 1
fi

echo "[1/5] Dizinler hazırlanıyor (${STACK_DIR})..."
mkdir -p "$STACK_DIR" "$TRIGGER_DIR" "$LOG_DIR" "${STACK_DIR}/scripts"
chown "${APP_UID}:${APP_GID}" "$TRIGGER_DIR" "$LOG_DIR"
chmod 750 "$TRIGGER_DIR"
chmod 755 "$LOG_DIR"

echo "[2/5] Host rollout betiği ve secret ön kontrol betiği kuruluyor..."
install -m 755 -o root -g root "${SCRIPT_DIR}/rollout.sh" /usr/local/sbin/marble-erp-host-rollout
install -m 755 -o root -g root "${REPO_ROOT}/scripts/ensure_secrets.sh" "${STACK_DIR}/scripts/ensure_secrets.sh"

echo "[3/5] Gizli dosyalar host üzerinde doğrulanıyor (${SECRETS_DIR})..."
COMPOSE_FOR_CHECK="${STACK_DIR}/docker-compose.prod.yml"
if [ ! -f "$COMPOSE_FOR_CHECK" ]; then
    COMPOSE_FOR_CHECK="${REPO_ROOT}/docker-compose.prod.yml"
fi
SECRETS_DIR="$SECRETS_DIR" APP_UID="$APP_UID" APP_GID="$APP_GID" \
    sh "${STACK_DIR}/scripts/ensure_secrets.sh" \
    --dir "$SECRETS_DIR" \
    --host-dir "$SECRETS_DIR" \
    --compose "$COMPOSE_FOR_CHECK" \
    --name totp_encryption_key.txt

for secret_file in "${SECRETS_DIR}"/*.txt; do
    [ -f "$secret_file" ] || continue
    chown "${APP_UID}:${APP_GID}" "$secret_file"
    chmod 400 "$secret_file"
done

echo "[4/5] systemd birimleri kuruluyor..."
install -m 644 -o root -g root "${SCRIPT_DIR}/marble-erp-updater.path" /etc/systemd/system/marble-erp-updater.path
install -m 644 -o root -g root "${SCRIPT_DIR}/marble-erp-updater.service" /etc/systemd/system/marble-erp-updater.service

echo "[5/5] systemd.path birimi etkinleştiriliyor..."
systemctl daemon-reload
systemctl enable --now marble-erp-updater.path

echo
echo "[OK] Soketsiz host güncelleyici kuruldu ve dinlemeye başladı."
echo
echo "Doğrulama adımları:"
echo "  1. systemctl status marble-erp-updater.path"
echo "  2. ls -la ${SECRETS_DIR} ${TRIGGER_DIR}"
echo "  3. touch ${TRIGGER_DIR}/deploy.req && journalctl -u marble-erp-updater.service -f"
echo "  4. Yeni docker-compose.prod.yml dosyasını ${STACK_DIR}/docker-compose.prod.yml konumuna kopyalayıp"
echo "     soketsiz imajı devreye alın: docker compose -f ${STACK_DIR}/docker-compose.prod.yml up -d app"
echo "  5. docker inspect marble-erp | grep -i docker.sock  # çıktı boş olmalıdır"
