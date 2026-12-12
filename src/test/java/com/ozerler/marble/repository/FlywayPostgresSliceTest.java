package com.ozerler.marble.repository;

import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

@Testcontainers(disabledWithoutDocker = true)
@SpringBootTest
@ActiveProfiles("test")
class FlywayPostgresSliceTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer(
            DockerImageName.parse("postgres:16-alpine"));

    @Autowired
    private JdbcTemplate jdbc;

    @DynamicPropertySource
    static void postgres(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.session.jdbc.initialize-schema", () -> "never");
    }

    @Test
    @DisplayName("Flyway applies the versioned scripts and the widened quantity scale")
    void flywayAppliesMigrations() {
        Integer latest = jdbc.queryForObject(
                "select max(version::int) from flyway_schema_history where version is not null",
                Integer.class);
        Assertions.assertThat(latest).isGreaterThanOrEqualTo(44);

        String auditUserType = jdbc.queryForObject(
                "select data_type from information_schema.columns "
                        + "where table_name = 'customer_type_definitions' and column_name = 'add_user_id'",
                String.class);
        Assertions.assertThat(auditUserType).isEqualTo("character varying");

        Integer auditUserLength = jdbc.queryForObject(
                "select character_maximum_length from information_schema.columns "
                        + "where table_name = 'customer_type_definitions' and column_name = 'update_user_id'",
                Integer.class);
        Assertions.assertThat(auditUserLength).isEqualTo(128);

        Integer supplierAuditColumns = jdbc.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_name in ("
                        + "'supplier_payments', 'outgoing_checks', 'supplier_cari_transactions') "
                        + "and column_name in ("
                        + "'created_date', 'updated_date', 'add_user_id', 'update_user_id')",
                Integer.class);
        Assertions.assertThat(supplierAuditColumns).isEqualTo(12);

        Integer quantityScale = jdbc.queryForObject(
                "select numeric_scale from information_schema.columns "
                        + "where table_name = 'sales_order_items' and column_name = 'quantity'",
                Integer.class);
        Assertions.assertThat(quantityScale).isEqualTo(4);

        Integer areaScale = jdbc.queryForObject(
                "select numeric_scale from information_schema.columns "
                        + "where table_name = 'project_locations' and column_name = 'planned_area_m2'",
                Integer.class);
        Assertions.assertThat(areaScale).isEqualTo(4);

        Integer versionType = jdbc.queryForObject(
                "select count(*) from information_schema.columns "
                        + "where table_name = 'invoices' and column_name = 'version'",
                Integer.class);
        Assertions.assertThat(versionType).isEqualTo(1);
    }
}
