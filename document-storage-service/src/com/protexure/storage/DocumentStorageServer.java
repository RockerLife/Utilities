package com.protexure.storage;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Internal document service. User authorization remains in the calling application. */
public final class DocumentStorageServer {
    public static final String API_KEY_HEADER = "X-Document-Api-Key";
    public static final String AUTHORIZED_OWNER_HEADER = "X-Authorized-Owner-Id";
    public static final String AUTHORIZED_QUOTE_HEADER = "X-Authorized-Quote-Number";
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    public static final String CATEGORY_HEADER = "X-Document-Category";
    public static final String OWNER_HEADER = "X-Document-Owner-Id";
    public static final String QUOTE_HEADER = "X-Quote-Number";
    public static final String FILE_NAME_HEADER = "X-Original-File-Name";
    public static final String SOURCE_TABLE_HEADER = "X-Source-Table";
    public static final String SOURCE_URL_HEADER = "X-Source-Doc-Url";

    private static final int BUFFER_SIZE = 8192;
    private final HttpServer server;
    private final ExecutorService executor;
    private final DocumentStoreDao dao;
    private final Path secureRoot;
    private final byte[] apiKey;
    private final long maxUploadBytes;
    private final Map<String, String> categories;
    private final String defaultSourceTable;

    private DocumentStorageServer(Properties config) throws Exception {
        String host = config.getProperty("bind.host", "127.0.0.1").trim();
        int port = integer(config, "port", 8787);
        int threadCount = integer(config, "thread.count", 8);
        maxUploadBytes = longValue(config, "max.upload.bytes", 104857600L);
        if (threadCount < 1 || maxUploadBytes < 1) {
            throw new IllegalArgumentException("thread.count and max.upload.bytes must be positive");
        }
        if (!isLoopbackHost(host)
                && !Boolean.parseBoolean(config.getProperty("allow.insecure.remote.bind", "false"))) {
            throw new IllegalArgumentException(
                    "Remote bind requires allow.insecure.remote.bind=true and an HTTPS reverse proxy/firewall");
        }

        apiKey = configuredApiKey(required(config, "api.key"));
        secureRoot = SecureDocumentPathUtil.secureRoot(required(config, "secure.document.root"));
        categories = configuredCategories(config.getProperty("document.categories", "*"));
        defaultSourceTable = configuredIdentifier(
                config.getProperty("default.source.table", "DocumentUpload"), "default.source.table");

        dao = new DocumentStoreDao(config);
        if (Boolean.parseBoolean(config.getProperty("verify.database.on.start", "true"))) {
            dao.verifySchema();
        }

        executor = Executors.newFixedThreadPool(threadCount, new StorageThreadFactory());
        server = HttpServer.create(new InetSocketAddress(host, port), 0);
        server.setExecutor(executor);
        server.createContext("/health", new HealthHandler());
        server.createContext("/documents", new DocumentHandler());
    }

