from pathlib import Path
from datetime import date

from docx import Document
from docx.enum.section import WD_SECTION
from docx.enum.table import WD_CELL_VERTICAL_ALIGNMENT
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_BREAK, WD_LINE_SPACING
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.shared import Inches, Pt, RGBColor


ROOT = Path(__file__).resolve().parents[1]
OUTPUT = ROOT / "docs" / "Lawyers_Accountants_Document_Storage_Integration_Guide.docx"

BLUE = "2E74B5"
DARK_BLUE = "1F4D78"
NAVY = "203748"
MUTED = "667085"
LIGHT_BLUE = "E8EEF5"
LIGHT_GRAY = "F4F6F9"
GREEN = "EAF5EE"
AMBER = "FFF4CE"
RED = "FCE8E6"
WHITE = "FFFFFF"
BLACK = "000000"


def rgb(value):
    return RGBColor.from_string(value)


def set_cell_shading(cell, fill):
    tc_pr = cell._tc.get_or_add_tcPr()
    shd = tc_pr.find(qn("w:shd"))
    if shd is None:
        shd = OxmlElement("w:shd")
        tc_pr.append(shd)
    shd.set(qn("w:fill"), fill)


def set_cell_margins(table, top=80, bottom=80, start=120, end=120):
    tbl_pr = table._tbl.tblPr
    margins = tbl_pr.find(qn("w:tblCellMar"))
    if margins is None:
        margins = OxmlElement("w:tblCellMar")
        tbl_pr.append(margins)
    for tag, value in (("top", top), ("bottom", bottom), ("start", start), ("end", end)):
        node = margins.find(qn("w:" + tag))
        if node is None:
            node = OxmlElement("w:" + tag)
            margins.append(node)
        node.set(qn("w:w"), str(value))
        node.set(qn("w:type"), "dxa")


def set_table_geometry(table, widths, indent=120):
    total = sum(widths)
    table.autofit = False
    tbl_pr = table._tbl.tblPr
    layout = tbl_pr.find(qn("w:tblLayout"))
    if layout is None:
        layout = OxmlElement("w:tblLayout")
        tbl_pr.append(layout)
    layout.set(qn("w:type"), "fixed")
    tbl_w = tbl_pr.find(qn("w:tblW"))
    if tbl_w is None:
        tbl_w = OxmlElement("w:tblW")
        tbl_pr.append(tbl_w)
    tbl_w.set(qn("w:w"), str(total))
    tbl_w.set(qn("w:type"), "dxa")
    tbl_ind = tbl_pr.find(qn("w:tblInd"))
    if tbl_ind is None:
        tbl_ind = OxmlElement("w:tblInd")
        tbl_pr.append(tbl_ind)
    tbl_ind.set(qn("w:w"), str(indent))
    tbl_ind.set(qn("w:type"), "dxa")

    grid = table._tbl.tblGrid
    for child in list(grid):
        grid.remove(child)
    for width in widths:
        col = OxmlElement("w:gridCol")
        col.set(qn("w:w"), str(width))
        grid.append(col)

    for row in table.rows:
        for index, cell in enumerate(row.cells):
            width = widths[min(index, len(widths) - 1)]
            tc_pr = cell._tc.get_or_add_tcPr()
            tc_w = tc_pr.find(qn("w:tcW"))
            if tc_w is None:
                tc_w = OxmlElement("w:tcW")
                tc_pr.append(tc_w)
            tc_w.set(qn("w:w"), str(width))
            tc_w.set(qn("w:type"), "dxa")
            cell.vertical_alignment = WD_CELL_VERTICAL_ALIGNMENT.CENTER
    set_cell_margins(table)


def repeat_header(row):
    tr_pr = row._tr.get_or_add_trPr()
    header = OxmlElement("w:tblHeader")
    header.set(qn("w:val"), "true")
    tr_pr.append(header)


def set_repeat_table_headers(table):
    if table.rows:
        repeat_header(table.rows[0])


def configure_numbering(document):
    numbering = document.part.numbering_part.element
    existing_abs = [int(x.get(qn("w:abstractNumId"))) for x in numbering.findall(qn("w:abstractNum"))]
    existing_num = [int(x.get(qn("w:numId"))) for x in numbering.findall(qn("w:num"))]
    next_abs = max(existing_abs or [0]) + 1
    next_num = max(existing_num or [0]) + 1

    def add_definition(num_fmt, level_text):
        nonlocal next_abs, next_num
        abstract = OxmlElement("w:abstractNum")
        abstract.set(qn("w:abstractNumId"), str(next_abs))
        multi = OxmlElement("w:multiLevelType")
        multi.set(qn("w:val"), "singleLevel")
        abstract.append(multi)
        level = OxmlElement("w:lvl")
        level.set(qn("w:ilvl"), "0")
        start = OxmlElement("w:start")
        start.set(qn("w:val"), "1")
        level.append(start)
        fmt = OxmlElement("w:numFmt")
        fmt.set(qn("w:val"), num_fmt)
        level.append(fmt)
        text = OxmlElement("w:lvlText")
        text.set(qn("w:val"), level_text)
        level.append(text)
        jc = OxmlElement("w:lvlJc")
        jc.set(qn("w:val"), "left")
        level.append(jc)
        p_pr = OxmlElement("w:pPr")
        tabs = OxmlElement("w:tabs")
        tab = OxmlElement("w:tab")
        tab.set(qn("w:val"), "num")
        tab.set(qn("w:pos"), "540")
        tabs.append(tab)
        p_pr.append(tabs)
        ind = OxmlElement("w:ind")
        ind.set(qn("w:left"), "540")
        ind.set(qn("w:hanging"), "270")
        p_pr.append(ind)
        level.append(p_pr)
        abstract.append(level)
        first_num = numbering.find(qn("w:num"))
        if first_num is None:
            numbering.append(abstract)
        else:
            numbering.insert(list(numbering).index(first_num), abstract)

        num = OxmlElement("w:num")
        num.set(qn("w:numId"), str(next_num))
        abstract_id = OxmlElement("w:abstractNumId")
        abstract_id.set(qn("w:val"), str(next_abs))
        num.append(abstract_id)
        numbering.append(num)
        result = next_num
        next_abs += 1
        next_num += 1
        return result

    return add_definition("bullet", "•"), add_definition("decimal", "%1.")


