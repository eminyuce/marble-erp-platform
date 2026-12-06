package com.ozerler.marble.config;

import jakarta.annotation.PostConstruct;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * Creates Spring Session JDBC tables on the local H2 file database.
 *
 * <p>Flyway is off for the {@code local} profile, and
 * {@code spring.session.jdbc.initialize-schema=embedded} only runs for an
 * in-memory URL ({@code jdbc:h2:mem:}). The file URL never creates
 * {@code SPRING_SESSION}, so login and every later request fail while
 * inserting the session. Postgres still owns these tables through Flyway.
 */
@Slf4j
@Component
@Profile("local")
@RequiredArgsConstructor
public class LocalSessionSchemaInitializer {

    private static final String CREATE_SESSION = "CREATE TABLE IF NOT EXISTS SPRING_SESSION ("
            + "PRIMARY_ID CHAR(36) NOT NULL, "
            + "SESSION_ID CHAR(36) NOT NULL, "
            + "CREATION_TIME BIGINT NOT NULL, "
            + "LAST_ACCESS_TIME BIGINT NOT NULL, "
            + "MAX_INACTIVE_INTERVAL INT NOT NULL, "
            + "EXPIRY_TIME BIGINT NOT NULL, "
            + "PRINCIPAL_NAME VARCHAR(100), "
            + "CONSTRAINT SPRING_SESSION_PK PRIMARY KEY (PRIMARY_ID))";

    private static final String CREATE_SESSION_ID_INDEX =
            "CREATE UNIQUE INDEX IF NOT EXISTS SPRING_SESSION_IX1 ON SPRING_SESSION (SESSION_ID)";

    private static final String CREATE_EXPIRY_INDEX =
            "CREATE INDEX IF NOT EXISTS SPRING_SESSION_IX2 ON SPRING_SESSION (EXPIRY_TIME)";

    private static final String CREATE_PRINCIPAL_INDEX =
            "CREATE INDEX IF NOT EXISTS SPRING_SESSION_IX3 ON SPRING_SESSION (PRINCIPAL_NAME)";

    private static final String CREATE_ATTRIBUTES = "CREATE TABLE IF NOT EXISTS SPRING_SESSION_ATTRIBUTES ("
            + "SESSION_PRIMARY_ID CHAR(36) NOT NULL, "
            + "ATTRIBUTE_NAME VARCHAR(200) NOT NULL, "
            + "ATTRIBUTE_BYTES LONGVARBINARY NOT NULL, "
            + "CONSTRAINT SPRING_SESSION_ATTRIBUTES_PK PRIMARY KEY (SESSION_PRIMARY_ID, ATTRIBUTE_NAME), "
            + "CONSTRAINT SPRING_SESSION_ATTRIBUTES_FK FOREIGN KEY (SESSION_PRIMARY_ID) "
            + "REFERENCES SPRING_SESSION (PRIMARY_ID) ON DELETE CASCADE)";

    private static final String[] STATEMENTS = {
        CREATE_SESSION,
        CREATE_SESSION_ID_INDEX,
        CREATE_EXPIRY_INDEX,
        CREATE_PRINCIPAL_INDEX,
        CREATE_ATTRIBUTES
    };

    private final JdbcTemplate jdbcTemplate;

    /**
     * Ensures the session tables exist before Tomcat accepts a request.
     */
    @PostConstruct
    void createSpringSessionTables() {
        for (String statement : STATEMENTS) {
            jdbcTemplate.execute(statement);
        }
        log.info("Local H2 Spring Session tables are present.");
    }
}
