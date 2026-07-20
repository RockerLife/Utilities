IF OBJECT_ID('dbo.DocumentStore', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.DocumentStore (
        DocumentId VARCHAR(50) NOT NULL PRIMARY KEY,
        SourceTable VARCHAR(50) NOT NULL,
        SourceDocUrl VARCHAR(1000) NULL,
        QuoteNumber VARCHAR(50) NOT NULL,
        DocumentCategory VARCHAR(50) NOT NULL,
        OriginalFileName VARCHAR(255) NOT NULL,
        StoredFileName VARCHAR(255) NOT NULL,
        RelativePath VARCHAR(500) NOT NULL,
        ContentType VARCHAR(100) NULL,
        FileSize BIGINT NULL,
        Sha256Hash VARCHAR(64) NULL,
        MigrationStatus VARCHAR(30) NOT NULL,
        ErrorMessage VARCHAR(1000) NULL,
        CreatedDate DATETIME NOT NULL CONSTRAINT DF_DocumentStore_CreatedDate DEFAULT GETDATE(),
        UpdatedDate DATETIME NULL
    );
END;

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_DocumentStore_QuoteNumber'
               AND object_id = OBJECT_ID('dbo.DocumentStore'))
    CREATE INDEX IX_DocumentStore_QuoteNumber ON dbo.DocumentStore (QuoteNumber);

IF NOT EXISTS (SELECT 1 FROM sys.indexes WHERE name = 'IX_DocumentStore_SourceTable_QuoteNumber'
               AND object_id = OBJECT_ID('dbo.DocumentStore'))
    CREATE INDEX IX_DocumentStore_SourceTable_QuoteNumber
        ON dbo.DocumentStore (SourceTable, QuoteNumber);

IF OBJECT_ID('dbo.DocumentDownloadAudit', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.DocumentDownloadAudit (
        AuditId INT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        DocumentId VARCHAR(50) NOT NULL,
        QuoteNumber VARCHAR(50) NULL,
        UserId VARCHAR(100) NULL,
        DownloadDate DATETIME NOT NULL CONSTRAINT DF_DocumentDownloadAudit_DownloadDate DEFAULT GETDATE(),
        ClientIp VARCHAR(50) NULL,
        Result VARCHAR(30) NOT NULL,
        ErrorMessage VARCHAR(1000) NULL
    );
END;