def set_num(paragraph, num_id):
    p_pr = paragraph._p.get_or_add_pPr()
    num_pr = p_pr.find(qn("w:numPr"))
    if num_pr is None:
        num_pr = OxmlElement("w:numPr")
        p_pr.append(num_pr)
    ilvl = OxmlElement("w:ilvl")
    ilvl.set(qn("w:val"), "0")
    num = OxmlElement("w:numId")
    num.set(qn("w:val"), str(num_id))
    num_pr.append(ilvl)
    num_pr.append(num)


def restart_num(document, template_num_id):
    numbering = document.part.numbering_part.element
    source = None
    for candidate in numbering.findall(qn("w:num")):
        if candidate.get(qn("w:numId")) == str(template_num_id):
            source = candidate
            break
    if source is None:
        raise ValueError("Numbering template not found: " + str(template_num_id))
    abstract_id = source.find(qn("w:abstractNumId")).get(qn("w:val"))
    ids = [int(item.get(qn("w:numId"))) for item in numbering.findall(qn("w:num"))]
    new_id = max(ids or [0]) + 1
    num = OxmlElement("w:num")
    num.set(qn("w:numId"), str(new_id))
    abstract = OxmlElement("w:abstractNumId")
    abstract.set(qn("w:val"), abstract_id)
    num.append(abstract)
    level_override = OxmlElement("w:lvlOverride")
    level_override.set(qn("w:ilvl"), "0")
    start_override = OxmlElement("w:startOverride")
    start_override.set(qn("w:val"), "1")
    level_override.append(start_override)
    num.append(level_override)
    numbering.append(num)
    return new_id


def add_field(paragraph, instruction):
    run = paragraph.add_run()
    begin = OxmlElement("w:fldChar")
    begin.set(qn("w:fldCharType"), "begin")
    instr = OxmlElement("w:instrText")
    instr.set(qn("xml:space"), "preserve")
    instr.text = instruction
    separate = OxmlElement("w:fldChar")
    separate.set(qn("w:fldCharType"), "separate")
    text = OxmlElement("w:t")
    text.text = "1"
    end = OxmlElement("w:fldChar")
    end.set(qn("w:fldCharType"), "end")
    run._r.extend([begin, instr, separate, text, end])
    return run


def set_style_font(style, name, size, color=BLACK, bold=False):
    style.font.name = name
    style.font.size = Pt(size)
    style.font.color.rgb = rgb(color)
    style.font.bold = bold
    style._element.get_or_add_rPr().rFonts.set(qn("w:ascii"), name)
    style._element.get_or_add_rPr().rFonts.set(qn("w:hAnsi"), name)


def configure_styles(document):
    styles = document.styles
    normal = styles["Normal"]
    set_style_font(normal, "Calibri", 11)
    normal.paragraph_format.space_before = Pt(0)
    normal.paragraph_format.space_after = Pt(6)
    normal.paragraph_format.line_spacing = 1.25

    heading_tokens = {
        "Heading 1": (16, BLUE, 18, 10),
        "Heading 2": (13, BLUE, 14, 7),
        "Heading 3": (12, DARK_BLUE, 10, 5),
    }
    for name, (size, color, before, after) in heading_tokens.items():
        style = styles[name]
        set_style_font(style, "Calibri", size, color, True)
        style.paragraph_format.space_before = Pt(before)
        style.paragraph_format.space_after = Pt(after)
        style.paragraph_format.keep_with_next = True
        style.paragraph_format.line_spacing = 1.0

    title = styles["Title"]
    set_style_font(title, "Calibri", 29, NAVY, True)
    title.paragraph_format.space_before = Pt(0)
    title.paragraph_format.space_after = Pt(8)
    title.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER

    subtitle = styles["Subtitle"]
    set_style_font(subtitle, "Calibri", 14, MUTED, False)
    subtitle.paragraph_format.space_after = Pt(16)
    subtitle.paragraph_format.alignment = WD_ALIGN_PARAGRAPH.CENTER

    code = styles.add_style("Code Block", 1)
    set_style_font(code, "Courier New", 8.5, BLACK, False)
    code.paragraph_format.space_before = Pt(4)
    code.paragraph_format.space_after = Pt(6)
    code.paragraph_format.line_spacing = 1.0
    code.paragraph_format.left_indent = Inches(0.12)
    code.paragraph_format.right_indent = Inches(0.12)
    p_pr = code._element.get_or_add_pPr()
    shd = OxmlElement("w:shd")
    shd.set(qn("w:fill"), "F5F7FA")
    p_pr.append(shd)
    borders = OxmlElement("w:pBdr")
    for side in ("top", "left", "bottom", "right"):
        border = OxmlElement("w:" + side)
        border.set(qn("w:val"), "single")
        border.set(qn("w:sz"), "4")
        border.set(qn("w:space"), "4")
        border.set(qn("w:color"), "D0D5DD")
        borders.append(border)
    p_pr.append(borders)

    caption = styles["Caption"]
    set_style_font(caption, "Calibri", 9, MUTED, False)
    caption.font.italic = True
    caption.paragraph_format.space_before = Pt(4)
    caption.paragraph_format.space_after = Pt(4)


def configure_page(document):
    for section in document.sections:
        section.page_width = Inches(8.5)
        section.page_height = Inches(11)
        section.top_margin = Inches(1)
        section.bottom_margin = Inches(1)
        section.left_margin = Inches(1)
        section.right_margin = Inches(1)
        section.header_distance = Inches(0.492)
        section.footer_distance = Inches(0.492)


