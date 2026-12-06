package com.ozerler.marble.session;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.assertj.core.api.Assertions;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * The local profile uses a file H2 database and Flyway is off. Session tables
 * come from Spring Session's own H2 script, not a second DDL copy.
 */
class SpringSessionH2FileSchemaTest {

    private static final String LOCAL_PROFILE = "application-local.yml";
    private static final String MAIN_PROFILE = "application.yml";
    private static final String SESSION_SCHEMA = "org/springframework/session/jdbc/schema-h2.sql";
    private static final String FILE_URL_OPTIONS =
            ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE";
    private static final long CREATED_AT_MILLIS = 1L;
    private static final long LAST_ACCESS_MILLIS = 1L;
    private static final int MAX_INACTIVE_SECONDS = 1800;
    private static final long EXPIRES_AT_MILLIS = 2L;
    private static final String SAMPLE_PRINCIPAL = "admin@eimece.test";

    @Test
    @DisplayName("local profile runs Spring Session's script; production leaves it to Flyway")
    void localProfileUsesSpringSessionScript() throws IOException {
        String localProfile = readClasspath(LOCAL_PROFILE);
        String mainProfile = readClasspath(MAIN_PROFILE);

        Assertions.assertThat(localProfile).contains("initialize-schema: always");
        Assertions.assertThat(mainProfile).contains("initialize-schema: never");
    }

    @Test
    @DisplayName("Spring Session H2 script creates tables and can run again on a file database")
    void springSessionH2ScriptIsIdempotentOnFileDatabase() throws IOException {
        Path databaseDirectory = Files.createTempDirectory("session-h2-script");
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:file:" + databaseDirectory.resolve("db") + FILE_URL_OPTIONS);
        dataSource.setUser("sa");
        dataSource.setPassword("");

        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.addScript(new ClassPathResource(SESSION_SCHEMA));
        populator.setContinueOnError(true);
        populator.execute(dataSource);
        populator.execute(dataSource);

        JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
        String primaryId = UUID.randomUUID().toString();
        jdbcTemplate.update(
                "INSERT INTO SPRING_SESSION "
                        + "(PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME, "
                        + "MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                primaryId,
                UUID.randomUUID().toString(),
                CREATED_AT_MILLIS,
                LAST_ACCESS_MILLIS,
                MAX_INACTIVE_SECONDS,
                EXPIRES_AT_MILLIS,
                SAMPLE_PRINCIPAL);
        Integer storedSessions = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
        Assertions.assertThat(storedSessions).isEqualTo(1);
        jdbcTemplate.execute("SHUTDOWN");
    }

    private static String readClasspath(String resourceName) throws IOException {
        ClassPathResource resource = new ClassPathResource(resourceName);
        try (InputStream input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
