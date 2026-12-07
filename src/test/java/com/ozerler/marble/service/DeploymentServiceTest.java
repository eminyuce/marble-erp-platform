package com.ozerler.marble.service;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.ozerler.marble.config.DeploymentProperties;
import com.ozerler.marble.dto.DeploymentLogDto;
import com.ozerler.marble.dto.DeploymentStartResult;
import com.ozerler.marble.dto.DeploymentState;
import com.ozerler.marble.dto.DeploymentStatusDto;

class DeploymentServiceTest {

    @TempDir
    private Path tempDir;

    private Path triggerDir;
    private Path triggerFile;
    private Path logFile;
    private Path statusFile;
    private DeploymentProperties properties;
    private DeploymentService deploymentService;

    @BeforeEach
    void setUp() throws Exception {
        triggerDir = tempDir.resolve("deploy-trigger");
        Files.createDirectories(triggerDir);
        triggerFile = triggerDir.resolve("deploy.req");
        logFile = tempDir.resolve("inapp-deploy.log");
        statusFile = tempDir.resolve("inapp-deploy.status");

        properties = new DeploymentProperties();
        properties.setEnabled(true);
        properties.setTriggerFile(triggerFile.toString());
        properties.setLogFile(logFile.toString());
        properties.setStatusFile(statusFile.toString());
        properties.setLockFile(tempDir.resolve("inapp-deploy.lock").toString());

        deploymentService = new DeploymentService(properties);
    }

    @Test
    @DisplayName("currentStatus refuses to start when the feature is disabled")
    void currentStatusDisabledCannotStart() {
        properties.setEnabled(false);

        DeploymentStatusDto status = deploymentService.currentStatus();

        Assertions.assertThat(status.isCanStart()).isFalse();
        Assertions.assertThat(status.getBlockingReasons()).anyMatch(reason -> reason.contains("kapalı"));
    }

    @Test
    @DisplayName("currentStatus refuses to start when the trigger directory is missing")
    void currentStatusMissingTriggerDirCannotStart() throws Exception {
        Files.deleteIfExists(triggerDir);

        DeploymentStatusDto status = deploymentService.currentStatus();

        Assertions.assertThat(status.isCanStart()).isFalse();
        Assertions.assertThat(status.getBlockingReasons()).anyMatch(reason -> reason.contains("tetikleme dizini"));
        Assertions.assertThat(status.isCommandAvailable()).isFalse();
    }

    @Test
    @DisplayName("startDeploy writes deploy.req atomically and reports accepted when ready")
    void startDeployWhenReadyWritesTriggerFile() throws Exception {
        properties.setImageTag("1.0.18");
        DeploymentService linuxService = new DeploymentService(properties) {
            @Override
            boolean isLinuxHost() {
                return true;
            }
        };

        DeploymentStartResult result = linuxService.startDeploy();

        Assertions.assertThat(result.isAccepted()).isTrue();
        Assertions.assertThat(result.getState()).isEqualTo(DeploymentState.RUNNING);
        Assertions.assertThat(triggerFile).isRegularFile();
        String content = Files.readString(triggerFile, StandardCharsets.UTF_8);
        Assertions.assertThat(content).contains("REQUESTED_AT=").contains("IMAGE_TAG=1.0.18");
    }

    @Test
    @DisplayName("startDeploy rejects duplicate trigger while deploy.req is pending")
    void startDeployRejectsWhenTriggerPending() throws Exception {
        Files.writeString(triggerFile, "REQUESTED_AT=2026-01-01T00:00:00Z\nIMAGE_TAG=latest\n", StandardCharsets.UTF_8);
        DeploymentService linuxService = new DeploymentService(properties) {
            @Override
            boolean isLinuxHost() {
                return true;
            }
        };

        DeploymentStartResult result = linuxService.startDeploy();

        Assertions.assertThat(result.isAccepted()).isFalse();
        Assertions.assertThat(result.getState()).isEqualTo(DeploymentState.RUNNING);
    }

    @Test
    @DisplayName("currentStatus on a non-Linux host cannot start a production deploy")
    void currentStatusNonLinuxCannotStart() {
        properties.setEnabled(true);
        DeploymentService windowsService = new DeploymentService(properties) {
            @Override
            boolean isLinuxHost() {
                return false;
            }
        };

        DeploymentStatusDto status = windowsService.currentStatus();

        Assertions.assertThat(status.isCanStart()).isFalse();
        Assertions.assertThat(status.isLinuxHost()).isFalse();
        Assertions.assertThat(status.getImageRepository()).isEqualTo("guvenulu/marble-erp-platform");
        Assertions.assertThat(status.getImageTag()).isEqualTo("latest");
        Assertions.assertThat(status.getBlockingReasons()).anyMatch(reason -> reason.contains("Linux"));
    }

