package com.ozerler.marble.build;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class DockerDependencyPomTest {

    private static final Pattern PROJECT_VERSION = Pattern.compile(
            "(<artifactId>marble-erp-platform</artifactId>\\s*<version>)([^<]+)(</version>)");

    @Test
    @DisplayName("dependency pom stays stable when only the project version changes")
    void dependencyPomIgnoresProjectVersion() throws Exception {
        String pom = Files.readString(Path.of("pom.xml"));
        Matcher matcher = PROJECT_VERSION.matcher(pom);
        Assertions.assertThat(matcher.find())
                .as("pom.xml is missing the marble-erp-platform version")
                .isTrue();
        String expected = pom.substring(0, matcher.start())
                + matcher.group(1) + "0" + matcher.group(3)
                + pom.substring(matcher.end());
        String resolve = Files.readString(Path.of("docker/pom-resolve.xml"));
        Assertions.assertThat(resolve)
                .as("docker/pom-resolve.xml does not match pom.xml with the project version set to 0")
                .isEqualTo(expected);
    }
}
