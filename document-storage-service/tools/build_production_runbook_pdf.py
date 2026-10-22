from pathlib import Path
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.enums import TA_CENTER, TA_LEFT
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.pdfbase import pdfmetrics
from reportlab.platypus import (
    KeepTogether,
    LongTable,
    PageBreak,
    Paragraph,
    SimpleDocTemplate,
    Spacer,
    Table,
    TableStyle,
)


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "output" / "pdf" / "Document_Storage_Production_Deployment_Runbook.pdf"

NAVY = colors.HexColor("#16324F")
BLUE = colors.HexColor("#1F6E9C")
TEAL = colors.HexColor("#168C8C")
GREEN = colors.HexColor("#267A4A")
AMBER = colors.HexColor("#B06B00")
RED = colors.HexColor("#A63D40")
INK = colors.HexColor("#263238")
MUTED = colors.HexColor("#5F6B73")
LIGHT_BLUE = colors.HexColor("#EAF4FA")
LIGHT_GREEN = colors.HexColor("#EAF6EF")
LIGHT_AMBER = colors.HexColor("#FFF4DD")
LIGHT_RED = colors.HexColor("#FBEAEC")
PANEL = colors.HexColor("#F4F7F9")
LINE = colors.HexColor("#D7E0E5")
WHITE = colors.white


def register_fonts():
    candidates = [
        ("SegoeUI", "C:/Windows/Fonts/segoeui.ttf"),
        ("SegoeUI-Bold", "C:/Windows/Fonts/segoeuib.ttf"),
        ("Consolas", "C:/Windows/Fonts/consola.ttf"),
    ]
    for name, path in candidates:
        if Path(path).exists():
            pdfmetrics.registerFont(TTFont(name, path))


register_fonts()
BODY_FONT = "SegoeUI" if "SegoeUI" in pdfmetrics.getRegisteredFontNames() else "Helvetica"
BOLD_FONT = "SegoeUI-Bold" if "SegoeUI-Bold" in pdfmetrics.getRegisteredFontNames() else "Helvetica-Bold"
MONO_FONT = "Consolas" if "Consolas" in pdfmetrics.getRegisteredFontNames() else "Courier"


styles = getSampleStyleSheet()
styles.add(ParagraphStyle(
    name="RunTitle", fontName=BOLD_FONT, fontSize=27, leading=32,
    textColor=WHITE, alignment=TA_LEFT, spaceAfter=10,
))
styles.add(ParagraphStyle(
    name="RunSubtitle", fontName=BODY_FONT, fontSize=12, leading=17,
    textColor=colors.HexColor("#D8EAF4"), spaceAfter=8,
))
styles.add(ParagraphStyle(
    name="Section", fontName=BOLD_FONT, fontSize=17, leading=21,
    textColor=NAVY, spaceBefore=5, spaceAfter=9, keepWithNext=True,
))
styles.add(ParagraphStyle(
    name="Subsection", fontName=BOLD_FONT, fontSize=11.5, leading=15,
    textColor=BLUE, spaceBefore=9, spaceAfter=5, keepWithNext=True,
))
styles.add(ParagraphStyle(
    name="BodyRun", fontName=BODY_FONT, fontSize=9.2, leading=13.2,
    textColor=INK, spaceAfter=6,
))
styles.add(ParagraphStyle(
    name="Small", fontName=BODY_FONT, fontSize=7.8, leading=10.5,
    textColor=MUTED, spaceAfter=4,
))
styles.add(ParagraphStyle(
    name="BulletRun", fontName=BODY_FONT, fontSize=9, leading=12.7,
    textColor=INK, leftIndent=13, firstLineIndent=-9, bulletIndent=1,
    spaceAfter=4,
))
styles.add(ParagraphStyle(
    name="CheckRun", fontName=BODY_FONT, fontSize=8.8, leading=12.3,
    textColor=INK, leftIndent=17, firstLineIndent=-14, spaceAfter=3,
))
styles.add(ParagraphStyle(
    name="TableHead", fontName=BOLD_FONT, fontSize=8, leading=10,
    textColor=WHITE, alignment=TA_LEFT,
))
styles.add(ParagraphStyle(
    name="TableCell", fontName=BODY_FONT, fontSize=7.8, leading=10.5,
    textColor=INK,
))
styles.add(ParagraphStyle(
    name="CodeRun", fontName=MONO_FONT, fontSize=7.1, leading=9.4,
    textColor=colors.HexColor("#1D2A33"), splitLongWords=True,
))
styles.add(ParagraphStyle(
    name="Phase", fontName=BOLD_FONT, fontSize=9.5, leading=12,
    textColor=NAVY, alignment=TA_CENTER,
))
styles.add(ParagraphStyle(
    name="Ref", fontName=BODY_FONT, fontSize=7.5, leading=10,
    textColor=MUTED, leftIndent=10, firstLineIndent=-10, spaceAfter=4,
))


