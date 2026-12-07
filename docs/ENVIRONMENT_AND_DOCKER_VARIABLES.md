# Environment, Docker, and Application Variables Guide

This guide explains the **recommended way** to configure and override Docker Compose variables, JVM flags, Spring Boot application properties, and secret files in **Özerler Mermer ERP (`marble-erp-platform`)**—both in production and locally.

---

## 1. The Best Way to Manage Variables in This Project

This repository intentionally keeps **no `.env` file in Git** (see `AGENTS.md` and [DOCKER_SECRETS.md](DOCKER_SECRETS.md)). Configuration is split cleanly into **three layers** based on sensitivity and scope:

```mermaid
flowchart LR
  secrets["/opt/marble-erp/secrets/*.txt\n(Passwords & keys, chmod 400)"] --> compose["Docker Compose\n(manual CLI or systemd rollout)"]
  env["/opt/marble-erp/.env\n(Host-only, non-secret overrides)"] --> compose
  override["docker-compose.override.yml\n(Optional: extra app/JVM vars)"] --> compose
  compose --> app["marble-erp (Java 25 / Spring Boot)"]
  compose --> pg["marble-erp-postgres (PostgreSQL 16)"]
  compose --> rustfs["marble-rustfs (RustFS S3)"]
```

| Layer | What Goes Here | Where It Lives | Committed to Git? |
| :--- | :--- | :--- | :--- |
| **1. Secrets** | Database password, `remember_me_key`, RustFS keys, TOTP AES-256 key | `/opt/marble-erp/secrets/*.txt` (`1001:1001`, mode `400`) | **Never** |
| **2. Non-secret host & Compose overrides** | `APP_MEM_LIMIT`, `POSTGRES_MEM_LIMIT`, `RUSTFS_MEM_LIMIT`, `APP_PORT`, `APP_TAG`, `CORS_ALLOWED_ORIGIN`, `SESSION_TIMEOUT`, etc. | Host-only `/opt/marble-erp/.env` (mode `640`) | **Never** |
| **3. Extra app / JVM variables not forwarded in Compose** | `JAVA_OPTS`, `DB_POOL_MAX`, `DB_POOL_MIN_IDLE`, `APP_LOG_LEVEL`, `RATE_LIMIT_*`, `BACKUP_*` | Host-only `docker-compose.override.yml` or added to `services.app.environment` in `docker-compose.prod.yml` | Override file: **No**; `docker-compose.prod.yml`: **Yes** (defaults only) |

### Why host-only `/opt/marble-erp/.env` is the best default for non-secrets

In production, in-app deployments run via `ops/systemd/marble-erp-updater.service` → `ops/systemd/rollout.sh`, which executes:

```bash
docker compose --project-directory /opt/marble-erp -f /opt/marble-erp/docker-compose.prod.yml up -d --no-deps app
```

Because `--project-directory /opt/marble-erp` is used, Docker Compose **automatically loads `/opt/marble-erp/.env`** for **both**:
1. Automatic in-app `systemd` rollouts, **and**
2. Manual `docker compose` commands you run over SSH.

> [!IMPORTANT]
> Put **only non-secret** values in `/opt/marble-erp/.env` (memory caps, ports, timeouts, public URLs). Keep all passwords and encryption keys in `/opt/marble-erp/secrets/*.txt` (see [DOCKER_SECRETS.md](DOCKER_SECRETS.md)).

---

## 2. How to Set Variables in Production

### A. Recommended: Host-only `/opt/marble-erp/.env` (non-secrets)

1. Create or edit `/opt/marble-erp/.env` on the Linux server:
   ```bash
   sudo nano /opt/marble-erp/.env
   ```
   Example contents (only include values you want to override from defaults):
   ```env
   # Container memory limits
   APP_MEM_LIMIT=4g
   POSTGRES_MEM_LIMIT=1536m
   RUSTFS_MEM_LIMIT=512m

   # Host port & image tag
   APP_PORT=81
   APP_TAG=latest

   # Forwarded application settings
   CORS_ALLOWED_ORIGIN=https://ozerler.naklink.com
   SESSION_TIMEOUT=30m
   PRESIGNED_IMAGE_EXPIRY_MINUTES=30
   PRESIGNED_DOCUMENT_EXPIRY_MINUTES=5
   ```

