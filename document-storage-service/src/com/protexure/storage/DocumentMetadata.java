package com.protexure.storage;

final class DocumentMetadata {
    final String documentId;
    final String sourceTable;
    final String sourceDocUrl;
    final String quoteNumber;
    final String documentCategory;
    final String originalFileName;
    final String storedFileName;
    final String relativePath;
    final String contentType;
    final long fileSize;
    final String sha256Hash;
    final String migrationStatus;

    DocumentMetadata(String documentId, String sourceTable, String sourceDocUrl, String quoteNumber,
                     String documentCategory, String originalFileName, String storedFileName,
                     String relativePath, String contentType, long fileSize, String sha256Hash,
                     String migrationStatus) {
        this.documentId = documentId;
        this.sourceTable = sourceTable;
        this.sourceDocUrl = sourceDocUrl;
        this.quoteNumber = quoteNumber;
        this.documentCategory = documentCategory;
        this.originalFileName = originalFileName;
        this.storedFileName = storedFileName;
        this.relativePath = relativePath;
        this.contentType = contentType;
        this.fileSize = fileSize;
        this.sha256Hash = sha256Hash;
        this.migrationStatus = migrationStatus;
    }
}
