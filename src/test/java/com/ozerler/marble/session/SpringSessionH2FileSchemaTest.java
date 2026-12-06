package com.ozerler.marble.session;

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

    @Test
    @DisplayName("local profile runs Spring Session's script; production leaves it to Flyway")
    void localProfileUsesSpringSessionScript() throws Exception {
        String local = read("application-local.yml");
        String main = read("application.yml");

        Assertions.assertThat(local).contains("initialize-schema: always");
        Assertions.assertThat(main).contains("initialize-schema: never");
    }

    @Test
    @DisplayName("Spring Session H2 script creates tables and can run again on a file database")
    void springSessionH2ScriptIsIdempotentOnFileDatabase() throws Exception {
        Path directory = Files.createTempDirectory("session-h2-script");
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:file:" + directory.resolve("db")
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        dataSource.setUser("sa");
        dataSource.setPassword("");

        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.addScript(new ClassPathResource("org/springframework/session/jdbc/schema-h2.sql"));
        populator.setContinueOnError(true);
        populator.execute(dataSource);
        populator.execute(dataSource);

        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        String primaryId = UUID.randomUUID().toString();
        jdbc.update(
                "INSERT INTO SPRING_SESSION "
                        + "(PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME, "
                        + "MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                primaryId, UUID.randomUUID().toString(), 1L, 1L, 1800, 2L, "admin@eimece.test");
        Integer sessions = jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
        Assertions.assertThat(sessions).isEqualTo(1);
        jdbc.execute("SHUTDOWN");
    }

    private static String read(String name) throws Exception {
        ClassPathResource resource = new ClassPathResource(name);
        return new String(resource.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    }
}
