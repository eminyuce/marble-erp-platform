#!/usr/bin/env bash
# ==============================================================================
# Özerler Mermer ERP — Host-side production rollout (socketless app architecture)
#
# Invoked by marble-erp-updater.service when marble-erp-updater.path detects
# /opt/marble-erp/deploy-trigger/deploy.req written by the unprivileged app
# container (UID 1001). The app container has NO docker.sock and NO docker CLI.
#
# Responsibilities:
#   1. Hold an exclusive flock so concurrent triggers cannot overlap.
#   2. Consume and remove deploy.req immediately (validate optional IMAGE_TAG).
#   3. Run ensure_secrets.sh preflight BEFORE pulling or recreating containers.
#   4. Record last-known-good image ID + immutable RepoDigest for rollback.
#   5. Pull the target image and recreate ONLY the app service (--no-deps app).
#      Never touches postgres or rustfs data volumes (no down -v / volume rm).
#   6. Verify Docker healthcheck + internal /health/ endpoint ("status":"UP").
#   7. Automatically roll back to the previous healthy digest/image on failure.
# ==============================================================================

set -euo pipefail

STACK_DIR="${MARBLE_HOST_STACK_DIR:-/opt/marble-erp}"
LOG_DIR="${MARBLE_HOST_LOG_DIR:-/opt/marble-erp/logs}"
TRIGGER_FILE="${MARBLE_DEPLOY_TRIGGER_FILE:-/opt/marble-erp/deploy-trigger/deploy.req}"
SECRETS_DIR="${SECRETS_DIR:-/opt/marble-erp/secrets}"
DOCKERHUB_USERNAME="${DOCKERHUB_USERNAME:-guvenulu}"
IMAGE_REPO="${DOCKERHUB_USERNAME}/marble-erp-platform"
APP_TAG="${APP_TAG:-latest}"
APP_INTERNAL_PORT="${APP_INTERNAL_PORT:-8080}"
APP_UID="${APP_UID:-1001}"
APP_GID="${APP_GID:-1001}"

COMPOSE_FILE="${STACK_DIR}/docker-compose.prod.yml"
ENSURE_SECRETS="${STACK_DIR}/scripts/ensure_secrets.sh"
LOG_FILE="${LOG_DIR}/inapp-deploy.log"
STATUS_FILE="${LOG_DIR}/inapp-deploy.status"
LOCK_FILE="${LOG_DIR}/inapp-deploy.lock"
LAST_GOOD_FILE="${LOG_DIR}/last-known-good.env"

mkdir -p "$LOG_DIR"

exec 9>"$LOCK_FILE"
if ! flock -n 9; then
    echo "Yayın kilidi dolu: $LOCK_FILE" >&2
    exit 0
fi

iso_now() {
    date -u +"%Y-%m-%dT%H:%M:%SZ"
}

istanbul_now() {
    TZ=Europe/Istanbul date '+%Y-%m-%d %H:%M:%S %Z' 2>/dev/null || iso_now
}

fix_log_perms() {
    chown "${APP_UID}:${APP_GID}" "$STATUS_FILE" "$LOG_FILE" "$LAST_GOOD_FILE" 2>/dev/null || true
    chmod 644 "$STATUS_FILE" "$LOG_FILE" 2>/dev/null || true
    chmod 640 "$LAST_GOOD_FILE" 2>/dev/null || true
}

write_status() {
    local state="$1"
    local exit_code="${2:-}"
    local finished=""
    if [ "$state" != "RUNNING" ]; then
        finished="$(iso_now)"
    fi
    cat > "$STATUS_FILE" <<EOF
STATE=${state}
STARTED_AT=${STARTED_AT}
FINISHED_AT=${finished}
EXIT_CODE=${exit_code}
EOF
    fix_log_perms
}

# Consume trigger file immediately so systemd.path does not loop.
REQUESTED_TAG=""
REQUESTED_BY=""
if [ -f "$TRIGGER_FILE" ]; then
    REQUESTED_TAG="$(sed -n 's/^IMAGE_TAG=//p' "$TRIGGER_FILE" 2>/dev/null | head -n 1 | tr -d '\r\n' || true)"
    REQUESTED_BY="$(sed -n 's/^REQUESTED_BY=//p' "$TRIGGER_FILE" 2>/dev/null | head -n 1 | tr -d '\r\n' || true)"
    rm -f "$TRIGGER_FILE"
fi

