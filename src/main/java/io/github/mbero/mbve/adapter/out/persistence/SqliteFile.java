package io.github.mbero.mbve.adapter.out.persistence;

import io.github.mbero.mbve.domain.port.out.StoreFailure;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * Opens one SQLite file and creates the tables of one schema script on each connection, so a file removed while
 * the service runs starts again empty and a broken file fails a call, never the start-up.
 */
final class SqliteFile {

    private static final int BUSY_TIMEOUT_MILLIS = 5_000;

    private final Path file;
    private final String schemaResource;
    private String schema;

    SqliteFile(Path file, String schemaResource) {
        this.file = file.toAbsolutePath();
        this.schemaResource = schemaResource;
    }

    Path path() {
        return file;
    }

    Connection open() throws SQLException {
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout = " + BUSY_TIMEOUT_MILLIS);
            if (schema == null) {
                schema = schema();
            }
            for (String sql : schema.split(";")) {
                if (!sql.isBlank()) {
                    statement.execute(sql);
                }
            }
            return connection;
        } catch (SQLException | RuntimeException failure) {
            connection.close();
            throw failure;
        }
    }

    private String schema() {
        try (InputStream in = SqliteFile.class.getResourceAsStream(schemaResource)) {
            if (in == null) {
                throw new StoreFailure("The schema script is missing: " + schemaResource, null);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("(?m)^--.*$", "");
        } catch (IOException failure) {
            throw new StoreFailure("The schema script cannot be read: " + schemaResource, failure);
        }
    }
}
