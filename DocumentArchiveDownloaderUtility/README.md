# Document archive migration utilities

This project builds two independent Java 8 utilities. They support `DocumentArchiveLW`, `DocumentArchive`, `BrokerageDocumentLW`, and `EstimateFormDocumentArchive` in the shared Lawyers/Accountants database. Both utilities can process all four tables in one run.

## 1. DocumentArchiveDownloader

`DocumentArchiveDownloader.jar` only downloads legacy SharePoint documents. It:

1. Exports legacy-URL rows from **every configured source** into separate CSVs, optionally using an exact-match filter for each source.
2. Only after every export succeeds, checks `output.dir` and downloads the files, preserving the URL path after the host and original filename.
3. Writes a separate status and failure CSV per source for audit and retry.
4. Skips existing non-empty files on rerun, including files placed in the same URL-derived path by an earlier utility version. No HTTP request is made for those files; the status is `ALREADY_PRESENT`.

CSV files have no sheets. One CSV per source gives separate Lawyers, Accountants, Brokerage, and estimate-form views in Excel. Because the applications share one database, each physical table appears only once in the example. The default names are `work/<source>-download.csv`, `work/<source>-download-status.csv`, and `work/<source>-download-failures.csv`. The CSVs are prepared even when `output.dir` is unavailable; no downloads begin until **all** exports finish. If any export fails, the run stops before downloading.

Each selected row is appended to `status.file` with a unique run ID, table, document ID,
original URL, resolved file path, status, and failure reason. `DOWNLOADED` and
`ALREADY_PRESENT` mean the file is available; `FAILED` identifies a document that
still needs attention. The ledger is append-only, so retries preserve earlier
outcomes. Use the latest run ID for the current pending list.

`failed.file` is a separate Excel-readable CSV containing only failed downloads: run ID, table, document ID, policy key, key type, original URL, and error. The key comes from `PolicyKey` for archive tables, `BrokeragePolicyKey` for brokerage, or `FormKey` for estimate-form documents (which have no policy key). The `DocumentId` column holds `FormDocumentKey` for estimate-form rows and `DocumentID` for the other tables. This report is append-only; filter by the latest run ID to see current failures. Keep a distinct `failed.file` for each application/table migration. CSV cells that could be interpreted as Excel formulas are escaped. New CSVs use the explicit `DocumentId` header; existing append-only status/failure CSVs retain their older `RowId` header, but that column has the same document ID values.

On Windows, export the failures from the latest run with:

```powershell
$rows = @(Import-Csv work\lawyers-download-status.csv)
$latestRun = $rows[-1].RunId
$rows | Where-Object { $_.RunId -eq $latestRun -and $_.Status -eq 'FAILED' } |
    Export-Csv work\lawyers-pending.csv -NoTypeInformation
```

The CSVs contain original document URLs; limit access to migration operators.

It never encrypts a path and never updates the database.

```bat
run-download.bat config\document-downloader-multi.properties
```

Create `config/document-downloader-multi.properties` from `config/document-downloader.properties.example`; do not overwrite an existing production config. Set one `jdbc.url`, `jdbc.user`, and `jdbc.password` for the shared database. Set `sources=lawyers,accountants,...` and configure each `source.<name>.table` and `.id.column`. Each source may also set `.filter.column`, `.filter.value`, `.work.file`, `.status.file`, and `.failed.file`. The older single-source properties remain supported when `sources` is absent.

## 2. DocumentPathEncryptor

`DocumentPathEncryptor.jar` only encrypts paths and updates `DocUrl`. It processes the configured tables one after another, independently querying the shared database; it does not read the downloader CSVs and never connects to SharePoint.

For each legacy row it:

1. Resolves the expected already-downloaded file below `output.dir` from the original URL path.
2. Requires that file to exist, remain below the root, and be non-empty.
3. Encrypts its application-relative path with AES-256-GCM as `enc:v1:<base64url>`.
4. Guarded-updates `DocUrl` only when its value still equals the legacy URL read by the utility.

Set `DOCUMENT_STORAGE_KEY` to the same Base64-encoded 256-bit AES key used by LawyersIns and AccountantIns, then run:

Generate that key once with `powershell -File New-DocumentStorageKey.ps1`, save it securely, and manually set `DOCUMENT_STORAGE_KEY` to that value for LawyersIns, AccountantIns, and the encryptor. Do not generate a replacement after encrypting document paths; the old references require the original key.

```bat
run-encrypt-paths.bat config\document-path-encryptor.properties
```

Create `config/document-path-encryptor.properties` from `config/document-path-encryptor.properties.example`. Use the same `sources`, table names, ID columns, shared `jdbc.url`, and per-source filters as the downloader. The old single-table properties still work when `sources` is absent.

Rows already containing an `enc:v1:` reference or an older supported UUID are skipped.

## Independent restore replay

After restoring a database backup, rerun only `DocumentPathEncryptor`. It derives paths from the restored legacy URLs and the existing filesystem, so the earlier downloader CSV is not required. A fresh AES-GCM nonce may create a different encrypted token for the same path; both tokens resolve to the same file.

## Selection rules

Each source selects all legacy-URL rows in its configured table. To select a subset, set an exact-match criterion for that source, for example:

```properties
source.lawyers.filter.column=DocFileName
source.lawyers.filter.value=document.pdf
```

Set both properties or neither. The column name is validated as a SQL identifier;
the value is bound as a query parameter. To encrypt only that subset, put the
same per-source criterion in the encryptor configuration. Confirm the selected column exists
on the configured archive table.

Each source represents one table in the shared database. Both utilities use the same four-source list, but run independently.

Set `output.dir=D:/ProtexureDocuments` in both configs. The first URL path segment after the host determines the document folder; no `lawyers.docs.folder` or `accountants.docs.folder` setting is needed. For example, `http://192.168.100.119:9090/LawyersDocs/QN-0092188/file.pdf` maps to `D:/ProtexureDocuments/LawyersDocs/QN-0092188/file.pdf`. Both download and encryption derive the same path.

Use `.id.column=DocumentID` for the two archive tables and brokerage; use `.id.column=FormDocumentKey` for `EstimateFormDocumentArchive`. `DocumentDetail` and `SingedDocument` have no `DocUrl` column and are not processed. Confirm the consuming application can resolve encrypted references for estimate-form documents before running its encryptor against that table.

## Database and storage requirements

No new table or column is required. The existing `DocUrl` stores the encrypted reference. Confirm it is wide enough because AES-GCM plus Base64 makes the value longer than the relative path.

The document bytes remain on the filesystem; the database stores no BLOB. Protect and back up the document root and `DOCUMENT_STORAGE_KEY` as production data. The key must remain identical in both applications and the encryptor.

## Build and test

```bat
test.bat
build.bat
```

Build output:

```text
dist/DocumentArchiveDownloader.jar
dist/DocumentPathEncryptor.jar
```

Neither utility has a runtime dependency on `document-storage-service`.