2. Apply the change by recreating only the affected service (**never** run `docker compose down -v`):
   ```bash
   cd /opt/marble-erp
   # Recreate only the Java app container:
   docker compose --project-directory /opt/marble-erp -f docker-compose.prod.yml up -d --no-deps app

   # Or recreate postgres / rustfs if you changed POSTGRES_MEM_LIMIT or RUSTFS_MEM_LIMIT:
   docker compose --project-directory /opt/marble-erp -f docker-compose.prod.yml up -d --no-deps postgres
   docker compose --project-directory /opt/marble-erp -f docker-compose.prod.yml up -d --no-deps rustfs
   ```

### B. Alternative: `systemd` drop-in override (updater-managed rollouts)

If you prefer not to create a `.env` file on the server at all, configure a `systemd` drop-in for the host updater:

```bash
sudo systemctl edit marble-erp-updater.service
```

Add:
```ini
[Service]
Environment="APP_MEM_LIMIT=4g"
Environment="POSTGRES_MEM_LIMIT=1536m"
Environment="RUSTFS_MEM_LIMIT=512m"
```

Reload `systemd` and trigger a rollout (or run Compose manually with the same variables):
```bash
sudo systemctl daemon-reload
touch /opt/marble-erp/deploy-trigger/deploy.req
journalctl -u marble-erp-updater.service -f
```

> [!NOTE]
> Variables placed only in a `systemd` drop-in apply when `marble-erp-updater.service` runs, not when you manually run `docker compose` from an interactive SSH shell unless you also export them in that shell.

### C. One-time override from an SSH command

```bash
cd /opt/marble-erp
APP_MEM_LIMIT=4g docker compose -f docker-compose.prod.yml up -d --no-deps app
```

> [!WARNING]
> A one-time command override is **not persisted**: the next in-app rollout will fall back to the default (`2g`) or whatever is set in `/opt/marble-erp/.env` / `systemd`.

---

## 3. Important: Forwarding Extra Spring Boot & JVM Variables into Docker

Docker Compose has **two different scopes**:

1. **Compose interpolation variables** (e.g., `APP_MEM_LIMIT`, `APP_PORT`, `SECRETS_DIR`) are evaluated on the **host** when Compose parses `docker-compose.prod.yml`.
2. **Container environment variables** are only visible inside `marble-erp` if they are listed under `services.app.environment:` (or defined as `ENV` in `Dockerfile`).

For example, `DB_POOL_MAX`, `DB_POOL_MIN_IDLE`, `APP_LOG_LEVEL`, `JAVA_OPTS`, `RATE_LIMIT_*`, and `BACKUP_*` are read by Spring Boot / the JVM, **not** currently listed under `services.app.environment:` in `docker-compose.prod.yml`. Setting `DB_POOL_MAX=20` in `/opt/marble-erp/.env` alone will **not** pass it into the container unless it is forwarded.

### How to pass extra app/JVM variables cleanly

- **Option 1 (Repo-wide, versioned):** Add the forwarding line under `services.app.environment:` in `docker-compose.prod.yml`:
  ```yaml
  environment:
    DB_POOL_MAX: ${DB_POOL_MAX:-15}
    DB_POOL_MIN_IDLE: ${DB_POOL_MIN_IDLE:-2}
    APP_LOG_LEVEL: ${APP_LOG_LEVEL:-INFO}
    JAVA_OPTS: ${JAVA_OPTS:--XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError}
  ```
- **Option 2 (Server-only override file):** Create `/opt/marble-erp/docker-compose.override.yml` on the host (untracked) and pass `-f docker-compose.prod.yml -f docker-compose.override.yml`:
  ```yaml
  services:
    app:
      environment:
        DB_POOL_MAX: "20"
        APP_LOG_LEVEL: "INFO"
        JAVA_OPTS: "-XX:MaxRAMPercentage=65.0 -XX:+UseZGC -XX:+ExitOnOutOfMemoryError"
  ```

