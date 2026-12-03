package io.github.mbero.mbve.adapter.out.persistence;

import java.util.UUID;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/** One PostgreSQL container for the whole test run; each test gets a schema of its own. */
public final class TestDatabase {

    static final String IMAGE = "postgres:18-alpine";

    private static final PostgreSQLContainer<?> CONTAINER = new PostgreSQLContainer<>(IMAGE);

    static {
        CONTAINER.start();
    }

    private TestDatabase() {
    }

    /** A new schema name that no other test uses; Flyway creates the schema on the first migration. */
    public static String newSchema() {
        return "t_" + UUID.randomUUID().toString().replace("-", "");
    }

    /** A data source on a new, empty schema with a unique name; its connections use that schema. */
    static PGSimpleDataSource freshSchema() {
        return dataSource(newSchema());
    }

    /** The JDBC URL without parameters, as {@code MBVE_DB_URL} accepts it. */
    public static String url() {
        return "jdbc:postgresql://" + CONTAINER.getHost() + ":" + CONTAINER.getMappedPort(5432) + "/"
                + CONTAINER.getDatabaseName();
    }

    public static String user() {
        return CONTAINER.getUsername();
    }

    public static String password() {
        return CONTAINER.getPassword();
    }

    static PGSimpleDataSource dataSource(String schema) {
        PGSimpleDataSource source = new PGSimpleDataSource();
        source.setUrl(CONTAINER.getJdbcUrl());
        source.setUser(CONTAINER.getUsername());
        source.setPassword(CONTAINER.getPassword());
        source.setCurrentSchema(schema);
        return source;
    }
}