def configure_header_footer(document):
    for section in document.sections:
        header = section.header
        p = header.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
        p.paragraph_format.space_after = Pt(2)
        run = p.add_run("TECHNICAL INTEGRATION GUIDE  |  DOCUMENT STORAGE")
        run.font.name = "Calibri"
        run.font.size = Pt(8)
        run.font.bold = True
        run.font.color.rgb = rgb(MUTED)
        p_pr = p._p.get_or_add_pPr()
        border = OxmlElement("w:pBdr")
        bottom = OxmlElement("w:bottom")
        bottom.set(qn("w:val"), "single")
        bottom.set(qn("w:sz"), "4")
        bottom.set(qn("w:space"), "3")
        bottom.set(qn("w:color"), "D0D5DD")
        border.append(bottom)
        p_pr.append(border)

        footer = section.footer
        p = footer.paragraphs[0]
        p.alignment = WD_ALIGN_PARAGRAPH.RIGHT
        p.paragraph_format.space_before = Pt(2)
        lead = p.add_run("Internal use  |  Page ")
        lead.font.name = "Calibri"
        lead.font.size = Pt(8)
        lead.font.color.rgb = rgb(MUTED)
        field = add_field(p, "PAGE")
        field.font.name = "Calibri"
        field.font.size = Pt(8)
        field.font.color.rgb = rgb(MUTED)


def add_title_page(document):
    p = document.add_paragraph()
    p.paragraph_format.space_after = Pt(78)
    p.add_run("")

    kicker = document.add_paragraph()
    kicker.alignment = WD_ALIGN_PARAGRAPH.CENTER
    kicker.paragraph_format.space_after = Pt(14)
    run = kicker.add_run("IMPLEMENTATION & ROLLOUT GUIDE")
    run.font.name = "Calibri"
    run.font.size = Pt(10)
    run.font.bold = True
    run.font.color.rgb = rgb(BLUE)

    document.add_paragraph("Document Storage Service\nIntegration Guide", style="Title")
    document.add_paragraph("LawyersIns and AccountantIns Applications", style="Subtitle")

    p = document.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(26)
    p.paragraph_format.space_after = Pt(4)
    run = p.add_run("Version 1.0  |  July 19, 2026")
    run.bold = True
    run.font.size = Pt(11)
    run.font.color.rgb = rgb(NAVY)

    p = document.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_after = Pt(8)
    run = p.add_run("Prepared for application, database, migration, and operations teams")
    run.font.size = Pt(10)
    run.font.color.rgb = rgb(MUTED)

    p = document.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.space_before = Pt(76)
    p.paragraph_format.space_after = Pt(0)
    run = p.add_run("Recommended design: add one nullable storage identifier to each existing archive table; keep all storage metadata inside the standalone service.")
    run.font.size = Pt(10.5)
    run.font.italic = True
    run.font.color.rgb = rgb(DARK_BLUE)
    document.add_page_break()


def add_heading(document, text, level=1):
    return document.add_heading(text, level=level)


def add_body(document, text, bold_lead=None):
    p = document.add_paragraph()
    if bold_lead and text.startswith(bold_lead):
        p.add_run(bold_lead).bold = True
        p.add_run(text[len(bold_lead):])
    else:
        p.add_run(text)
    return p


def add_bullet(document, text, bullet_num_id):
    p = document.add_paragraph()
    set_num(p, bullet_num_id)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.25
    p.add_run(text)
    return p


def add_number(document, text, number_num_id):
    p = document.add_paragraph()
    set_num(p, number_num_id)
    p.paragraph_format.space_after = Pt(4)
    p.paragraph_format.line_spacing = 1.25
    p.add_run(text)
    return p


def add_code(document, text):
    p = document.add_paragraph(style="Code Block")
    p.paragraph_format.keep_together = True
    p.add_run(text.strip("\n"))
    return p


def add_callout(document, label, text, fill=LIGHT_BLUE):
    table = document.add_table(rows=1, cols=1)
    table.style = "Table Grid"
    cell = table.cell(0, 0)
    tr_pr = table.rows[0]._tr.get_or_add_trPr()
    cant_split = OxmlElement("w:cantSplit")
    tr_pr.append(cant_split)
    set_cell_shading(cell, fill)
    set_table_geometry(table, [9360])
    p = cell.paragraphs[0]
    p.paragraph_format.space_after = Pt(0)
    r = p.add_run(label + "  ")
    r.bold = True
    r.font.color.rgb = rgb(DARK_BLUE)
    p.add_run(text)
    document.add_paragraph().paragraph_format.space_after = Pt(0)
    return table


def add_table(document, headers, rows, widths):
    table = document.add_table(rows=1, cols=len(headers))
    table.style = "Table Grid"
    for i, header in enumerate(headers):
        cell = table.rows[0].cells[i]
        set_cell_shading(cell, LIGHT_BLUE)
        p = cell.paragraphs[0]
        p.paragraph_format.space_after = Pt(0)
        run = p.add_run(header)
        run.bold = True
        run.font.color.rgb = rgb(NAVY)
    for row_data in rows:
        row = table.add_row()
        for i, value in enumerate(row_data):
            p = row.cells[i].paragraphs[0]
            p.paragraph_format.space_after = Pt(0)
            p.add_run(str(value))
        tr_pr = row._tr.get_or_add_trPr()
        cant_split = OxmlElement("w:cantSplit")
        tr_pr.append(cant_split)
    set_table_geometry(table, widths)
    set_repeat_table_headers(table)
    document.add_paragraph().paragraph_format.space_after = Pt(0)
    return table


def add_contents(document, bullet_num_id):
    add_heading(document, "Contents", 1)
    sections = [
        "1. Executive summary and recommended design",
        "2. Architecture and data ownership",
        "3. Minimal database changes",
        "4. Storage service deployment and configuration",
        "5. Shared Java client integration",
        "6. Upload integration",
        "7. Download integration and legacy fallback",
        "8. Migration of existing SharePoint documents",
        "9. Error handling, security, and operations",
        "10. Testing, rollout, and acceptance",
        "Appendices: API contract, SQL examples, and checklists",
    ]
    for item in sections:
        add_bullet(document, item, bullet_num_id)
    add_callout(document, "Reader note", "Examples assume an existing archive primary key named ArchiveId. Replace that name with the real primary key in each application. All other names match the current storage service contract.", LIGHT_GRAY)
    document.add_page_break()