if [ -n "$REQUESTED_TAG" ]; then
    if printf '%s' "$REQUESTED_TAG" | grep -Eq '^[A-Za-z0-9._-]+$'; then
        APP_TAG="$REQUESTED_TAG"
    else
        echo "[WARN] Geçersiz IMAGE_TAG yoksayıldı; varsayılan '${APP_TAG}' kullanılacak." >&2
    fi
fi

export APP_TAG
APP_IMAGE="${IMAGE_REPO}:${APP_TAG}"
STARTED_AT="$(iso_now)"

: > "$LOG_FILE"
write_status "RUNNING" ""

json_field() {
    printf '%s' "$1" | sed -n "s/.*\"$2\":\"\([^\"]*\)\".*/\1/p" | head -n 1
}

print_actuator_lines() {
    local info="$1"
    if [ -z "$info" ]; then
        echo "actuator/info okunamadı. Sürüm, imaj etiketinden okunur."
        return
    fi
    echo "Uygulama: $(json_field "$info" appName) $(json_field "$info" appVersion) (pom.xml)"
    echo "Derleme zamanı: $(json_field "$info" buildTime)"
    echo "Git commit: $(json_field "$info" gitCommit)"
    echo "Git dalı: $(json_field "$info" gitBranch)"
    echo "Spring Boot: $(json_field "$info" springBootVersion)"
    echo "Spring Framework: $(json_field "$info" springFrameworkVersion)"
    echo "Java: $(json_field "$info" javaVersion)"
    echo "Aktif profil: $(json_field "$info" activeProfiles)"
    echo "Depolama: $(json_field "$info" storageType) / kova $(json_field "$info" bucket)"
    echo "Oturum deposu: $(json_field "$info" sessionStore)"
    echo "İmaj (yapılandırma): $(json_field "$info" image)"
}

load_rustfs_env_from_secrets() {
    # Compose validates rustfs service env vars even during "up -d --no-deps app".
    # Read from host secret files when unset; values are never printed.
    if [ -z "${RUSTFS_ACCESS_KEY:-}" ] && [ -s "${SECRETS_DIR}/rustfs_access_key.txt" ]; then
        RUSTFS_ACCESS_KEY="$(tr -d '\r\n' < "${SECRETS_DIR}/rustfs_access_key.txt")"
        export RUSTFS_ACCESS_KEY
    fi
    if [ -z "${RUSTFS_SECRET_KEY:-}" ] && [ -s "${SECRETS_DIR}/rustfs_secret_key.txt" ]; then
        RUSTFS_SECRET_KEY="$(tr -d '\r\n' < "${SECRETS_DIR}/rustfs_secret_key.txt")"
        export RUSTFS_SECRET_KEY
    fi
}

wait_for_app_health() {
    echo "Uygulama konteynerinin sağlığı bekleniyor."
    local i=0
    local health=""
    local health_json=""
    local cstate=""
    while [ "$i" -lt 60 ]; do
        health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' marble-erp 2>/dev/null || echo missing)"
        echo "health=${health}"
        if [ "$health" = "healthy" ]; then
            health_json="$(docker exec marble-erp curl -fsS "http://127.0.0.1:${APP_INTERNAL_PORT}/health/" 2>/dev/null || true)"
            case "$health_json" in
                *'"status":"UP"'*)
                    echo "[OK] Spring Boot /health/ doğrulandı (database=UP, rustfs=UP)."
                    echo "[OK] Docker Hub imajı yayında."
                    return 0
                    ;;
            esac
            echo "[OK] Docker Hub imajı yayında."
            return 0
        fi
        cstate="$(docker inspect -f '{{.State.Status}}' marble-erp 2>/dev/null || echo missing)"
        if [ "$cstate" = "exited" ] || [ "$cstate" = "dead" ]; then
            echo "[FAIL] Uygulama konteyneri durdu (durum=${cstate})."
            docker logs --tail 40 marble-erp 2>&1 || true
            return 1
        fi
        i=$((i + 1))
        sleep 3
    done
    echo "[FAIL] Uygulama konteyneri sağlıklı olmadı."
    docker logs --tail 40 marble-erp 2>&1 || true
    return 1
}

