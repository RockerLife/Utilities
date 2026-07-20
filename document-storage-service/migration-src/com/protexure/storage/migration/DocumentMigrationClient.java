package com.protexure.storage.migration;

import com.protexure.storage.client.DocumentStorageClient;

import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Properties;

/** Migrates the existing CSV exported by DocumentArchiveDownloaderUtility. */
public final class DocumentMigrationClient {
    private DocumentMigrationClient() {
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: DocumentMigrationClient <document-migration.properties>");
            System.exit(1);
        }
        try {
            Properties config = load(args[0]);
            run(config);
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(2);
        }
    }

    private static void run(Properties config) throws Exception {
        Path workFile = Paths.get(required(config, "work.file")).toAbsolutePath().normalize();
        Path errorLog = Paths.get(config.getProperty("error.log.file", "logs/document-migration-error.log"))
                .toAbsolutePath().normalize();
        Path errorLogParent = errorLog.getParent();
        if (errorLogParent != null) {
            Files.createDirectories(errorLogParent);
        }

        int connectTimeout = integer(config, "connect.timeout.millis", 30000);
        int readTimeout = integer(config, "read.timeout.millis", 120000);
        int progressInterval = integer(config, "log.progress.interval", 25);
        String lawyersFolder = config.getProperty("lawyers.docs.folder", "LawyersDocs");
        String accountantFolder = config.getProperty("accountants.docs.folder", "AccountantDocs");
        DocumentStorageClient client = new DocumentStorageClient(
                required(config, "document.storage.url"),
                required(config, "document.storage.api.key"),
                connectTimeout,
                readTimeout);

        int total = 0;
        int succeeded = 0;
        int failed = 0;
        log("Migration started workFile=" + workFile);
        try (BufferedReader reader = Files.newBufferedReader(workFile, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                throw new IOException("Migration work file is empty: " + workFile);
            }
            String line;
            int fileLine = 1;
            while ((line = reader.readLine()) != null) {
                fileLine++;
                if (line.trim().length() == 0) {
                    continue;
                }
                total++;
                try {
                    String[] columns = parseCsv(line);
                    if (columns.length != 3) {
                        throw new IOException("Expected 3 CSV columns but found " + columns.length);
                    }
                    String sourceTable = columns[0];
                    String docUrl = columns[2];
                    String category = category(sourceTable, lawyersFolder, accountantFolder);
                    String quoteNumber = pathValueAfter(docUrl, category);
                    String originalFileName = fileName(docUrl);

                    DocumentStorageClient.UploadResponse uploaded = migrateOne(client, docUrl, sourceTable,
                            category, quoteNumber, originalFileName, connectTimeout, readTimeout);
                    succeeded++;
                    log("SUCCESS line=" + fileLine + " table=" + sourceTable + " quoteNumber=" + quoteNumber
                            + " documentId=" + uploaded.getDocumentId()
                            + " correlationId=" + uploaded.getCorrelationId());
                } catch (Exception ex) {
                    failed++;
                    log("FAILED line=" + fileLine + " reason=" + ex.getMessage());
                    appendFailure(errorLog, fileLine, line, ex);
                }
                if (progressInterval > 0 && total % progressInterval == 0) {
                    log("PROGRESS total=" + total + " succeeded=" + succeeded + " failed=" + failed);
                }
            }
        }
        log("Migration finished total=" + total + " succeeded=" + succeeded + " failed=" + failed);
        if (failed > 0) {
            throw new IOException("Migration completed with " + failed + " failed document(s); see " + errorLog);
        }
    }

    private static DocumentStorageClient.UploadResponse migrateOne(DocumentStorageClient client, String docUrl,
            String sourceTable, String category, String quoteNumber, String originalFileName,
            int connectTimeout, int readTimeout) throws Exception {
        URI uri = new URI(docUrl.trim().replace(" ", "%20"));
        String scheme = uri.getScheme();
        if (scheme == null || !("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))) {
            throw new IOException("Only HTTP/HTTPS source URLs are supported");
        }

        HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
        connection.setConnectTimeout(connectTimeout);
        connection.setReadTimeout(readTimeout);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "ProtexureDocumentMigration/1.0");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IOException("Source download returned HTTP " + status + " " + connection.getResponseMessage());
            }
            String contentType = connection.getContentType();
            try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
                return client.upload(input, connection.getContentLengthLong(), quoteNumber, category,
                        originalFileName, contentType, sourceTable, docUrl);
            }
        } finally {
            connection.disconnect();
        }
    }

    private static String category(String sourceTable, String lawyersFolder, String accountantFolder) throws IOException {
        if ("DocumentArchiveLW".equalsIgnoreCase(sourceTable)) {
            return lawyersFolder;
        }
        if ("DocumentArchive".equalsIgnoreCase(sourceTable)) {
            return accountantFolder;
        }
        throw new IOException("Unknown source table: " + sourceTable);
    }

    private static String pathValueAfter(String docUrl, String marker) throws Exception {
        String[] segments = new URI(docUrl.trim().replace(" ", "%20")).getRawPath().split("/");
        for (int i = 0; i < segments.length - 1; i++) {
            if (marker.equalsIgnoreCase(decode(segments[i]))) {
                String value = decode(segments[i + 1]).trim();
                if (value.matches("[A-Za-z0-9._-]{1,50}")) {
                    return value;
                }
                throw new IOException("Invalid quote number in source URL");
            }
        }
        throw new IOException("Unable to find " + marker + " in source URL");
    }

    private static String fileName(String docUrl) throws Exception {
        String[] segments = new URI(docUrl.trim().replace(" ", "%20")).getRawPath().split("/");
        for (int i = segments.length - 1; i >= 0; i--) {
            if (segments[i].length() > 0) {
                String value = decode(segments[i]);
                if (value.length() > 0) {
                    return value;
                }
            }
        }
        throw new IOException("Unable to find original file name in source URL");
    }

    private static String decode(String value) throws Exception {
        return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
    }

    private static String[] parseCsv(String line) throws IOException {
        java.util.List<String> values = new java.util.ArrayList<String>();
        StringBuilder value = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted && ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                value.append('"');
                i++;
            } else if (ch == '"') {
                quoted = !quoted;
            } else if (ch == ',' && !quoted) {
                values.add(value.toString());
                value.setLength(0);
            } else {
                value.append(ch);
            }
        }
        if (quoted) {
            throw new IOException("Unclosed quoted CSV value");
        }
        values.add(value.toString());
        return values.toArray(new String[values.size()]);
    }

    private static Properties load(String fileName) throws IOException {
        Properties config = new Properties();
        try (InputStream input = new FileInputStream(fileName)) {
            config.load(input);
        }
        return config;
    }

    private static void appendFailure(Path errorLog, int lineNumber, String sourceLine, Exception error) {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLog, StandardOpenOption.CREATE, StandardOpenOption.APPEND), "UTF-8"))) {
            writer.println();
            writer.println(timestamp() + " line=" + lineNumber);
            writer.println("Source: " + sourceLine);
            error.printStackTrace(writer);
        } catch (Exception logError) {
            log("Unable to write migration error log: " + logError.getMessage());
        }
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value.trim();
    }

    private static int integer(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        return value == null || value.trim().length() == 0 ? defaultValue : Integer.parseInt(value.trim());
    }

    private static void log(String message) {
        System.out.println(timestamp() + " INFO  " + message);
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
    }
}