---

## 4. How to Set Variables Locally (Development)

### Local Docker Compose (`docker/docker-compose.yml`)

- **Windows PowerShell:**
  ```powershell
  $env:APP_MEM_LIMIT = "3g"
  $env:POSTGRES_MEM_LIMIT = "1536m"
  $env:RUSTFS_MEM_LIMIT = "512m"
  docker compose -f docker\docker-compose.yml up -d
  ```
- **Linux / macOS Bash:**
  ```bash
  APP_MEM_LIMIT=3g POSTGRES_MEM_LIMIT=1536m RUSTFS_MEM_LIMIT=512m \
    docker compose -f docker/docker-compose.yml up -d
  ```

### Running Spring Boot directly (without Docker)

- **Windows PowerShell:**
  ```powershell
  $env:SPRING_PROFILES_ACTIVE = "dev"
  $env:SERVER_PORT = "8080"
  $env:DB_POOL_MAX = "15"
  $env:APP_LOG_LEVEL = "DEBUG"
  .\mvnw.cmd spring-boot:run
  ```
- **Linux / macOS Bash:**
  ```bash
  SPRING_PROFILES_ACTIVE=dev SERVER_PORT=8080 DB_POOL_MAX=15 ./mvnw spring-boot:run
  ```
- **IntelliJ IDEA:** *Run → Edit Configurations → Environment variables* (semicolon-separated, e.g., `SERVER_PORT=8080;DB_POOL_MAX=15`).

---

## 5. Complete Variable Reference

### A. Docker Compose & Host Resource Variables

Evaluated on the host by `docker-compose.prod.yml` and `docker/docker-compose.yml`:

| Variable | Default (`prod`) | Default (`local`) | Purpose |
| :--- | :--- | :--- | :--- |
| `APP_MEM_LIMIT` | `2g` | `2g` | Hard memory cap for `marble-erp` (`mem_limit` + `deploy.resources.limits.memory`) |
| `POSTGRES_MEM_LIMIT` | `1536m` | `1536m` | Hard memory cap for `marble-erp-postgres` (paired with `shm_size: 256m`) |
| `RUSTFS_MEM_LIMIT` | `512m` | `512m` | Hard memory cap for `marble-rustfs` |
| `APP_PORT` | `81` | `81` | Host port mapped to container port `8080` |
| `DB_PORT` | `5432` | `5432` | Host port mapped to PostgreSQL `5432` (bound to `127.0.0.1` in prod) |
| `RUSTFS_API_PORT` | `9000` | `9000` | Host port mapped to RustFS S3 API `9000` (bound to `127.0.0.1` in prod) |
| `RUSTFS_CONSOLE_PORT` | *(disabled)* | `9001` | Local-only RustFS web console port |
| `DOCKERHUB_USERNAME` | `guvenulu` | `guvenulu` | Docker Hub namespace for the ERP image |
| `APP_TAG` | `latest` | `latest` | Docker image tag (`latest`, semantic version, or immutable Git SHA) |
| `SECRETS_DIR` | `/opt/marble-erp/secrets` | *(unused)* | Host directory holding read-only Docker secret `.txt` files |
| `POSTGRES_VOLUME_NAME` | `docker_postgres_data` | `docker_postgres_data` | External PostgreSQL data volume name (**do not change in prod**) |
| `RUSTFS_DATA_DIR` | `/opt/rustfs/data` | `rustfs_data` | Host bind path (prod) or named volume (local) for RustFS object storage |
| `MARBLE_HOST_LOG_DIR` | `/opt/marble-erp/logs` | *(unused)* | Host directory for in-app rollout logs/status (mounted `:ro` in `app`) |
| `MARBLE_DEPLOY_TRIGGER_DIR` | `/opt/marble-erp/deploy-trigger` | *(unused)* | Host directory where `app` writes `deploy.req` for host `systemd` |

