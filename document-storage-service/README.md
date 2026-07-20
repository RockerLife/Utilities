# Standalone Document Storage Service

A Java 8 HTTP service for applications that need document upload and download without storing files in their own deployment directories.

- Streams uploads and downloads without loading whole files into memory.
- Stores files under UUID names outside application servers.
- Records owner, category, original name, relative path, size, and SHA-256 in SQL Server.
- Requires an API key and verifies the caller-provided owner ID on every download.
- Uses only the JDK HTTP server and the existing SQL Server JDBC driver.

The calling application remains responsible for authenticating its user and deciding whether that user may access the supplied owner ID.

## Build

```bat
build.bat
test.bat
```

The `dist` directory contains:

- `DocumentStorageService.jar` - standalone server;
- `DocumentStorageClient.jar` - optional Java 8 client;
- `DocumentMigrationClient.jar` - legacy SharePoint migration utility.

## Configure and run

1. Run [DocumentStore.sql](sql/DocumentStore.sql) in the SQL Server database that will hold document metadata.
2. Copy `config/document-storage.properties.example` to `config/document-storage.properties`.
3. Set the JDBC values, a random API key of at least 24 characters, and `secure.document.root`.
4. Set `document.categories=*` to accept any safe category, or use an allowlist such as `Contracts,Invoices,Claims`.
5. Start the service with `run.bat`.
6. Verify `GET http://127.0.0.1:8787/health` returns HTTP 200 and code `READY`.

Keep `bind.host=127.0.0.1` when callers run on the same host. For callers on other hosts, place the service behind an HTTPS reverse proxy and firewall, then bind it to the required private interface or `0.0.0.0`.

`secure.document.root` must be outside application deployment directories. Back it up together with the `DocumentStore` table.

## HTTP API

All document operations require `X-Document-Api-Key`. Request and response bodies are streamed.

### Upload

```text
POST /documents
X-Document-Api-Key: <internal key>
X-Document-Owner-Id: CUSTOMER-123
X-Document-Category: Contracts
X-Original-File-Name: Agreement%20July.pdf
Content-Type: application/pdf

<raw file bytes>
```

`X-Source-Table` and `X-Source-Doc-Url` are optional migration metadata. If `X-Source-Table` is absent, `default.source.table` is used.

A successful upload returns HTTP 201:

```json
{
  "code": "UPLOAD_SUCCESS",
  "documentId": "7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21",
  "downloadPath": "/documents/7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21",
  "fileSize": 42811,
  "sha256": "<digest>"
}
```

Persist `documentId` in the calling application's record.

### Download

```text
GET /documents/{documentId}
X-Document-Api-Key: <internal key>
X-Authorized-Owner-Id: CUSTOMER-123
```

Before calling this endpoint, the application must verify that its logged-in user may access `CUSTOMER-123`. The service independently checks that the authorized owner matches the owner stored at upload time, then streams the original content with a download filename.

Do not expose this internal API directly to browsers or the public internet. Route browser downloads through an authenticated endpoint in the calling application.

## Java integration

Deploy `dist/DocumentStorageClient.jar` with the calling application and add:

```properties
document.storage.url=http://127.0.0.1:8787
document.storage.api.key=<same internal key>
document.storage.connect.timeout.millis=30000
document.storage.read.timeout.millis=120000
```

The core calls are:

```java
DocumentStorageClient client = new DocumentStorageClient(url, apiKey, 30000, 120000);
DocumentStorageClient.UploadResponse uploaded =
        client.upload(file, ownerId, "Contracts", file.getName(), "application/pdf", null, null);
client.download(uploaded.getDocumentId(), ownerId, responseOutputStream);
```

The older `X-Quote-Number` and `X-Authorized-Quote-Number` headers remain accepted for compatibility. SQL column names also remain unchanged, so existing installations do not require a schema migration.

## Legacy migration

`migrate.bat` and `config/document-migration.properties.example` retain the existing SharePoint CSV migration flow. When using it, include its `LawyersDocs` and `AccountantDocs` categories in `document.categories`, or leave the service configured with `*`.

## Production files

```text
run.bat
dist/DocumentStorageService.jar
config/document-storage.properties
lib/jtds-1.2.2.jar
```

Migration sources, test sources, and client artifacts are not required by the running server.
