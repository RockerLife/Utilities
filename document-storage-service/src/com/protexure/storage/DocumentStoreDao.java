package com.protexure.storage;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.Properties;

final class DocumentStoreDao {
    private final String jdbcUrl;
    private final String jdbcUser;
    private final String jdbcPassword;
    private final int queryTimeoutSeconds;

    DocumentStoreDao(Properties config) throws Exception {
        String driver = trimToNull(config.getProperty("jdbc.driver"));
        if (driver != null) {
            Class.forName(driver);
        }
        jdbcUrl = required(config, "jdbc.url");
        jdbcUser = config.getProperty("jdbc.user", "");
        jdbcPassword = config.getProperty("jdbc.password", "");
        queryTimeoutSeconds = integer(config, "jdbc.query.timeout.seconds", 30);
    }

    void verifySchema() throws SQLException {
        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            try (ResultSet ignored = statement.executeQuery("SELECT TOP 1 DocumentId FROM DocumentStore")) {
                // Opening the result is enough to verify connectivity and schema.
            }
        }
    }

    void insert(DocumentMetadata document) throws SQLException {
        String sql = "INSERT INTO DocumentStore ("
                + "DocumentId, SourceTable, SourceDocUrl, QuoteNumber, DocumentCategory, "
                + "OriginalFileName, StoredFileName, RelativePath, ContentType, FileSize, "
                + "Sha256Hash, MigrationStatus) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, document.documentId);
            statement.setString(2, document.sourceTable);
            setNullable(statement, 3, document.sourceDocUrl);
            statement.setString(4, document.quoteNumber);
            statement.setString(5, document.documentCategory);
            statement.setString(6, document.originalFileName);
            statement.setString(7, document.storedFileName);
            statement.setString(8, document.relativePath);
            setNullable(statement, 9, document.contentType);
            statement.setLong(10, document.fileSize);
            statement.setString(11, document.sha256Hash);
            statement.setString(12, document.migrationStatus);
            statement.executeUpdate();
        }
    }

    DocumentMetadata find(String documentId) throws SQLException {
        String sql = "SELECT DocumentId, SourceTable, SourceDocUrl, QuoteNumber, DocumentCategory, "
                + "OriginalFileName, StoredFileName, RelativePath, ContentType, FileSize, "
                + "Sha256Hash, MigrationStatus FROM DocumentStore WHERE DocumentId = ?";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, documentId);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? metadata(row) : null;
            }
        }
    }

    DocumentMetadata findLatestBySourceUrl(String sourceDocUrl) throws SQLException {
        String sql = "SELECT TOP 1 DocumentId, SourceTable, SourceDocUrl, QuoteNumber, DocumentCategory, "
                + "OriginalFileName, StoredFileName, RelativePath, ContentType, FileSize, "
                + "Sha256Hash, MigrationStatus FROM DocumentStore "
                + "WHERE SourceDocUrl = ? AND MigrationStatus = 'SUCCESS' ORDER BY CreatedDate DESC";
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setQueryTimeout(queryTimeoutSeconds);
            statement.setString(1, sourceDocUrl);
            try (ResultSet row = statement.executeQuery()) {
                return row.next() ? metadata(row) : null;
            }
        }
    }

    private static DocumentMetadata metadata(ResultSet row) throws SQLException {
        return new DocumentMetadata(
                row.getString("DocumentId"),
                row.getString("SourceTable"),
                row.getString("SourceDocUrl"),
                row.getString("QuoteNumber"),
                row.getString("DocumentCategory"),
                row.getString("OriginalFileName"),
                row.getString("StoredFileName"),
                row.getString("RelativePath"),
                row.getString("ContentType"),
                row.getLong("FileSize"),
                row.getString("Sha256Hash"),
                row.getString("MigrationStatus"));
    }

    private Connection open() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
    }

    private static void setNullable(PreparedStatement statement, int index, String value) throws SQLException {
        if (value == null) {
            statement.setNull(index, Types.VARCHAR);
        } else {
            statement.setString(index, value);
        }
    }

    private static String required(Properties properties, String key) {
        String value = trimToNull(properties.getProperty(key));
        if (value == null) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value;
    }

    private static int integer(Properties properties, String key, int defaultValue) {
        String value = trimToNull(properties.getProperty(key));
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() == 0 ? null : trimmed;
    }
}
