package com.mcgowan.utilities.documentarchive;

import java.io.IOException;
import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Comparator;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;
import javax.crypto.SecretKey;

public final class DocumentArchiveDownloaderTest {
    public static void main(String[] args) throws Exception {
        DocumentArchiveDownloader.validateWorkFileHeader("TableName,DocumentId,PolicyKey,DocUrl");
        assertTrue(DocumentArchiveDownloader.readSources(DocumentArchiveDownloader.loadConfig(
                "config/document-downloader.properties.example")).size() == 4);
        List<DocumentArchiveDownloader.SourceSpec> encryptSources =
                DocumentArchiveDownloader.readSources(DocumentArchiveDownloader.loadConfig(
                        "config/document-path-encryptor.properties.example"));
        assertTrue(encryptSources.size() == 4);
        assertEquals("EstimateFormDocumentArchive", encryptSources.get(3).table);
        assertEquals("FormDocumentKey", encryptSources.get(3).idColumn);
        Properties multi = new Properties();
        multi.setProperty("sources", "lawyers,accountants");
        multi.setProperty("jdbc.url", "jdbc:shared");
        multi.setProperty("jdbc.user", "operator");
        multi.setProperty("source.lawyers.table", "DocumentArchiveLW");
        multi.setProperty("source.lawyers.id.column", "DocumentID");
        multi.setProperty("source.accountants.table", "DocumentArchive");
        multi.setProperty("source.accountants.id.column", "DocumentID");
        List<DocumentArchiveDownloader.SourceSpec> sources = DocumentArchiveDownloader.readSources(multi);
        assertEquals("lawyers", sources.get(0).name);
        assertEquals("jdbc:shared", sources.get(0).jdbcUrl);
        assertEquals("jdbc:shared", sources.get(1).jdbcUrl);
        assertTrue(!sources.get(0).workFile.equals(sources.get(1).workFile));
        multi.setProperty("source.accountants.table", "DocumentArchiveLW");
        expectFailure(new Action() {
            public void run() throws Exception {
                DocumentArchiveDownloader.readSources(multi);
            }
        });
        multi.setProperty("source.accountants.table", "DocumentArchive");
        multi.setProperty("source.accountants.work.file", sources.get(0).workFile.toString());
        expectFailure(new Action() {
            public void run() throws Exception {
                DocumentArchiveDownloader.readSources(multi);
            }
        });
        assertEquals(
                "SELECT DocumentID AS RowId, PolicyKey AS PolicyKey, DocUrl FROM dbo.DocumentArchiveLW "
                        + "WHERE DocUrl IS NOT NULL "
                        + "AND LTRIM(RTRIM(DocUrl)) <> '' ORDER BY DocumentID",
                DocumentArchiveDownloader.buildSql("dbo", "DocumentArchiveLW", "DocumentID", null));
        assertEquals(
                "SELECT DocumentID AS RowId, PolicyKey AS PolicyKey, DocUrl FROM dbo.DocumentArchiveLW "
                        + "WHERE DocUrl IS NOT NULL "
                        + "AND LTRIM(RTRIM(DocUrl)) <> '' AND QuoteNumber = ? ORDER BY DocumentID",
                DocumentArchiveDownloader.buildSql("dbo", "DocumentArchiveLW", "DocumentID", "QuoteNumber"));
        assertEquals(
                "UPDATE dbo.DocumentArchiveLW SET DocUrl = ? WHERE ArchiveId = ? "
                        + "AND LTRIM(RTRIM(DocUrl)) = ?",
                DocumentArchiveDownloader.updateSql("dbo", "DocumentArchiveLW", "ArchiveId"));
        assertEquals("BrokerageDocumentLW", DocumentArchiveDownloader.sourceTable("brokeragedocumentlw"));
        assertEquals("EstimateFormDocumentArchive",
                DocumentArchiveDownloader.sourceTable("estimateformdocumentarchive"));
        assertEquals(
                "UPDATE dbo.EstimateFormDocumentArchive SET DocUrl = ? WHERE FormDocumentKey = ? "
                        + "AND LTRIM(RTRIM(DocUrl)) = ?",
                DocumentArchiveDownloader.updateSql("dbo", "EstimateFormDocumentArchive", "FormDocumentKey"));
        assertEquals(
                "SELECT DocumentID AS RowId, BrokeragePolicyKey AS PolicyKey, DocUrl FROM dbo.BrokerageDocumentLW "
                        + "WHERE DocUrl IS NOT NULL "
                        + "AND LTRIM(RTRIM(DocUrl)) <> '' ORDER BY DocumentID",
                DocumentArchiveDownloader.buildSql("dbo", "BrokerageDocumentLW", "DocumentID", null));
        assertEquals(
                "UPDATE dbo.BrokerageDocumentLW SET DocUrl = ? WHERE DocumentID = ? "
                        + "AND LTRIM(RTRIM(DocUrl)) = ?",
                DocumentArchiveDownloader.updateSql("dbo", "BrokerageDocumentLW", "DocumentID"));
        assertEquals(
                "SELECT DocumentID AS RowId, PolicyKey AS PolicyKey, DocUrl FROM dbo.DocumentArchiveLW "
                        + "WHERE DocUrl IS NOT NULL "
                        + "AND LTRIM(RTRIM(DocUrl)) <> '' ORDER BY DocumentID",
                DocumentPathEncryptor.selectSql("dbo", "DocumentArchiveLW", "DocumentID", null));

        String knownId = "7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21";
        assertTrue(DocumentArchiveDownloader.isDocumentId(knownId));
        assertTrue(DocumentArchiveDownloader.isDocumentId(knownId.toUpperCase()));
        assertTrue(!DocumentArchiveDownloader.isDocumentId(
                "https://sharepoint/LawyersDocs/Q100/file.pdf"));

        byte[] keyBytes = new byte[32];
        for (int i = 0; i < keyBytes.length; i++) {
            keyBytes[i] = (byte) i;
        }
        SecretKey key = DocumentArchiveDownloader.referenceKey(
                Base64.getEncoder().encodeToString(keyBytes));
        String relativePath = "LawyersDocs/Q 1/file+name.pdf";
        String encrypted = DocumentArchiveDownloader.encryptReference(relativePath, key);
        assertTrue(DocumentArchiveDownloader.isEncryptedReference(encrypted));
        assertEquals(relativePath, DocumentArchiveDownloader.decryptReference(encrypted, key));

        Path testParent = Paths.get("build", "test-temp").toAbsolutePath().normalize();
        Files.createDirectories(testParent);
        Path testRoot = Files.createTempDirectory(testParent, "document-archive-test-").toRealPath();
        try {
            Path storageRoot = Files.createDirectories(testRoot.resolve("storage")).toRealPath();
            String url = "http://192.168.100.119:9090/LawyersDocs/Q%201/file+name.pdf?download=1";
            Path document = DocumentArchiveDownloader.downloadedDocumentPath(
                    storageRoot, url);
            assertEquals(storageRoot.resolve("LawyersDocs/Q 1/file+name.pdf").toString(),
                    document.toString());
            Files.createDirectories(document.getParent());
            Files.write(document, "previous-version-file".getBytes(StandardCharsets.UTF_8));
            DocumentArchiveDownloader.JobSummary existingSummary =
                    new DocumentArchiveDownloader.JobSummary();
            assertEquals("ALREADY_PRESENT", DocumentArchiveDownloader.downloadDocument(
                    storageRoot, "http://127.0.0.1:1/not-available", document,
                    "lawyers", "DocumentArchiveLW", "42", 100, 100, existingSummary));
            assertEquals("previous-version-file",
                    new String(Files.readAllBytes(document), StandardCharsets.UTF_8));
            Path emptyDocument = storageRoot.resolve("LawyersDocs/Q 1/empty.pdf");
            Files.createFile(emptyDocument);
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.downloadDocument(storageRoot,
                            "http://127.0.0.1:1/not-available", emptyDocument,
                            "lawyers", "DocumentArchiveLW", "43", 100, 100,
                            new DocumentArchiveDownloader.JobSummary());
                }
            });
            Path brokerageDocument = DocumentArchiveDownloader.downloadedDocumentPath(
                    storageRoot, "https://sharepoint/LawyersBrokerageDocs/B1/file.pdf");
            assertEquals(storageRoot.resolve("LawyersBrokerageDocs/B1/file.pdf").toString(),
                    brokerageDocument.toString());
            assertEquals(storageRoot.resolve("AccountantDocs/Q2/file.pdf").toString(),
                    DocumentArchiveDownloader.downloadedDocumentPath(storageRoot,
                            "https://example/AccountantDocs/Q2/file.pdf").toString());
            Path statusFile = testRoot.resolve("status.csv");
            try (BufferedWriter writer = Files.newBufferedWriter(statusFile, StandardCharsets.UTF_8)) {
                DocumentArchiveDownloader.writeStatus(writer, "run-1", "DocumentArchiveLW", "42",
                        "https://example/file,one.pdf", document, "FAILED", "HTTP 404, not found");
            }
            String status = new String(Files.readAllBytes(statusFile), StandardCharsets.UTF_8);
            assertTrue(status.contains("\"run-1\",\"DocumentArchiveLW\",\"42\","
                    + "\"https://example/file,one.pdf\""));
            assertTrue(status.contains("\"FAILED\",\"HTTP 404, not found\""));
            Path failedFile = testRoot.resolve("failed.csv");
            try (BufferedWriter writer = Files.newBufferedWriter(failedFile, StandardCharsets.UTF_8)) {
                DocumentArchiveDownloader.writeFailed(writer, "run-1", "BrokerageDocumentLW", "42",
                        "867", "https://example/file.pdf", "HTTP 404, not found");
                DocumentArchiveDownloader.writeFailed(writer, "run-1", "DocumentArchiveLW", "43",
                        "868", "https://example/file.pdf", "=malicious()");
            }
            String failures = new String(Files.readAllBytes(failedFile), StandardCharsets.UTF_8);
            assertTrue(failures.contains("\"867\",\"BrokeragePolicyKey\""));
            assertTrue(failures.contains("\"BrokerageDocumentLW\",\"42\",\"867\""));
            assertTrue(failures.contains("\"'=malicious()\""));

            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.validateWorkFileHeader("TableName,RowId,PolicyKey,DocUrl");
                }
            });
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.referenceKey("not-a-256-bit-key");
                }
            });
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.decryptReference(encrypted + "x", key);
                }
            });
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.updateSql(
                            "dbo", "DocumentArchive", "ArchiveId; DROP TABLE x");
                }
            });
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.buildSql("dbo", "DocumentArchive", "DocumentID",
                            "QuoteNumber; DROP TABLE x");
                }
            });
            expectFailure(new Action() {
                public void run() throws Exception {
                    DocumentArchiveDownloader.downloadedDocumentPath(storageRoot,
                            "https://sharepoint/LawyersDocs/%2e%2e/%2e%2e/escape.pdf");
                }
            });
        } finally {
            deleteTree(testRoot);
        }
        System.out.println("DocumentArchiveDownloaderTest passed");
    }

    private static void deleteTree(Path root) throws IOException {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ex) {
                    throw new IllegalStateException(ex);
                }
            });
        }
    }

    private static void assertEquals(String expected, String actual) {
        if (!expected.equals(actual)) {
            throw new AssertionError("Expected: " + expected + " but was: " + actual);
        }
    }

    private static void assertTrue(boolean condition) {
        if (!condition) {
            throw new AssertionError("Expected condition to be true");
        }
    }

    private static void expectFailure(Action action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Unsafe input was accepted");
        } catch (IllegalArgumentException | IOException expected) {
            // Expected validation failure.
        }
    }

    private interface Action {
        void run() throws Exception;
    }
}
