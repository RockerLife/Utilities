# DocumentArchiveDownloaderUtility

Java 1.8 utility to read `DocUrl` values from `DocumentArchiveLW` and `DocumentArchive`, download each URL, and save the document hierarchy under a local drive.

The batch job first exports the database rows to a local CSV work file, then closes the database connection and downloads from that file.

## Files

- `src/com/mcgowan/utilities/documentarchive/DocumentArchiveDownloader.java` - Java 1.8 source file.
- `config/document-downloader.properties.example` - copy this to `config/document-downloader.properties` and update the database/output settings.
- `lib/` - runtime jars used by the batch job. Currently includes `jtds-1.2.2.jar`.
- `run-download.bat` - main batch job. It is location independent and writes to `logs/document-downloader.log`.
- `build.bat` - rebuilds `dist/DocumentArchiveDownloaderUtility.jar` only when source code changes.
- `clean-generated.bat` - removes generated `bin` and `build` folders.
- `.project` and `.classpath` - Eclipse Java project files.

## Eclipse Setup

1. Import this folder in Eclipse using `File > Import > Existing Projects into Workspace`.
2. Copy `config/document-downloader.properties.example` to `config/document-downloader.properties`.
3. Update the JDBC settings and `output.dir`.
4. The jTDS driver jar is already under `lib` and included in `.classpath`.

## Batch Job

Use this file for normal execution:

```bat
run-download.bat
```

The batch file uses its own folder as the app folder, so it does not depend on the current command prompt folder or Task Scheduler's `Start in` value.

Minimum runtime files/folders:

```text
run-download.bat
dist/DocumentArchiveDownloaderUtility.jar
config/document-downloader.properties
lib/jtds-1.2.2.jar
```

Each run creates or refreshes:

```text
work/document-download-list.csv
```

Set `refresh.work.file=false` to reuse the same work file for a rerun without querying the database again.

For Windows Task Scheduler, use only:

```bat
Program/script: D:\Eclipse_Workspace_Practice\DocumentArchiveDownloaderUtility\run-download.bat
```

The `Start in` field can be blank because `run-download.bat` changes to its own folder automatically.

## Build Jar

Use this only when source code changes:

```bat
build.bat
```

It compiles Java 1.8 classes and exports:

```text
dist/DocumentArchiveDownloaderUtility.jar
```

## Logs

Each run writes detailed progress to:

```text
logs/document-downloader.log
logs/document-downloader-error.log
```

The log includes:

- job start/end and total duration
- database export into `work/document-download-list.csv`
- each table start/end with counts
- each document URL, destination path, HTTP status, downloaded bytes, and duration
- progress summaries every `log.progress.interval` URLs
- full Java stack traces for failed URLs in the separate error log

Change progress frequency in `config/document-downloader.properties`:

```properties
work.file=work/document-download-list.csv
refresh.work.file=true
log.progress.interval=25
error.log.file=logs/document-downloader-error.log
```

## Output Hierarchy

Documents are saved by document type and quote number.
The quote number is parsed from the `DocUrl` path, not from a separate database column.

Rows from `DocumentArchiveLW` are saved under:

```text
output.dir/LawyersDocs/<QuoteNumber>/<file name from URL>
```

Rows from `DocumentArchive` are saved under:

```text
output.dir/AccountantDocs/<QuoteNumber>/<file name from URL>
```

Example:

```text
D:/ProtexureDocuments/LawyersDocs/LQ12345/file.pdf
D:/ProtexureDocuments/AccountantDocs/AQ12345/file.pdf
```

These folder names are controlled in `config/document-downloader.properties`:

```properties
lawyers.docs.folder=LawyersDocs
accountants.docs.folder=AccountantDocs
```