def P(text, style="BodyRun"):
    return Paragraph(text, styles[style])


def bullet(text):
    return Paragraph("- " + text, styles["BulletRun"])


def check(text):
    return Paragraph("[ ] " + text, styles["CheckRun"])


def section(number, title):
    return Paragraph(f"{number}. {escape(title)}", styles["Section"])


def subsection(title):
    return Paragraph(escape(title), styles["Subsection"])


def callout(title, text, kind="info"):
    palette = {
        "info": (BLUE, LIGHT_BLUE),
        "good": (GREEN, LIGHT_GREEN),
        "warn": (AMBER, LIGHT_AMBER),
        "stop": (RED, LIGHT_RED),
    }
    accent, background = palette[kind]
    content = Paragraph(
        f'<font name="{BOLD_FONT}" color="{accent.hexval()}">{escape(title)}</font><br/>{text}',
        styles["BodyRun"],
    )
    table = Table([["", content]], colWidths=[3 * mm, 164 * mm])
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), background),
        ("BACKGROUND", (0, 0), (0, 0), accent),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LEFTPADDING", (1, 0), (1, 0), 9),
        ("RIGHTPADDING", (1, 0), (1, 0), 9),
        ("TOPPADDING", (0, 0), (-1, -1), 8),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 7),
        ("BOX", (0, 0), (-1, -1), 0.4, accent),
    ]))
    return KeepTogether([table, Spacer(1, 6)])


def code_block(text):
    lines = [escape(line) if line else "&nbsp;" for line in text.strip("\n").splitlines()]
    content = Paragraph("<br/>".join(lines), styles["CodeRun"])
    table = Table([[content]], colWidths=[167 * mm])
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), PANEL),
        ("BOX", (0, 0), (-1, -1), 0.5, LINE),
        ("LEFTPADDING", (0, 0), (-1, -1), 9),
        ("RIGHTPADDING", (0, 0), (-1, -1), 9),
        ("TOPPADDING", (0, 0), (-1, -1), 8),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 8),
    ]))
    return KeepTogether([table, Spacer(1, 6)])


def data_table(headers, rows, widths, header_color=NAVY):
    data = [[P(escape(h), "TableHead") for h in headers]]
    for row in rows:
        data.append([P(str(cell), "TableCell") for cell in row])
    table = LongTable(data, colWidths=widths, repeatRows=1, hAlign="LEFT")
    table.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, 0), header_color),
        ("ROWBACKGROUNDS", (0, 1), (-1, -1), [WHITE, colors.HexColor("#F7F9FA")]),
        ("GRID", (0, 0), (-1, -1), 0.35, LINE),
        ("VALIGN", (0, 0), (-1, -1), "TOP"),
        ("LEFTPADDING", (0, 0), (-1, -1), 6),
        ("RIGHTPADDING", (0, 0), (-1, -1), 6),
        ("TOPPADDING", (0, 0), (-1, -1), 5),
        ("BOTTOMPADDING", (0, 0), (-1, -1), 5),
    ]))
    return table