    @Test
    @DisplayName("startDeploy is rejected while a RUNNING status file exists")
    void startDeployAlreadyRunningRejected() throws Exception {
        Files.writeString(statusFile, """
                STATE=RUNNING
                STARTED_AT=%s
                FINISHED_AT=
                EXIT_CODE=
                """.formatted(Instant.now().toString()), StandardCharsets.UTF_8);

        DeploymentStartResult result = deploymentService.startDeploy();

        Assertions.assertThat(result.isAccepted()).isFalse();
        Assertions.assertThat(result.getState()).isEqualTo(DeploymentState.RUNNING);
        Assertions.assertThat(triggerFile).doesNotExist();
    }

    @Test
    @DisplayName("readLog returns incremental chunks from the deploy log file")
    void readLogReturnsChunksFromOffset() throws Exception {
        Files.writeString(logFile, "hello\nworld\n", StandardCharsets.UTF_8);

        DeploymentLogDto first = deploymentService.readLog(0);
        Assertions.assertThat(first.getChunk()).isEqualTo("hello\nworld\n");
        Assertions.assertThat(first.getNextOffset())
                .isEqualTo("hello\nworld\n".getBytes(StandardCharsets.UTF_8).length);

        DeploymentLogDto second = deploymentService.readLog(first.getNextOffset());
        Assertions.assertThat(second.getChunk()).isEmpty();
        Assertions.assertThat(second.getNextOffset()).isEqualTo(first.getNextOffset());
    }

    @Test
    @DisplayName("stale RUNNING status older than the timeout is treated as FAILED")
    void currentStatusStaleRunningBecomesFailed() throws Exception {
        properties.setStaleRunningMinutes(1);
        Files.writeString(statusFile, """
                STATE=RUNNING
                STARTED_AT=%s
                FINISHED_AT=
                EXIT_CODE=
                """.formatted(Instant.now().minus(Duration.ofHours(2)).toString()), StandardCharsets.UTF_8);

        DeploymentStatusDto status = deploymentService.currentStatus();

        Assertions.assertThat(status.getState()).isEqualTo(DeploymentState.FAILED);
    }

    @Test
    @DisplayName("docker-compose.prod.yml removes docker.sock, hardens app container, and mounts trigger dir")
    void prodComposeIsSocketlessAndHardened() throws Exception {
        String compose = stripComments(Files.readString(Path.of("docker-compose.prod.yml"), StandardCharsets.UTF_8));

        Assertions.assertThat(compose).doesNotContain("/var/run/docker.sock");
        Assertions.assertThat(compose).doesNotContain("DOCKER_GID");
        Assertions.assertThat(compose).doesNotContain("./docker-compose.prod.yml:/stack/docker-compose.prod.yml");
        Assertions.assertThat(compose).doesNotContain("./.env:/stack/.env");
        Assertions.assertThat(compose).contains("no-new-privileges:true");
        Assertions.assertThat(compose).contains("cap_drop:");
        Assertions.assertThat(compose).contains("- ALL");
        Assertions.assertThat(compose).contains(":/deploy-trigger");
        Assertions.assertThat(compose).contains(":/opt/marble-erp/logs:ro");
        Assertions.assertThat(compose).contains("\"${APP_PORT:-81}:8080\"");
        Assertions.assertThat(compose).contains("SERVER_PORT: \"8080\"");
        Assertions.assertThat(compose).contains("chown -R 1001:1001 /logs /uploads /media /deploy-trigger");
    }

    @Test
    @DisplayName("Host systemd rollout script performs app-only update, deep health check, and automatic rollback")
    void hostRolloutScriptUsesAppOnlyUpdateAndAutomaticRollback() throws Exception {
        String script = stripComments(Files.readString(Path.of("ops/systemd/rollout.sh"), StandardCharsets.UTF_8));

        Assertions.assertThat(script).contains("ensure_secrets.sh");
        Assertions.assertThat(script).contains("pull app");
        Assertions.assertThat(script).contains("up -d --no-deps --wait postgres rustfs");
        Assertions.assertThat(script).contains("up -d --no-deps app");
        Assertions.assertThat(script).contains("rollback-previous");
        Assertions.assertThat(script).contains("last-known-good.env");
        Assertions.assertThat(script).contains("/health/");
        Assertions.assertThat(script).contains("Yayın öncesi — teknik özet");
        Assertions.assertThat(script).contains("Yayın sonrası — teknik özet");
        Assertions.assertThat(script).contains("SONUÇ: BAŞARILI");
        Assertions.assertThat(script).contains("Europe/Istanbul");
        Assertions.assertThat(script).contains("/actuator/info");
        Assertions.assertThat(script).contains("Spring Boot:");
        Assertions.assertThat(script).contains("Spring Framework:");
        Assertions.assertThat(script).contains("Git commit:");
        Assertions.assertThat(script).contains("Flyway şema sürümü");
        Assertions.assertThat(script).doesNotContain("down -v");
        Assertions.assertThat(script).doesNotContain("volume rm");
        Assertions.assertThat(script).doesNotContain("volume prune");
    }

