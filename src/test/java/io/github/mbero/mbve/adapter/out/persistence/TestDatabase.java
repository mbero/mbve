package io.github.mbero.mbve.adapter.out.persistence;

import java.util.UUID;
import org.postgresql.ds.PGSimpleDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

/** One PostgreSQL container for the whole test run; each test gets a schema of its own. */
final class TestDatabase {

    static final String IMAGE = "postgres:18-alpine";

    private static final PostgreSQLContainer<?> CONTAINER = new PostgreSQLContainer<>(IMAGE);

    static {
        CONTAINER.start();
    }

    private TestDatabase() {
    }

    /** A data source on a new, empty schema with a unique name; its connections use that schema. */
    static PGSimpleDataSource freshSchema() {
        return dataSource("t_" + UUID.randomUUID().toString().replace("-", ""));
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