def page_header_footer(canvas, doc):
    canvas.saveState()
    width, height = A4
    page_number = canvas.getPageNumber()
    if page_number > 1:
        canvas.setFillColor(NAVY)
        canvas.rect(0, height - 13 * mm, width, 13 * mm, fill=1, stroke=0)
        canvas.setFont(BOLD_FONT, 8)
        canvas.setFillColor(WHITE)
        canvas.drawString(21 * mm, height - 8.3 * mm, "DOCUMENT STORAGE - PRODUCTION RUNBOOK")
        canvas.setFont(BODY_FONT, 7.2)
        canvas.setFillColor(colors.HexColor("#D8EAF4"))
        canvas.drawRightString(width - 21 * mm, height - 8.3 * mm, "LawyersIns | AccountantIns | Migration")
    canvas.setStrokeColor(LINE)
    canvas.line(21 * mm, 14 * mm, width - 21 * mm, 14 * mm)
    canvas.setFont(BODY_FONT, 7)
    canvas.setFillColor(MUTED)
    canvas.drawString(21 * mm, 9.5 * mm, "Controlled deployment guide - validate values for your environment")
    canvas.drawRightString(width - 21 * mm, 9.5 * mm, f"Page {page_number}")
    canvas.restoreState()


def cover(story):
    banner = Table([[
        P("PRODUCTION DEPLOYMENT<br/>AND MIGRATION RUNBOOK", "RunTitle"),
        P("Document Storage Service<br/>LawyersIns and AccountantIns", "RunSubtitle"),
    ]], colWidths=[105 * mm, 62 * mm], rowHeights=[66 * mm])
    banner.setStyle(TableStyle([
        ("BACKGROUND", (0, 0), (-1, -1), NAVY),
        ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
        ("LEFTPADDING", (0, 0), (0, 0), 14),
        ("LEFTPADDING", (1, 0), (1, 0), 8),
        ("RIGHTPADDING", (0, 0), (-1, -1), 12),
        ("LINEBEFORE", (1, 0), (1, 0), 1, TEAL),
    ]))
    story.extend([
        Spacer(1, 15 * mm), banner, Spacer(1, 12 * mm),
        P("Purpose", "Subsection"),
        P("A practical, ordered checklist for securely deploying the standalone document service, integrating both applications, migrating legacy SharePoint documents, validating the cutover, and operating the service after go-live."),
        Spacer(1, 5 * mm),
        data_table(
            ["Document control", "Value"],
            [
                ("Version", "1.0"),
                ("Prepared", "12 August 2026"),
                ("Scope", "Document Storage Service, independent SharePoint migration utility, LawyersIns, AccountantIns"),
                ("Audience", "Application developers, DBA, infrastructure, security, operations, release manager"),
                ("Change class", "Database schema, service deployment, application integration, one-time migration"),
            ],
            [42 * mm, 125 * mm],
        ),
        Spacer(1, 7 * mm),
        callout(
            "Go-live rule",
            "Do not begin production migration until every item marked <b>GO-LIVE BLOCKER</b> is resolved, backups have been restored successfully in a test environment, and the real archive primary-key columns are confirmed.",
            "stop",
        ),
        Spacer(1, 5 * mm),
        P("Runbook map", "Subsection"),
        data_table(
            ["Phase", "Outcome"],
            [
                ("1 - Decide", "Confirm topology, keys, security and business controls"),
                ("2 - Prepare", "Patch runtime, create databases, service account, storage and TLS"),
                ("3 - Deploy", "Configure and start the document service"),
                ("4 - Integrate", "Connect LawyersIns and AccountantIns"),
                ("5 - Migrate", "Export stable row IDs and write UUIDs back safely"),
                ("6 - Validate", "Complete acceptance, security and recovery tests"),
                ("7 - Operate", "Monitor, back up, rotate secrets and reconcile"),
            ],
            [35 * mm, 132 * mm],
            header_color=TEAL,
        ),
        Spacer(1, 7 * mm),
        callout(
            "How to use this runbook",
            "Assign an owner and evidence location for every checklist item. Execute the phases in order, record deviations through change control, and keep the completed copy with release and recovery records.",
            "info",
        ),
        P("Required sign-offs", "Subsection"),
        data_table(
            ["Role", "Approval focus"],
            [
                ("Application owners", "Authorization, upload/download behavior and business validation"),
                ("DBA", "Schema, keys, permissions, backup and reconciliation"),
                ("Infrastructure", "Host, service account, TLS, proxy, firewall and monitoring"),
                ("Security/compliance", "Secrets, audit, malware, retention and incident controls"),
                ("Release manager", "Evidence, cutover window, rollback owner and final go/no-go"),
            ],
            [48 * mm, 119 * mm],
        ),
        PageBreak(),
    ])


