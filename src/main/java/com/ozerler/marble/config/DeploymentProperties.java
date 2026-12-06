package com.ozerler.marble.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

/**
 * In-app production deploy settings. Enabled only on the Linux host (prod profile).
 * The application container writes a signal file into a shared trigger directory; a host
 * systemd.path unit observes it and performs the Docker Compose rollout outside the container.
 */
@Configuration
@ConfigurationProperties(prefix = "app.deployment")
@Getter
@Setter
public class DeploymentProperties {

    private static final int DEFAULT_LOG_CHUNK_BYTES = 32768;
    private static final int DEFAULT_STALE_RUNNING_MINUTES = 45;

    /**
     * Master switch. Keep false on local/dev/Windows.
     */
    private boolean enabled = false;

    /**
     * Signal file written by the unprivileged app container and watched by host systemd.path.
     */
    private String triggerFile = "/deploy-trigger/deploy.req";

    /**
     * Image published by GitHub Actions. Shown on the deployment screen.
     */
    private String imageRepository = "guvenulu/marble-erp-platform";

    private String imageTag = "latest";

    private String logFile = "/opt/marble-erp/logs/inapp-deploy.log";

    private String statusFile = "/opt/marble-erp/logs/inapp-deploy.status";

    private String lockFile = "/opt/marble-erp/logs/inapp-deploy.lock";

    private String gitRemote = "origin";

    private String gitBranch = "main";

    /**
     * Treat a RUNNING status older than this as stale (crash / reboot mid-deploy).
     */
    private int staleRunningMinutes = DEFAULT_STALE_RUNNING_MINUTES;

    /**
     * Maximum log bytes returned per poll.
     */
    private int logChunkBytes = DEFAULT_LOG_CHUNK_BYTES;
}