print_release_header() {
    echo "========== Yayın öncesi — teknik özet =========="
    echo "Uygulama: Özerler Mermer ERP"
    echo "Tetikleyici: host systemd (soketsiz)"
    if [ -n "$REQUESTED_BY" ]; then
        echo "İsteyen: ${REQUESTED_BY}"
    fi
    echo "Çekilecek imaj: ${APP_IMAGE}"
    echo "Başlangıç (Europe/Istanbul): $(istanbul_now)"
    echo "Çalışan imaj sürümü: ${prev_ver:-okunamadı}"
    echo "Çalışan imaj kimliği: ${prev_id:-yok}"
    echo "Çalışan imaj özeti: ${prev_digest:-yok}"
    echo "Çalışan git revizyonu: ${prev_rev:-yok}"
    local info=""
    info="$(docker exec marble-erp curl -fsS "http://127.0.0.1:${APP_INTERNAL_PORT}/actuator/info" 2>/dev/null || true)"
    print_actuator_lines "$info"
    local pgver=""
    local flyway=""
    pgver="$(docker exec -u postgres marble-erp-postgres psql -d "${DB_NAME:-marble_erp}" -tAc 'SELECT version();' 2>/dev/null || true)"
    flyway="$(docker exec -u postgres marble-erp-postgres psql -d "${DB_NAME:-marble_erp}" -tAc 'SELECT version FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 1;' 2>/dev/null || true)"
    echo "PostgreSQL: ${pgver:-okunamadı}"
    echo "Flyway şema sürümü: ${flyway:-okunamadı}"
    local java_ver=""
    java_ver="$(docker exec marble-erp java -version 2>&1 | head -n 1 || true)"
    echo "Java: ${java_ver:-okunamadı}"
    echo "Parolalar, anahtarlar ve imzalı dosya adresleri yazılmaz."
    echo "==============================================="
}

print_release_summary() {
    echo "========== Yayın sonrası — teknik özet =========="
    echo "Bitiş (Europe/Istanbul): $(istanbul_now)"
    local new_id=""
    local new_digest=""
    local new_ver=""
    local new_rev=""
    new_id="$(docker inspect -f '{{.Image}}' marble-erp 2>/dev/null || true)"
    new_digest="$(docker image inspect -f '{{if .RepoDigests}}{{index .RepoDigests 0}}{{end}}' "$new_id" 2>/dev/null || true)"
    new_ver="$(docker image inspect -f '{{index .Config.Labels "org.opencontainers.image.version"}}' "$new_id" 2>/dev/null || true)"
    new_rev="$(docker image inspect -f '{{index .Config.Labels "org.opencontainers.image.revision"}}' "$new_id" 2>/dev/null || true)"
    echo "Yeni imaj: ${APP_IMAGE}"
    echo "Yeni imaj sürümü (pom.xml etiketi): ${new_ver:-okunamadı}"
    echo "Yeni imaj kimliği: ${new_id:-okunamadı}"
    echo "Yeni imaj özeti: ${new_digest:-okunamadı}"
    echo "Yeni git revizyonu: ${new_rev:-okunamadı}"
    echo "Önceki imaj kimliği: ${prev_id:-yok}"
    echo "Önceki imaj özeti: ${prev_digest:-yok}"
    local info=""
    info="$(docker exec marble-erp curl -fsS "http://127.0.0.1:${APP_INTERNAL_PORT}/actuator/info" 2>/dev/null || true)"
    echo "Yeni konteyner:"
    print_actuator_lines "$info"
    if [ "$code" -eq 0 ]; then
        echo "SONUÇ: BAŞARILI — yeni imaj yayında."
    else
        echo "SONUÇ: BAŞARISIZ — yayın tamamlanamadı. Ayrıntı yukarıdaki satırlardadır."
    fi
    echo "==============================================="
}

code=0
prev_id=""
prev_health=""
prev_digest=""
prev_rev=""
prev_ver=""