def build_story():
    story = []
    cover(story)

    story.extend([
        section("1", "Production readiness decisions"),
        callout(
            "GO-LIVE BLOCKERS",
            "Confirm the real primary key for both archive tables; whether both tables are reachable through one database connection; maximum document size; allowed file types; retention/deletion policy; download-audit requirements; and malware-scanning requirements.",
            "stop",
        ),
        subsection("Required decisions and owners"),
        data_table(
            ["Decision", "Required answer", "Owner"],
            [
                ("Lawyers table key", "Stable unique column for dbo.DocumentArchiveLW", "LawyersIns developer + DBA"),
                ("Accountant table key", "Stable unique column for dbo.DocumentArchive", "AccountantIns developer + DBA"),
                ("Database topology", "One shared DB, cross-database access, or separate DB connections", "DBA"),
                ("Service topology", "Same host/loopback or private HTTPS endpoint", "Infrastructure"),
                ("Document policy", "Allowed types, size, retention, deletion and legal hold", "Business + security"),
                ("Security controls", "Malware scan, audit, key rotation and incident response", "Security"),
                ("Recovery objectives", "RPO, RTO, backup frequency and restore-test cadence", "Operations"),
            ],
            [45 * mm, 82 * mm, 40 * mm],
        ),
        Spacer(1, 6),
        subsection("Current implementation assumptions"),
        bullet("The storage service owns physical paths, UUID filenames, SHA-256 hashes and file sizes in <b>DocumentStore</b>."),
        bullet("The application archive rows remain the business records and store only <b>StorageDocumentId</b>."),
        bullet("The independent archive-downloader utility currently uses one JDBC connection for both archive tables."),
        bullet("The service supports one shared, long-lived API key; it does not yet support independent keys per application."),
        bullet("Rate limiting and TLS termination are expected to be provided by the host or reverse proxy."),
        PageBreak(),

        section("2", "Runtime, driver and release preparation"),
        subsection("2.1 Supported runtime"),
        P("Use a currently patched, supported Java runtime approved by your organization. The development machine used Java 8u221, which should not be copied unchanged into production. If Java 8 compatibility must be retained, use a supported and regularly patched distribution."),
        subsection("2.2 Replace legacy jTDS"),
        P("Replace jTDS 1.2.2 with the current Microsoft JDBC Driver for SQL Server. Use the artifact matching the deployed Java runtime. Configure encrypted SQL Server connections with certificate validation."),
        code_block("""
jdbc.driver=com.microsoft.sqlserver.jdbc.SQLServerDriver
jdbc.url=jdbc:sqlserver://SQL01:1433;\\
  databaseName=DocumentDB;\\
  encrypt=true;\\
  trustServerCertificate=false
jdbc.user=document_service
jdbc.password=<secret supplied at deployment>
"""),
        callout("Certificate requirement", "Install a SQL Server certificate trusted by the JVM or configure an approved trust store. Do not use <b>trustServerCertificate=true</b> in production.", "warn"),
        subsection("2.3 Build and package"),
        check("Build and test Document Storage Service using test.bat and build.bat."),
        check("Build and release any CSV export utility independently, if one is used."),
        check("Record SHA-256 hashes for all production JAR files."),
        check("Store binaries and configuration templates in the approved release repository."),
        check("Do not package local .properties files containing passwords or API keys."),
        check("Document Java distribution, exact runtime version, JDBC driver version and license approval."),
        PageBreak(),

        section("3", "Database preparation"),
        subsection("3.1 Apply schema scripts"),
        P("Run schema changes through the normal DBA change process. Take database backups before changes and retain the execution output."),
        code_block("""
-- Storage metadata database
sql/DocumentStore.sql

-- Audit database: accinsurancedb_audit
sql/DocumentDownloadAudit.sql

-- Application database(s), supplied with the independent archive-downloader utility
archive-downloader/sql/ArchiveTables.sql
"""),
        subsection("3.2 Validate the result"),
        code_block("""
SELECT COL_LENGTH('dbo.DocumentArchive', 'StorageDocumentId') AS AccountantColumn;
SELECT COL_LENGTH('dbo.DocumentArchiveLW', 'StorageDocumentId') AS LawyersColumn;
SELECT TOP 1 DocumentId FROM dbo.DocumentStore;
SELECT TOP 1 AuditId FROM accinsurancedb_audit.dbo.DocumentDownload_audit;
"""),
        subsection("3.3 Least-privilege database accounts"),
        data_table(
            ["Identity", "Minimum permissions"],
            [
                ("Schema deployment account", "Temporary DDL rights needed to run the approved scripts"),
                ("Storage service", "Connect plus SELECT/INSERT on dbo.DocumentStore only"),
                ("Downloader export", "SELECT on DocumentArchive and DocumentArchiveLW only"),
                ("Archive downloader/migrator", "SELECT plus UPDATE of StorageDocumentId on both archive tables"),
                ("Application accounts", "Existing archive permissions plus read/write StorageDocumentId as required"),
            ],
            [46 * mm, 121 * mm],
        ),
        callout("Do not delete legacy data", "Keep existing DocUrl values throughout migration and the agreed rollback window. StorageDocumentId remains nullable until migration and business validation are complete.", "warn"),
        PageBreak(),

        section("4", "Storage host and network security"),
        subsection("4.1 Service account and filesystem"),
        check("Create a dedicated non-interactive operating-system service account."),
        check("Create a storage root outside Tomcat, IIS and every web-accessible directory."),
        check("Use an encrypted volume and ensure uploaded files cannot be executed."),
        check("Grant filesystem access only to the service account, approved administrators and backup operators."),
        check("Set disk-space warning and critical thresholds below full capacity."),
        code_block("""
Example secure root:
E:/ProtexureSecureDocuments
"""),
        subsection("4.2 Network models"),
        data_table(
            ["Model", "Required configuration"],
            [
                ("Same host", "bind.host=127.0.0.1; allow.insecure.remote.bind=false; applications use http://127.0.0.1:8787"),
                ("Different hosts", "Private HTTPS reverse proxy with trusted certificate; firewall allowlist; backend bound only as required"),
            ],
            [42 * mm, 125 * mm],
        ),
        subsection("4.3 Reverse proxy controls"),
        check("Permit traffic only from LawyersIns, AccountantIns, migration host and monitoring."),
        check("Set request-body limit equal to or lower than max.upload.bytes."),
        check("Set connect, request-header, upload and idle timeouts."),
        check("Apply rate and concurrent-connection limits."),
        check("Do not log X-Document-Api-Key or document bodies."),
        check("Do not expose /documents directly to browsers or the public internet."),
        PageBreak(),

        section("5", "Deploy and configure the storage service"),
        subsection("5.1 Generate the local configuration"),
        P("Run <b>run.bat</b> once. It creates the ignored local configuration and generates a cryptographically random 256-bit API key. Edit the file, then run it again to start the service."),
        code_block("""
config/document-storage.properties
"""),
        subsection("5.2 Recommended production settings"),
        code_block("""
bind.host=127.0.0.1
allow.insecure.remote.bind=false
port=8787
thread.count=8
max.upload.bytes=104857600

api.key=<generated 32-byte key; preserve trailing equals signs>
secure.document.root=E:/ProtexureSecureDocuments
document.categories=LawyersDocs,AccountantDocs
default.source.table=DocumentUpload

jdbc.driver=com.microsoft.sqlserver.jdbc.SQLServerDriver
jdbc.url=jdbc:sqlserver://SQL01:1433;databaseName=DocumentDB;encrypt=true;trustServerCertificate=false
jdbc.user=document_service
jdbc.password=<secret>
jdbc.query.timeout.seconds=30
verify.database.on.start=true
"""),
        callout("Secret handling", "Protect configuration files with service-account-only permissions. Prefer injecting secrets from the organization's approved secret manager. Never commit live .properties files or send keys through email or tickets.", "warn"),
        subsection("5.3 Install as a managed service"),
        check("Use Windows Service Manager or the approved service wrapper; do not rely on an interactive command window."),
        check("Set automatic startup and controlled restart behavior."),
        check("Send stdout/stderr to retained, access-controlled logs."),
        check("Run GET /health and confirm HTTP 200 with code READY."),
        check("Reboot the host during staging and verify automatic recovery."),
        PageBreak(),

        section("6", "Integrate LawyersIns and AccountantIns"),
        subsection("6.1 Application configuration"),
        code_block("""
document.storage.url=https://documents.internal.example
document.storage.api.key=<same key as the service>
document.storage.connect.timeout.millis=30000
document.storage.read.timeout.millis=120000
"""),
        P("When the service is strictly loopback-only, use http://127.0.0.1:8787. Remote clients must use HTTPS; the Java client rejects non-loopback plain HTTP."),
        subsection("6.2 Upload sequence"),
        data_table(
            ["Step", "Application responsibility"],
            [
                ("1", "Authenticate the user and authorize adding a document to the quote/account"),
                ("2", "Stream the upload through DocumentStorageClient; never buffer large files in memory"),
                ("3", "Require HTTP 201 and capture documentId plus correlationId"),
                ("4", "Write documentId to the exact archive row's StorageDocumentId"),
                ("5", "Log archive key, quote number, documentId, correlationId and outcome; never log the API key or bytes"),
            ],
            [17 * mm, 150 * mm],
            header_color=TEAL,
        ),
        subsection("6.3 Download sequence"),
        data_table(
            ["Condition", "Behavior"],
            [
                ("StorageDocumentId present", "Authorize the logged-in user against the archive row, then download by UUID and owner/quote"),
                ("StorageDocumentId null; DocUrl present", "Use the legacy SharePoint fallback only during the migration window"),
                ("Both values null", "Return a controlled missing-document response and open reconciliation if unexpected"),
            ],
            [55 * mm, 112 * mm],
        ),
        callout("Authorization boundary", "The API key authenticates the calling application, not the end user. LawyersIns and AccountantIns must authorize the logged-in user before every service call.", "stop"),
        PageBreak(),

        section("7", "Migrate legacy documents"),
        subsection("7.1 Configure the exporter"),
        P("Set the real stable primary-key columns. Use export-only mode so the utility creates the migration CSV without downloading a second local copy of every file."),
        code_block("""
db.schema=dbo
lawyers.id.column=<real DocumentArchiveLW primary key>
accountants.id.column=<real DocumentArchive primary key>
work.file=work/document-download-list.csv
refresh.work.file=true
export.only=true
"""),
        subsection("7.2 Export and inspect"),
        check("Take backups of both application databases."),
        check("Place a validated TableName,RowId,DocUrl CSV at the configured local work.file path."),
        check("Verify the first CSV line is exactly TableName,RowId,DocUrl."),
        check("Confirm sample RowId values match real rows in both tables."),
        check("Protect the CSV because it contains source document URLs and record identifiers."),
        subsection("7.3 Configure and execute migration"),
        P("Configure and run the independently deployed archive-downloader utility. Supply source JDBC access, stable key columns, the storage-service URL and API key. Run one migration process at a time."),
        data_table(
            ["Result", "Meaning and action"],
            [
                ("SUCCESS", "File uploaded and exactly one source row updated with StorageDocumentId"),
                ("SKIPPED", "Source row already contains a valid UUID; no upload performed"),
                ("FAILED before upload", "Correct source data/configuration and rerun"),
                ("Uploaded but updated 0 rows", "Do not blindly retry; reconcile the logged documentId and source row first"),
            ],
            [43 * mm, 124 * mm],
        ),
        subsection("7.4 Migration order"),
        check("Pilot a small, approved sample from both applications."),
        check("Validate downloads and owner isolation with business users."),
        check("Record eligible, succeeded, skipped and failed counts."),
        check("Bulk migrate in a controlled window with disk and error monitoring."),
        check("Rerun documented failures only after correcting their cause."),
        check("Retain DocUrl and fallback behavior through the rollback period."),
        PageBreak(),

        section("8", "Acceptance and security testing"),
        subsection("8.1 Minimum release tests"),
        data_table(
            ["Test", "Expected result"],
            [
                ("Lawyers upload", "HTTP 201; DocumentArchiveLW.StorageDocumentId populated"),
                ("Accountant upload", "HTTP 201; DocumentArchive.StorageDocumentId populated"),
                ("Authorized download", "Original bytes and filename returned"),
                ("Wrong owner/quote", "HTTP 403; no document bytes exposed"),
                ("Missing/wrong API key", "HTTP 401"),
                ("Unknown UUID", "HTTP 404 without filesystem-path disclosure"),
                ("Oversized upload", "HTTP 413 and understandable user message"),
                ("Invalid metadata/filename", "HTTP 400; no file remains"),
                ("Legacy fallback", "Null StorageDocumentId still uses DocUrl during transition"),
                ("Migration rerun", "Completed rows are skipped; no duplicate upload"),
                ("Service restart", "Previously stored documents remain downloadable"),
                ("Database unavailable", "/health returns 503; alert fires"),
            ],
            [55 * mm, 112 * mm],
        ),
        subsection("8.2 Security tests"),
        check("Attempt cross-quote downloads from both applications."),
        check("Verify the API key never appears in browser responses, access logs or error logs."),
        check("Verify remote plain HTTP is rejected by clients."),
        check("Verify reverse proxy limits large requests and slow connections."),
        check("Verify storage files cannot be served directly or executed."),
        check("Scan a safe test artifact through the approved malware-scanning path, if required."),
        PageBreak(),

        section("9", "Monitoring, backup and recovery"),
        subsection("9.1 Monitoring"),
        data_table(
            ["Signal", "Recommended action"],
            [
                ("/health", "Check every 30-60 seconds; alert on repeated 503 or connection failure"),
                ("HTTP results", "Trend 401, 403, 413, 500 and 503 separately"),
                ("Latency", "Alert on sustained upload/download duration increase"),
                ("Disk", "Alert before capacity can be exhausted by maximum-size uploads"),
                ("Process", "Alert on unexpected exit or repeated restart"),
                ("Migration", "Review failure log and reconcile uploaded-but-unlinked UUIDs"),
            ],
            [43 * mm, 124 * mm],
        ),
        subsection("9.2 Backup as one recovery unit"),
        P("Back up the secure file root and DocumentStore to a mutually consistent recovery point. Also back up application archive tables containing StorageDocumentId. Preserve filesystem ACLs."),
        check("Define RPO and RTO."),
        check("Schedule database and filesystem backups accordingly."),
        check("Encrypt backup media and control access."),
        check("Restore into an isolated environment on a regular schedule."),
        check("Prove recovery by downloading sampled UUIDs through the API, not by opening files directly."),
        subsection("9.3 Secret rotation"),
        P("The current service accepts one key, so rotation requires a coordinated deployment: stop or isolate writes, update the service key and every authorized client, restart, validate, then revoke the old configuration copies."),
        PageBreak(),

        section("10", "Cutover and rollback"),
        subsection("10.1 Go-live approval checklist"),
        check("All production-readiness decisions in Section 1 are resolved."),
        check("Supported Java and Microsoft JDBC driver are installed and recorded."),
        check("TLS certificates validate for service and database connections."),
        check("Least-privilege accounts and secret-file permissions are verified."),
        check("Application integration and cross-owner security tests pass."),
        check("Pilot migration reconciles exactly: eligible = succeeded + skipped + documented failures."),
        check("Backup restore test succeeds."),
        check("Monitoring, incident contacts and rollback owner are active."),
        check("Business owners approve sampled lawyer and accountant documents."),
        subsection("10.2 Cutover"),
        data_table(
            ["Order", "Action"],
            [
                ("1", "Freeze or coordinate legacy document writes for the cutover window"),
                ("2", "Take final backups and export a fresh unmigrated-row CSV"),
                ("3", "Run final migration and reconcile counts"),
                ("4", "Enable new upload flow in both applications"),
                ("5", "Validate uploads/downloads and monitor errors closely"),
                ("6", "Keep DocUrl fallback enabled for the approved rollback period"),
            ],
            [18 * mm, 149 * mm],
            header_color=TEAL,
        ),
        subsection("10.3 Rollback"),
        bullet("Disable new storage-service writes in LawyersIns and AccountantIns."),
        bullet("Restore legacy behavior for rows that still have valid DocUrl values."),
        bullet("Do not delete newly stored files or UUIDs during incident response; preserve them for reconciliation."),
        bullet("Restore DocumentStore and the secure file root together if recovery is required."),
        bullet("Document every uploaded-but-unlinked UUID before any rerun."),
        PageBreak(),

        section("11", "Known gaps requiring acceptance or follow-up"),
        data_table(
            ["Gap", "Production impact / required decision"],
            [
                ("Download audit not implemented", "accinsurancedb_audit.dbo.DocumentDownload_audit exists, but service code does not write it. Implement if compliance requires access history."),
                ("No delete/retention API", "Define controlled deletion, legal hold and retention before removing any document."),
                ("No built-in malware scanner", "Add an approved quarantine/scan workflow if uploads are not fully trusted."),
                ("One shared API key", "Accept coordinated rotation risk or add per-application keys and overlap rotation."),
                ("No built-in rate limiting", "Enforce at reverse proxy/firewall."),
                ("One migration DB connection", "Change the archive-downloader configuration if the two archive tables cannot be reached through one connection."),
                ("No distributed migration lock", "Run exactly one migration instance at a time."),
            ],
            [52 * mm, 115 * mm],
        ),
        callout("Production status", "The software can proceed to staging after environment-specific values are supplied. Production approval should remain blocked until the organization explicitly resolves or accepts the gaps above.", "warn"),
        subsection("Reference links"),
        Paragraph('- <link href="https://learn.microsoft.com/en-us/sql/connect/jdbc/download-microsoft-jdbc-driver-for-sql-server">Microsoft JDBC Driver for SQL Server - download and Java compatibility</link>', styles["Ref"]),
        Paragraph('- <link href="https://learn.microsoft.com/en-us/sql/connect/jdbc/understanding-ssl-support?view=sql-server-ver17">Microsoft JDBC encryption and certificate validation</link>', styles["Ref"]),
        Paragraph('- <link href="https://cheatsheetseries.owasp.org/cheatsheets/File_Upload_Cheat_Sheet.html">OWASP File Upload Cheat Sheet</link>', styles["Ref"]),
        Paragraph('- <link href="https://cheatsheetseries.owasp.org/cheatsheets/Secrets_Management_Cheat_Sheet.html">OWASP Secrets Management Cheat Sheet</link>', styles["Ref"]),
        Paragraph('- <link href="https://csrc.nist.gov/pubs/sp/800/34/r1/upd1/final">NIST SP 800-34 contingency planning and recovery testing</link>', styles["Ref"]),
        Paragraph('- <link href="https://www.oracle.com/java/technologies/java-se-support-roadmap.html">Oracle Java SE Support Roadmap</link>', styles["Ref"]),
        Spacer(1, 8),
        P("End of runbook", "Small"),
    ])
    return story


def main():
    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    doc = SimpleDocTemplate(
        str(OUTPUT), pagesize=A4,
        rightMargin=21 * mm, leftMargin=21 * mm,
        topMargin=19 * mm, bottomMargin=20 * mm,
        title="Document Storage Production Deployment and Migration Runbook",
        author="Protexure Engineering",
        subject="Production deployment, application integration and legacy document migration",
    )
    doc.build(build_story(), onFirstPage=page_header_footer, onLaterPages=page_header_footer)
    print(OUTPUT)


if __name__ == "__main__":
    main()