### B. Container-Forwarded Application Variables (`docker-compose.prod.yml`)

These are already wired under `services.app.environment:` in `docker-compose.prod.yml` and respond directly to `/opt/marble-erp/.env`:

| Variable | Default (`prod`) | Purpose |
| :--- | :--- | :--- |
| `DB_NAME` | `marble_erp` | PostgreSQL database name |
| `DB_USERNAME` | `marbleuser` | PostgreSQL role name |
| `RUSTFS_ENDPOINT` | `http://rustfs:9000` | Internal S3 endpoint used by the backend container |
| `RUSTFS_PUBLIC_ENDPOINT` | `https://ozerler.naklink.com` | Public HTTPS origin embedded in presigned download URLs |
| `RUSTFS_BUCKET` | `erp-files` | Private S3 bucket name |
| `RUSTFS_REGION` | `us-east-1` | S3 signing region |
| `PRESIGNED_IMAGE_EXPIRY_MINUTES` | `30` | Presigned URL lifetime for inline images |
| `PRESIGNED_DOCUMENT_EXPIRY_MINUTES` | `5` | Presigned URL lifetime for document downloads |
| `CORS_ALLOWED_ORIGIN` | *(empty)* | Comma-separated allowed CORS origins |
| `SESSION_STORE_TYPE` | `jdbc` | Operator note (Spring Boot 4 selects the store by classpath starter) |
| `SESSION_TIMEOUT` | `30m` | Spring Session + servlet session timeout |
| `SESSION_CLEANUP_CRON` | `0 * * * * *` | Cron schedule for deleting expired `SPRING_SESSION` rows |

### C. JVM & Spring Boot Variables (`Dockerfile`, `application.yml`, `application-prod.yml`)

