package com.protexure.storage;

import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.UUID;

final class SecureDocumentPathUtil {
    private SecureDocumentPathUtil() {
    }

    static Path secureRoot(String root) throws IOException {
        Path rootPath = Paths.get(root).toAbsolutePath().normalize();
        java.nio.file.Files.createDirectories(rootPath);
        return rootPath.toRealPath();
    }

    static Path buildSafePath(Path root, String relativePath) throws IOException {
        Path filePath = root.resolve(relativePath).normalize();
        if (!filePath.startsWith(root)) {
            throw new IOException("Invalid document path outside secure root");
        }
        return filePath;
    }

    static String relativePath(String category, String ownerId, String storedFileName) {
        return sanitize(category) + "/" + sanitize(ownerId) + "/" + sanitize(storedFileName);
    }

    static String newDocumentId() {
        return UUID.randomUUID().toString();
    }

    static String storedFileName(String documentId, String originalFileName) {
        UUID.fromString(documentId);
        return documentId.toLowerCase(Locale.ENGLISH) + extension(originalFileName);
    }

    static String safeOriginalFileName(String fileName) {
        if (fileName == null) {
            throw new IllegalArgumentException("Original file name is required");
        }
        String value = fileName.trim();
        if (value.length() == 0 || value.length() > 255 || ".".equals(value) || "..".equals(value)
                || value.indexOf('/') >= 0 || value.indexOf('\\') >= 0 || value.endsWith(".") || value.endsWith(" ")) {
            throw new IllegalArgumentException("Invalid original file name");
        }
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch < 32 || ch == 127 || ch == '"') {
                throw new IllegalArgumentException("Invalid original file name");
            }
        }
        return value;
    }

    static String sanitize(String value) {
        if (value == null) {
            return "_";
        }
        String cleaned = value.trim().replaceAll("[\\\\/:*?\"<>|]", "_");
        cleaned = cleaned.replaceAll("\\p{Cntrl}", "_");
        while (cleaned.endsWith(".") || cleaned.endsWith(" ")) {
            cleaned = cleaned.substring(0, cleaned.length() - 1);
        }
        return cleaned.length() == 0 || ".".equals(cleaned) || "..".equals(cleaned) ? "_" : cleaned;
    }

    private static String extension(String fileName) {
        if (fileName == null) {
            return "";
        }
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        String extension = fileName.substring(dot).toLowerCase(Locale.ENGLISH);
        return extension.matches("\\.[a-z0-9]{1,10}") ? extension : "";
    }
}
