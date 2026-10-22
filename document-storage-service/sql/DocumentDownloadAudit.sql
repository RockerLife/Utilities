IF DB_ID(N'accinsurancedb_audit') IS NULL
    THROW 50000, 'Required database accinsurancedb_audit does not exist.', 1;
GO

USE [accinsurancedb_audit];
GO

IF OBJECT_ID(N'dbo.DocumentDownload_audit', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.DocumentDownload_audit (
        AuditId INT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        DocumentId VARCHAR(50) NOT NULL,
        QuoteNumber VARCHAR(50) NULL,
        UserId VARCHAR(100) NULL,
        DownloadDate DATETIME NOT NULL
            CONSTRAINT DF_DocumentDownload_audit_DownloadDate DEFAULT GETDATE(),
        ClientIp VARCHAR(50) NULL,
        Result VARCHAR(30) NOT NULL,
        ErrorMessage VARCHAR(1000) NULL
    );
END;
GO
