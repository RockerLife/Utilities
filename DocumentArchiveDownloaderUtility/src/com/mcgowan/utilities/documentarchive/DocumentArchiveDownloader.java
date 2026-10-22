package com.mcgowan.utilities.documentarchive;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Base64;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class DocumentArchiveDownloader {
    private static final int BUFFER_SIZE = 8192;
    private static final String ENCRYPTED_PREFIX = "enc:v1:";
    private static final String LAWYERS_TABLE = "DocumentArchiveLW";
    private static final String ACCOUNTANTS_TABLE = "DocumentArchive";
    private static final String BROKERAGE_TABLE = "BrokerageDocumentLW";
    private static final String ESTIMATE_FORM_TABLE = "EstimateFormDocumentArchive";
    private static final SecureRandom RANDOM = new SecureRandom();

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java DocumentArchiveDownloader <document-downloader.properties>");
            System.exit(1);
        }

        try {
            new DocumentArchiveDownloader().run(loadConfig(args[0]));
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(2);
        }
    }

    private void run(Properties config) throws Exception {
        List<SourceSpec> sources = readSources(config);
        Path storageRoot = Paths.get(required(config, "output.dir")).toAbsolutePath().normalize();
        Path errorLogFile = Paths.get(config.getProperty(
                "error.log.file", "logs/document-downloader-error.log"))
                .toAbsolutePath().normalize();
        for (SourceSpec source : sources) {
            if (errorLogFile.equals(source.workFile) || errorLogFile.equals(source.statusFile)
                    || errorLogFile.equals(source.failedFile)) {
                throw new IOException("error.log.file must differ from every CSV file");
            }
        }
        int connectTimeoutMillis = intProperty(config, "connect.timeout.millis", 30000);
        int readTimeoutMillis = intProperty(config, "read.timeout.millis", 120000);
        int progressInterval = intProperty(config, "log.progress.interval", 25);

        long jobStartTime = System.currentTimeMillis();
        logInfo("==================================================");
        logInfo("Document archive download started");
        logInfo("Configured sources: " + sources.size());
        logInfo("Document storage root: " + storageRoot);

        createParent(errorLogFile);
        appendErrorLogHeader(errorLogFile, "download");
        for (SourceSpec source : sources) {
            createParent(source.workFile);
            createParent(source.statusFile);
            createParent(source.failedFile);
            if (source.jdbcDriver != null) {
                Class.forName(source.jdbcDriver);
            }
            logInfo("EXPORT source=" + source.name + " table=" + source.table
                    + " jdbcUrl=" + source.jdbcUrl + " workFile=" + source.workFile);
            exportWorkFile(source.jdbcUrl, source.jdbcUser, source.jdbcPassword,
                    source.schema, source.table, source.idColumn,
                    source.filterColumn, source.filterValue, source.workFile);
        }
        logInfo("All source CSV exports completed; starting downloads");
        Files.createDirectories(storageRoot);
        storageRoot = storageRoot.toRealPath();
        JobSummary totals = new JobSummary();
        for (SourceSpec source : sources) {
            logInfo("DOWNLOAD source=" + source.name + " table=" + source.table
                    + " statusFile=" + source.statusFile + " failedFile=" + source.failedFile);
            JobSummary summary = processWorkFile(source.workFile, storageRoot,
                    connectTimeoutMillis, readTimeoutMillis,
                    progressInterval, errorLogFile, source.statusFile, source.failedFile, source.table,
                    source.name);
            totals.totalRows += summary.totalRows;
            totals.downloaded += summary.downloaded;
            totals.skippedExisting += summary.skippedExisting;
            totals.failed += summary.failed;
        }

        logInfo("Document archive download finished");
        logInfo("Total rows: " + totals.totalRows);
        logInfo("Downloaded: " + totals.downloaded);
        logInfo("Skipped existing downloads: " + totals.skippedExisting);
        logInfo("Failed: " + totals.failed);
        logInfo("Total duration ms: " + elapsed(jobStartTime));
        logInfo("==================================================");
        if (totals.failed > 0) {
            throw new IOException("Download completed with "
                    + totals.failed + " failed row(s); check the error log before continuing");
        }
    }

    static Properties loadConfig(String fileName) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(fileName)) {
            properties.load(input);
        }
        return properties;
    }

    static List<SourceSpec> readSources(Properties config) throws IOException {
        String jdbcUrl = required(config, "jdbc.url");
        String jdbcUser = config.getProperty("jdbc.user", "");
        String jdbcPassword = config.getProperty("jdbc.password", "");
        String jdbcDriver = trimToNull(config.getProperty("jdbc.driver"));
        String configured = trimToNull(config.getProperty("sources"));
        boolean multiple = configured != null;
        String[] names = multiple ? configured.split(",", -1) : new String[] { "single" };
        List<SourceSpec> sources = new ArrayList<>();
        Set<String> usedNames = new HashSet<>();
        Set<String> usedTables = new HashSet<>();
        Set<String> usedFiles = new HashSet<>();
        for (String rawName : names) {
            String name = rawName.trim();
            if (!name.matches("[A-Za-z0-9_-]+")
                    || !usedNames.add(name.toLowerCase(Locale.ENGLISH))) {
                throw new IOException("Invalid or duplicate source name: " + rawName);
            }
            String prefix = multiple ? "source." + name + "." : "";
            String table = sourceTable(required(config, multiple ? prefix + "table" : "source.table"));
            if (!usedTables.add(table)) {
                throw new IOException("Source table configured more than once: " + table);
            }
            String idColumn = sqlIdentifier(required(config,
                    multiple ? prefix + "id.column" : "source.id.column"), "source.id.column");
            String configuredSchema = trimToNull(config.getProperty(prefix + "db.schema",
                    config.getProperty("db.schema")));
            String schema = configuredSchema == null ? null
                    : sqlIdentifier(configuredSchema, "db.schema");
            String filterColumn = trimToNull(config.getProperty(prefix + "filter.column",
                    config.getProperty("filter.column")));
            String filterValue = trimToNull(config.getProperty(prefix + "filter.value",
                    config.getProperty("filter.value")));
            if ((filterColumn == null) != (filterValue == null)) {
                throw new IOException("filter.column and filter.value must be set together for " + name);
            }
            if (filterColumn != null) {
                filterColumn = sqlIdentifier(filterColumn, "filter.column");
            }
            String workDefault = multiple ? "work/" + name + "-download.csv"
                    : "work/document-download-list.csv";
            String statusDefault = multiple ? "work/" + name + "-download-status.csv"
                    : "work/document-download-status.csv";
            String failedDefault = multiple ? "work/" + name + "-download-failures.csv"
                    : "work/failed-documents.csv";
            Path workFile = Paths.get(config.getProperty(prefix + "work.file", workDefault))
                    .toAbsolutePath().normalize();
            Path statusFile = Paths.get(config.getProperty(prefix + "status.file", statusDefault))
                    .toAbsolutePath().normalize();
            Path failedFile = Paths.get(config.getProperty(prefix + "failed.file", failedDefault))
                    .toAbsolutePath().normalize();
            for (Path file : new Path[] { workFile, statusFile, failedFile }) {
                if (!usedFiles.add(file.toString().toLowerCase(Locale.ENGLISH))) {
                    throw new IOException("CSV files must be distinct across sources: " + file);
                }
            }
            sources.add(new SourceSpec(name, jdbcUrl, jdbcUser, jdbcPassword, jdbcDriver,
                    schema, table, idColumn, filterColumn, filterValue,
                    workFile, statusFile, failedFile));
        }
        return sources;
    }

    static String buildSql(String schema, String table, String idColumn, String filterColumn) {
        String safeId = sqlIdentifier(idColumn, "source.id.column");
        String keyColumn = "EstimateFormDocumentArchive".equals(table) ? "FormKey"
                : "BrokerageDocumentLW".equals(table) ? "BrokeragePolicyKey" : "PolicyKey";
        return "SELECT " + safeId + " AS RowId, " + keyColumn + " AS PolicyKey, DocUrl FROM "
                + qualifiedTable(schema, table)
                + " WHERE DocUrl IS NOT NULL AND LTRIM(RTRIM(DocUrl)) <> ''"
                + (filterColumn == null ? "" : " AND " + sqlIdentifier(filterColumn, "filter.column") + " = ?")
                + " ORDER BY " + safeId;
    }

    private static void exportWorkFile(String jdbcUrl, String jdbcUser, String jdbcPassword,
                                       String schema, String table, String idColumn,
                                       String filterColumn, String filterValue, Path workFile)
            throws Exception {
        long startTime = System.currentTimeMillis();
        Path temporary = Files.createTempFile(workFile.getParent(), ".document-list-", ".tmp");
        int totalRows = 0;
        try {
            logInfo("Exporting legacy database rows to work file");
            try (Connection connection = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
                 PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                         Files.newOutputStream(temporary), StandardCharsets.UTF_8))) {
                writer.println("TableName,DocumentId,PolicyKey,DocUrl");
                String sql = buildSql(schema, table, idColumn, filterColumn);
                logInfo("SQL: " + sql);
                try (PreparedStatement statement = connection.prepareStatement(sql)) {
                    if (filterColumn != null) {
                        statement.setString(1, filterValue);
                    }
                    try (ResultSet rows = statement.executeQuery()) {
                    while (rows.next()) {
                        String rowId = trimToNull(rows.getString("RowId"));
                        String docUrl = trimToNull(rows.getString("DocUrl"));
                        if (rowId == null) {
                            throw new IOException("Configured ID column returned an empty RowId for " + table);
                        }
                        if (docUrl == null || isStoredReference(docUrl)) {
                            continue;
                        }
                        writer.println(toCsvLine(table, rowId, rows.getString("PolicyKey"), docUrl));
                        totalRows++;
                    }
                    }
                }
                if (writer.checkError()) {
                    throw new IOException("Unable to finish writing work file");
                }
            }
            moveReplacing(temporary, workFile);
        } finally {
            Files.deleteIfExists(temporary);
        }
        logInfo("Work file export completed rows=" + totalRows + " file=" + workFile
                + " durationMs=" + elapsed(startTime));
    }

    private static JobSummary processWorkFile(Path workFile, Path storageRoot,
                                              int connectTimeoutMillis, int readTimeoutMillis,
                                              int progressInterval, Path errorLogFile,
                                              Path statusFile, Path failedFile, String configuredTable,
                                              String sourceName)
            throws Exception {
        JobSummary summary = new JobSummary();
        String runId = new SimpleDateFormat("yyyyMMdd-HHmmss-SSS").format(new Date())
                + "-" + UUID.randomUUID();
        logInfo("Status run ID: " + runId + " source=" + sourceName);
        boolean newStatusFile = !Files.exists(statusFile) || Files.size(statusFile) == 0;
        boolean newFailedFile = !Files.exists(failedFile) || Files.size(failedFile) == 0;
        try (BufferedReader reader = Files.newBufferedReader(workFile, StandardCharsets.UTF_8);
             BufferedWriter statusWriter = Files.newBufferedWriter(statusFile, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.APPEND);
             BufferedWriter failedWriter = Files.newBufferedWriter(failedFile, StandardCharsets.UTF_8,
                     StandardOpenOption.CREATE, StandardOpenOption.APPEND)) {
            if (newStatusFile) {
                statusWriter.write("RunId,TableName,DocumentId,DocUrl,DocumentPath,Status,Reason");
                statusWriter.newLine();
                statusWriter.flush();
            }
            if (newFailedFile) {
                failedWriter.write("RunId,TableName,DocumentId,PolicyKey,KeyType,DocUrl,Error");
                failedWriter.newLine();
                failedWriter.flush();
            }
            String header = reader.readLine();
            if (header == null) {
                logInfo("Work file is empty: " + workFile);
                return summary;
            }
            validateWorkFileHeader(header);

            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                if (trimToNull(line) == null) {
                    continue;
                }
                summary.totalRows++;
                String table = "WORK_FILE";
                String rowId = "";
                String policyKey = "";
                String docUrl = line;
                Path document = null;
                try {
                    String[] columns = parseCsvLine(line);
                    if (columns.length != 4) {
                        throw new IOException("Expected 4 CSV columns but found " + columns.length);
                    }
                    table = sourceTable(columns[0]);
                    rowId = requiredValue(columns[1], "DocumentId");
                    policyKey = columns[2];
                    docUrl = requiredValue(columns[3], "DocUrl");
                    if (!configuredTable.equals(table)) {
                        throw new IOException("Work-file table " + table
                                + " does not match configured source.table " + configuredTable);
                    }

                    document = downloadedDocumentPath(storageRoot, docUrl);

                    String status = downloadDocument(storageRoot, docUrl, document, sourceName,
                            table, rowId,
                            connectTimeoutMillis, readTimeoutMillis, summary);
                    writeStatus(statusWriter, runId, table, rowId, docUrl,
                            document, status, "");
                } catch (Exception ex) {
                    summary.failed++;
                    String reason = rowId.isEmpty() ? "workFileLine=" + lineNumber + " "
                            + valueOrBlank(ex.getMessage()) : valueOrBlank(ex.getMessage());
                    logError("FAILED operation=download source=" + sourceName + " table=" + table
                            + " documentId=" + rowId + " reason=" + reason);
                    ex.printStackTrace(System.err);
                    writeDocumentFailure(errorLogFile, "download", table,
                            sourceName, rowId, lineNumber, docUrl, document, ex);
                    writeStatus(statusWriter, runId, table, rowId, docUrl,
                            document, "FAILED", reason);
                    writeFailed(failedWriter, runId, table, rowId, policyKey, docUrl,
                            reason);
                }

                if (progressInterval > 0 && summary.totalRows % progressInterval == 0) {
                    logInfo("PROGRESS operation=download source=" + sourceName
                            + " totalRows=" + summary.totalRows
                            + " downloaded=" + summary.downloaded
                            + " skippedExisting=" + summary.skippedExisting
                            + " failed=" + summary.failed);
                }
            }
        }
        return summary;
    }

    static String downloadDocument(Path storageRoot, String docUrl, Path destination,
                                         String sourceName, String table, String documentId,
                                         int connectTimeoutMillis, int readTimeoutMillis,
                                         JobSummary summary) throws IOException {
        if (Files.exists(destination, LinkOption.NOFOLLOW_LINKS)) {
            validateDownloadedFile(storageRoot, destination);
            summary.skippedExisting++;
            logInfo("SKIPPED_EXISTING source=" + sourceName + " table=" + table
                    + " documentId=" + documentId
                    + " path=" + destination);
            return "ALREADY_PRESENT";
        }
        DownloadOutcome result = download(storageRoot, docUrl, destination,
                connectTimeoutMillis, readTimeoutMillis);
        summary.downloaded++;
        logInfo("DOWNLOADED source=" + sourceName + " table=" + table
                + " documentId=" + documentId
                + " httpStatus=" + result.httpStatus
                + " bytes=" + result.bytes
                + " contentLength=" + result.contentLength
                + " durationMs=" + result.durationMillis
                + " savedTo=" + result.savedPath);
        return "DOWNLOADED";
    }

    static void writeStatus(BufferedWriter writer, String runId, String table, String rowId,
                            String docUrl, Path document, String status, String reason) throws IOException {
        writer.write(csvEscape(runId) + "," + csvEscape(table) + "," + csvEscape(rowId)
                + "," + csvEscape(docUrl) + ","
                + csvEscape(document == null ? "" : document.toString()) + ","
                + csvEscape(status) + "," + csvEscape(reason));
        writer.newLine();
        writer.flush();
    }

    static void writeFailed(BufferedWriter writer, String runId, String table, String rowId,
                            String policyKey, String docUrl, String error) throws IOException {
        String keyType = "EstimateFormDocumentArchive".equals(table) ? "FormKey"
                : "BrokerageDocumentLW".equals(table) ? "BrokeragePolicyKey" : "PolicyKey";
        writer.write(excelCsvEscape(runId) + "," + excelCsvEscape(table) + ","
                + excelCsvEscape(rowId) + "," + excelCsvEscape(policyKey) + ","
                + excelCsvEscape(keyType) + "," + excelCsvEscape(docUrl) + ","
                + excelCsvEscape(error));
        writer.newLine();
        writer.flush();
    }

    static String updateSql(String schema, String table, String idColumn) throws IOException {
        return "UPDATE " + qualifiedTable(schema, table)
                + " SET DocUrl = ? WHERE " + sqlIdentifier(idColumn, "ID column")
                + " = ? AND LTRIM(RTRIM(DocUrl)) = ?";
    }

    static String qualifiedTable(String schema, String table) {
        String safeTable;
        try {
            safeTable = sourceTable(table);
        } catch (IOException ex) {
            throw new IllegalArgumentException(ex.getMessage(), ex);
        }
        return schema == null ? safeTable : sqlIdentifier(schema, "db.schema") + "." + safeTable;
    }

    static String sourceTable(String value) throws IOException {
        if (LAWYERS_TABLE.equalsIgnoreCase(value == null ? "" : value.trim())) {
            return LAWYERS_TABLE;
        }
        if (ACCOUNTANTS_TABLE.equalsIgnoreCase(value == null ? "" : value.trim())) {
            return ACCOUNTANTS_TABLE;
        }
        if (BROKERAGE_TABLE.equalsIgnoreCase(value == null ? "" : value.trim())) {
            return BROKERAGE_TABLE;
        }
        if (ESTIMATE_FORM_TABLE.equalsIgnoreCase(value == null ? "" : value.trim())) {
            return ESTIMATE_FORM_TABLE;
        }
        throw new IOException("Unknown source table: " + value);
    }

    static Path downloadedDocumentPath(Path storageRoot, String docUrl) throws IOException {
        String relativePath = storageRelativePath(docUrl);
        Path destination = storageRoot.resolve(relativePath.replace('/', java.io.File.separatorChar))
                .normalize();
        if (!destination.startsWith(storageRoot)) {
            throw new IOException("Document URL resolves outside output.dir");
        }
        return destination;
    }

    private static String storageRelativePath(String docUrl) throws IOException {
        java.net.URL url = new java.net.URL(requiredValue(docUrl, "DocUrl"));
        if (!"http".equalsIgnoreCase(url.getProtocol())
                && !"https".equalsIgnoreCase(url.getProtocol())) {
            throw new IOException("Document URL must use HTTP or HTTPS");
        }
        String encoded = url.getPath();
        if (encoded == null || !encoded.startsWith("/") || encoded.length() == 1) {
            throw new IOException("Document URL does not contain a storage path");
        }
        encoded = encoded.substring(1);
        String decoded = URLDecoder.decode(encoded.replace("+", "%2B"), "UTF-8");
        int separator = decoded.indexOf('/');
        if (separator <= 0 || separator == decoded.length() - 1) {
            throw new IOException("Document URL must contain a folder and file path");
        }
        safeStorageDirectory(decoded.substring(0, separator));
        return decoded;
    }

    private static String safeStorageDirectory(String value) {
        String directory = value == null ? "" : value.trim();
        if (directory.length() == 0 || directory.indexOf('/') >= 0
                || directory.indexOf('\\') >= 0 || directory.indexOf(':') >= 0
                || ".".equals(directory) || "..".equals(directory)) {
            throw new IllegalArgumentException("Invalid document storage directory");
        }
        return directory;
    }

    static SecretKey referenceKey() throws IOException {
        return referenceKey(System.getenv("DOCUMENT_STORAGE_KEY"));
    }

    static SecretKey referenceKey(String encoded) throws IOException {
        if (encoded == null || encoded.trim().length() == 0) {
            throw new IOException("DOCUMENT_STORAGE_KEY is missing");
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(encoded.trim());
            if (bytes.length != 32) {
                throw new IllegalArgumentException("Expected a 256-bit key");
            }
            return new SecretKeySpec(bytes, "AES");
        } catch (IllegalArgumentException ex) {
            throw new IOException("DOCUMENT_STORAGE_KEY must be a Base64-encoded 256-bit key", ex);
        }
    }

    static String encryptReference(String relativePath, SecretKey key) throws IOException {
        byte[] nonce = new byte[12];
        RANDOM.nextBytes(nonce);
        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            byte[] ciphertext = cipher.doFinal(relativePath.getBytes(StandardCharsets.UTF_8));
            byte[] value = new byte[nonce.length + ciphertext.length];
            System.arraycopy(nonce, 0, value, 0, nonce.length);
            System.arraycopy(ciphertext, 0, value, nonce.length, ciphertext.length);
            return ENCRYPTED_PREFIX
                    + Base64.getUrlEncoder().withoutPadding().encodeToString(value);
        } catch (Exception ex) {
            throw new IOException("Could not encrypt document reference", ex);
        }
    }

    static String decryptReference(String reference, SecretKey key) throws IOException {
        try {
            byte[] value = Base64.getUrlDecoder().decode(
                    reference.substring(ENCRYPTED_PREFIX.length()));
            if (value.length < 29) {
                throw new IllegalArgumentException("Encrypted reference is too short");
            }
            byte[] nonce = new byte[12];
            System.arraycopy(value, 0, nonce, 0, nonce.length);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, nonce));
            return new String(cipher.doFinal(value, nonce.length, value.length - nonce.length),
                    StandardCharsets.UTF_8);
        } catch (Exception ex) {
            throw new IOException("Invalid encrypted document reference", ex);
        }
    }

    static boolean isEncryptedReference(String value) {
        return value != null && value.trim().startsWith(ENCRYPTED_PREFIX);
    }

    static boolean isStoredReference(String value) {
        return isEncryptedReference(value) || isDocumentId(value);
    }

    static void validateDownloadedFile(Path storageRoot, Path document) throws IOException {
        if (!Files.isRegularFile(document)) {
            throw new IOException("Downloaded document was not found: " + document);
        }
        Path realDocument = document.toRealPath();
        if (!realDocument.startsWith(storageRoot)) {
            throw new IOException("Downloaded document resolves outside document.storage.root");
        }
        if (Files.size(realDocument) == 0) {
            throw new IOException("Downloaded document is empty: " + document);
        }
    }

    private static DownloadOutcome download(Path storageRoot, String docUrl, Path destination,
                                             int connectTimeoutMillis, int readTimeoutMillis)
            throws IOException {
        long startTime = System.currentTimeMillis();
        Path parent = destination.getParent();
        Files.createDirectories(parent);
        if (!parent.toRealPath().startsWith(storageRoot)) {
            throw new IOException("Document path resolves outside document.storage.root");
        }

        URL url;
        try {
            url = normalizeUri(docUrl).toURL();
        } catch (URISyntaxException ex) {
            throw new IOException("Invalid URL: " + docUrl, ex);
        }

        Path temporary = Files.createTempFile(parent, ".download-", ".tmp");
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(connectTimeoutMillis);
            connection.setReadTimeout(readTimeoutMillis);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "DocumentArchiveDownloader/2.0");
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new IOException("HTTP " + status + " " + connection.getResponseMessage());
            }
            long contentLength = connection.getContentLengthLong();
            long bytes = 0;
            try (InputStream input = new BufferedInputStream(connection.getInputStream());
                 OutputStream output = new BufferedOutputStream(Files.newOutputStream(temporary))) {
                byte[] buffer = new byte[BUFFER_SIZE];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    output.write(buffer, 0, read);
                    bytes += read;
                }
            }
            if (bytes == 0) {
                throw new IOException("Downloaded document is empty");
            }
            moveNew(temporary, destination);
            return new DownloadOutcome(destination, bytes, status, contentLength, elapsed(startTime));
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
            Files.deleteIfExists(temporary);
        }
    }

    private static URI normalizeUri(String docUrl) throws URISyntaxException {
        String normalizedUrl = docUrl.trim().replace(" ", "%20");
        URI uri = new URI(normalizedUrl);
        if (uri.getScheme() == null) {
            uri = new URI("http://" + normalizedUrl);
        }
        String scheme = uri.getScheme().toLowerCase(Locale.US);
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            throw new URISyntaxException(docUrl, "Only http and https URLs are supported");
        }
        return uri;
    }

    private static void moveNew(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target);
        }
    }

    private static void moveReplacing(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static void createParent(Path file) throws IOException {
        if (file.getParent() != null) {
            Files.createDirectories(file.getParent());
        }
    }

    static String required(Properties properties, String key) {
        String value = trimToNull(properties.getProperty(key));
        if (value == null) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value;
    }

    private static String requiredValue(String value, String label) throws IOException {
        String result = trimToNull(value);
        if (result == null) {
            throw new IOException("Missing " + label);
        }
        return result;
    }

    static void validateWorkFileHeader(String header) throws IOException {
        if (!"TableName,DocumentId,PolicyKey,DocUrl".equals(header == null ? "" : header.trim())) {
            throw new IOException("Unsupported work file header; expected TableName,DocumentId,PolicyKey,DocUrl");
        }
    }

    static boolean isDocumentId(String value) {
        try {
            return value != null && UUID.fromString(value.trim()).toString()
                    .equalsIgnoreCase(value.trim());
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static int intProperty(Properties properties, String key, int defaultValue) {
        String value = trimToNull(properties.getProperty(key));
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static String toCsvLine(String table, String rowId, String policyKey, String docUrl) {
        return csvEscape(table) + "," + csvEscape(rowId) + ","
                + csvEscape(policyKey) + "," + csvEscape(docUrl);
    }

    private static String excelCsvEscape(String value) {
        String text = value == null ? "" : value;
        if (!text.isEmpty() && "=+-@\t\r".indexOf(text.charAt(0)) >= 0) {
            text = "'" + text;
        }
        return csvEscape(text);
    }

    private static String csvEscape(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static String[] parseCsvLine(String line) throws IOException {
        String[] values = new String[4];
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int column = 0;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '\"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '\"') {
                        current.append('\"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '\"') {
                inQuotes = true;
            } else if (ch == ',') {
                if (column >= values.length) {
                    throw new IOException("Too many CSV columns");
                }
                values[column++] = current.toString();
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (inQuotes) {
            throw new IOException("Unclosed quoted CSV value");
        }
        if (column >= values.length) {
            throw new IOException("Too many CSV columns");
        }
        values[column++] = current.toString();
        if (column == values.length) {
            return values;
        }
        String[] resized = new String[column];
        System.arraycopy(values, 0, resized, 0, column);
        return resized;
    }

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() == 0 ? null : trimmed;
    }

    static String sqlIdentifier(String value, String label) {
        if (value == null || !value.matches("[A-Za-z_][A-Za-z0-9_]*")) {
            throw new IllegalArgumentException("Invalid SQL identifier for " + label);
        }
        return value;
    }

    private static void logInfo(String message) {
        System.out.println(timestamp() + " INFO  " + message);
    }

    private static void logError(String message) {
        System.err.println(timestamp() + " ERROR " + message);
    }

    private static void appendErrorLogHeader(Path errorLogFile, String selectedOperation)
            throws IOException {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLogFile, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND), StandardCharsets.UTF_8))) {
            writer.println();
            writer.println("==================================================");
            writer.println(timestamp() + " ERROR_LOG_START operation=" + selectedOperation);
            writer.println("==================================================");
        }
    }

    private static void writeDocumentFailure(Path errorLogFile, String selectedOperation,
                                             String table, String sourceName, String rowId,
                                             int workFileLine, String docUrl,
                                             Path document, Exception ex) {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLogFile, StandardOpenOption.CREATE,
                        StandardOpenOption.APPEND), StandardCharsets.UTF_8))) {
            writer.println();
            writer.println("--------------------------------------------------");
            writer.println(timestamp() + " DOCUMENT_FAILURE");
            writer.println("Operation: " + selectedOperation);
            writer.println("Source: " + sourceName);
            writer.println("Table: " + table);
            writer.println("DocumentId: " + rowId);
            writer.println("WorkFileLine: " + workFileLine);
            writer.println("DocUrl: " + valueOrBlank(docUrl));
            writer.println("Document: " + (document == null ? "" : document));
            writer.println("Reason: " + valueOrBlank(ex.getMessage()));
            writer.println("StackTrace:");
            ex.printStackTrace(writer);
        } catch (Exception logEx) {
            logError("Unable to write document failure to error log: " + logEx.getMessage());
        }
    }

    private static String timestamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date());
    }

    private static long elapsed(long startTimeMillis) {
        return System.currentTimeMillis() - startTimeMillis;
    }

    private static String valueOrBlank(String value) {
        return value == null ? "" : value;
    }

    static class SourceSpec {
        final String name;
        final String jdbcUrl;
        final String jdbcUser;
        final String jdbcPassword;
        final String jdbcDriver;
        final String schema;
        final String table;
        final String idColumn;
        final String filterColumn;
        final String filterValue;
        final Path workFile;
        final Path statusFile;
        final Path failedFile;

        SourceSpec(String name, String jdbcUrl, String jdbcUser, String jdbcPassword,
                   String jdbcDriver, String schema, String table, String idColumn,
                   String filterColumn, String filterValue, Path workFile, Path statusFile,
                   Path failedFile) {
            this.name = name;
            this.jdbcUrl = jdbcUrl;
            this.jdbcUser = jdbcUser;
            this.jdbcPassword = jdbcPassword;
            this.jdbcDriver = jdbcDriver;
            this.schema = schema;
            this.table = table;
            this.idColumn = idColumn;
            this.filterColumn = filterColumn;
            this.filterValue = filterValue;
            this.workFile = workFile;
            this.statusFile = statusFile;
            this.failedFile = failedFile;
        }
    }

    static class JobSummary {
        private int totalRows;
        private int downloaded;
        private int skippedExisting;
        private int failed;
    }

    private static class DownloadOutcome {
        private final Path savedPath;
        private final long bytes;
        private final int httpStatus;
        private final long contentLength;
        private final long durationMillis;

        private DownloadOutcome(Path savedPath, long bytes, int httpStatus,
                                long contentLength, long durationMillis) {
            this.savedPath = savedPath;
            this.bytes = bytes;
            this.httpStatus = httpStatus;
            this.contentLength = contentLength;
            this.durationMillis = durationMillis;
        }
    }
}
