package com.protexure.storage.client;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Standard-library client for document upload and download applications. */
public final class DocumentStorageClient {
    private static final String API_KEY_HEADER = "X-Document-Api-Key";
    private static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    private static final String AUTHORIZED_OWNER_HEADER = "X-Authorized-Owner-Id";
    private static final Pattern DOCUMENT_ID = Pattern.compile("\\\"documentId\\\"\\s*:\\s*\\\"([0-9a-fA-F-]{36})\\\"");
    private static final int BUFFER_SIZE = 8192;

    private final String baseUrl;
    private final String apiKey;
    private final int connectTimeoutMillis;
    private final int readTimeoutMillis;

    public DocumentStorageClient(String baseUrl, String apiKey, int connectTimeoutMillis, int readTimeoutMillis) {
        String configuredKey = apiKey == null ? "" : apiKey.trim();
        if (configuredKey.length() < 32
                || configuredKey.toUpperCase(Locale.ENGLISH).contains("CHANGE_ME")) {
            throw new IllegalArgumentException("Document storage API key must contain at least 32 non-placeholder characters");
        }
        if (connectTimeoutMillis < 1 || readTimeoutMillis < 1) {
            throw new IllegalArgumentException("Document storage timeouts must be positive");
        }
        this.baseUrl = validatedBaseUrl(baseUrl);
        this.apiKey = configuredKey;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.readTimeoutMillis = readTimeoutMillis;
    }

    public UploadResponse upload(File file, String ownerId, String category, String originalFileName,
                                 String contentType, String sourceTable, String sourceDocUrl) throws IOException {
        if (file == null || !file.isFile()) {
            throw new IOException("Upload source file does not exist: " + file);
        }
        try (InputStream input = new BufferedInputStream(new FileInputStream(file))) {
            return upload(input, file.length(), ownerId, category, originalFileName,
                    contentType, sourceTable, sourceDocUrl);
        }
    }

    public UploadResponse upload(InputStream input, long contentLength, String ownerId, String category,
                                 String originalFileName, String contentType, String sourceTable,
                                 String sourceDocUrl) throws IOException {
        HttpURLConnection connection = open("/documents", "POST");
        try {
            connection.setDoOutput(true);
            connection.setRequestProperty("X-Document-Owner-Id", required(ownerId, "owner ID"));
            connection.setRequestProperty("X-Document-Category", required(category, "document category"));
            connection.setRequestProperty("X-Original-File-Name", encodeHeader(required(originalFileName, "file name")));
            if (contentType != null && contentType.trim().length() > 0) {
                connection.setRequestProperty("Content-Type", contentType.trim());
            }
            if (sourceTable != null && sourceTable.trim().length() > 0) {
                connection.setRequestProperty("X-Source-Table", sourceTable.trim());
            }
            if (sourceDocUrl != null && sourceDocUrl.trim().length() > 0) {
                connection.setRequestProperty("X-Source-Doc-Url", encodeHeader(sourceDocUrl.trim()));
            }
            if (contentLength >= 0) {
                connection.setFixedLengthStreamingMode(contentLength);
            } else {
                connection.setChunkedStreamingMode(BUFFER_SIZE);
            }

            try (OutputStream output = new BufferedOutputStream(connection.getOutputStream())) {
                copy(input, output);
            }

            int status = connection.getResponseCode();
            String body = responseBody(connection, status);
            if (status != HttpURLConnection.HTTP_CREATED) {
                throw new IOException("Document upload failed: HTTP " + status + " " + body);
            }
            Matcher matcher = DOCUMENT_ID.matcher(body);
            if (!matcher.find()) {
                throw new IOException("Document upload response did not contain documentId");
            }
            return new UploadResponse(UUID.fromString(matcher.group(1)).toString(),
                    connection.getHeaderField(CORRELATION_ID_HEADER));
        } finally {
            connection.disconnect();
        }
    }

