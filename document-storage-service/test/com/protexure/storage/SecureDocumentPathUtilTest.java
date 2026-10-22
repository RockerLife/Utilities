package com.protexure.storage;

import com.protexure.storage.client.DocumentStorageClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

public class SecureDocumentPathUtilTest {
    private static final String API_KEY = "0123456789abcdef0123456789abcdef";

    public static void main(String[] args) throws Exception {
        Path temporaryRoot = Files.createTempDirectory("secure-document-path-test");
        try {
            Path root = SecureDocumentPathUtil.secureRoot(temporaryRoot.toString());
            String documentId = SecureDocumentPathUtil.newDocumentId();
            String storedName = SecureDocumentPathUtil.storedFileName(documentId, "Policy Form.PDF");
            if (!storedName.equals(documentId + ".pdf")) {
                throw new AssertionError("Stored file name is not UUID based: " + storedName);
            }

            String relative = SecureDocumentPathUtil.relativePath("LawyersDocs", "QN-0000123", storedName);
            Path resolved = SecureDocumentPathUtil.buildSafePath(root, relative);
            if (!resolved.startsWith(root) || !relative.startsWith("LawyersDocs/QN-0000123/")) {
                throw new AssertionError("Secure path was not built correctly: " + resolved);
            }

            expectFailure(new CheckedAction() {
                public void run() throws Exception {
                    SecureDocumentPathUtil.buildSafePath(root, "../outside.txt");
                }
            });

            Map<String, String> categories = DocumentStorageServer.configuredCategories("Contracts, Invoices");
            if (!"Contracts".equals(categories.get("contracts"))
                    || !"Invoices".equals(categories.get("invoices"))
                    || !DocumentStorageServer.configuredCategories("*").isEmpty()) {
                throw new AssertionError("Document category configuration was not parsed correctly");
            }
            expectFailure(new CheckedAction() {
                public void run() {
                    DocumentStorageServer.configuredCategories("Contracts, ../unsafe");
                }
            });
            expectFailure(new CheckedAction() {
                public void run() throws Exception {
                    SecureDocumentPathUtil.safeOriginalFileName("../secret.pdf");
                }
            });

            if (!DocumentStorageServer.isLoopbackHost("127.0.0.1")
                    || DocumentStorageServer.isLoopbackHost("0.0.0.0")) {
                throw new AssertionError("Loopback bind validation is incorrect");
            }
            DocumentStorageServer.configuredApiKey(API_KEY);
            expectFailure(new CheckedAction() {
                public void run() {
                    DocumentStorageServer.configuredApiKey("CHANGE_ME_WITH_AT_LEAST_32_CHARACTERS");
                }
            });

            new DocumentStorageClient("http://127.0.0.1:8787", API_KEY, 1000, 1000);
            new DocumentStorageClient("https://documents.example.com", API_KEY, 1000, 1000);
            expectFailure(new CheckedAction() {
                public void run() {
                    new DocumentStorageClient("http://documents.example.com", API_KEY, 1000, 1000);
                }
            });
            expectFailure(new CheckedAction() {
                public void run() {
                    new DocumentStorageClient("https://documents.example.com/api", API_KEY, 1000, 1000);
                }
            });

            System.out.println("SecureDocumentPathUtilTest passed");
        } finally {
            try (Stream<Path> paths = Files.walk(temporaryRoot)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ex) {
                        throw new RuntimeException(ex);
                    }
                });
            }
        }
    }

    private static void expectFailure(CheckedAction action) throws Exception {
        try {
            action.run();
            throw new AssertionError("Unsafe value was accepted");
        } catch (IOException expected) {
            // Expected safe path rejection.
        } catch (IllegalArgumentException expected) {
            // Expected unsafe file name rejection.
        }
    }

    private interface CheckedAction {
        void run() throws Exception;
    }
}