def build_document():
    document = Document()
    configure_page(document)
    configure_styles(document)
    bullet_num_id, number_num_id = configure_numbering(document)
    configure_header_footer(document)
    document.core_properties.title = "Document Storage Service Integration Guide"
    document.core_properties.subject = "LawyersIns and AccountantIns application integration"
    document.core_properties.author = "Protexure Engineering"
    document.core_properties.keywords = "document storage, LawyersIns, AccountantIns, upload, download, migration"

    add_title_page(document)
    add_contents(document, bullet_num_id)

    add_heading(document, "1. Executive summary and recommended design", 1)
    add_callout(document, "Decision", "Keep DocumentArchive and DocumentArchiveLW as the application-facing records. Add only StorageDocumentId to each table. The standalone service owns file paths, hashes, storage names, and physical files through its DocumentStore table.", GREEN)
    add_body(document, "This approach minimizes change in LawyersIns and AccountantIns while preserving a clean boundary around document storage. Each application continues to use its existing archive row, quote authorization, original filename, description, and user interface. The only new value stored by the application is the UUID returned by the storage service.")
    add_body(document, "Existing DocUrl values remain unchanged during migration. A row with StorageDocumentId uses the new service; a row without it follows the current SharePoint fallback. This supports an incremental rollout, immediate rollback, and straightforward reconciliation.")

    add_heading(document, "1.1 Goals", 2)
    for item in [
        "Provide one standalone upload/download capability for both applications.",
        "Avoid storing document files under Tomcat webapps or application deployment directories.",
        "Reuse current quote authorization and archive screens.",
        "Limit each existing archive table to one new nullable column.",
        "Allow old SharePoint documents and new storage-service documents to coexist during rollout.",
        "Stream large files without loading the complete document into JVM memory.",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "1.2 Non-goals", 2)
    for item in [
        "The storage service does not authenticate end users or decide whether a user can access a quote.",
        "The service does not replace DocumentArchive or DocumentArchiveLW as application business records.",
        "The integration does not duplicate physical paths, hashes, or storage filenames in the application databases.",
        "The initial rollout does not delete or overwrite existing DocUrl values.",
    ]:
        add_bullet(document, item, bullet_num_id)

    document.add_page_break()
    add_heading(document, "2. Architecture and data ownership", 1)
    add_heading(document, "2.1 Components", 2)
    add_table(document,
              ["Component", "Responsibility", "Owned data"],
              [
                  ("LawyersIns", "User authentication, quote permission, archive screens, business record", "DocumentArchiveLW + StorageDocumentId"),
                  ("AccountantIns", "User authentication, quote permission, archive screens, business record", "DocumentArchive + StorageDocumentId"),
                  ("Document Storage Service", "API-key validation, upload/download streaming, owner match, metadata lookup", "DocumentStore"),
                  ("Secure file root", "Physical document bytes stored outside Tomcat", "UUID-named files by category and quote"),
                  ("SQL Server", "Persistent metadata and application references", "Existing archive tables plus DocumentStore"),
              ],
              [1750, 4100, 3510])

    add_heading(document, "2.2 Ownership rule", 2)
    add_body(document, "An application archive row answers who the document belongs to and how it appears in the application. DocumentStore answers where the file is stored and whether the stored bytes are valid. Neither side should duplicate the other side's responsibility.")
    add_table(document,
              ["Information", "Application archive table", "DocumentStore"],
              [
                  ("Archive primary key", "Yes", "No"),
                  ("Quote number / owner", "Yes", "Yes - authorization cross-check"),
                  ("Business description", "Yes", "No"),
                  ("Original filename", "Usually existing", "Yes"),
                  ("Storage UUID", "StorageDocumentId", "DocumentId primary key"),
                  ("Relative disk path", "No", "Yes"),
                  ("SHA-256 and file size", "No", "Yes"),
                  ("Legacy SharePoint URL", "DocUrl retained", "Optional SourceDocUrl during migration"),
              ],
              [2800, 3200, 3360])

    add_heading(document, "2.3 Upload sequence", 2)
    upload_sequence_num_id = restart_num(document, number_num_id)
    for item in [
        "The application authenticates the user and validates permission to add a document to the quote.",
        "The application streams the uploaded bytes to POST /documents through DocumentStorageClient.",
        "The service validates headers, streams the file to a temporary path, calculates SHA-256, atomically moves the file, and inserts DocumentStore metadata.",
        "The service returns documentId (UUID).",
        "The application inserts or updates its existing archive row and stores the UUID in StorageDocumentId.",
    ]:
        add_number(document, item, upload_sequence_num_id)

    add_heading(document, "2.4 Download sequence", 2)
    download_sequence_num_id = restart_num(document, number_num_id)
    for item in [
        "The application loads the archive row using its existing primary key.",
        "The application authorizes the logged-in user against the row's quote number.",
        "If StorageDocumentId exists, the application calls GET /documents/{documentId} and sends the authorized quote/owner.",
        "The service confirms the stored owner matches and streams the file.",
        "If StorageDocumentId is null during transition, the application uses the existing DocUrl fallback.",
    ]:
        add_number(document, item, download_sequence_num_id)

    add_heading(document, "3. Minimal database changes", 1)
    add_callout(document, "Minimum change", "Add one nullable VARCHAR(50) column to each existing archive table. VARCHAR keeps mapping simple for legacy Java code and matches the current DocumentStore.DocumentId type.", LIGHT_BLUE)
    add_heading(document, "3.1 Idempotent SQL", 2)
    add_body(document, "AccountantIns table:")
    add_code(document, """
IF COL_LENGTH('dbo.DocumentArchive', 'StorageDocumentId') IS NULL
BEGIN
    ALTER TABLE dbo.DocumentArchive
        ADD StorageDocumentId VARCHAR(50) NULL;
END;
""")
    lawyers_sql_label = add_body(document, "LawyersIns table:")
    lawyers_sql_label.paragraph_format.keep_with_next = True
    add_code(document, """
IF COL_LENGTH('dbo.DocumentArchiveLW', 'StorageDocumentId') IS NULL
BEGIN
    ALTER TABLE dbo.DocumentArchiveLW
        ADD StorageDocumentId VARCHAR(50) NULL;
END;
""")
    add_body(document, "Do not add an index initially. Normal downloads locate the archive row using the existing primary key and then read StorageDocumentId. Add an index only if a measured query later searches directly by StorageDocumentId.")

    add_heading(document, "3.2 Entity mapping", 2)
    add_code(document, """
private String storageDocumentId;

public String getStorageDocumentId() {
    return storageDocumentId;
}

public void setStorageDocumentId(String storageDocumentId) {
    this.storageDocumentId = storageDocumentId;
}
""")
    add_body(document, "Hibernate XML example, if these applications use .hbm.xml mappings:")
    add_code(document, """
<property name="storageDocumentId"
          column="StorageDocumentId"
          type="string"
          length="50"/>
""")
    add_body(document, "JPA annotation example, if annotations are used:")
    add_code(document, """
@Column(name = "StorageDocumentId", length = 50)
public String getStorageDocumentId() {
    return storageDocumentId;
}
""")

    add_heading(document, "3.3 Compatibility rule", 2)
    add_table(document,
              ["StorageDocumentId", "DocUrl", "Behavior"],
              [
                  ("Present", "Any value", "Use storage service; do not access SharePoint"),
                  ("Null", "Present", "Use legacy SharePoint fallback during migration"),
                  ("Null", "Null", "Report document missing / incomplete archive record"),
              ],
              [2400, 1800, 5160])

    document.add_page_break()
    add_heading(document, "4. Storage service deployment and configuration", 1)
    add_heading(document, "4.1 Required runtime files", 2)
    for item in [
        "run.bat",
        "dist/DocumentStorageService.jar",
        "config/document-storage.properties",
        "lib/jtds-1.2.2.jar",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "4.2 Recommended configuration", 2)
    add_code(document, """
bind.host=127.0.0.1
port=8787
thread.count=8
max.upload.bytes=104857600

api.key=<at-least-32-random-characters>
secure.document.root=D:/ProtexureSecureDocs
document.categories=LawyersDocs,AccountantDocs
default.source.table=DocumentUpload

jdbc.driver=net.sourceforge.jtds.jdbc.Driver
jdbc.url=jdbc:jtds:sqlserver://SQLSERVER:1433/DocumentMetadataDb
jdbc.user=<service-user>
jdbc.password=<service-password>
jdbc.query.timeout.seconds=30
verify.database.on.start=true
""")
    add_callout(document, "Network boundary", "Keep bind.host=127.0.0.1 when the applications and service share a host. If they run on separate hosts, use a private interface behind an HTTPS reverse proxy and firewall. Never expose port 8787 directly to the public internet.", AMBER)

    add_heading(document, "4.3 Database and filesystem setup", 2)
    setup_sequence_num_id = restart_num(document, number_num_id)
    for item in [
        "Run sql/DocumentStore.sql in the metadata database used by the service.",
        "Run sql/DocumentDownloadAudit.sql to create dbo.DocumentDownload_audit in accinsurancedb_audit.",
        "Create secure.document.root outside every Tomcat webapps directory.",
        "Grant the service account modify permission only on the secure root and required log/config locations.",
        "Back up the secure root and DocumentStore together; a file backup without its metadata is incomplete.",
        "Use run.bat to start the service and confirm GET /health returns HTTP 200 with code READY.",
    ]:
        add_number(document, item, setup_sequence_num_id)

    add_heading(document, "4.4 Health check", 2)
    add_code(document, """
GET http://127.0.0.1:8787/health

Expected HTTP 200 body:
{"code":"READY","message":"Document storage is ready",...}
""")

    add_heading(document, "5. Shared Java client integration", 1)
    add_heading(document, "5.1 Add the client JAR", 2)
    add_body(document, "Copy dist/DocumentStorageClient.jar into WEB-INF/lib for both LawyersIns and AccountantIns. The client uses only Java 8 standard-library networking and does not add a framework dependency.")

    add_heading(document, "5.2 Application properties", 2)
    add_code(document, """
document.storage.url=http://127.0.0.1:8787
document.storage.api.key=<same-key-as-the-service>
document.storage.connect.timeout.millis=30000
document.storage.read.timeout.millis=120000
""")
    add_callout(document, "Secret handling", "Keep the API key in the same protected external configuration mechanism already used for database passwords. Do not commit the real value to source control or log it.", AMBER)

    add_heading(document, "5.3 Create one reusable client", 2)
    add_code(document, """
DocumentStorageClient storageClient = new DocumentStorageClient(
        SystemProperties.get("document.storage.url"),
        SystemProperties.get("document.storage.api.key"),
        Integer.parseInt(SystemProperties.get(
                "document.storage.connect.timeout.millis")),
        Integer.parseInt(SystemProperties.get(
                "document.storage.read.timeout.millis"))
);
""")
    add_body(document, "Create this client through the application's existing dependency/configuration mechanism. The class holds immutable configuration and may be reused; no per-request client wrapper is required.")

    constants_heading = add_heading(document, "5.4 Application constants", 2)
    constants_heading.paragraph_format.page_break_before = True
    add_table(document,
              ["Application", "Category", "Source table"],
              [
                  ("LawyersIns", "LawyersDocs", "DocumentArchiveLW"),
                  ("AccountantIns", "AccountantDocs", "DocumentArchive"),
              ],
              [2500, 3000, 3860])
    add_code(document, """
// LawyersIns
private static final String DOCUMENT_CATEGORY = "LawyersDocs";
private static final String SOURCE_TABLE = "DocumentArchiveLW";

// AccountantIns
private static final String DOCUMENT_CATEGORY = "AccountantDocs";
private static final String SOURCE_TABLE = "DocumentArchive";
""")

    add_heading(document, "6. Upload integration", 1)
    add_heading(document, "6.1 Required input", 2)
    add_table(document,
              ["Value", "Source", "Requirement"],
              [
                  ("File bytes", "Multipart request or existing stream", "Must not be empty; service limit applies"),
                  ("Quote number", "Existing archive/business record", "Required; used as owner authorization key"),
                  ("Category", "Application constant", "LawyersDocs or AccountantDocs"),
                  ("Original filename", "Upload part", "Required; no path separators/control characters"),
                  ("Content type", "Upload part", "Optional; default download type is application/octet-stream"),
                  ("Source table", "Application constant", "DocumentArchiveLW or DocumentArchive"),
              ],
              [2000, 3300, 4060])

    add_heading(document, "6.2 Servlet/service example", 2)
    add_code(document, """
public String storeDocument(
        InputStream input,
        long size,
        String quoteNumber,
        String originalFileName,
        String contentType,
        long archiveId) throws IOException {

    DocumentStorageClient.UploadResponse uploaded = storageClient.upload(
            input,
            size,
            quoteNumber,
            DOCUMENT_CATEGORY,
            originalFileName,
            contentType,
            SOURCE_TABLE,
            null);

    archiveDao.updateStorageDocumentId(
            archiveId,
            quoteNumber,
            uploaded.getDocumentId());

    return uploaded.getDocumentId();
}
""")
    add_body(document, "The same method works in both applications. Only DOCUMENT_CATEGORY, SOURCE_TABLE, and the DAO/table mapping differ.")

    add_heading(document, "6.3 Multipart endpoint example", 2)
    add_code(document, """
Part filePart = request.getPart("document");
String quoteNumber = request.getParameter("quoteNumber");

if (!quotePermissionService.canAddDocument(currentUser, quoteNumber)) {
    response.sendError(HttpServletResponse.SC_FORBIDDEN);
    return;
}

try (InputStream input = filePart.getInputStream()) {
    String documentId = storeDocument(
            input,
            filePart.getSize(),
            quoteNumber,
            filePart.getSubmittedFileName(),
            filePart.getContentType(),
            archiveId);

    response.setStatus(HttpServletResponse.SC_CREATED);
    response.getWriter().write(documentId);
}
""")

    add_heading(document, "6.4 DAO update examples", 2)
    add_body(document, "Examples assume the existing primary key is ArchiveId. Replace it with the actual primary key name. Including QuoteNumber in the WHERE clause prevents accidentally attaching a document to a row from another quote.")
    add_code(document, """
-- LawyersIns
UPDATE dbo.DocumentArchiveLW
   SET StorageDocumentId = ?
 WHERE ArchiveId = ?
   AND QuoteNumber = ?;

-- AccountantIns
UPDATE dbo.DocumentArchive
   SET StorageDocumentId = ?
 WHERE ArchiveId = ?
   AND QuoteNumber = ?;
""")
    add_callout(document, "Transaction boundary", "The file upload and application database update cannot share one ACID transaction. If upload succeeds but the archive update fails, log documentId and correlationId for reconciliation. Do not silently retry an upload because that creates another stored document.", AMBER)

    add_heading(document, "6.5 Upload success handling", 2)
    for item in [
        "Require HTTP 201 from the service client; the client throws IOException for other statuses.",
        "Persist uploaded.getDocumentId() only after the application archive row is known.",
        "Log the service correlation ID with the archive primary key and quote number.",
        "Return a normal application response; do not expose the internal service URL or API key to the browser.",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "7. Download integration and legacy fallback", 1)
    add_heading(document, "7.1 Controller/servlet flow", 2)
    add_code(document, """
ArchiveDocument archive = archiveDao.findById(archiveId);
if (archive == null) {
    response.sendError(HttpServletResponse.SC_NOT_FOUND);
    return;
}

String quoteNumber = archive.getQuoteNumber();
if (!quotePermissionService.canViewDocument(currentUser, quoteNumber)) {
    response.sendError(HttpServletResponse.SC_FORBIDDEN);
    return;
}

if (archive.getStorageDocumentId() == null) {
    legacySharePointDownload(archive, response); // migration-only fallback
    return;
}

response.setContentType(defaultContentType(archive.getContentType()));
response.setHeader("Content-Disposition",
        "attachment; filename=\"" + safeDownloadName(
                archive.getOriginalFileName()) + "\"");

storageClient.download(
        archive.getStorageDocumentId(),
        quoteNumber,
        response.getOutputStream());
""")

    add_heading(document, "7.2 Safe filename helper", 2)
    add_code(document, """
private static String safeDownloadName(String value) {
    String name = value == null || value.trim().isEmpty()
            ? "document"
            : value.trim();
    return name.replace('\\r', '_')
               .replace('\\n', '_')
               .replace('"', '_');
}

private static String defaultContentType(String value) {
    return value == null || value.trim().isEmpty()
            ? "application/octet-stream"
            : value;
}
""")

    add_heading(document, "7.3 Authorization rule", 2)
    add_callout(document, "Mandatory", "Always authorize the current user before calling the storage service. Then pass the exact quote number from the authorized archive row. The service performs a second owner match but does not know the user or application permissions.", RED)

    add_heading(document, "7.4 Failure response behavior", 2)
    add_table(document,
              ["Service result", "Meaning", "Application response"],
              [
                  ("400", "Bad document ID or missing/invalid metadata", "Log integration defect; show generic download error"),
                  ("401", "API key missing or wrong", "Return 502/503; alert operations"),
                  ("403", "Authorized quote does not match stored owner", "Return 403; log security-relevant mismatch"),
                  ("404", "Metadata or file missing", "Return 404; open reconciliation incident"),
                  ("413", "Upload exceeds configured maximum", "Tell user the allowed maximum"),
                  ("500", "Unexpected storage/database failure", "Return 502/503; retain correlation ID"),
                  ("503 /health", "Metadata database unavailable", "Remove instance from service/monitoring readiness"),
              ],
              [1300, 3650, 4410])

    add_heading(document, "8. Migration of existing SharePoint documents", 1)
    add_heading(document, "8.1 Migration objective", 2)
    add_body(document, "For every existing archive row with DocUrl and without StorageDocumentId, copy the bytes into the storage service and update that same row with the returned UUID. Keep DocUrl unchanged until validation and rollback windows are complete.")

    add_heading(document, "8.2 Resumable migration algorithm", 2)
    migration_sequence_num_id = restart_num(document, number_num_id)
    for item in [
        "Select rows where StorageDocumentId IS NULL and DocUrl is not null/blank.",
        "Read the archive primary key, quote number, original filename, and DocUrl.",
        "Download the legacy URL as a stream.",
        "Upload the stream to the service using the correct category and source table.",
        "Update only the selected archive row with the returned documentId.",
        "Commit the row update and log the primary key, documentId, correlationId, byte count, and outcome.",
        "On rerun, skip rows whose StorageDocumentId is already present.",
    ]:
        add_number(document, item, migration_sequence_num_id)

    add_heading(document, "8.3 Selection examples", 2)
    add_code(document, """
SELECT ArchiveId, QuoteNumber, OriginalFileName, DocUrl
  FROM dbo.DocumentArchiveLW
 WHERE StorageDocumentId IS NULL
   AND NULLIF(LTRIM(RTRIM(DocUrl)), '') IS NOT NULL;

SELECT ArchiveId, QuoteNumber, OriginalFileName, DocUrl
  FROM dbo.DocumentArchive
 WHERE StorageDocumentId IS NULL
   AND NULLIF(LTRIM(RTRIM(DocUrl)), '') IS NOT NULL;
""")

    add_heading(document, "8.4 Safe update after upload", 2)
    add_code(document, """
UPDATE dbo.DocumentArchiveLW
   SET StorageDocumentId = ?
 WHERE ArchiveId = ?
   AND StorageDocumentId IS NULL;

UPDATE dbo.DocumentArchive
   SET StorageDocumentId = ?
 WHERE ArchiveId = ?
   AND StorageDocumentId IS NULL;
""")
    add_callout(document, "Implemented migration behavior", "The independently deployed archive-downloader utility owns the full migration flow. It checks the exact source row, skips an existing valid UUID, downloads the SharePoint document, uploads it through the storage-service HTTP API, and writes the returned UUID to StorageDocumentId with a guarded prepared statement.", GREEN)

    add_heading(document, "8.5 Validation before cutover", 2)
    for item in [
        "Counts: eligible legacy rows = migrated rows + documented failures.",
        "Sampling: download documents from both applications and compare file size and SHA-256 where available.",
        "Authorization: confirm a user from another quote receives access denied.",
        "Fallback: confirm a null StorageDocumentId still follows DocUrl during the transition.",
        "Restart: confirm migrated documents remain downloadable after service restart.",
        "Backup: confirm DocumentStore and secure file root are included in coordinated backup jobs.",
    ]:
        add_bullet(document, item, bullet_num_id)

    document.add_page_break()
    add_heading(document, "9. Error handling, security, and operations", 1)
    add_heading(document, "9.1 Logging contract", 2)
    add_table(document,
              ["System", "Log these values", "Never log"],
              [
                  ("Application", "Archive ID, quote number, documentId, correlationId, result", "API key, file contents"),
                  ("Storage service", "Correlation ID, method, path, status, bytes, duration", "API key, JDBC password"),
                  ("Migration", "Source table, source PK, documentId, correlation ID, error", "Credentials, downloaded bytes"),
              ],
              [2000, 4700, 2660])

    add_heading(document, "9.2 Security checklist", 2)
    for item in [
        "Authenticate and authorize the browser request inside LawyersIns/AccountantIns before any service call.",
        "Use a long random API key and restrict access to application/service configuration files.",
        "Keep the storage endpoint private; use HTTPS when traffic crosses hosts.",
        "Use a dedicated SQL account with only the permissions required by DocumentStore.",
        "Grant filesystem access only to the service account and backup operators.",
        "Keep secure.document.root outside Tomcat and outside any directly served web directory.",
        "Validate upload size and preserve the service's filename/path validation.",
        "Rotate API keys during a planned deployment because the current configuration supports one shared key.",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "9.3 Backup and recovery", 2)
    add_body(document, "Treat DocumentStore and the secure file root as one recovery unit. Restore both to a mutually consistent point. The application archive tables need only their StorageDocumentId values; they never need physical path information.")
    for item in [
        "Back up the secure root with file ACLs preserved.",
        "Back up DocumentStore on the same recovery schedule.",
        "Test a restore by downloading a sampled UUID through the API, not by opening files directly.",
        "Monitor free disk space and alert before max upload traffic can exhaust the volume.",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "9.4 Reconciliation queries", 2)
    add_code(document, """
-- Application rows still using the legacy path
SELECT COUNT(*) AS RemainingLegacyDocuments
  FROM dbo.DocumentArchive
 WHERE StorageDocumentId IS NULL
   AND NULLIF(LTRIM(RTRIM(DocUrl)), '') IS NOT NULL;

-- Storage metadata with missing/failed status
SELECT DocumentId, SourceTable, QuoteNumber, MigrationStatus, ErrorMessage
  FROM dbo.DocumentStore
 WHERE MigrationStatus <> 'SUCCESS';
""")

    add_heading(document, "10. Testing, rollout, and acceptance", 1)
    add_heading(document, "10.1 Minimum integration tests", 2)
    add_table(document,
              ["Test", "Expected result"],
              [
                  ("Upload small PDF from LawyersIns", "201 from service; DocumentArchiveLW.StorageDocumentId populated"),
                  ("Upload from AccountantIns", "201 from service; DocumentArchive.StorageDocumentId populated"),
                  ("Download with permitted user", "Original bytes streamed with correct filename"),
                  ("Download with wrong quote", "Application or service returns 403; no bytes exposed"),
                  ("Unknown UUID", "404 without disk path disclosure"),
                  ("Oversized upload", "413 and understandable application message"),
                  ("Storage database unavailable", "Health returns 503; application shows temporary failure"),
                  ("Legacy row with null storage ID", "Existing DocUrl fallback works during transition"),
                  ("Restart service", "Previously uploaded UUID remains downloadable"),
                  ("Duplicate migration rerun", "Rows already carrying StorageDocumentId are skipped"),
              ],
              [3550, 5810])

    add_heading(document, "10.2 Recommended rollout", 2)
    phases = [
        ("Phase 1 - Prepare", "Deploy service, create DocumentStore, add nullable columns, configure clients; keep all existing behavior."),
        ("Phase 2 - New uploads", "Send new uploads to the service and populate StorageDocumentId. Retain DocUrl fallback."),
        ("Phase 3 - Pilot migration", "Migrate a small quote set in both applications; reconcile and obtain business validation."),
        ("Phase 4 - Bulk migration", "Run resumable batches, write UUIDs back to source rows, track failures."),
        ("Phase 5 - Cutover", "Confirm remaining legacy count is zero or formally accepted; disable direct SharePoint writes."),
        ("Phase 6 - Cleanup", "After the rollback window, remove fallback code. Retain DocUrl only as historical metadata if required."),
    ]
    add_table(document, ["Phase", "Action"], phases, [2450, 6910])

    add_heading(document, "10.3 Acceptance criteria", 2)
    for item in [
        "Both applications can upload and download documents using existing quote authorization.",
        "Only StorageDocumentId was added to DocumentArchive and DocumentArchiveLW.",
        "No physical file path or API key reaches a browser response.",
        "Cross-quote download attempts are rejected.",
        "Legacy documents remain accessible until their migration is complete.",
        "Every successful migration updates the exact original archive row.",
        "Backups and restore tests cover both DocumentStore and the secure file root.",
        "Operations can correlate an application failure with a storage-service request using correlationId.",
    ]:
        add_bullet(document, item, bullet_num_id)

    add_heading(document, "Appendix A. HTTP API contract", 1)
    add_heading(document, "A.1 Upload", 2)
    add_code(document, """
POST /documents
X-Document-Api-Key: <internal shared key>
X-Document-Owner-Id: QN-0000123
X-Document-Category: LawyersDocs
X-Original-File-Name: Policy%20Form.pdf
X-Source-Table: DocumentArchiveLW
Content-Type: application/pdf

<raw file bytes>
""")
    success_response_label = add_body(document, "Successful response (HTTP 201):")
    success_response_label.paragraph_format.keep_with_next = True
    add_code(document, """
{
  "code": "UPLOAD_SUCCESS",
  "documentId": "7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21",
  "downloadPath": "/documents/7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21",
  "fileSize": 42811,
  "sha256": "<SHA-256 digest>",
  "correlationId": "<request correlation ID>"
}
""")

    add_heading(document, "A.2 Download", 2)
    add_code(document, """
GET /documents/7f3a9c4e-41ab-4a98-b7cf-9db2d9f31c21
X-Document-Api-Key: <internal shared key>
X-Authorized-Owner-Id: QN-0000123
""")
    add_body(document, "The response is the streamed file body with Content-Type, Content-Disposition, X-Document-Id, and X-Correlation-Id headers. Legacy X-Quote-Number and X-Authorized-Quote-Number headers remain accepted by the server for compatibility.")

    add_heading(document, "Appendix B. Implementation checklist", 1)
    checklist = [
        "DocumentStore.sql executed successfully.",
        "DocumentDownloadAudit.sql created accinsurancedb_audit.dbo.DocumentDownload_audit.",
        "Secure document root created outside Tomcat.",
        "Service configuration contains production JDBC values and API key.",
        "document.categories is LawyersDocs,AccountantDocs.",
        "StorageDocumentId added to both existing tables.",
        "Entity/ORM mappings updated in both applications.",
        "DocumentStorageClient.jar deployed to both WEB-INF/lib directories.",
        "Four client properties configured in both applications.",
        "New upload flow writes StorageDocumentId.",
        "Download flow authorizes first and supports temporary DocUrl fallback.",
        "Migration process writes each returned UUID back to the source row.",
        "Health, disk space, backup, and error alerts configured.",
        "Pilot tests and cross-quote security tests passed.",
        "Rollback owner and production cutover date documented.",
    ]
    for item in checklist:
        add_bullet(document, "[ ] " + item, bullet_num_id)

    document.add_page_break()
    add_heading(document, "Appendix C. Open items before implementation", 1)
    add_callout(document, "Required confirmation", "Confirm the actual primary key, quote-number, original-filename, and content-type column names in DocumentArchive and DocumentArchiveLW. Update the DAO and migration SQL examples accordingly before deployment.", AMBER)
    add_table(document,
              ["Open item", "Why it matters"],
              [
                  ("Actual archive primary keys", "Required to update exactly one row after upload/migration"),
                  ("Database topology", "Determines whether both archive tables and DocumentStore share a SQL Server/database"),
                  ("Current ORM technology", "Determines whether .hbm.xml, annotations, or manual DAO mappings change"),
                  ("Existing filename/content-type columns", "Determines browser response headers without adding more columns"),
                  ("Maximum required file size", "Confirms max.upload.bytes and reverse-proxy limits"),
                  ("Service host topology", "Determines loopback binding versus private HTTPS reverse proxy"),
              ],
              [3200, 6160])

    OUTPUT.parent.mkdir(parents=True, exist_ok=True)
    document.save(OUTPUT)
    return OUTPUT


if __name__ == "__main__":
    print(build_document())
