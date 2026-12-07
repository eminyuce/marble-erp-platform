package com.ozerler.marble.deployment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/**
 * Verifies the socketless secret wiring: the host updater prepares all secret files (including
 * TOTP) before "compose up", Docker Compose mounts totp_encryption_key read-only via /run/secrets,
 * and the container entrypoint never touches docker.sock.
 */
class DeploySecretWiringTest {

    private static String read(String path) throws IOException {
        return Files.readString(Path.of(path)).replace("\r\n", "\n");
    }

    @Test
    @DisplayName("Compose mounts totp_encryption_key as a read-only secret without docker.sock")
    void composeWiring() throws IOException {
        String compose = read("docker-compose.prod.yml");
        String appSection = compose.substring(compose.indexOf("  app:"), compose.indexOf("\nsecrets:"));
        Assertions.assertThat(appSection)
                .contains("- totp_encryption_key")
                .contains("TOTP_ENCRYPTION_KEY_FILE: /run/secrets/totp_encryption_key")
                .doesNotContain("/var/run/docker.sock")
                .doesNotContain("DOCKER_GID")
                .doesNotContain("MARBLE_HOST_SECRETS_DIR:");

        String topLevelSecrets = compose.substring(compose.indexOf("\nsecrets:"),
                compose.indexOf("\nnetworks:"));
        Assertions.assertThat(topLevelSecrets)
                .contains("totp_encryption_key:")
                .contains("totp_encryption_key.txt");
    }

    @Test
    @DisplayName("Entrypoint is socketless and does not spawn helper containers")
    void entrypointIsSocketless() throws IOException {
        String entrypoint = read("scripts/docker-entrypoint.sh").lines()
                .filter(line -> !line.stripLeading().startsWith("#"))
                .reduce("", (left, right) -> left + "\n" + right);
        Assertions.assertThat(entrypoint)
                .doesNotContain("docker run")
                .doesNotContain("ensure_totp_key")
                .contains("exec java");
    }

    @Test
    @DisplayName("Host rollout runs ensure_secrets preflight before pull and up, and keeps rollback")
    void rolloutRunsPreflightFirst() throws IOException {
        String script = read("ops/systemd/rollout.sh");
        int preflight = script.indexOf("sh \"$ENSURE_SECRETS\"");
        int composePull = script.indexOf(
                "docker compose --project-directory \"$STACK_DIR\" -f \"$COMPOSE_FILE\" pull app");
        int composeUp = script.indexOf(
                "docker compose --project-directory \"$STACK_DIR\" -f \"$COMPOSE_FILE\" up -d --no-deps app");
        Assertions.assertThat(preflight).isPositive().isLessThan(composePull).isLessThan(composeUp);
        Assertions.assertThat(script).contains("rollback-previous").contains("PREV_IMAGE_DIGEST");

        String installer = read("ops/systemd/install-host-updater.sh");
        Assertions.assertThat(installer).contains("ensure_secrets.sh").contains("totp_encryption_key.txt");
    }

    @Test
    @DisplayName("Host scripts never overwrite an existing (even empty) secret file")
    void hostScriptsKeepExistingFiles() throws IOException {
        Assertions.assertThat(read("scripts/deploy_production.sh")).contains("var ama boş. Üzerine yazılmadı");
        Assertions.assertThat(read("scripts/setup-secrets.sh")).contains("require_content \"$target\"");
    }
}
