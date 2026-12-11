package com.ozerler.marble.build;

import java.nio.charset.StandardCharsets;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DockerDependencyPomTest {

    @Test
    @DisplayName("dependency pom stays stable when only the project version changes")
    void dependencyPomIgnoresProjectVersion() throws Exception {
        Process process = new ProcessBuilder("python3", ".github/scripts/dep-pom.py", "check")
                .redirectErrorStream(true)
                .start();
        String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        int code = process.waitFor();
        Assertions.assertThat(code).as(output).isZero();
    }
}