    @Test
    @DisplayName("Dockerfile strips docker CLI and deploy scripts, runs non-root on port 8080")
    void dockerfileIsSocketlessAndUsesUnprivilegedPort() throws Exception {
        String dockerfile = stripComments(Files.readString(Path.of("Dockerfile"), StandardCharsets.UTF_8));
        String dockerignore = Files.readString(Path.of(".dockerignore"), StandardCharsets.UTF_8);

        Assertions.assertThat(dockerignore).doesNotContain("!.env.example");
        Assertions.assertThat(dockerfile).doesNotContain("download.docker.com/linux/static");
        Assertions.assertThat(dockerfile).doesNotContain("/usr/local/lib/docker/cli-plugins/docker-compose");
        Assertions.assertThat(dockerfile).doesNotContain("marble-erp-inapp-deploy");
        Assertions.assertThat(dockerfile).doesNotContain(".env.example");
        Assertions.assertThat(dockerfile).contains("USER 1001:1001");
        Assertions.assertThat(dockerfile).contains("EXPOSE 8080");
        Assertions.assertThat(dockerfile).contains("http://127.0.0.1:8080/health/");
        Assertions.assertThat(dockerfile).contains("postgresql-client");
        Assertions.assertThat(dockerfile).contains("ENTRYPOINT [\"/usr/local/bin/docker-entrypoint.sh\"]");
    }

    @Test
    @DisplayName("Production compose, CI/CD pipelines, systemd units, and operational scripts enforce security rules")
    void productionInfrastructureEnforcesZeroDataLossAndSecurityRules() throws Exception {
        String prodCompose = Files.readString(Path.of("docker-compose.prod.yml"), StandardCharsets.UTF_8);
        String githubWorkflow =
                Files.readString(
                        Path.of(".github/workflows/docker-publish.yml"), StandardCharsets.UTF_8);
        String pathUnit = Files.readString(Path.of("ops/systemd/marble-erp-updater.path"), StandardCharsets.UTF_8);
        String serviceUnit =
                Files.readString(Path.of("ops/systemd/marble-erp-updater.service"), StandardCharsets.UTF_8);
        String installer =
                Files.readString(Path.of("ops/systemd/install-host-updater.sh"), StandardCharsets.UTF_8);
        String backupScript = Files.readString(Path.of("scripts/backup_production.sh"), StandardCharsets.UTF_8);
        String rollbackScript = Files.readString(Path.of("scripts/rollback_production.sh"), StandardCharsets.UTF_8);
        String freshInstallScript = Files.readString(Path.of("scripts/init_fresh_install.sh"), StandardCharsets.UTF_8);

        Assertions.assertThat(prodCompose).contains("name: ${POSTGRES_VOLUME_NAME:-docker_postgres_data}");
        Assertions.assertThat(prodCompose).contains("external: true");
        Assertions.assertThat(githubWorkflow).contains("type=sha");
        Assertions.assertThat(githubWorkflow).contains("GIT_COMMIT_SHA=${{ github.sha }}");
        Assertions.assertThat(githubWorkflow).contains("aquasecurity/trivy-action");
        Assertions.assertThat(githubWorkflow).contains("severity: CRITICAL,HIGH");
        Assertions.assertThat(pathUnit).contains("PathExists=/opt/marble-erp/deploy-trigger/deploy.req");
        Assertions.assertThat(serviceUnit).contains("ExecStart=/usr/local/sbin/marble-erp-host-rollout");
        Assertions.assertThat(installer).contains("marble-erp-updater.path");
        Assertions.assertThat(installer).contains("ensure_secrets.sh");
        Assertions.assertThat(backupScript).contains("-Fc");
        Assertions.assertThat(backupScript).contains("pg_restore --list");
        Assertions.assertThat(rollbackScript).contains("up -d --no-deps app");
        Assertions.assertThat(freshInstallScript).contains("Existing production installation detected");
    }

    private static String stripComments(String text) {
        return text.lines()
                .filter(line -> !line.stripLeading().startsWith("#"))
                .reduce("", (left, right) -> left + "\n" + right);
    }
}