    public static DocumentStorageServer start(Properties config) throws Exception {
        DocumentStorageServer service = new DocumentStorageServer(config);
        service.server.start();
        logInfo("DocumentStorageServer started address=" + service.server.getAddress());
        return service;
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java -jar DocumentStorageService.jar <document-storage.properties>");
            System.exit(1);
        }
        try {
            Properties config = new Properties();
            try (InputStream input = new FileInputStream(args[0])) {
                config.load(input);
            }
            final DocumentStorageServer service = start(config);
            Runtime.getRuntime().addShutdownHook(new Thread(new Runnable() {
                public void run() {
                    service.stop();
                }
            }, "document-storage-shutdown"));
        } catch (Exception ex) {
            ex.printStackTrace(System.err);
            System.exit(2);
        }
    }

    public void stop() {
        server.stop(1);
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        logInfo("DocumentStorageServer stopped");
    }

    private final class HealthHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            String correlationId = correlationId(exchange);
            prepareHeaders(exchange, correlationId);
            try {
                if (!"GET".equals(exchange.getRequestMethod())) {
                    exchange.getResponseHeaders().set("Allow", "GET");
                    respondJson(exchange, 405, "METHOD_NOT_ALLOWED", "Only GET is supported", correlationId, null);
                    return;
                }
                try {
                    dao.verifySchema();
                    respondJson(exchange, 200, "READY", "Document storage is ready", correlationId, null);
                } catch (Exception ex) {
                    respondJson(exchange, 503, "DATABASE_UNAVAILABLE", "Document metadata database is unavailable", correlationId, null);
                }
            } finally {
                exchange.close();
            }
        }
    }

    private final class DocumentHandler implements HttpHandler {
        public void handle(HttpExchange exchange) throws IOException {
            long started = System.currentTimeMillis();
            String correlationId = correlationId(exchange);
            String method = exchange.getRequestMethod();
            String rawPath = exchange.getRequestURI().getRawPath();
            int status = 500;
            long bytes = 0;
            String result = "INTERNAL_ERROR";
            prepareHeaders(exchange, correlationId);
            try {
                authorize(exchange);
                if ("POST".equals(method) && isCollectionPath(rawPath)) {
                    UploadResult uploaded = upload(exchange, correlationId);
                    status = 201;
                    bytes = uploaded.bytes;
                    result = "UPLOAD_SUCCESS";
                } else if ("GET".equals(method)) {
                    DocumentMetadata metadata;
                    if (isCollectionPath(rawPath)) {
                        String sourceUrl = decodeHeader(requiredHeader(exchange, SOURCE_URL_HEADER), "source document URL");
                        metadata = dao.findLatestBySourceUrl(limited(sourceUrl, 1000, "source document URL"));
                    } else {
                        metadata = dao.find(documentId(rawPath));
                    }
                    bytes = download(exchange, metadata);
                    status = 200;
                    result = "DOWNLOAD_SUCCESS";
                } else {
                    exchange.getResponseHeaders().set("Allow", "GET, POST");
                    throw new RequestFailure(405, "METHOD_NOT_ALLOWED", "Use POST /documents or GET /documents/{documentId}");
                }
            } catch (RequestFailure ex) {
                status = ex.status;
                result = ex.code;
                safeErrorResponse(exchange, ex.status, ex.code, ex.getMessage(), correlationId);
            } catch (Exception ex) {
                result = "INTERNAL_ERROR";
                safeErrorResponse(exchange, 500, result, "Document operation failed", correlationId);
                ex.printStackTrace(System.err);
            } finally {
                exchange.close();
                logRequest(correlationId, method, rawPath, status, result, bytes, started);
            }
        }
    }

    private UploadResult upload(HttpExchange exchange, String correlationId) throws Exception {
        String quoteNumber = identifier(requiredHeader(exchange, OWNER_HEADER, QUOTE_HEADER), "owner ID", 50);
        String categoryValue = identifier(requiredHeader(exchange, CATEGORY_HEADER), "document category", 50);
        String category = categories.isEmpty()
                ? categoryValue
                : categories.get(categoryValue.toLowerCase(Locale.ENGLISH));
        if (!categories.isEmpty() && category == null) {
            throw new RequestFailure(400, "INVALID_CATEGORY", "Unknown document category");
        }
        String originalFileName;
        try {
            originalFileName = SecureDocumentPathUtil.safeOriginalFileName(
                    decodeHeader(requiredHeader(exchange, FILE_NAME_HEADER), "original file name"));
        } catch (IllegalArgumentException ex) {
            throw new RequestFailure(400, "INVALID_FILE_NAME", ex.getMessage());
        }

        String sourceTable = optionalHeader(exchange, SOURCE_TABLE_HEADER);
        sourceTable = sourceTable == null ? defaultSourceTable : identifier(sourceTable, "source table", 50);
        String encodedSourceUrl = optionalHeader(exchange, SOURCE_URL_HEADER);
        String sourceDocUrl = limited(encodedSourceUrl == null ? null : decodeHeader(encodedSourceUrl, "source document URL"),
                1000, "source document URL");
        String contentType = limited(optionalHeader(exchange, "Content-Type"), 100, "content type");

        long contentLength = contentLength(exchange.getRequestHeaders());
        if (contentLength == 0) {
            throw new RequestFailure(400, "EMPTY_DOCUMENT", "The uploaded document is empty");
        }
        if (contentLength > maxUploadBytes) {
            throw new RequestFailure(413, "DOCUMENT_TOO_LARGE", "The document exceeds max.upload.bytes");
        }

        String documentId = SecureDocumentPathUtil.newDocumentId();
        String storedFileName = SecureDocumentPathUtil.storedFileName(documentId, originalFileName);
        String relativePath = SecureDocumentPathUtil.relativePath(category, quoteNumber, storedFileName);
        Path target = SecureDocumentPathUtil.buildSafePath(secureRoot, relativePath);
        Path parent = target.getParent();
        if (parent == null) {
            throw new RequestFailure(400, "INVALID_PATH", "The document path has no parent folder");
        }
        Files.createDirectories(parent);
        Path realParent = parent.toRealPath();
        if (!realParent.startsWith(secureRoot)) {
            throw new RequestFailure(400, "INVALID_PATH", "The document path resolves outside secure.document.root");
        }

        Path temporary = Files.createTempFile(realParent, ".upload-", ".tmp");
        boolean moved = false;
        try {
            DigestResult digest = writeUpload(exchange.getRequestBody(), temporary);
            if (digest.bytes == 0) {
                throw new RequestFailure(400, "EMPTY_DOCUMENT", "The uploaded document is empty");
            }
            moveAtomically(temporary, target);
            moved = true;

            DocumentMetadata metadata = new DocumentMetadata(documentId, sourceTable, sourceDocUrl, quoteNumber,
                    category, originalFileName, storedFileName, relativePath, contentType,
                    digest.bytes, digest.sha256, "SUCCESS");
            try {
                dao.insert(metadata);
            } catch (Exception ex) {
                Files.deleteIfExists(target);
                throw ex;
            }

            String extra = "\"documentId\":\"" + json(documentId) + "\","
                    + "\"downloadPath\":\"/documents/" + json(documentId) + "\","
                    + "\"fileSize\":" + digest.bytes + ","
                    + "\"sha256\":\"" + digest.sha256 + "\"";
            respondJson(exchange, 201, "UPLOAD_SUCCESS", "Document stored", correlationId, extra);
            return new UploadResult(digest.bytes);
        } finally {
            if (!moved) {
                Files.deleteIfExists(temporary);
            }
        }
    }

    private long download(HttpExchange exchange, DocumentMetadata metadata) throws Exception {
        if (metadata == null || !"SUCCESS".equals(metadata.migrationStatus)) {
            throw new RequestFailure(404, "DOCUMENT_NOT_FOUND", "The requested document was not found");
        }
        String authorizedQuote = identifier(
                requiredHeader(exchange, AUTHORIZED_OWNER_HEADER, AUTHORIZED_QUOTE_HEADER), "authorized owner ID", 50);
        if (!metadata.quoteNumber.equalsIgnoreCase(authorizedQuote)) {
            throw new RequestFailure(403, "OWNER_ACCESS_DENIED", "The authorized owner does not match this document");
        }

        Path file = SecureDocumentPathUtil.buildSafePath(secureRoot, metadata.relativePath);
        if (!Files.exists(file) || !Files.isRegularFile(file)) {
            throw new RequestFailure(404, "FILE_NOT_FOUND", "Document metadata exists but the file is missing");
        }
        Path realFile = file.toRealPath();
        if (!realFile.startsWith(secureRoot)) {
            throw new RequestFailure(400, "INVALID_PATH", "The document path resolves outside secure.document.root");
        }

        long size = Files.size(realFile);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", blank(metadata.contentType) ? "application/octet-stream" : metadata.contentType);
        headers.set("Content-Disposition", "attachment; filename=\"" + metadata.originalFileName + "\"");
        headers.set("X-Document-Id", metadata.documentId);
        exchange.sendResponseHeaders(200, size);
        try (InputStream input = new BufferedInputStream(Files.newInputStream(realFile));
             OutputStream output = new BufferedOutputStream(exchange.getResponseBody())) {
            copy(input, output);
        }
        return size;
    }

    private DigestResult writeUpload(InputStream requestBody, Path temporary) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long total = 0;
        try (InputStream input = new BufferedInputStream(requestBody);
             OutputStream output = new BufferedOutputStream(Files.newOutputStream(temporary))) {
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > maxUploadBytes) {
                    throw new RequestFailure(413, "DOCUMENT_TOO_LARGE", "The document exceeds max.upload.bytes");
                }
                output.write(buffer, 0, read);
                digest.update(buffer, 0, read);
            }
        }
        return new DigestResult(total, hex(digest.digest()));
    }

    private void authorize(HttpExchange exchange) throws RequestFailure {
        String supplied = exchange.getRequestHeaders().getFirst(API_KEY_HEADER);
        if (supplied == null || !MessageDigest.isEqual(apiKey, supplied.getBytes(StandardCharsets.UTF_8))) {
            exchange.getResponseHeaders().set("WWW-Authenticate", "ApiKey");
            throw new RequestFailure(401, "UNAUTHORIZED", "A valid document API key is required");
        }
    }

    private static String documentId(String rawPath) throws RequestFailure {
        String prefix = "/documents/";
        if (rawPath == null || !rawPath.startsWith(prefix) || rawPath.length() == prefix.length()
                || rawPath.indexOf('/', prefix.length()) >= 0) {
            throw new RequestFailure(400, "INVALID_DOCUMENT_ID", "Use GET /documents/{documentId}");
        }
        String value = rawPath.substring(prefix.length());
        try {
            return UUID.fromString(value).toString();
        } catch (IllegalArgumentException ex) {
            throw new RequestFailure(400, "INVALID_DOCUMENT_ID", "documentId must be a UUID");
        }
    }

    private static boolean isCollectionPath(String rawPath) {
        return "/documents".equals(rawPath) || "/documents/".equals(rawPath);
    }

    private static void moveAtomically(Path source, Path target) throws IOException {
        try {
            Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException ex) {
            Files.move(source, target);
        }
    }

    private static long copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[BUFFER_SIZE];
        long total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
            total += read;
        }
        return total;
    }

    private static void prepareHeaders(HttpExchange exchange, String correlationId) {
        Headers headers = exchange.getResponseHeaders();
        headers.set(CORRELATION_ID_HEADER, correlationId);
        headers.set("Cache-Control", "no-store");
        headers.set("X-Content-Type-Options", "nosniff");
    }

    private static void safeErrorResponse(HttpExchange exchange, int status, String code, String message,
                                          String correlationId) {
        try {
            respondJson(exchange, status, code, message, correlationId, null);
        } catch (IOException ignored) {
            // The response may already be committed if a client disconnected during streaming.
        }
    }

    private static void respondJson(HttpExchange exchange, int status, String code, String message,
                                    String correlationId, String extraFields) throws IOException {
        StringBuilder body = new StringBuilder("{")
                .append("\"code\":\"").append(json(code)).append("\",")
                .append("\"message\":\"").append(json(message)).append("\",")
                .append("\"correlationId\":\"").append(json(correlationId)).append("\"");
        if (extraFields != null) {
            body.append(',').append(extraFields);
        }
        body.append('}');
        byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static String requiredHeader(HttpExchange exchange, String name) throws RequestFailure {
        String value = optionalHeader(exchange, name);
        if (value == null) {
            throw new RequestFailure(400, "MISSING_HEADER", "Missing required header: " + name);
        }
        return value;
    }

    private static String requiredHeader(HttpExchange exchange, String name, String legacyName)
            throws RequestFailure {
        String value = optionalHeader(exchange, name);
        if (value == null) {
            value = optionalHeader(exchange, legacyName);
        }
        if (value == null) {
            throw new RequestFailure(400, "MISSING_HEADER", "Missing required header: " + name);
        }
        return value;
    }

    private static String decodeHeader(String value, String label) throws RequestFailure {
        try {
            return URLDecoder.decode(value.replace("+", "%2B"), "UTF-8");
        } catch (Exception ex) {
            throw new RequestFailure(400, "INVALID_METADATA", "Invalid encoded " + label);
        }
    }

    private static String optionalHeader(HttpExchange exchange, String name) {
        String value = exchange.getRequestHeaders().getFirst(name);
        return blank(value) ? null : value.trim();
    }

    private static String identifier(String value, String label, int maxLength) throws RequestFailure {
        String result = value == null ? "" : value.trim();
        if (result.length() == 0 || result.length() > maxLength || !result.matches("[A-Za-z0-9._-]+")) {
            throw new RequestFailure(400, "INVALID_METADATA", "Invalid " + label);
        }
        return result;
    }

    private static String limited(String value, int maxLength, String label) throws RequestFailure {
        if (value != null && value.length() > maxLength) {
            throw new RequestFailure(400, "INVALID_METADATA", label + " exceeds " + maxLength + " characters");
        }
        return value;
    }

    private static long contentLength(Headers headers) throws RequestFailure {
        String value = headers.getFirst("Content-Length");
        if (value == null) {
            return -1;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new RequestFailure(400, "INVALID_CONTENT_LENGTH", "Content-Length is invalid");
        }
    }

    private static String correlationId(HttpExchange exchange) {
        String value = exchange.getRequestHeaders().getFirst(CORRELATION_ID_HEADER);
        return value != null && value.matches("[A-Za-z0-9._-]{1,64}") ? value : UUID.randomUUID().toString();
    }

    private static String json(String value) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '\\' || ch == '"') {
                result.append('\\').append(ch);
            } else if (ch == '\n') {
                result.append("\\n");
            } else if (ch == '\r') {
                result.append("\\r");
            } else if (ch == '\t') {
                result.append("\\t");
            } else if (ch >= 32) {
                result.append(ch);
            }
        }
        return result.toString();
    }

    private static String hex(byte[] bytes) {
        StringBuilder result = new StringBuilder(bytes.length * 2);
        for (byte value : bytes) {
            result.append(String.format("%02x", value & 0xff));
        }
        return result.toString();
    }

    private static void logRequest(String correlationId, String method, String path, int status,
                                   String result, long bytes, long started) {
        logInfo("correlationId=" + correlationId + " method=" + method + " path=" + path
                + " status=" + status + " result=" + result + " bytes=" + bytes
                + " durationMs=" + (System.currentTimeMillis() - started));
    }

    private static void logInfo(String message) {
        System.out.println(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS").format(new Date()) + " INFO  " + message);
    }

    private static String required(Properties properties, String key) {
        String value = properties.getProperty(key);
        if (blank(value)) {
            throw new IllegalArgumentException("Missing required property: " + key);
        }
        return value.trim();
    }

    static Map<String, String> configuredCategories(String configured) {
        Map<String, String> result = new HashMap<String, String>();
        String value = configured == null ? "" : configured.trim();
        if ("*".equals(value)) {
            return result;
        }
        if (value.length() == 0) {
            throw new IllegalArgumentException("document.categories must be * or a comma-separated list");
        }
        for (String entry : value.split(",")) {
            String category = configuredIdentifier(entry, "document category");
            result.put(category.toLowerCase(Locale.ENGLISH), category);
        }
        return result;
    }

    static byte[] configuredApiKey(String configuredKey) {
        if (configuredKey.length() < 32
                || configuredKey.toUpperCase(Locale.ENGLISH).contains("CHANGE_ME")) {
            throw new IllegalArgumentException("api.key must contain at least 32 non-placeholder characters");
        }
        return configuredKey.getBytes(StandardCharsets.UTF_8);
    }

    static boolean isLoopbackHost(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "::1".equals(host)
                || "0:0:0:0:0:0:0:1".equals(host);
    }

    private static String configuredIdentifier(String value, String label) {
        String result = value == null ? "" : value.trim();
        if (result.length() == 0 || result.length() > 50 || !result.matches("[A-Za-z0-9._-]+")) {
            throw new IllegalArgumentException("Invalid " + label + ": " + result);
        }
        return result;
    }

    private static int integer(Properties properties, String key, int defaultValue) {
        String value = properties.getProperty(key);
        return blank(value) ? defaultValue : Integer.parseInt(value.trim());
    }

    private static long longValue(Properties properties, String key, long defaultValue) {
        String value = properties.getProperty(key);
        return blank(value) ? defaultValue : Long.parseLong(value.trim());
    }

    private static boolean blank(String value) {
        return value == null || value.trim().length() == 0;
    }

    private static final class DigestResult {
        private final long bytes;
        private final String sha256;

        private DigestResult(long bytes, String sha256) {
            this.bytes = bytes;
            this.sha256 = sha256;
        }
    }

    private static final class UploadResult {
        private final long bytes;

        private UploadResult(long bytes) {
            this.bytes = bytes;
        }
    }

    private static final class RequestFailure extends Exception {
        private final int status;
        private final String code;

        private RequestFailure(int status, String code, String message) {
            super(message);
            this.status = status;
            this.code = code;
        }
    }

    private static final class StorageThreadFactory implements ThreadFactory {
        private final AtomicInteger sequence = new AtomicInteger();

        public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "document-storage-" + sequence.incrementAndGet());
            thread.setDaemon(false);
            return thread;
        }
    }
}