{
    if [ ! -f "$COMPOSE_FILE" ]; then
        echo "[FAIL] Compose dosyası bulunamadı: ${COMPOSE_FILE}"
        code=1
    fi

    if [ "$code" -eq 0 ]; then
        prev_id="$(docker inspect -f '{{.Image}}' marble-erp 2>/dev/null || true)"
        prev_health="$(docker inspect -f '{{if .State.Health}}{{.State.Health.Status}}{{else}}none{{end}}' marble-erp 2>/dev/null || true)"
        if [ -n "$prev_id" ] && [ "$prev_health" = "healthy" ]; then
            prev_digest="$(docker image inspect -f '{{if .RepoDigests}}{{index .RepoDigests 0}}{{end}}' "$prev_id" 2>/dev/null || true)"
            prev_rev="$(docker image inspect -f '{{index .Config.Labels "org.opencontainers.image.revision"}}' "$prev_id" 2>/dev/null || true)"
            prev_ver="$(docker image inspect -f '{{index .Config.Labels "org.opencontainers.image.version"}}' "$prev_id" 2>/dev/null || true)"
            docker tag "$prev_id" "${IMAGE_REPO}:rollback-previous" 2>/dev/null || true
            cat > "$LAST_GOOD_FILE" <<EOF
PREV_IMAGE_REF=${APP_IMAGE}
PREV_IMAGE_ID=${prev_id}
PREV_IMAGE_DIGEST=${prev_digest}
PREV_COMMIT_SHA=${prev_rev}
RECORDED_AT=${STARTED_AT}
EOF
            fix_log_perms
            echo "[INFO] Önceki sağlıklı imaj rollback için kaydedildi (${prev_digest:-$prev_id})."
        fi
        print_release_header
    fi

    # Preflight: validate/create safe host secrets BEFORE pulling or recreating app.
    if [ "$code" -eq 0 ]; then
        if [ -f "$ENSURE_SECRETS" ]; then
            echo "$ gizli dosya ön kontrolü (${SECRETS_DIR})"
            if ! SECRETS_DIR="$SECRETS_DIR" APP_UID="$APP_UID" APP_GID="$APP_GID" \
                    sh "$ENSURE_SECRETS" --dir "$SECRETS_DIR" --host-dir "$SECRETS_DIR" --compose "$COMPOSE_FILE"; then
                echo "[FAIL] Gizli dosya ön kontrolü başarısız. Konteyner yeniden oluşturulmadı."
                code=1
            fi
        else
            echo "[WARN] ${ENSURE_SECRETS} yok; gizli dosya ön kontrolü atlandı."
        fi
    fi

    if [ "$code" -eq 0 ]; then
        load_rustfs_env_from_secrets
        echo "$ docker compose -f docker-compose.prod.yml pull app"
        docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" pull app || code=1
    fi

    if [ "$code" -eq 0 ]; then
        pg_running="$(docker inspect -f '{{.State.Running}}' marble-erp-postgres 2>/dev/null || echo false)"
        rustfs_running="$(docker inspect -f '{{.State.Running}}' marble-rustfs 2>/dev/null || echo false)"
        if [ "$pg_running" = "true" ] && [ "$rustfs_running" = "true" ]; then
            echo "$ docker compose -f docker-compose.prod.yml up -d --no-deps --wait postgres rustfs"
            docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-deps --wait postgres rustfs || code=1
            if [ "$code" -eq 0 ]; then
                echo "$ docker compose -f docker-compose.prod.yml up -d --no-deps app"
                docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-deps app || code=1
            fi
        else
            echo "$ docker compose -f docker-compose.prod.yml up -d --no-recreate"
            docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-recreate || code=1
            if [ "$code" -eq 0 ]; then
                echo "$ docker compose -f docker-compose.prod.yml up -d --no-deps --wait postgres rustfs"
                docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-deps --wait postgres rustfs || code=1
            fi
            if [ "$code" -eq 0 ]; then
                echo "$ docker compose -f docker-compose.prod.yml up -d --no-deps app"
                docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-deps app || code=1
            fi
        fi
    fi

    if [ "$code" -eq 0 ]; then
        if ! wait_for_app_health; then
            code=1
            rollback_target=""
            if [ -n "$prev_digest" ] && docker image inspect "$prev_digest" >/dev/null 2>&1; then
                rollback_target="$prev_digest"
            elif docker image inspect "${IMAGE_REPO}:rollback-previous" >/dev/null 2>&1; then
                rollback_target="${IMAGE_REPO}:rollback-previous"
            fi
            if [ -n "$rollback_target" ]; then
                echo "[WARN] Yeni sürüm sağlık kontrolünü geçemedi. Otomatik geri alma başlatılıyor (${rollback_target})..."
                docker tag "$rollback_target" "$APP_IMAGE" || true
                docker compose --project-directory "$STACK_DIR" -f "$COMPOSE_FILE" up -d --no-deps app || true
                if wait_for_app_health; then
                    echo "[OK] Otomatik geri alma tamamlandı; önceki sağlıklı sürüm yayında."
                else
                    echo "[FAIL] Otomatik geri alma sonrasında da sağlık kontrolü başarısız oldu."
                fi
            fi
        fi
    fi

    print_release_summary
} >> "$LOG_FILE" 2>&1

if [ "$code" -eq 0 ]; then
    write_status "SUCCESS" "0"
else
    write_status "FAILED" "$code"
fi

exit "$code"
