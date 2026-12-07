package com.ozerler.marble.service;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.ozerler.marble.config.DeploymentProperties;
import com.ozerler.marble.dto.DeploymentLogDto;
import com.ozerler.marble.dto.DeploymentStartResult;
import com.ozerler.marble.dto.DeploymentState;
import com.ozerler.marble.dto.DeploymentStatusDto;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class DeploymentService extends AbstractService {

    private static final int SHORT_SHA_LENGTH = 7;

    private final DeploymentProperties properties;

    public DeploymentStatusDto currentStatus() {
        List<String> blockingReasons = new ArrayList<>();
        boolean linuxHost = isLinuxHost();
        boolean enabled = properties.isEnabled();
        Path triggerPath = triggerPath();
        Path triggerDir = triggerPath.getParent();
        boolean triggerDirExists = triggerDir != null && Files.isDirectory(triggerDir);
        boolean triggerDirWritable = triggerDirExists && Files.isWritable(triggerDir);
        boolean triggerPending = Files.isRegularFile(triggerPath);
        GitHead gitHead = readReleaseHead();
        DeployFileStatus fileStatus = readStatusFile();
        DeploymentState effectiveFileState = effectiveFileState(fileStatus.state(), triggerPending);

        if (!enabled) {
            blockingReasons.add("Üretim yayın ekranı bu ortamda kapalı (yalnızca Linux prod).");
        }
        if (!linuxHost) {
            blockingReasons.add("Bu makina Linux üretim sunucusu değil.");
        }
        if (!triggerDirExists) {
            blockingReasons.add(
                    "Yayın tetikleme dizini bulunamadı. Sunucuda ops/systemd/install-host-updater.sh "
                            + "kurulu olmalıdır.");
        } else if (!triggerDirWritable) {
            blockingReasons.add("Yayın tetikleme dizinine yazma izni yok (sahip 1001:1001 olmalıdır).");
        }
        if (effectiveFileState == DeploymentState.RUNNING) {
            blockingReasons.add("Bir yayın işlemi zaten sürüyor.");
        }

        boolean canStart = enabled && linuxHost && triggerDirExists && triggerDirWritable
                && effectiveFileState != DeploymentState.RUNNING;

        DeploymentState state = resolvePublicState(
                enabled, linuxHost, triggerDirExists, triggerDirWritable, effectiveFileState);
        return DeploymentStatusDto.builder()
                .state(state)
                .canStart(canStart)
                .linuxHost(linuxHost)
                .enabled(enabled)
                .commandAvailable(triggerDirExists)
                .sudoReady(triggerDirWritable)
                .branch(gitHead.branch())
                .headCommit(gitHead.commit())
                .headMessage(gitHead.message())
                .imageRepository(properties.getImageRepository())
                .imageTag(properties.getImageTag())
                .startedAt(emptyToNull(fileStatus.startedAt()))
                .finishedAt(emptyToNull(fileStatus.finishedAt()))
                .message(statusMessage(state, canStart))
                .blockingReasons(List.copyOf(blockingReasons))
                .build();
    }

    public DeploymentStartResult startDeploy() {
        DeploymentStatusDto status = currentStatus();
        if (status.getState() == DeploymentState.RUNNING) {
            return DeploymentStartResult.builder()
                    .accepted(false)
                    .state(DeploymentState.RUNNING)
                    .message("Bir yayın işlemi zaten sürüyor.")
                    .build();
        }
        if (!status.isCanStart()) {
            String reason;
            if (status.getBlockingReasons().isEmpty()) {
                reason = "Yayın bu ortamda başlatılamaz.";
            } else {
                reason = status.getBlockingReasons().getFirst();
            }
            return DeploymentStartResult.builder()
                    .accepted(false)
                    .state(status.getState())
                    .message(reason)
                    .build();
        }

        try {
            writeTriggerRequest(triggerPath());
        } catch (IOException ex) {
            log.error("Deploy trigger file could not be written: {}", properties.getTriggerFile(), ex);
            return DeploymentStartResult.builder()
                    .accepted(false)
                    .state(DeploymentState.FAILED)
                    .message("Yayın tetikleme dosyası yazılamadı. Dizin izinlerini kontrol edin.")
                    .build();
        }

        return DeploymentStartResult.builder()
                .accepted(true)
                .state(DeploymentState.RUNNING)
                .message("Yayın isteği iletildi. Sunucu güncelleyici servisi Docker Hub imajını indirip "
                        + "uygulamayı yenileyecek.")
                .build();
    }

    public DeploymentLogDto readLog(long offset) {
        DeployFileStatus fileStatus = readStatusFile();
        DeploymentState effectiveState = effectiveFileState(fileStatus.state(), Files.isRegularFile(triggerPath()));
        Path logPath = Path.of(properties.getLogFile());
        if (!Files.isRegularFile(logPath)) {
            return DeploymentLogDto.builder()
                    .offset(Math.max(0, offset))
                    .nextOffset(Math.max(0, offset))
                    .chunk("")
                    .state(effectiveState)
                    .startedAt(emptyToNull(fileStatus.startedAt()))
                    .finishedAt(emptyToNull(fileStatus.finishedAt()))
                    .build();
        }

        try (RandomAccessFile file = new RandomAccessFile(logPath.toFile(), "r")) {
            long size = file.length();
            long start;
            if (offset < 0) {
                start = 0;
            } else {
                start = offset;
            }
            if (start > size) {
                start = 0;
            }
            int chunkSize = Math.min(properties.getLogChunkBytes(), (int) Math.min(Integer.MAX_VALUE, size - start));
            file.seek(start);
            byte[] buffer = new byte[Math.max(chunkSize, 0)];
            int read;
            if (chunkSize > 0) {
                read = file.read(buffer);
            } else {
                read = 0;
            }
            String chunk;
            if (read > 0) {
                chunk = new String(buffer, 0, read, StandardCharsets.UTF_8);
            } else {
                chunk = "";
            }
            int value;
            if (read < 0) {
                value = 0;
            } else {
                value = read;
            }
            return DeploymentLogDto.builder()
                    .offset(start)
                    .nextOffset(start + value)
                    .chunk(chunk)
                    .state(effectiveState)
                    .startedAt(emptyToNull(fileStatus.startedAt()))
                    .finishedAt(emptyToNull(fileStatus.finishedAt()))
                    .build();
        } catch (IOException ex) {
            return DeploymentLogDto.builder()
                    .offset(Math.max(0, offset))
                    .nextOffset(Math.max(0, offset))
                    .chunk("")
                    .state(effectiveState)
                    .startedAt(emptyToNull(fileStatus.startedAt()))
                    .finishedAt(emptyToNull(fileStatus.finishedAt()))
                    .build();
        }
    }

    private void writeTriggerRequest(Path target) throws IOException {
        Path parent = target.getParent();
        if (parent == null || !Files.isDirectory(parent)) {
            throw new IOException("Trigger directory does not exist: " + target);
        }
        String imageTag = sanitizeImageTag(properties.getImageTag());
        String payload = "REQUESTED_AT=" + Instant.now() + "\n"
                + "IMAGE_TAG=" + imageTag + "\n";
        Path tempFile = Files.createTempFile(parent, ".deploy-", ".tmp");
        try {
            Files.writeString(tempFile, payload, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException ex) {
            Files.deleteIfExists(tempFile);
            throw ex;
        }
    }

    private static String sanitizeImageTag(String rawTag) {
        if (rawTag == null || rawTag.isBlank()) {
            return "latest";
        }
        String trimmed = rawTag.trim();
        if (trimmed.matches("^[A-Za-z0-9._-]+$")) {
            return trimmed;
        }
        return "latest";
    }

    private GitHead readReleaseHead() {
        String envSha = System.getenv("APP_GIT_SHA");
        String envVersion = System.getenv("APP_VERSION");
        if (envSha != null && !envSha.isBlank() && !"unknown".equalsIgnoreCase(envSha)) {
            String shortSha;
            if (envSha.length() > SHORT_SHA_LENGTH) {
                shortSha = envSha.substring(0, SHORT_SHA_LENGTH);
            } else {
                shortSha = envSha;
            }
            String msg;
            if (envVersion != null && !envVersion.isBlank()) {
                msg = "v" + envVersion;
            } else {
                msg = "docker-image";
            }
            return new GitHead(properties.getGitBranch(), shortSha, msg);
        }
        return GitHead.unknown();
    }

    private DeployFileStatus readStatusFile() {
        Path statusPath = Path.of(properties.getStatusFile());
        if (!Files.isRegularFile(statusPath)) {
            return DeployFileStatus.idle();
        }
        Map<String, String> values = readKeyValues(statusPath);
        DeploymentState state = parseState(values.get("STATE"));
        String startedAt = values.getOrDefault("STARTED_AT", "");
        if (state == DeploymentState.RUNNING && isStale(startedAt)) {
            return new DeployFileStatus(DeploymentState.FAILED, startedAt, values.getOrDefault("FINISHED_AT", ""),
                    values.getOrDefault("EXIT_CODE", ""));
        }
        return new DeployFileStatus(state, startedAt, values.getOrDefault("FINISHED_AT", ""),
                values.getOrDefault("EXIT_CODE", ""));
    }

    private boolean isStale(String startedAt) {
        if (startedAt == null || startedAt.isBlank()) {
            return false;
        }
        try {
            Instant started = Instant.parse(startedAt);
            return Instant.now().isAfter(started.plus(Duration.ofMinutes(properties.getStaleRunningMinutes())));
        } catch (DateTimeParseException ex) {
            return false;
        }
    }

    private static DeploymentState effectiveFileState(DeploymentState fileState, boolean triggerPending) {
        if (triggerPending) {
            return DeploymentState.RUNNING;
        }
        return fileState;
    }

    private static Map<String, String> readKeyValues(Path path) {
        Map<String, String> values = new LinkedHashMap<>();
        try {
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                int separator = line.indexOf('=');
                if (separator <= 0) {
                    continue;
                }
                values.put(line.substring(0, separator).trim(), line.substring(separator + 1).trim());
            }
        } catch (IOException ex) {
            log.debug("Deploy status file could not be read: {}", path, ex);
        }
        return values;
    }

    private static DeploymentState parseState(String raw) {
        if (raw == null || raw.isBlank()) {
            return DeploymentState.IDLE;
        }
        try {
            return DeploymentState.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return DeploymentState.IDLE;
        }
    }

    private static DeploymentState resolvePublicState(boolean enabled, boolean linuxHost, boolean triggerDirExists,
                                                      boolean triggerDirWritable, DeploymentState fileState) {
        if (fileState == DeploymentState.RUNNING
                || fileState == DeploymentState.SUCCESS
                || fileState == DeploymentState.FAILED) {
            return fileState;
        }
        if (!enabled || !linuxHost || !triggerDirExists || !triggerDirWritable) {
            return DeploymentState.UNAVAILABLE;
        }
        return DeploymentState.IDLE;
    }

    private static String statusMessage(DeploymentState state, boolean canStart) {
        return switch (state) {
            case RUNNING -> "Yayın sürüyor. Sunucu kısa süre yanıt vermeyebilir.";
            case SUCCESS -> "Son yayın tamamlandı.";
            case FAILED -> "Son yayın başarısız oldu. Günlüğü inceleyin.";
            case UNAVAILABLE -> "Bu ortamdan yayın başlatılamaz.";
            case IDLE -> idleMessage(canStart);
        };
    }

    private static String idleMessage(boolean canStart) {
        if (canStart) {
            return "Docker Hub imajını çekip yayına almaya hazır.";
        }
        return "Yayın şu anda başlatılamaz.";
    }

    private Path triggerPath() {
        return Path.of(properties.getTriggerFile());
    }

    boolean isLinuxHost() {
        String os = System.getProperty("os.name", "");
        return os.toLowerCase(Locale.ROOT).contains("linux");
    }

    private static String emptyToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value;
    }

    private record GitHead(String branch, String commit, String message) {
        static GitHead unknown() {
            return new GitHead("", "", "");
        }
    }

    private record DeployFileStatus(DeploymentState state, String startedAt, String finishedAt, String exitCode) {
        static DeployFileStatus idle() {
            return new DeployFileStatus(DeploymentState.IDLE, "", "", "");
        }
    }
}