Used by the JVM or Spring Boot profiles. To override these in production Docker Compose, forward them in `services.app.environment:` or a `docker-compose.override.yml` (see [Section 3](#3-important-forwarding-extra-spring-boot--jvm-variables-into-docker)):

| Variable | Default (`prod` / `base`) | Purpose |
| :--- | :--- | :--- |
| `JAVA_OPTS` | `-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError` | JVM heap ratio and OOM behavior (defined in `Dockerfile`) |
| `SPRING_PROFILES_ACTIVE` | `prod` (`dev` locally) | Active Spring profile (`prod`, `dev`, `local`) |
| `SERVER_PORT` / `PORT` | `8080` (in container) | Embedded Tomcat listen port |
| `DB_POOL_MAX` | `15` (`application-prod.yml`) | HikariCP maximum database connections |
| `DB_POOL_MIN_IDLE` | `2` (`application-prod.yml`) | HikariCP minimum idle connections |
| `APP_LOG_LEVEL` | `INFO` (`application-prod.yml`) | Log level for `com.ozerler.marble` in production |
| `SESSION_COOKIE_NAME` | `SESSION` | HTTP session cookie name |
| `SESSION_COOKIE_SECURE` | `true` in prod (`false` locally) | Sets `Secure` flag on session cookie (keep `true` on HTTPS) |
| `CORS_ALLOWED_ORIGIN_PATTERN` | *(empty in prod)* | Wildcard origin pattern (dev default: `https://*.trycloudflare.com`) |
| `STORAGE_TYPE` | `rustfs` | Active `ObjectStorageService` backend |
| `STORAGE_MAX_FILE_SIZE_BYTES` | `52428800` (50 MB) | Max uploaded file size in bytes |
| `STORAGE_PRESIGNED_URL_EXPIRY` | `15m` | Default storage presigned URL duration |
| `APP_UPLOAD_DIR` / `APP_MEDIA_DIR` | `/app/uploads` / `/app/media` | Legacy upload/media mount paths inside the container |
| `APP_BACKUP_TEMP_DIR` | `/tmp/erp-backups` | Temporary directory for backup archives |
| `BACKUP_PREFIX` | `backups/` | RustFS object key prefix for backups |
| `BACKUP_PRESIGNED_MINUTES` | `30` | Presigned URL validity for backup downloads |
| `BACKUP_RETENTION_DAYS` | `10` | Days to retain automated backups |
| `BACKUP_CLEANUP_CRON` | `0 0 3 * * ?` | Cron schedule for backup retention cleanup |
| `BACKUP_ALLOW_FALLBACK` | `true` | Allows fallback SQL dump if `pg_dump` fails |
| `PG_DUMP_PATH` / `PG_RESTORE_PATH` | `pg_dump` / `psql` | Paths to PostgreSQL client binaries inside the container |
| `RATE_LIMIT_LOGIN_MAX` / `RATE_LIMIT_LOGIN_WINDOW` | `10` / `60` | Login endpoint max requests per window (seconds) |
| `RATE_LIMIT_FORM_MAX` / `RATE_LIMIT_FORM_WINDOW` | `30` / `60` | Form submission max requests per window (seconds) |
| `RATE_LIMIT_GENERAL_MAX` / `RATE_LIMIT_GENERAL_WINDOW` | `120` / `60` | General endpoint max requests per window (seconds) |

### D. Secret Variables (File-Backed Only in Production)

Loaded by `SecretFileEnvironmentPostProcessor` from `/run/secrets/*` (see [DOCKER_SECRETS.md](DOCKER_SECRETS.md) for creation, permissions, and rotation):

| Secret File on Host (`SECRETS_DIR`) | Container `*_FILE` Env Var | Spring Property Target |
| :--- | :--- | :--- |
| `db_password.txt` | `DB_PASSWORD_FILE` (`POSTGRES_PASSWORD_FILE` on Postgres) | `DB_PASSWORD` |
| `remember_me_key.txt` | `REMEMBER_ME_KEY_FILE` | `REMEMBER_ME_KEY` |
| `rustfs_access_key.txt` | `RUSTFS_ACCESS_KEY_FILE` | `RUSTFS_ACCESS_KEY` |
| `rustfs_secret_key.txt` | `RUSTFS_SECRET_KEY_FILE` | `RUSTFS_SECRET_KEY` |
| `totp_encryption_key.txt` | `TOTP_ENCRYPTION_KEY_FILE` | `TOTP_ENCRYPTION_KEY` |

> [!CAUTION]
> The `rustfs/rustfs:1.0.1` image reads `RUSTFS_ACCESS_KEY` and `RUSTFS_SECRET_KEY` from its container environment (it does not support `*_FILE`), so export them from `/opt/marble-erp/secrets/*.txt` in the shell right before recreating `rustfs`—do not save them in plaintext `.env` files or Git.

---

## 6. Verification & Troubleshooting

Check the resolved Compose configuration before applying:
```bash
cd /opt/marble-erp
docker compose --project-directory /opt/marble-erp -f docker-compose.prod.yml config --quiet
```

Verify actual container memory limits after recreating containers:
```bash
docker inspect marble-erp --format 'app mem={{.HostConfig.Memory}} pids={{.HostConfig.PidsLimit}}'
docker inspect marble-erp-postgres --format 'pg mem={{.HostConfig.Memory}} shm={{.HostConfig.ShmSize}}'
docker inspect marble-rustfs --format 'rustfs mem={{.HostConfig.Memory}}'
```
*(Byte reference: `536870912` = 512 MB, `1610612736` = 1536 MB / 1.5 GB, `2147483648` = 2 GB, `4294967296` = 4 GB.)*

Verify non-secret environment variables inside the running `app` container (secret values stay in `/run/secrets/*` and are not printed):
```bash
docker inspect marble-erp --format '{{range .Config.Env}}{{println .}}{{end}}' | sort
```

Check the JVM's calculated max heap inside the container:
```bash
docker exec marble-erp java -XX:+PrintFlagsFinal -version 2>/dev/null | grep -E 'MaxHeapSize|MaxRAMPercentage'
```
