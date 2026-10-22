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
- `DocumentStorageClient.jar` - optional Java 8 upload/download client.

## Configure and run

1. Run [DocumentStore.sql](sql/DocumentStore.sql) in the SQL Server database that will hold document metadata.
   Run [DocumentDownloadAudit.sql](sql/DocumentDownloadAudit.sql) to create `dbo.DocumentDownload_audit` in `accinsurancedb_audit`.
2. Run `run.bat` once. It creates the ignored local config with a cryptographically random API key.
3. Set the JDBC values and `secure.document.root` in `config/document-storage.properties`.
4. Set `document.categories=*` to accept any safe category, or use an allowlist such as `Contracts,Invoices,Claims`.
5. Run `run.bat` again. It builds the JAR automatically if needed, then starts the service.
6. Verify `GET http://127.0.0.1:8787/health` returns HTTP 200 and code `READY`.

Keep `bind.host=127.0.0.1` when callers run on the same host. For callers on other hosts, place the service behind an HTTPS reverse proxy and firewall, bind it to the required private interface or `0.0.0.0`, and explicitly set `allow.insecure.remote.bind=true`. The Java client rejects plain HTTP for non-loopback hosts so that the API key is not sent over the network without TLS.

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

`X-Source-Table` and `X-Source-Doc-Url` are optional source-provenance metadata. If `X-Source-Table` is absent, `default.source.table` is used.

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

The generated local configuration files are ignored by Git. Keep their filesystem permissions limited to the service account and rotate the API key if it is ever disclosed.

## Java integration

Deploy `dist/DocumentStorageClient.jar` with the calling application and add:

```properties
document.storage.url=http://127.0.0.1:8787
document.storage.api.key=<same generated internal key>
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

## Production files

```text
run.bat
dist/DocumentStorageService.jar
config/document-storage.properties
lib/jtds-1.2.2.jar
```

Test sources and client artifacts are not required by the running server. SharePoint migration is owned by the separately deployed archive-downloader utility, which uses this service only through its HTTP API.