    public byte[] download(String documentId, String authorizedOwnerId) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        download(documentId, authorizedOwnerId, output);
        return output.toByteArray();
    }

    public void download(String documentId, String authorizedOwnerId, OutputStream output) throws IOException {
        String normalizedId;
        try {
            normalizedId = UUID.fromString(documentId).toString();
        } catch (Exception ex) {
            throw new IllegalArgumentException("documentId must be a UUID", ex);
        }

        HttpURLConnection connection = open("/documents/" + normalizedId, "GET");
        try {
            connection.setRequestProperty(AUTHORIZED_OWNER_HEADER,
                    required(authorizedOwnerId, "authorized owner ID"));
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Document download failed: HTTP " + status + " " + responseBody(connection, status));
            }
            try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
                copy(input, output);
            }
        } finally {
            connection.disconnect();
        }
    }

    public byte[] downloadBySourceUrl(String sourceDocUrl, String authorizedOwnerId) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        downloadBySourceUrl(sourceDocUrl, authorizedOwnerId, output);
        return output.toByteArray();
    }

    public void downloadBySourceUrl(String sourceDocUrl, String authorizedOwnerId, OutputStream output)
            throws IOException {
        HttpURLConnection connection = open("/documents", "GET");
        try {
            connection.setRequestProperty("X-Source-Doc-Url", encodeHeader(required(sourceDocUrl, "source document URL")));
            connection.setRequestProperty(AUTHORIZED_OWNER_HEADER,
                    required(authorizedOwnerId, "authorized owner ID"));
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("Document download failed: HTTP " + status + " " + responseBody(connection, status));
            }
            try (InputStream input = new BufferedInputStream(connection.getInputStream())) {
                copy(input, output);
            }
        } finally {
            connection.disconnect();
        }
    }

    private HttpURLConnection open(String path, String method) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(baseUrl + path).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(connectTimeoutMillis);
        connection.setReadTimeout(readTimeoutMillis);
        connection.setUseCaches(false);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty(API_KEY_HEADER, apiKey);
        connection.setRequestProperty(CORRELATION_ID_HEADER, UUID.randomUUID().toString());
        return connection;
    }

    private static String responseBody(HttpURLConnection connection, int status) throws IOException {
        InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        if (stream == null) {
            return "";
        }
        try (InputStream input = stream; ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            copy(input, output);
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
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

    private static String encodeHeader(String value) throws IOException {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20");
    }

    private static String required(String value, String label) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException("Missing " + label);
        }
        return value.trim();
    }

    private static String trimTrailingSlash(String value) {
        String result = value.trim();
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }

    private static String validatedBaseUrl(String value) {
        try {
            URL url = new URL(trimTrailingSlash(value == null ? "" : value));
            String protocol = url.getProtocol().toLowerCase(Locale.ENGLISH);
            String path = url.getPath();
            if (url.getHost().length() == 0
                    || url.getUserInfo() != null
                    || url.getQuery() != null
                    || url.getRef() != null
                    || !(path.length() == 0 || "/".equals(path))) {
                throw new IllegalArgumentException("Document storage URL must be a server origin without credentials, path, query, or fragment");
            }
            if (!"https".equals(protocol) && !("http".equals(protocol) && isLoopbackHost(url.getHost()))) {
                throw new IllegalArgumentException("Document storage URL must use HTTPS unless it targets localhost");
            }
            return trimTrailingSlash(url.toExternalForm());
        } catch (MalformedURLException ex) {
            throw new IllegalArgumentException("Document storage URL is invalid", ex);
        }
    }

    private static boolean isLoopbackHost(String host) {
        return "localhost".equalsIgnoreCase(host)
                || "127.0.0.1".equals(host)
                || "[::1]".equals(host)
                || "[0:0:0:0:0:0:0:1]".equals(host);
    }

    public static final class UploadResponse {
        private final String documentId;
        private final String correlationId;

        private UploadResponse(String documentId, String correlationId) {
            this.documentId = documentId;
            this.correlationId = correlationId;
        }

        public String getDocumentId() {
            return documentId;
        }

        public String getCorrelationId() {
            return correlationId;
        }
    }
}
