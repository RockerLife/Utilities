package com.mcgowan.utilities.documentarchive;

import java.io.IOException;
import java.io.InputStream;
import java.io.FileInputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Properties;
import javax.crypto.SecretKey;

public final class DocumentPathEncryptor {

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java DocumentPathEncryptor <document-path-encryptor.properties>");
            System.exit(1);
        }

        try {
            new DocumentPathEncryptor().run(loadConfig(args[0]));
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(2);
        }
    }

    private void run(Properties config) throws Exception {
        List<DocumentArchiveDownloader.SourceSpec> sources =
                DocumentArchiveDownloader.readSources(config);

        Path storageRoot = Paths.get(DocumentArchiveDownloader.required(
                config, "output.dir")).toAbsolutePath().normalize();
        if (!Files.isDirectory(storageRoot)) {
            throw new IOException("Document storage root does not exist: " + storageRoot);
        }
        storageRoot = storageRoot.toRealPath();

        int queryTimeoutSeconds = intProperty(config, "jdbc.query.timeout.seconds", 30);
        int progressInterval = intProperty(config, "log.progress.interval", 25);
        Path errorLog = Paths.get(config.getProperty(
                "error.log.file", "logs/document-path-encryptor-error.log"))
                .toAbsolutePath().normalize();
        createParent(errorLog);
        appendErrorLogHeader(errorLog);
        SecretKey key = DocumentArchiveDownloader.referenceKey();

        if (sources.get(0).jdbcDriver != null) {
            Class.forName(sources.get(0).jdbcDriver);
        }

        logInfo("==================================================");
        logInfo("Document path encryption started");
        logInfo("Configured sources: " + sources.size());
        logInfo("Document storage root: " + storageRoot);

        Summary totals = new Summary();
        for (DocumentArchiveDownloader.SourceSpec source : sources) {
            logInfo("SOURCE name=" + source.name + " table=" + source.table
                    + " filter=" + (source.filterColumn == null ? "none"
                    : source.filterColumn + " = " + source.filterValue));
            Summary summary = encryptSource(source, storageRoot, key, errorLog,
                    queryTimeoutSeconds, progressInterval);
            totals.total += summary.total;
            totals.updated += summary.updated;
            totals.skipped += summary.skipped;
            totals.failed += summary.failed;
        }

        logInfo("Document path encryption finished");
        logInfo("Total rows: " + totals.total);
        logInfo("Database rows updated: " + totals.updated);
        logInfo("Skipped already migrated: " + totals.skipped);
        logInfo("Failed: " + totals.failed);
        logInfo("==================================================");
        if (totals.failed > 0) {
            throw new IOException("Path encryption completed with " + totals.failed
                    + " failed row(s); check the error log");
        }
    }

    private static Summary encryptSource(DocumentArchiveDownloader.SourceSpec source,
                                         Path storageRoot, SecretKey key, Path errorLog,
                                         int queryTimeoutSeconds, int progressInterval) throws Exception {
        Summary summary = new Summary();
        String selectSql = selectSql(source.schema, source.table, source.idColumn,
                source.filterColumn);
        try (Connection reader = DriverManager.getConnection(
                source.jdbcUrl, source.jdbcUser, source.jdbcPassword);
             Connection writer = DriverManager.getConnection(
                     source.jdbcUrl, source.jdbcUser, source.jdbcPassword);
             PreparedStatement select = reader.prepareStatement(selectSql);
             PreparedStatement update = writer.prepareStatement(
                     DocumentArchiveDownloader.updateSql(source.schema, source.table,
                             source.idColumn))) {
            select.setQueryTimeout(queryTimeoutSeconds);
            if (source.filterColumn != null) {
                select.setString(1, source.filterValue);
            }
            update.setQueryTimeout(queryTimeoutSeconds);

            try (ResultSet rows = select.executeQuery()) {
                while (rows.next()) {
                    summary.total++;
                    long rowId = rows.getLong("RowId");
                    if (rows.wasNull()) {
                        throw new IOException("Configured ID column returned NULL for " + source.table);
                    }
                    String docUrl = DocumentArchiveDownloader.trimToNull(rows.getString("DocUrl"));
                    Path document = null;
                    try {
                        if (DocumentArchiveDownloader.isStoredReference(docUrl)) {
                            summary.skipped++;
                            logInfo("SKIPPED_ALREADY_MIGRATED source=" + source.name
                                    + " table=" + source.table
                                    + " documentId=" + rowId);
                            continue;
                        }
                        if (docUrl == null) {
                            throw new IOException("DocUrl is empty");
                        }

                        document = DocumentArchiveDownloader.downloadedDocumentPath(
                                storageRoot, docUrl);
                        DocumentArchiveDownloader.validateDownloadedFile(storageRoot, document);

                        String relativePath = storageRoot.relativize(document)
                                .toString().replace('\\', '/');
                        String encrypted = DocumentArchiveDownloader.encryptReference(relativePath, key);
                        update.setString(1, encrypted);
                        update.setLong(2, rowId);
                        update.setString(3, docUrl);
                        int updated = update.executeUpdate();
                        if (updated != 1) {
                            throw new IOException("Guarded update changed " + updated + " rows");
                        }
                        summary.updated++;
                        logInfo("REFERENCE_ASSIGNED source=" + source.name
                                + " table=" + source.table + " documentId=" + rowId);
                    } catch (Exception ex) {
                        summary.failed++;
                        logError("FAILED operation=encrypt-path source=" + source.name
                                + " table=" + source.table
                                + " documentId=" + rowId + " reason=" + ex.getMessage());
                        writeFailure(errorLog, source.name, source.table, rowId,
                                docUrl, document, ex);
                    }

                    if (progressInterval > 0 && summary.total % progressInterval == 0) {
                        logInfo("PROGRESS source=" + source.name + " total=" + summary.total
                                + " updated=" + summary.updated
                                + " skipped=" + summary.skipped + " failed=" + summary.failed);
                    }
                }
            }
        }

        return summary;
    }

    static String selectSql(String schema, String table, String idColumn,
                            String filterColumn) {
        return DocumentArchiveDownloader.buildSql(schema, table, idColumn, filterColumn);
    }

    private static Properties loadConfig(String fileName) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(fileName)) {
            properties.load(input);
        }
        return properties;
    }

    private static int intProperty(Properties properties, String key, int defaultValue) {
        String value = DocumentArchiveDownloader.trimToNull(properties.getProperty(key));
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static void createParent(Path file) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
    }

    private static void appendErrorLogHeader(Path errorLog) throws IOException {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLog, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND), StandardCharsets.UTF_8))) {
            writer.println();
            writer.println(timestamp() + " ERROR_LOG_START operation=encrypt-path");
        }
    }

    private static void writeFailure(Path errorLog, String sourceName, String table, long rowId,
                                     String docUrl, Path document, Exception ex) {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLog, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND), StandardCharsets.UTF_8))) {
            writer.println();
            writer.println(timestamp() + " DOCUMENT_FAILURE");
            writer.println("Source: " + sourceName);
            writer.println("Table: " + table);
            writer.println("DocumentId: " + rowId);
            writer.println("DocUrl: " + (docUrl == null ? "" : docUrl));
            writer.println("Document: " + (document == null ? "" : document));
            writer.println("Reason: " + (ex.getMessage() == null ? "" : ex.getMessage()));
            ex.printStackTrace(writer);
        } catch (Exception logEx) {
            logError("Unable to write failure log: " + logEx.getMessage());
        }
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
    }

    private static void logInfo(String message) {
        System.out.println(timestamp() + " INFO  " + message);
    }

    private static void logError(String message) {
        System.err.println(timestamp() + " ERROR " + message);
    }

    private static final class Summary {
        private int total;
        private int updated;
        private int skipped;
        private int failed;
    }
}
