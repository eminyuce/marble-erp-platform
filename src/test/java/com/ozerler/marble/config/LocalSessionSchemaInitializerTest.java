package com.ozerler.marble.config;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.assertj.core.api.Assertions;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * The local profile uses an H2 file database. Spring Session treats only
 * {@code jdbc:h2:mem:} as embedded, so the file database needs its own tables.
 */
class LocalSessionSchemaInitializerTest {

    @Test
    @DisplayName("file H2 receives Spring Session tables and accepts a session row")
    void createsSessionTablesOnFileDatabase() throws Exception {
        Path directory = Files.createTempDirectory("local-session-schema");
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:file:" + directory.resolve("db")
                + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);

        Assertions.assertThatThrownBy(() -> jdbc.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION", Integer.class))
                .isInstanceOf(BadSqlGrammarException.class);

        LocalSessionSchemaInitializer initializer = new LocalSessionSchemaInitializer(jdbc);
        initializer.createSpringSessionTables();
        initializer.createSpringSessionTables();

        String primaryId = UUID.randomUUID().toString();
        jdbc.update(
                "INSERT INTO SPRING_SESSION "
                        + "(PRIMARY_ID, SESSION_ID, CREATION_TIME, LAST_ACCESS_TIME, "
                        + "MAX_INACTIVE_INTERVAL, EXPIRY_TIME, PRINCIPAL_NAME) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                primaryId, UUID.randomUUID().toString(), 1L, 1L, 1800, 2L, "admin@eimece.test");
        jdbc.update(
                "INSERT INTO SPRING_SESSION_ATTRIBUTES "
                        + "(SESSION_PRIMARY_ID, ATTRIBUTE_NAME, ATTRIBUTE_BYTES) VALUES (?, ?, ?)",
                primaryId, "SPRING_SECURITY_CONTEXT", new byte[] {1, 2, 3});

        Integer sessions = jdbc.queryForObject("SELECT COUNT(*) FROM SPRING_SESSION", Integer.class);
        Integer attributes = jdbc.queryForObject(
                "SELECT COUNT(*) FROM SPRING_SESSION_ATTRIBUTES", Integer.class);
        Assertions.assertThat(sessions).isEqualTo(1);
        Assertions.assertThat(attributes).isEqualTo(1);

        jdbc.execute("SHUTDOWN");
    }
}
