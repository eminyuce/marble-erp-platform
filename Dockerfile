# syntax=docker/dockerfile:1

# Marble ERP production image (socketless, non-root, unprivileged port 8080).
# GitHub Actions builds, Trivy-scans, and pushes this image to Docker Hub.
# The server does not compile anything; host systemd pulls and runs the image.

FROM node:22-bookworm-slim AS frontend
WORKDIR /src/frontend
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/src ./src
COPY src/main/resources/templates /src/src/main/resources/templates
COPY src/main/resources/static/js /src/src/main/resources/static/js
RUN npm run build

FROM maven:3.9.16-eclipse-temurin-25-noble AS build
WORKDIR /build

COPY --chmod=755 scripts/mvn-retry.sh /usr/local/bin/mvn-retry
# Project version is 0 in this copy. A version-bump commit must not change it,
# so this layer stays cached and Maven Central is not downloaded again.
# mvn-retry still covers a cold build that receives HTTP 429.
COPY docker/pom-resolve.xml pom.xml
RUN mvn-retry -B -DskipTests dependency:resolve
COPY src ./src
COPY --from=frontend /src/src/main/resources/static/css/app.css src/main/resources/static/css/app.css
# .git is not in the image context. The publish workflow passes GIT_COMMIT_SHA.
ARG GIT_COMMIT_SHA=unknown
RUN printf 'git.commit.id=%s\n' "$GIT_COMMIT_SHA" > src/main/resources/git.properties
# Checkstyle runs during mvn package (validate) and reads config/checkstyle/.
# The real pom, including the project version, is copied after dependencies
# are already in this image.
COPY config ./config
COPY pom.xml pom.xml
RUN mvn-retry -B -DskipTests package

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app

# Upgrade pulls Ubuntu security fixes such as glibc CVE-2026-136270.
# Trivy fails the publish on a fixed HIGH or CRITICAL OS package.
RUN --mount=type=cache,target=/var/cache/apt,sharing=locked \
    --mount=type=cache,target=/var/lib/apt,sharing=locked \
    apt-get update \
    && DEBIAN_FRONTEND=noninteractive apt-get upgrade -y --no-install-recommends \
    && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
      ca-certificates \
      curl \
      postgresql-client \
    && groupadd --system --gid 1001 marble \
    && useradd --system --uid 1001 --gid 1001 --create-home --home-dir /home/marble marble \
    && mkdir -p /app/uploads /app/media \
    && chown -R 1001:1001 /app

COPY --chmod=755 scripts/docker-entrypoint.sh /usr/local/bin/docker-entrypoint.sh
COPY --from=build --chown=1001:1001 --link /build/target/marble-erp-platform-*.jar /app/app.jar

ARG APP_VERSION=1.0.0
ARG GIT_COMMIT_SHA=unknown

LABEL org.opencontainers.image.title="Marble ERP Platform" \
      org.opencontainers.image.source="https://github.com/eminyuce/marble-erp-platform" \
      org.opencontainers.image.description="Ozerler Mermer ERP" \
      org.opencontainers.image.version="${APP_VERSION}" \
      org.opencontainers.image.revision="${GIT_COMMIT_SHA}"

USER 1001:1001

# Unprivileged container port 8080 (compatible with cap_drop: [ALL]).
# Host Compose maps "${APP_PORT:-81}:8080" so upstream Nginx/proxy keeps port 81.
ENV SERVER_PORT=8080 \
    SPRING_PROFILES_ACTIVE=prod \
    APP_VERSION="${APP_VERSION}" \
    APP_GIT_SHA="${GIT_COMMIT_SHA}" \
    APP_UPLOAD_DIR=/app/uploads \
    APP_MEDIA_DIR=/app/media \
    JAVA_OPTS="-XX:MaxRAMPercentage=65.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=10s --start-period=120s --retries=3 \
  CMD curl -fsS http://127.0.0.1:8080/health/ || exit 1

ENTRYPOINT ["/usr/local/bin/docker-entrypoint.sh"]
