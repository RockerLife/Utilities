package com.mcgowan.utilities.documentarchive;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.BufferedReader;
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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.Properties;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class DocumentArchiveDownloader {
    private static final String[] TABLES = {"DocumentArchiveLW", "DocumentArchive"};
    private static final int BUFFER_SIZE = 8192;
    private static final String LAWYERS_TABLE = "DocumentArchiveLW";
    private static final String ACCOUNTANTS_TABLE = "DocumentArchive";
    private static final Pattern QUOTE_NUMBER_PATTERN = Pattern.compile("(?i)\\bQN[-_]?\\d+\\b");

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java DocumentArchiveDownloader <document-downloader.properties>");
            System.exit(1);
        }

        try {
            Properties config = loadConfig(args[0]);
            new DocumentArchiveDownloader().run(config);
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(2);
        }
    }

    private void run(Properties config) throws Exception {
        String jdbcUrl = required(config, "jdbc.url");
        String jdbcUser = config.getProperty("jdbc.user", "");
        String jdbcPassword = config.getProperty("jdbc.password", "");
        String jdbcDriver = trimToNull(config.getProperty("jdbc.driver"));
        String schema = trimToNull(config.getProperty("db.schema"));
        Path outputRoot = Paths.get(required(config, "output.dir")).toAbsolutePath().normalize();
        String lawyersFolder = config.getProperty("lawyers.docs.folder", "LawyersDocs");
        String accountantsFolder = config.getProperty("accountants.docs.folder", "AccountantDocs");
        int connectTimeoutMillis = intProperty(config, "connect.timeout.millis", 30000);
        int readTimeoutMillis = intProperty(config, "read.timeout.millis", 120000);
        boolean overwriteExisting = Boolean.parseBoolean(config.getProperty("overwrite.existing", "false"));
        int progressInterval = intProperty(config, "log.progress.interval", 25);
        Path errorLogFile = Paths.get(config.getProperty("error.log.file", "logs/document-downloader-error.log"))
                .toAbsolutePath()
                .normalize();
        Path workFile = Paths.get(config.getProperty("work.file", "work/document-download-list.csv"))
                .toAbsolutePath()
                .normalize();
        boolean refreshWorkFile = Boolean.parseBoolean(config.getProperty("refresh.work.file", "true"));

        long jobStartTime = System.currentTimeMillis();
        logInfo("==================================================");
        logInfo("Document download job started");
        logInfo("JDBC driver: " + valueOrBlank(jdbcDriver));
        logInfo("JDBC URL: " + jdbcUrl);
        logInfo("JDBC user: " + valueOrBlank(jdbcUser));
        logInfo("DB schema: " + valueOrBlank(schema));
        logInfo("Output directory: " + outputRoot);
        logInfo("Lawyers docs folder: " + lawyersFolder);
        logInfo("Accountants docs folder: " + accountantsFolder);
        logInfo("Quote number source: DocUrl path segment after LawyersDocs/AccountantDocs");
        logInfo("Overwrite existing: " + overwriteExisting);
        logInfo("Connect timeout ms: " + connectTimeoutMillis);
        logInfo("Read timeout ms: " + readTimeoutMillis);
        logInfo("Progress interval: " + progressInterval);
        logInfo("Error log file: " + errorLogFile);
        logInfo("Work file: " + workFile);
        logInfo("Refresh work file from database: " + refreshWorkFile);

        if (errorLogFile.getParent() != null) {
            Files.createDirectories(errorLogFile.getParent());
        }
        if (workFile.getParent() != null) {
            Files.createDirectories(workFile.getParent());
        }
        appendErrorLogHeader(errorLogFile);

        if ((refreshWorkFile || !Files.exists(workFile)) && jdbcDriver != null) {
            logInfo("Loading JDBC driver class: " + jdbcDriver);
            Class.forName(jdbcDriver);
        }

        Files.createDirectories(outputRoot);
        Files.createDirectories(outputRoot.resolve(sanitizePathPart(lawyersFolder)));
        Files.createDirectories(outputRoot.resolve(sanitizePathPart(accountantsFolder)));
        logInfo("Output directories are ready");

        if (refreshWorkFile || !Files.exists(workFile)) {
            exportWorkFile(jdbcUrl, jdbcUser, jdbcPassword, schema, workFile);
        } else {
            logInfo("Using existing work file without refreshing from database: " + workFile);
        }

        DownloadSummary summary = processWorkFile(workFile, outputRoot, lawyersFolder, accountantsFolder,
                connectTimeoutMillis, readTimeoutMillis, overwriteExisting, progressInterval, errorLogFile);

        logInfo("Document download job finished");
        logInfo("Total URLs: " + summary.totalUrls);
        logInfo("Downloaded: " + summary.downloaded);
        logInfo("Skipped existing: " + summary.skipped);
        logInfo("Failed: " + summary.failed);
        logInfo("Total duration ms: " + elapsed(jobStartTime));
        logInfo("==================================================");
    }

    private static Properties loadConfig(String fileName) throws IOException {
        Properties properties = new Properties();
        try (InputStream input = new FileInputStream(fileName)) {
            properties.load(input);
        }
        return properties;
    }

    private static String buildSql(String schema, String table) {
        String tableName = schema == null ? table : schema + "." + table;
        return "SELECT DocUrl FROM " + tableName + " WHERE DocUrl IS NOT NULL AND LTRIM(RTRIM(DocUrl)) <> ''";
    }

    private static void exportWorkFile(String jdbcUrl, String jdbcUser, String jdbcPassword, String schema, Path workFile)
            throws Exception {
        long exportStartTime = System.currentTimeMillis();
        int totalRows = 0;

        logInfo("Exporting database rows to work file");
        logInfo("Opening database connection for export");
        try (Connection connection = DriverManager.getConnection(jdbcUrl, jdbcUser, jdbcPassword);
             PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                     Files.newOutputStream(workFile, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING),
                     "UTF-8"))) {
            logInfo("Database connection opened for export");
            writer.println("TableName,RowNumber,DocUrl");

            for (String table : TABLES) {
                long tableStartTime = System.currentTimeMillis();
                int tableRows = 0;
                String sql = buildSql(schema, table);
                logInfo("Exporting table: " + table);
                logInfo("SQL: " + sql);

                try (Statement statement = connection.createStatement();
                     ResultSet rows = statement.executeQuery(sql)) {
                    int rowNumber = 0;
                    while (rows.next()) {
                        rowNumber++;
                        String docUrl = trimToNull(rows.getString("DocUrl"));
                        if (docUrl == null) {
                            continue;
                        }

                        writer.println(toCsvLine(table, Integer.toString(rowNumber), docUrl));
                        tableRows++;
                        totalRows++;
                    }
                }

                logInfo("Finished exporting table: " + table
                        + " rows=" + tableRows
                        + " durationMs=" + elapsed(tableStartTime));
            }
        }

        logInfo("Work file export completed rows=" + totalRows
                + " file=" + workFile
                + " durationMs=" + elapsed(exportStartTime));
    }

    private static DownloadSummary processWorkFile(Path workFile, Path outputRoot, String lawyersFolder, String accountantsFolder,
                                                   int connectTimeoutMillis, int readTimeoutMillis, boolean overwriteExisting,
                                                   int progressInterval, Path errorLogFile) throws IOException {
        long processStartTime = System.currentTimeMillis();
        DownloadSummary summary = new DownloadSummary();

        logInfo("Starting document downloads from work file: " + workFile);
        try (BufferedReader reader = Files.newBufferedReader(workFile, StandardCharsets.UTF_8)) {
            String header = reader.readLine();
            if (header == null) {
                logInfo("Work file is empty: " + workFile);
                return summary;
            }

            String line;
            int fileLineNumber = 1;
            while ((line = reader.readLine()) != null) {
                fileLineNumber++;
                if (trimToNull(line) == null) {
                    continue;
                }

                String[] columns;
                try {
                    columns = parseCsvLine(line);
                    if (columns.length != 3) {
                        throw new IOException("Expected 3 CSV columns but found " + columns.length);
                    }
                } catch (Exception ex) {
                    summary.failed++;
                    logError("FAILED workFileLine=" + fileLineNumber + " reason=" + ex.getMessage());
                    writeDocumentFailure(errorLogFile, "WORK_FILE", fileLineNumber, null, line, null, ex);
                    continue;
                }

                String table = columns[0];
                int rowNumber = parseInt(columns[1], fileLineNumber);
                String docUrl = columns[2];
                String documentTypeFolder = getDocumentTypeFolder(table, lawyersFolder, accountantsFolder);
                String quoteNumber = null;
                Path destination = null;

                summary.totalUrls++;
                try {
                    quoteNumber = extractQuoteNumberFromDocUrl(docUrl, documentTypeFolder);
                    destination = buildDestination(outputRoot, documentTypeFolder, quoteNumber, docUrl);
                    logInfo("START table=" + table + " row=" + rowNumber + " quoteNumber=" + quoteNumber + " url=" + docUrl);
                    logInfo("DESTINATION table=" + table + " row=" + rowNumber + " quoteNumber=" + quoteNumber + " path=" + destination);

                    DownloadOutcome result = download(docUrl, destination, connectTimeoutMillis, readTimeoutMillis, overwriteExisting);
                    if (result.status == DownloadStatus.DOWNLOADED) {
                        summary.downloaded++;
                    } else {
                        summary.skipped++;
                    }

                    logInfo(result.status.name()
                            + " table=" + table
                            + " row=" + rowNumber
                            + " quoteNumber=" + quoteNumber
                            + " httpStatus=" + result.httpStatus
                            + " bytes=" + result.bytes
                            + " contentLength=" + result.contentLength
                            + " durationMs=" + result.durationMillis
                            + " savedTo=" + result.savedPath);
                } catch (Exception ex) {
                    summary.failed++;
                    logError("FAILED table=" + table + " row=" + rowNumber + " quoteNumber=" + quoteNumber + " url=" + docUrl);
                    logError("Reason: " + ex.getMessage());
                    ex.printStackTrace(System.err);
                    writeDocumentFailure(errorLogFile, table, rowNumber, quoteNumber, docUrl, destination, ex);
                }

                if (progressInterval > 0 && summary.totalUrls % progressInterval == 0) {
                    logInfo("PROGRESS totalUrls=" + summary.totalUrls
                            + " downloaded=" + summary.downloaded
                            + " skipped=" + summary.skipped
                            + " failed=" + summary.failed);
                }
            }
        }

        logInfo("Finished processing work file durationMs=" + elapsed(processStartTime));
        return summary;
    }

    private static Path buildDestination(Path outputRoot, String documentTypeFolder, String quoteNumber, String docUrl)
            throws URISyntaxException, IOException {
        URI uri = normalizeUri(docUrl);
        Path destinationFolder = outputRoot
                .resolve(sanitizePathPart(documentTypeFolder))
                .resolve(sanitizePathPart(quoteNumber));

        String rawPath = uri.getRawPath();
        if (rawPath == null || rawPath.trim().length() == 0 || "/".equals(rawPath.trim())) {
            return validateDestination(outputRoot, destinationFolder.resolve("doc-" + sha1(docUrl) + ".bin"));
        }

        String[] parts = rawPath.split("/");
        String lastPart = "";
        for (int i = parts.length - 1; i >= 0; i--) {
            if (parts[i].length() > 0) {
                lastPart = parts[i];
                break;
            }
        }

        String fileName = sanitizePathPart(urlDecode(lastPart));
        if (fileName.length() == 0 || ".".equals(fileName) || "..".equals(fileName)) {
            fileName = "doc-" + sha1(docUrl) + ".bin";
        }

        return validateDestination(outputRoot, destinationFolder.resolve(fileName));
    }

    private static Path validateDestination(Path outputRoot, Path destination) throws IOException {
        Path normalized = destination.normalize();
        if (!normalized.startsWith(outputRoot)) {
            throw new IOException("Resolved path is outside output directory: " + normalized);
        }
        return normalized;
    }

    private static String extractQuoteNumberFromDocUrl(String docUrl, String documentTypeFolder)
            throws URISyntaxException, IOException {
        URI uri = normalizeUri(docUrl);
        String rawPath = uri.getRawPath();
        if (rawPath == null || rawPath.trim().length() == 0) {
            return extractQuoteNumberByPattern(docUrl);
        }

        String[] parts = rawPath.split("/");
        for (int i = 0; i < parts.length - 1; i++) {
            String currentSegment = urlDecode(parts[i]);
            if (documentTypeFolder.equalsIgnoreCase(currentSegment)) {
                String quoteNumber = trimToNull(urlDecode(parts[i + 1]));
                if (quoteNumber != null) {
                    return sanitizePathPart(quoteNumber);
                }
            }
        }

        return extractQuoteNumberByPattern(docUrl);
    }

    private static String extractQuoteNumberByPattern(String docUrl) throws IOException {
        Matcher matcher = QUOTE_NUMBER_PATTERN.matcher(docUrl);
        if (!matcher.find()) {
            throw new IOException("Unable to find quote number in DocUrl");
        }
        return normalizeQuoteNumber(matcher.group());
    }

    private static String normalizeQuoteNumber(String quoteNumber) {
        String cleaned = quoteNumber.toUpperCase(Locale.US).replace("_", "-");
        if (cleaned.startsWith("QN-")) {
            return sanitizePathPart(cleaned);
        }
        if (cleaned.startsWith("QN")) {
            return sanitizePathPart("QN-" + cleaned.substring(2));
        }
        return sanitizePathPart(cleaned);
    }

    private static String getDocumentTypeFolder(String table, String lawyersFolder, String accountantsFolder) {
        if (LAWYERS_TABLE.equalsIgnoreCase(table)) {
            return lawyersFolder;
        }
        if (ACCOUNTANTS_TABLE.equalsIgnoreCase(table)) {
            return accountantsFolder;
        }
        return table;
    }

    private static DownloadOutcome download(String docUrl, Path destination, int connectTimeoutMillis, int readTimeoutMillis,
                                            boolean overwriteExisting) throws IOException {
        long startTime = System.currentTimeMillis();
        Path finalDestination = overwriteExisting ? destination : nextAvailablePath(destination);
        if (!overwriteExisting && Files.exists(destination)) {
            return new DownloadOutcome(DownloadStatus.SKIPPED_EXISTING, destination, Files.size(destination), -1, Files.size(destination),
                    elapsed(startTime));
        }

        Files.createDirectories(finalDestination.getParent());

        URL url;
        try {
            url = normalizeUri(docUrl).toURL();
        } catch (URISyntaxException ex) {
            throw new IOException("Invalid URL: " + docUrl, ex);
        }
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setConnectTimeout(connectTimeoutMillis);
        connection.setReadTimeout(readTimeoutMillis);
        connection.setInstanceFollowRedirects(true);
        connection.setRequestProperty("User-Agent", "DocumentArchiveDownloader/1.0");

        int status = connection.getResponseCode();
        if (status < 200 || status >= 300) {
            throw new IOException("HTTP " + status + " " + connection.getResponseMessage());
        }
        long contentLength = connection.getContentLengthLong();
        long bytes = 0;

        try (InputStream input = new BufferedInputStream(connection.getInputStream());
             OutputStream output = new BufferedOutputStream(Files.newOutputStream(finalDestination))) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
                bytes += read;
            }
        } finally {
            connection.disconnect();
        }

        return new DownloadOutcome(DownloadStatus.DOWNLOADED, finalDestination, bytes, status, contentLength, elapsed(startTime));
    }

    private static Path nextAvailablePath(Path destination) {
        if (!Files.exists(destination)) {
            return destination;
        }

        Path parent = destination.getParent();
        String fileName = destination.getFileName().toString();
        int dot = fileName.lastIndexOf('.');
        String baseName = dot > 0 ? fileName.substring(0, dot) : fileName;
        String extension = dot > 0 ? fileName.substring(dot) : "";

        int counter = 1;
        Path candidate;
        do {
            candidate = parent.resolve(baseName + "-" + counter + extension);
            counter++;
        } while (Files.exists(candidate));
        return candidate;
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

    private static String sanitizePathPart(String value) {
        if (value == null) {
            return "";
        }
        String cleaned = value.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        cleaned = cleaned.replaceAll("\\p{Cntrl}", "_");
        while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        if (cleaned.length() == 0 || ".".equals(cleaned) || "..".equals(cleaned)) {
            return "_";
        }
        return cleaned;
    }

    private static String urlDecode(String value) {
        try {
            return URLDecoder.decode(value, "UTF-8");
        } catch (Exception ex) {
            return value;
        }
    }

    private static String sha1(String value) throws IOException {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-1");
            byte[] hash = digest.digest(value.getBytes("UTF-8"));
            StringBuilder result = new StringBuilder();
            for (byte b : hash) {
                result.append(String.format("%02x", b));
            }
            return result.toString();
        } catch (Exception ex) {
            throw new IOException("Unable to hash URL", ex);
        }
    }

    private static String required(Properties properties, String key) {
        String value = trimToNull(properties.getProperty(key));
        if (value == null) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value;
    }

    private static int intProperty(Properties properties, String key, int defaultValue) {
        String value = trimToNull(properties.getProperty(key));
        return value == null ? defaultValue : Integer.parseInt(value);
    }

    private static int parseInt(String value, int defaultValue) {
        try {
            return Integer.parseInt(value);
        } catch (Exception ex) {
            return defaultValue;
        }
    }

    private static String toCsvLine(String table, String rowNumber, String docUrl) {
        return csvEscape(table) + "," + csvEscape(rowNumber) + "," + csvEscape(docUrl);
    }

    private static String csvEscape(String value) {
        String text = value == null ? "" : value;
        return "\"" + text.replace("\"", "\"\"") + "\"";
    }

    private static String[] parseCsvLine(String line) throws IOException {
        String[] values = new String[3];
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        int column = 0;

        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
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

        if (column != values.length) {
            String[] resized = new String[column];
            System.arraycopy(values, 0, resized, 0, column);
            return resized;
        }
        return values;
    }

    private static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() == 0 ? null : trimmed;
    }

    private static void logInfo(String message) {
        System.out.println(timestamp() + " INFO  " + message);
    }

    private static void logError(String message) {
        System.err.println(timestamp() + " ERROR " + message);
    }

    private static void appendErrorLogHeader(Path errorLogFile) throws IOException {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLogFile, StandardOpenOption.CREATE, StandardOpenOption.APPEND), "UTF-8"))) {
            writer.println();
            writer.println("==================================================");
            writer.println(timestamp() + " ERROR_LOG_START Document download error log");
            writer.println("==================================================");
        }
    }

    private static void writeDocumentFailure(Path errorLogFile, String table, int rowNumber, String quoteNumber,
                                             String docUrl, Path destination, Exception ex) {
        try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
                Files.newOutputStream(errorLogFile, StandardOpenOption.CREATE, StandardOpenOption.APPEND), "UTF-8"))) {
            writer.println();
            writer.println("--------------------------------------------------");
            writer.println(timestamp() + " DOCUMENT_FAILURE");
            writer.println("Table: " + table);
            writer.println("Row: " + rowNumber);
            writer.println("QuoteNumber: " + valueOrBlank(quoteNumber));
            writer.println("DocUrl: " + valueOrBlank(docUrl));
            writer.println("Destination: " + (destination == null ? "" : destination));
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

    private enum DownloadStatus {
        DOWNLOADED,
        SKIPPED_EXISTING
    }

    private static class DownloadSummary {
        private int totalUrls;
        private int downloaded;
        private int skipped;
        private int failed;
    }

    private static class DownloadOutcome {
        private final DownloadStatus status;
        private final Path savedPath;
        private final long bytes;
        private final int httpStatus;
        private final long contentLength;
        private final long durationMillis;

        private DownloadOutcome(DownloadStatus status, Path savedPath, long bytes, int httpStatus, long contentLength,
                                long durationMillis) {
            this.status = status;
            this.savedPath = savedPath;
            this.bytes = bytes;
            this.httpStatus = httpStatus;
            this.contentLength = contentLength;
            this.durationMillis = durationMillis;
        }
    }
}
