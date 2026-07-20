package com.vic;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import javax.imageio.ImageIO;

import org.apache.pdfbox.cos.COSDictionary;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSString;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.COSObjectable;
import org.apache.pdfbox.pdmodel.edit.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.PDTrueTypeFont;
import org.apache.pdfbox.pdmodel.graphics.color.PDGamma;
import org.apache.pdfbox.pdmodel.graphics.xobject.PDJpeg;
import org.apache.pdfbox.pdmodel.graphics.xobject.PDXObjectImage;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceCharacteristicsDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream;
import org.apache.pdfbox.pdmodel.interactive.annotation.PDBorderStyleDictionary;
import org.apache.pdfbox.pdmodel.interactive.action.type.PDActionGoTo;
import org.apache.pdfbox.pdmodel.interactive.documentnavigation.destination.PDPageXYZDestination;
import org.apache.pdfbox.pdmodel.interactive.form.PDAcroForm;
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckbox;
import org.apache.pdfbox.pdmodel.interactive.form.PDRadioCollection;
import org.apache.pdfbox.pdmodel.interactive.form.PDTextbox;

public class GeneratePDFFormNew {
    private static final String WIDGET_SUBTYPE = "Widget";
    private static final String BUTTON_FIELD_TYPE = "Btn";
    private static final int RADIO_BUTTON_FLAG = 1 << 15;
    private static final String DEFAULT_OUTPUT_PDF =
            "D:/LawyersApplicationpdf_NewBusiness.pdf";
    private static final float PAGE_MARGIN = 20f;
    private static final float BODY_FONT_SIZE = 11f;
    private static final float PLACEHOLDER_FONT_SIZE = 9f;
    private static final float MIN_TEXT_FONT_SIZE = 8f;
    private static final float RADIO_BUTTON_SIZE = 15f;
    private static final float RADIO_LABEL_GAP = 5f;
    private static final float RADIO_OPTION_GAP = 18f;
    private static final float RADIO_ROW_GAP = 18f;
    private static final String FORM_FONT_RESOURCE_NAME = "TNR";
    private static final String TIMES_NEW_ROMAN_REGULAR = "C:/Windows/Fonts/times.ttf";
    private static final String TIMES_NEW_ROMAN_BOLD = "C:/Windows/Fonts/timesbd.ttf";
    private static final String TIMES_NEW_ROMAN_ITALIC = "C:/Windows/Fonts/timesi.ttf";
    private static final String LIMITS_PLACEHOLDER = "per claim / aggregate";
    private static final String FIRST_DOLLAR_DEFENSE_TEXT =
            "Deductible does not apply to defense expenses (first dollar defense)";

    private static PDFont regularFont = PDType1Font.TIMES_ROMAN;
    private static PDFont boldFont = PDType1Font.TIMES_BOLD;
    private static PDFont italicFont = PDType1Font.TIMES_ITALIC;

    public static void main(String[] args) {
        try (PDDocument document = new PDDocument()) {

            loadTimesNewRomanFonts(document);
            PDAcroForm acroForm = createAcroForm(document);

            // Core application complete (Pages 1 to 9)
            drawFirmProfilePage(acroForm, document);
            drawInsuranceHistory(acroForm, document);
            drawCoverageAndAttorneysPage(acroForm, document);
            drawAreaOfPracticePage(acroForm, document);
            drawAboutYourFirmAndPracticeManagementPage(acroForm, document);
            drawSecuritiesAndSharedOfficePage(acroForm, document);
            drawUnderwritingInformationPage(acroForm, document);
            drawPastClaimsPage(acroForm, document);
            drawContactInformationPage(acroForm, document);
            drawFraudWarningsAndSignaturePage(acroForm, document);
            drawSupplementPages(acroForm, document);
            addPageFooters(document);
            focusFirstPageOnOpen(document);

            File outputFile = new File(DEFAULT_OUTPUT_PDF);
            File outputDir = outputFile.getParentFile();
            if (outputDir != null && !outputDir.exists()) {
                outputDir.mkdirs();
            }

            document.save(outputFile.getAbsolutePath());
            System.out.println("PDF Form created successfully at " + outputFile.getAbsolutePath());

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static PDAcroForm createAcroForm(PDDocument document) {
        PDResources resources = new PDResources();
        resources.addFont(regularFont, FORM_FONT_RESOURCE_NAME);

        PDAcroForm acroForm = new PDAcroForm(document);
        document.getDocumentCatalog().setAcroForm(acroForm);
        acroForm.setDefaultResources(resources);

        String defaultAppearanceString = "/" + FORM_FONT_RESOURCE_NAME + " 10 Tf 0 g";
        acroForm.getDictionary().setItem(COSName.DA, new COSString(defaultAppearanceString));
        return acroForm;
    }

    private static void addText(PDDocument document, PDPage page, String myText, float x, float y, boolean bold) {
        PDFont selectedFont = bold ? boldFont : regularFont;
        float fontSize = fitFontSize(selectedFont, BODY_FONT_SIZE, myText, getRemainingPageWidth(page, x));
        addText(document, page, myText, x, y, selectedFont, fontSize);
    }

    private static void loadTimesNewRomanFonts(PDDocument document) {
        regularFont = loadTrueTypeFont(document, TIMES_NEW_ROMAN_REGULAR, PDType1Font.TIMES_ROMAN);
        boldFont = loadTrueTypeFont(document, TIMES_NEW_ROMAN_BOLD, PDType1Font.TIMES_BOLD);
        italicFont = loadTrueTypeFont(document, TIMES_NEW_ROMAN_ITALIC, PDType1Font.TIMES_ITALIC);
    }

    private static PDFont loadTrueTypeFont(PDDocument document, String fontPath, PDFont fallbackFont) {
        try {
            File fontFile = new File(fontPath);
            if (fontFile.exists()) {
                return PDTrueTypeFont.loadTTF(document, fontFile);
            }
        } catch (IOException e) {
            System.out.println("Warning: Could not load font " + fontPath + ". Using PDFBox Times fallback.");
        }
        return fallbackFont;
    }

    private static void addText(PDDocument document, PDPage page, String myText, float x, float y, PDFont font, float fontSize) {
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, true, true, true)) {
            contentStream.beginText();
            contentStream.setFont(font, fontSize);
            contentStream.moveTextPositionByAmount(x, y);
            contentStream.drawString(myText);
            contentStream.endText();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void addTextInLine(PDDocument document, PDPage page, String myText, float x, float y, boolean bold) {
        addText(document, page, myText, x, y, bold);
    }

    private static float addInlineTextSegment(PDDocument document, PDPage page, String myText, float x, float y, boolean bold) {
        PDFont selectedFont = bold ? boldFont : regularFont;
        addText(document, page, myText, x, y, selectedFont, BODY_FONT_SIZE);
        return x + getTextWidth(selectedFont, myText, BODY_FONT_SIZE);
    }

    private static void addTextInBox(PDDocument document, PDPage page, String myText, float x, float y, float maxWidth, boolean bold) {
        PDFont selectedFont = bold ? boldFont : regularFont;
        float fontSize = fitFontSize(selectedFont, BODY_FONT_SIZE, myText, maxWidth);
        addText(document, page, myText, x, y, selectedFont, fontSize);
    }

    private static void addPlaceHolderText(PDDocument document, PDPage page, String myText, float x, float y) {
        float fontSize = fitFontSize(italicFont, PLACEHOLDER_FONT_SIZE, myText, getRemainingPageWidth(page, x));
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, true, true, true)) {
            contentStream.beginText();
            contentStream.setFont(italicFont, fontSize);
            contentStream.moveTextPositionByAmount(x, y);
            contentStream.drawString(myText);
            contentStream.endText();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static PDPage createPage(PDDocument document) {
        PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
        document.addPage(page);
        return page;
    }

    private static float addWrappedText(PDDocument document, PDPage page, String text, float x, float y,
            float maxWidth, boolean bold) {
        return addWrappedText(document, page, text, x, y, maxWidth, bold ? boldFont : regularFont, BODY_FONT_SIZE, 13f);
    }

    private static float addWrappedText(PDDocument document, PDPage page, String text, float x, float y,
            float maxWidth, PDFont font, float fontSize, float lineHeight) {
        List<String> lines = wrapText(font, text, fontSize, maxWidth);
        for (String line : lines) {
            addText(document, page, line, x, y, font, fontSize);
            y -= lineHeight;
        }
        return y;
    }

    private static List<String> wrapText(PDFont font, String text, float fontSize, float maxWidth) {
        List<String> lines = new ArrayList<String>();
        String[] words = text.split("\\s+");
        StringBuilder currentLine = new StringBuilder();

        for (String word : words) {
            String candidate = currentLine.length() == 0 ? word : currentLine.toString() + " " + word;
            if (getTextWidth(font, candidate, fontSize) <= maxWidth) {
                currentLine.setLength(0);
                currentLine.append(candidate);
            } else {
                if (currentLine.length() > 0) {
                    lines.add(currentLine.toString());
                }
                currentLine.setLength(0);
                currentLine.append(word);
            }
        }

        if (currentLine.length() > 0) {
            lines.add(currentLine.toString());
        }
        return lines;
    }

    private static float addYesNoQuestion(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName,
            String defaultValue, String text, float x, float y) {
        y = addWrappedText(document, page, text, x, y, 425, false);
        addYesNoButtons(document, acroForm, page, groupName, defaultValue, x + 450, y + 13);
        return y - 8;
    }

    private static float addYesNoNAQuestion(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName,
            String defaultValue, String text, float x, float y) {
        y = addWrappedText(document, page, text, x, y, 390, false);
        addYesNoNAButtons(document, acroForm, page, groupName, defaultValue, x + 400, y + 13);
        return y - 8;
    }

    private static float addLabeledField(PDDocument document, PDAcroForm acroForm, PDPage page, String label,
            String fieldName, float x, float y, float fieldX, int fieldWidth) {
        addText(document, page, label, x, y + 2, false);
        addField(acroForm, page, fieldName, "", fieldX, y, fieldWidth, 15);
        return y - 24;
    }

    private static void addSmallText(PDDocument document, PDPage page, String text, float x, float y, boolean bold) {
        addText(document, page, text, x, y, bold ? boldFont : regularFont, 8.5f);
    }

    private static float addWrappedSmallText(PDDocument document, PDPage page, String text, float x, float y,
            float maxWidth, boolean bold) {
        return addWrappedText(document, page, text, x, y, maxWidth, bold ? boldFont : regularFont, 8.5f, 10f);
    }

    private static void drawLine(PDDocument document, PDPage page, float x1, float y1, float x2, float y2) {
        drawLine(document, page, x1, y1, x2, y2, 0.5f);
    }

    private static void drawLine(PDDocument document, PDPage page, float x1, float y1, float x2, float y2, float lineWidth) {
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, true, true, true)) {
            contentStream.setStrokingColor(Color.BLACK);
            contentStream.setLineWidth(lineWidth);
            contentStream.drawLine(x1, y1, x2, y2);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void drawBox(PDDocument document, PDPage page, float x, float y, float width, float height) {
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, true, true, true)) {
            contentStream.setStrokingColor(Color.BLACK);
            contentStream.setLineWidth(0.5f);
            contentStream.addRect(x, y, width, height);
            contentStream.stroke();
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void drawColumnTable(PDDocument document, PDPage page, float x, float topY,
            int[] colWidths, int rowCount, float headerHeight, float rowHeight) {
        int totalWidth = 0;
        for (int width : colWidths) {
            totalWidth += width;
        }

        float bottomY = topY - headerHeight - (rowCount * rowHeight);
        drawBox(document, page, x, bottomY, totalWidth, headerHeight + (rowCount * rowHeight));
        drawLine(document, page, x, topY - headerHeight, x + totalWidth, topY - headerHeight);

        float currentX = x;
        for (int width : colWidths) {
            currentX += width;
            drawLine(document, page, currentX, bottomY, currentX, topY);
        }

        for (int row = 1; row < rowCount; row++) {
            float rowY = topY - headerHeight - (row * rowHeight);
            drawLine(document, page, x, rowY, x + totalWidth, rowY);
        }
    }

    private static float addCompactYesNoQuestion(PDDocument document, PDAcroForm acroForm, PDPage page,
            String groupName, String defaultValue, String text, float x, float y) {
        y = addWrappedSmallText(document, page, text, x, y, 430, false);
        addRadioButtons(document, acroForm, page, groupName, createCompactYesNoButtons(), defaultValue, x + 465, y + 9);
        return y - 5;
    }

    private static float addCompactYesNoQuestionInColumn(PDDocument document, PDAcroForm acroForm, PDPage page,
            String groupName, String defaultValue, String text, float x, float y, float radioX) {
        y = addWrappedSmallText(document, page, text, x, y, 430, false);
        addRadioButtons(document, acroForm, page, groupName, createCompactYesNoButtons(), defaultValue, radioX, y + 9);
        return y - 5;
    }

    private static float addSmallYesNoQuestion(PDDocument document, PDAcroForm acroForm, PDPage page,
            String groupName, String defaultValue, String text, float x, float y, float maxWidth) {
        y = addWrappedSmallText(document, page, text, x, y, maxWidth, false);
        addYesNoButtons(document, acroForm, page, groupName, defaultValue, x + 505, y + 8);
        return y - 8;
    }

    private static void addPageFooters(PDDocument document) {
        try {
            List pages = document.getDocumentCatalog().getAllPages();
            for (int i = 0; i < pages.size(); i++) {
                PDPage page = (PDPage) pages.get(i);
                addText(document, page, "ISMIE ALA-04-S001 (09012021)", 20, 8, regularFont, 6.5f);
                addText(document, page, "Page " + (i + 1) + " of " + pages.size(), 520, 8, regularFont, 6.5f);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void focusFirstPageOnOpen(PDDocument document) {
        try {
            List pages = document.getDocumentCatalog().getAllPages();
            if (pages.isEmpty()) {
                return;
            }

            PDPage firstPage = (PDPage) pages.get(0);
            PDPageXYZDestination destination = new PDPageXYZDestination();
            destination.setPage(firstPage);
            destination.setLeft(0);
            destination.setTop((int) firstPage.getMediaBox().getHeight());
            destination.setZoom(0);

            PDActionGoTo openFirstPage = new PDActionGoTo();
            openFirstPage.setDestination(destination);
            document.getDocumentCatalog().setOpenAction(openFirstPage);
            document.getDocumentCatalog().setPageMode("UseNone");
            document.getDocumentCatalog().setPageLayout("SinglePage");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static class LayoutCursor {
        private final PDDocument document;
        private PDPage page;
        private float y;

        LayoutCursor(PDDocument document) {
            this.document = document;
            newPage();
        }

        void newPage() {
            page = createPage(document);
            y = 740;
        }

        void ensure(float requiredHeight) {
            if (y - requiredHeight < 55) {
                newPage();
            }
        }
    }

    private static Button createButton(String name, String value) {
        Button button = new Button();
        button.setName(name);
        button.setValue(value);
        return button;
    }

    private static ArrayList<Button> createButtonList(Button... buttons) {
        ArrayList<Button> buttonList = new ArrayList<Button>();
        Collections.addAll(buttonList, buttons);
        return buttonList;
    }

    private static List<Button> createYesNoButtons() {
        return createButtonList(createButton("Yes", "Y"), createButton("No", "N"));
    }

    private static List<Button> createYesNoNAButtons() {
        return createButtonList(createButton("Yes", "Y"), createButton("No", "N"), createButton("N/A", "N/A"));
    }

    private static List<Button> createCompactYesNoButtons() {
        return createButtonList(createButton("Y", "Y"), createButton("N", "N"));
    }

    private static List<Button> createDefenseExpenseButtons() {
        return createButtonList(
                createButton("Defense expenses reduce limits of liability", "REDUCE"),
                createButton("Defense expenses are paid in addition to limits of liability", "ADDITION"));
    }

    private static List<Button> createDeductibleTypeButtons() {
        return createButtonList(createButton("Per Claim", "PER_CLAIM"), createButton("Annual Aggregate", "ANNUAL_AGG"));
    }

    private static void addField(PDAcroForm acroForm, PDPage page, String name, String defaultValue, float x, float y, int fieldWidth, int fieldHeight) {
        try {
            PDTextbox textBox = new PDTextbox(acroForm);
            initializeWidgetAnnotation(textBox.getDictionary());
            textBox.setPartialName(name);
            acroForm.getFields().add(textBox);

            PDAnnotationWidget widget = textBox.getWidget();
            PDRectangle rect = createRectangle(x, y, fieldWidth, fieldHeight);
            widget.setRectangle(rect);
            widget.setPage(page);

            PDAppearanceCharacteristicsDictionary fieldAppearance = new PDAppearanceCharacteristicsDictionary(new COSDictionary());
            fieldAppearance.setBorderColour(createColor(0, 0, 0));
            widget.setAppearanceCharacteristics(fieldAppearance);
            widget.setPrinted(true);

            page.getAnnotations().add(widget);
            textBox.setValue(defaultValue);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void addCheckBox(PDDocument document, PDAcroForm acroForm, PDPage page, String name, boolean checked, float x, float y) {
        try {
            PDRectangle rect = createRectangle(x, y, RADIO_BUTTON_SIZE, RADIO_BUTTON_SIZE);
            PDCheckbox checkbox = new PDCheckbox(acroForm, createFieldDictionary(BUTTON_FIELD_TYPE));
            initializeWidgetAnnotation(checkbox.getDictionary());
            checkbox.setPartialName(name);
            PDAnnotationWidget widget = checkbox.getWidget();
            widget.setPage(page);
            widget.setRectangle(rect);
            widget.setPrinted(true);

            PDAppearanceCharacteristicsDictionary appearanceCharacteristics = new PDAppearanceCharacteristicsDictionary(new COSDictionary());
            appearanceCharacteristics.setBorderColour(createColor(0, 0, 0));
            appearanceCharacteristics.setBackground(createColor(1, 1, 1));
            widget.setAppearanceCharacteristics(appearanceCharacteristics);

            PDBorderStyleDictionary borderStyleDictionary = new PDBorderStyleDictionary();
            borderStyleDictionary.setWidth(1);
            borderStyleDictionary.setStyle(PDBorderStyleDictionary.STYLE_SOLID);
            widget.setBorderStyle(borderStyleDictionary);

            PDAppearanceDictionary ap = new PDAppearanceDictionary();
            Map<String, PDAppearanceStream> normalAppearance = new HashMap<String, PDAppearanceStream>();
            normalAppearance.put("Off", createCheckBoxAppearanceStream(document, widget, false));
            normalAppearance.put("Yes", createCheckBoxAppearanceStream(document, widget, true));
            ap.setNormalAppearance(normalAppearance);
            widget.setAppearance(ap);
            widget.setAppearanceStream("Off");

            page.getAnnotations().add(widget);
            acroForm.getFields().add(checkbox);

            if (checked) {
                checkbox.check();
            } else {
                checkbox.unCheck();
            }
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static void addRadioButtons(PDDocument document, PDAcroForm acroForm, PDPage page, List<Button> buttonList, String defaultValue, float x, float y) {
        addRadioButtons(document, acroForm, page, "RadioGrp_" + System.currentTimeMillis(), buttonList, defaultValue, x, y);
    }

    private static void addRadioButtons(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName,
            List<Button> buttonList, String defaultValue, float x, float y) {
        try {
            List<String> buttonValues = new ArrayList<String>();
            for (Button button : buttonList) {
                buttonValues.add(button.getValue());
            }

            PDRadioCollection radioButton = new PDRadioCollection(acroForm, createFieldDictionary(BUTTON_FIELD_TYPE));
            radioButton.setPartialName(groupName);
            radioButton.getDictionary().setInt(COSName.FF, RADIO_BUTTON_FLAG);
            radioButton.setOptions(buttonValues);

            PDAppearanceCharacteristicsDictionary appearanceCharacteristics = new PDAppearanceCharacteristicsDictionary(new COSDictionary());
            appearanceCharacteristics.setBorderColour(createColor(0, 0, 0));
            appearanceCharacteristics.setBackground(createColor(1, 1, 1));

            ArrayList<COSObjectable> radioOptions = new ArrayList<COSObjectable>();
            float startX = x;
            float currentX = x;
            float currentY = y;
            float pageRight = getPageRight(page);

            for (Button button : buttonList) {
                float labelWidth = getTextWidth(regularFont, button.getName(), BODY_FONT_SIZE);
                float optionWidth = RADIO_BUTTON_SIZE + RADIO_LABEL_GAP + labelWidth;
                if (currentX > startX && currentX + optionWidth > pageRight) {
                    currentX = startX;
                    currentY -= RADIO_ROW_GAP;
                }

                PDCheckbox radioOption = new PDCheckbox(acroForm, createFieldDictionary(BUTTON_FIELD_TYPE));
                initializeWidgetAnnotation(radioOption.getDictionary());
                radioOption.setParent(radioButton);

                PDAnnotationWidget widget = radioOption.getWidget();
                widget.setRectangle(createRectangle(currentX, currentY, RADIO_BUTTON_SIZE, RADIO_BUTTON_SIZE));
                widget.setAppearanceCharacteristics(appearanceCharacteristics);

                PDBorderStyleDictionary borderStyleDictionary = new PDBorderStyleDictionary();
                borderStyleDictionary.setWidth(1);
                borderStyleDictionary.setStyle(PDBorderStyleDictionary.STYLE_SOLID);
                widget.setBorderStyle(borderStyleDictionary);
                widget.setPage(page);
                widget.setPrinted(true);

                PDAppearanceDictionary appearance = new PDAppearanceDictionary();
                Map<String, PDAppearanceStream> appearanceMap = new HashMap<String, PDAppearanceStream>();
                appearanceMap.put("Off", createRadioButtonAppearanceStream(document, widget, false));
                appearanceMap.put(button.getValue(), createRadioButtonAppearanceStream(document, widget, true));
                appearance.setNormalAppearance(appearanceMap);
                widget.setAppearance(appearance);
                widget.setAppearanceStream("Off");
                radioOptions.add(radioOption);
                page.getAnnotations().add(widget);

                addText(document, page, button.getName(), currentX + RADIO_BUTTON_SIZE + RADIO_LABEL_GAP, currentY + 4, false);
                currentX += optionWidth + RADIO_OPTION_GAP;
            }

            radioButton.setKids(radioOptions);
            acroForm.getFields().add(radioButton);
            radioButton.setValue(defaultValue);

        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private static PDAppearanceStream createCheckBoxAppearanceStream(final PDDocument document, PDAnnotationWidget widget, boolean on) throws IOException {
        PDRectangle rect = widget.getRectangle();
        PDAppearanceCharacteristicsDictionary appearanceCharacteristics = widget.getAppearanceCharacteristics();
        PDAppearanceStream yesAP = new PDAppearanceStream(document.getDocument().createCOSStream());
        yesAP.setBoundingBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
        yesAP.setResources(new PDResources());
        PDGamma backgroundColor = getBackgroundColor(appearanceCharacteristics);
        PDGamma borderColor = getBorderColor(appearanceCharacteristics);
        float lineWidth = getLineWidth(widget);
        StringBuilder appearance = new StringBuilder();
        appearance.append("q\n");
        appearance.append(toPdfColor(backgroundColor, false));
        appearance.append(rectangleCommand(0, 0, rect.getWidth(), rect.getHeight()));
        appearance.append("f\n");
        appearance.append(toPdfColor(borderColor, true));
        appearance.append(formatPdfNumber(lineWidth)).append(" w\n");
        appearance.append(rectangleCommand(lineWidth / 2, lineWidth / 2, rect.getWidth() - lineWidth, rect.getHeight() - lineWidth));
        appearance.append("S\n");

        if (on) {
            float startX = lineWidth + rect.getWidth() * 0.15f;
            float startY = rect.getHeight() * 0.45f;
            float midX = rect.getWidth() * 0.42f;
            float midY = lineWidth + rect.getHeight() * 0.18f;
            float endX = rect.getWidth() - lineWidth - rect.getWidth() * 0.12f;
            float endY = rect.getHeight() - lineWidth - rect.getHeight() * 0.18f;

            appearance.append("1 J\n1 j\n");
            appearance.append(formatPdfNumber(Math.max(1f, lineWidth * 1.5f))).append(" w\n");
            appearance.append(formatPdfNumber(startX)).append(" ").append(formatPdfNumber(startY)).append(" m\n");
            appearance.append(formatPdfNumber(midX)).append(" ").append(formatPdfNumber(midY)).append(" l\n");
            appearance.append(formatPdfNumber(endX)).append(" ").append(formatPdfNumber(endY)).append(" l\n");
            appearance.append("S\n");
        }

        appearance.append("Q\n");
        writeAppearanceStream(yesAP, appearance.toString());
        return yesAP;
    }

    private static PDAppearanceStream createRadioButtonAppearanceStream(final PDDocument document, PDAnnotationWidget widget, boolean on) throws IOException {
        PDRectangle rect = widget.getRectangle();
        PDAppearanceStream onAP = new PDAppearanceStream(document.getDocument().createCOSStream());
        onAP.setBoundingBox(new PDRectangle(rect.getWidth(), rect.getHeight()));
        onAP.setResources(new PDResources());
        PDAppearanceCharacteristicsDictionary appearanceCharacteristics = widget.getAppearanceCharacteristics();
        PDGamma backgroundColor = getBackgroundColor(appearanceCharacteristics);
        PDGamma borderColor = getBorderColor(appearanceCharacteristics);
        float lineWidth = getLineWidth(widget);
        float radius = Math.min(rect.getWidth() / 2, rect.getHeight() / 2);

        StringBuilder appearance = new StringBuilder();
        appearance.append("q\n");
        appearance.append(toPdfColor(backgroundColor, false));
        appearance.append(circlePath(rect.getWidth() / 2, rect.getHeight() / 2, radius));
        appearance.append("f\n");
        appearance.append(toPdfColor(borderColor, true));
        appearance.append(formatPdfNumber(lineWidth)).append(" w\n");
        appearance.append(circlePath(rect.getWidth() / 2, rect.getHeight() / 2, radius - lineWidth / 2));
        appearance.append("S\n");

        if (on) {
            appearance.append("0 0 0 rg\n");
            appearance.append(circlePath(rect.getWidth() / 2, rect.getHeight() / 2, (radius - lineWidth) / 2));
            appearance.append("f\n");
        }

        appearance.append("Q\n");
        writeAppearanceStream(onAP, appearance.toString());
        return onAP;
    }

    private static float getLineWidth(PDAnnotationWidget widget) {
        PDBorderStyleDictionary bs = widget.getBorderStyle();
        if (bs != null) {
            return bs.getWidth();
        }
        return 1;
    }

    private static String circlePath(float x, float y, float r) {
        float magic = r * 0.551784f;
        StringBuilder builder = new StringBuilder();
        builder.append(formatPdfNumber(x)).append(" ").append(formatPdfNumber(y + r)).append(" m\n");
        builder.append(formatPdfNumber(x + magic)).append(" ").append(formatPdfNumber(y + r)).append(" ")
                .append(formatPdfNumber(x + r)).append(" ").append(formatPdfNumber(y + magic)).append(" ")
                .append(formatPdfNumber(x + r)).append(" ").append(formatPdfNumber(y)).append(" c\n");
        builder.append(formatPdfNumber(x + r)).append(" ").append(formatPdfNumber(y - magic)).append(" ")
                .append(formatPdfNumber(x + magic)).append(" ").append(formatPdfNumber(y - r)).append(" ")
                .append(formatPdfNumber(x)).append(" ").append(formatPdfNumber(y - r)).append(" c\n");
        builder.append(formatPdfNumber(x - magic)).append(" ").append(formatPdfNumber(y - r)).append(" ")
                .append(formatPdfNumber(x - r)).append(" ").append(formatPdfNumber(y - magic)).append(" ")
                .append(formatPdfNumber(x - r)).append(" ").append(formatPdfNumber(y)).append(" c\n");
        builder.append(formatPdfNumber(x - r)).append(" ").append(formatPdfNumber(y + magic)).append(" ")
                .append(formatPdfNumber(x - magic)).append(" ").append(formatPdfNumber(y + r)).append(" ")
                .append(formatPdfNumber(x)).append(" ").append(formatPdfNumber(y + r)).append(" c\n");
        builder.append("h\n");
        return builder.toString();
    }

    private static PDRectangle createRectangle(float x, float y, float width, float height) {
        PDRectangle rectangle = new PDRectangle();
        rectangle.setLowerLeftX(x);
        rectangle.setLowerLeftY(y);
        rectangle.setUpperRightX(x + width);
        rectangle.setUpperRightY(y + height);
        return rectangle;
    }

    private static float getPageRight(PDPage page) {
        return page.getMediaBox().getWidth() - PAGE_MARGIN;
    }

    private static float getRemainingPageWidth(PDPage page, float x) {
        return Math.max(0, getPageRight(page) - x);
    }

    private static float getTextWidth(PDFont font, String text, float fontSize) {
        if (text == null || text.length() == 0) {
            return 0;
        }

        try {
            return font.getStringWidth(text) / 1000f * fontSize;
        } catch (IOException e) {
            return text.length() * fontSize * 0.5f;
        }
    }

    private static float drawCoverageOptionsBlock(PDDocument document, PDAcroForm acroForm, PDPage page, float x, float y,
            String limitsFieldName, String limitsDefaultValue, String defenseGroupName, String defenseDefaultValue,
            String deductibleFieldName, String deductibleDefaultValue, String deductibleTypeGroupName,
            String deductibleTypeDefaultValue, String firstDollarDefenseFieldName, boolean firstDollarDefenseChecked) {
        addText(document, page, "Limits of Liability: $", x, y + 2, false);
        addField(acroForm, page, limitsFieldName, limitsDefaultValue, x + 100, y, 120, 15);
        addPlaceHolderText(document, page, LIMITS_PLACEHOLDER, x + 110, y - 10);
        y -= 38;

        addText(document, page, "Defense Expenses:", x, y + 2, false);
        addRadioButtons(document, acroForm, page, defenseGroupName, createDefenseExpenseButtons(), defenseDefaultValue, x + 145, y);
        y -= 48;

        addText(document, page, "Deductible: $", x, y + 2, false);
        addField(acroForm, page, deductibleFieldName, deductibleDefaultValue, x + 70, y, 80, 15);
        y -= 28;

        addText(document, page, "Deductible Type:", x, y + 2, false);
        addRadioButtons(document, acroForm, page, deductibleTypeGroupName, createDeductibleTypeButtons(),
                deductibleTypeDefaultValue, x + 110, y);
        y -= 28;

        addCheckBox(document, acroForm, page, firstDollarDefenseFieldName, firstDollarDefenseChecked, x, y);
        addTextInBox(document, page, FIRST_DOLLAR_DEFENSE_TEXT, x + 25, y + 4, getRemainingPageWidth(page, x + 25), false);
        return y - 40;
    }

    private static float fitFontSize(PDFont font, float preferredFontSize, String text, float maxWidth) {
        float textWidth = getTextWidth(font, text, preferredFontSize);
        if (maxWidth <= 0 || textWidth <= maxWidth) {
            return preferredFontSize;
        }

        return Math.max(MIN_TEXT_FONT_SIZE, preferredFontSize * maxWidth / textWidth);
    }

    private static COSDictionary createFieldDictionary(String fieldType) {
        COSDictionary dictionary = new COSDictionary();
        dictionary.setItem(COSName.FT, COSName.getPDFName(fieldType));
        return dictionary;
    }

    private static void initializeWidgetAnnotation(COSDictionary dictionary) {
        dictionary.setItem(COSName.TYPE, COSName.getPDFName("Annot"));
        dictionary.setItem(COSName.SUBTYPE, COSName.getPDFName(WIDGET_SUBTYPE));
    }

    private static PDGamma createColor(float r, float g, float b) {
        PDGamma color = new PDGamma();
        color.setR(r);
        color.setG(g);
        color.setB(b);
        return color;
    }

    private static PDGamma getBorderColor(PDAppearanceCharacteristicsDictionary appearanceCharacteristics) {
        if (appearanceCharacteristics != null && appearanceCharacteristics.getBorderColour() != null) {
            return appearanceCharacteristics.getBorderColour();
        }
        return createColor(0, 0, 0);
    }

    private static PDGamma getBackgroundColor(PDAppearanceCharacteristicsDictionary appearanceCharacteristics) {
        if (appearanceCharacteristics != null && appearanceCharacteristics.getBackground() != null) {
            return appearanceCharacteristics.getBackground();
        }
        return createColor(1, 1, 1);
    }

    private static String toPdfColor(PDGamma color, boolean stroking) {
        return formatPdfNumber(color.getR()) + " " + formatPdfNumber(color.getG()) + " "
                + formatPdfNumber(color.getB()) + (stroking ? " RG\n" : " rg\n");
    }

    private static String rectangleCommand(float x, float y, float width, float height) {
        return formatPdfNumber(x) + " " + formatPdfNumber(y) + " " + formatPdfNumber(width) + " "
                + formatPdfNumber(height) + " re\n";
    }

    private static String formatPdfNumber(float value) {
        String text = String.format(Locale.US, "%.4f", value);
        while (text.contains(".") && (text.endsWith("0") || text.endsWith("."))) {
            text = text.substring(0, text.length() - 1);
        }
        return text.isEmpty() ? "0" : text;
    }

    private static void writeAppearanceStream(PDAppearanceStream appearanceStream, String content) throws IOException {
        OutputStream outputStream = appearanceStream.getStream().createUnfilteredStream();
        try {
            outputStream.write(content.getBytes("ISO-8859-1"));
        } finally {
            outputStream.close();
        }
    }

    private static void addImageToPage(PDDocument pdDoc, PDPage pdPage, float x, float y, float width, float height) {
        try {
            File imgFile = new File("D:/ISMIELogo.jpg");
            if (imgFile.exists()) {
                BufferedImage bufferedImage = ImageIO.read(imgFile);
                PDXObjectImage pdImage = new PDJpeg(pdDoc, bufferedImage);
                try (PDPageContentStream contentStream = new PDPageContentStream(pdDoc, pdPage, true, true, true)) {
                    contentStream.drawXObject(pdImage, x, y, width, height);
                }
            } else {
                System.out.println("Warning: Logo image not found at D:/ISMIELogo.jpg. Skipping image draw.");
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawFirmProfilePage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            addImageToPage(document, page, x, y, 150, 40);
            y -= 30;
            addText(document, page, "LAWYERS PROFESSIONAL LIABILITY APPLICATION", x + 120, y, true);
            y -= 25;
            addText(document, page, "NOTICE: COVERAGE FOR WHICH THIS APPLICATION IS MADE IS WRITTEN ON A CLAIMS MADE AND REPORTED", x, y, false);
            y -= 15;
            float inlineX = addInlineTextSegment(document, page, "BASIS MEANING, EXCEPT AS OTHERWISE PROVIDED, COVERAGE APPLIES ONLY TO ", x, y, false);
            addInlineTextSegment(document, page, "CLAIMS ", inlineX, y, true);
            y -= 15;
            inlineX = addInlineTextSegment(document, page, "FIRST MADE AGAINST THE ", x, y, false);
            inlineX = addInlineTextSegment(document, page, "INSURED", inlineX, y, true);
            inlineX = addInlineTextSegment(document, page, " AND REPORTED TO THE ", inlineX, y, false);
            inlineX = addInlineTextSegment(document, page, "INSURER", inlineX, y, true);
            inlineX = addInlineTextSegment(document, page, " DURING THE ", inlineX, y, false);
            addInlineTextSegment(document, page, "POLICY PERIOD", inlineX, y, true);
            y -= 15;
            addTextInLine(document, page, "OR DURING ANY APPLICABLE EXTENDED REPORTING PERIOD.", x, y, false);

            y -= 18;
            y = addWrappedText(document, page,
                    "CAREFULLY READ THE ENTIRE POLICY FOR WHICH THIS APPLICATION IS MADE. WORDS AND PHRASES WHICH ARE PRINTED IN BOLD TYPEFACE HAVE SPECIFIC MEANING AND ARE DEFINED IN SECTION IV. OF THE POLICY.",
                    x, y, 560, regularFont, 8f, 9f);
            y -= 3;
            y = addWrappedText(document, page,
                    "THE APPLICATION, ITS ATTACHMENTS AND ALL PREVIOUS APPLICATIONS AND THEIR ATTACHMENTS SHALL SERVE AS THE BASIS OF THE POLICY, AND SHALL BECOME PART OF SUCH POLICY SHOULD A POLICY BE ISSUED, AS IF PHYSICALLY ATTACHED. THE INSURER RELIES UPON THE APPLICATION IN ISSUING THE POLICY. COMPLETION OF THIS APPLICATION DOES NOT IN ANY WAY IMPLY SUCH COVERAGE UNDER THE POLICY. COVERAGE IS AFFORDED ONLY IF AND TO THE EXTENT INDICATED BY THE TERMS AND CONDITIONS OF THE POLICY IF ISSUED.",
                    x, y, 560, regularFont, 8f, 9f);
            y -= 3;
            y = addWrappedText(document, page,
                    "Wherever the word \"You, Your or Firm\" is used, it will be deemed to include all attorneys within the firm and any predecessor firms.",
                    x, y, 560, regularFont, 8f, 9f);

            y -= 15;
            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "FIRM PROFILE", x, y, 570, 15, x + 5, y + 4);

            y -= 25;
            addText(document, page, "1.  Firm Name:", x, y + 2, false);
            addField(acroForm, page, "firmName", " FirmName", x + 85, y, 485, 15);
            y -= 12;
            addPlaceHolderText(document, page, "Legal name of the Firm to be insured", x + 250, y + 1);

            y -= 25;
            addText(document, page, "Address:", x + 25, y + 2, false);
            addField(acroForm, page, "address", "MyAddress", x + 85, y, 280, 15);
            addText(document, page, "County:", x + 380, y + 2, false);
            addField(acroForm, page, "county", "MyCounty", x + 430, y, 140, 15);
            y -= 12;
            addPlaceHolderText(document, page, "Physical location of Principal office", x + 150, y + 1);

            y -= 25;
            addText(document, page, "Address Line 2:", x, y + 2, false);
            addField(acroForm, page, "address2", "MyAddress Line 2", x + 85, y, 485, 15);

            y -= 25;
            addText(document, page, "City:", x + 40, y + 2, false);
            addField(acroForm, page, "city", "MyCity", x + 85, y, 140, 15);
            addText(document, page, "State:", x + 240, y + 2, false);
            addField(acroForm, page, "state", "MyState", x + 280, y, 100, 15);
            addText(document, page, "Zip:", x + 400, y + 2, false);
            addField(acroForm, page, "zip", "MyZip", x + 430, y, 140, 15);

            y -= 30;
            addText(document, page, "2.  When would you like your insurance to start?", x, y + 2, false);
            addField(acroForm, page, "policyEffectiveDate", "mm/dd/yyyy", x + 250, y, 150, 15);
            y -= 12;
            addPlaceHolderText(document, page, "mm/dd/yyyy", x + 280, y + 1);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawRect(PDDocument document, PDPage page, Color color, PDRectangle rect, boolean fill, String label, float startX, float startY, float width, float height, float labelX, float labelY) {
        try (PDPageContentStream contentStream = new PDPageContentStream(document, page, true, true, true)) {
            contentStream.addRect(startX, startY, width, height);
            if (fill) {
                contentStream.setNonStrokingColor(color);
                contentStream.fill(1);
                contentStream.addRect(startX, startY, width, height);
                contentStream.setStrokingColor(Color.BLACK);
                contentStream.setLineWidth(0.5f);
                contentStream.stroke();
            } else {
                contentStream.setStrokingColor(color);
                contentStream.stroke();
            }
            contentStream.beginText();
            contentStream.moveTextPositionByAmount(labelX, labelY);
            contentStream.setFont(boldFont, 11);
            contentStream.setNonStrokingColor(Color.BLACK);
            contentStream.drawString(label);
            contentStream.endText();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawInsuranceHistory(PDAcroForm acroForm, PDDocument document) {
        try {
            // Reuse the first page created by drawFirmProfilePage
            PDPage page = (PDPage) document.getDocumentCatalog().getAllPages().get(0);
            float x = 20;
            float y = 365;

            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "INSURANCE HISTORY", x, y, 570, 15, x + 5, y + 4);
            y -= 25;

            addText(document, page, "3.  Do you currently carry professional liability insurance?", x, y, false);
            addYesNoButtons(document, acroForm, page, "insurance_history_current_coverage", "Y", x + 350, y - 4);
            y -= 30;

            addTextInLine(document, page, "If \"Yes\" , provide the information requested below:", x, y, false);
            y -= 25;

            addText(document, page, "Insurance Company (not broker/agent):", x, y + 2, false);
            addField(acroForm, page, "insuranceCompany", "Starstone", x + 210, y, 160, 15);

            addText(document, page, "Policy Expiration Date:", x + 380, y + 2, false);
            addField(acroForm, page, "policyExpirationDate", "mm/dd/yyyy", x + 500, y, 70, 15);
            y -= 12;
            addPlaceHolderText(document, page, "mm/dd/yyyy", x + 505, y + 1);
            y -= 25;
            y = drawCoverageOptionsBlock(document, acroForm, page, x, y, "limitsOfLiability", "250,000/500,000",
                    "insurance_history_defense_expenses", "REDUCE", "deductible", "5,000",
                    "insurance_history_deductible_type", "PER_CLAIM", "firstDollarDefense", false);

            addText(document, page, "Indicate the prior acts date (also known as retroactive date) for your policy:", x, y + 2, false);
            addField(acroForm, page, "priorActsDate", "MM/DD/YYYY", x + 380, y, 80, 15);
            y -= 12;
            addPlaceHolderText(document, page, "MM/DD/YYYY", x + 385, y + 1);

            addText(document, page, "Premium: $", x + 470, y + 13, false);
            addField(acroForm, page, "premium", "", x + 530, y + 10, 40, 15);
            y -= 25;

            addText(document, page, "If your current policy has Full prior acts, please provide the number of years of continuous insurance:", x, y + 2, false);
            addField(acroForm, page, "continuousInsuranceYears", "", x + 530, y, 40, 15);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
  
    private static void drawCoverageAndAttorneysPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            // 1. COVERAGE SECTION
            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "COVERAGE", x, y, 570, 15, x + 5, y + 4);
            
            y -= 25;
            addText(document, page, "4.  Indicate your desired coverage selection:", x, y, false);
            
            y -= 25;
            y = drawCoverageOptionsBlock(document, acroForm, page, x, y, "desiredLimitsOfLiability", "500,000/1,500,000",
                    "coverage_defense_expenses", "REDUCE", "desiredDeductible", "2,500",
                    "coverage_deductible_type", "PER_CLAIM", "desiredFirstDollarDefense", true);

            // 2. ATTORNEYS SECTION
            drawRect(document, page, color, rect, true, "ATTORNEYS", x, y, 570, 15, x + 5, y + 4);
            y -= 25;
            
            addText(document, page, "5.  List all of your attorneys:", x, y, false);
            y -= 25;

            // Draw Table Headers
            int[] colWidths = {120, 80, 90, 60, 90, 100};
            String[] headers = {
                "Attorney Name", "*Attorney Designation", "States Licensed", 
                "Annual Hours", "Date Joined", "# Years in Practice"
            };
            
            float currentX = x;
            for (int i = 0; i < headers.length; i++) {
                addTextInBox(document, page, headers[i], currentX + 3, y, colWidths[i] - 6, true);
                currentX += colWidths[i];
            }
            
            y -= 25;

            // Draw 3 Empty Rows for Attorney Entries
            for (int row = 1; row <= 3; row++) {
                currentX = x;
                addField(acroForm, page, "attorneyName_" + row, "", currentX, y, colWidths[0] - 5, 15);
                currentX += colWidths[0];
                
                addField(acroForm, page, "attorneyDesignation_" + row, "", currentX, y, colWidths[1] - 5, 15);
                currentX += colWidths[1];
                
                addField(acroForm, page, "statesLicensed_" + row, "", currentX, y, colWidths[2] - 5, 15);
                currentX += colWidths[2];
                
                addField(acroForm, page, "annualHours_" + row, "", currentX, y, colWidths[3] - 5, 15);
                currentX += colWidths[3];
                
                addField(acroForm, page, "dateJoined_" + row, "", currentX, y, colWidths[4] - 5, 15);
                currentX += colWidths[4];
                
                addField(acroForm, page, "yearsInPractice_" + row, "", currentX, y, colWidths[5] - 5, 15);
                
                y -= 20;
            }

            y -= 15;
            addPlaceHolderText(document, page, "*Attorney Designations:", x, y);
            y -= 10;
            addPlaceHolderText(document, page, "A=Associate, E=Employee, IC=Independent Contractor, OC=Of Counsel, P=Partner, RP=Retired Partner, O=Owner, S=Solo Practitioner", x, y);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    private static void drawAreaOfPracticePage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            // AREA OF PRACTICE HEADER
            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "AREA OF PRACTICE", x, y, 570, 15, x + 5, y + 4);

            y -= 25;
            addText(document, page, "6. a. Enter the percentage of revenue for each area below in the past fiscal year.", x, y, false);
            y -= 12;
            addPlaceHolderText(document, page, "Indicate percentages in whole numbers next to the type of law the firm practices:", x + 15, y);
            y -= 25;

            // TABLE HEADERS
            addText(document, page, "AREA OF PRACTICE", x + 5, y, true);
            addText(document, page, "% OF REVENUE", x + 200, y, true);
            addText(document, page, "AREA OF PRACTICE", x + 295, y, true);
            addText(document, page, "% OF REVENUE", x + 490, y, true);
            y -= 20;

            // Define left and right columns (abbreviated for brevity, add the rest as needed)
            String[] leftCol = {
                "1. Administrative or Regulatory", "2. Admiralty and Maritime", "3. Alternate Dispute Resolution",
                "4. Anti-trust", "5. Appellate Practice", "6. Aviation", "7. Bankruptcy/Insolvency(1)",
                "8. Civil Litigation - Defense", "9. Civil Litigation - Plaintiff(7)", "10. Civil Rights/Discrimination",
                "11. Collections / Repossession(2)", "12. Communications / Media", "13. Construction", 
                "14. Construction Lit - Defense", "15. Construction Lit - Plaintiff(7)", "16. Copyright / Trademark(3)",
                "17. Corp/Commercial Lit - Def", "18. Corp/Commercial Lit - Plain(7)", "19. Corporate/Commercial",
                "20. Creditor Debtor Rights", "21. Criminal Defense", "22. Education", "23. Elder Law", 
                "24. Employee Benefits (ERISA)", "25. Employment", "26. Entertainment / Sports", "27. Environmental", 
                "28. Family Law(4)", "29. Financial Institution/Banking(5)", "30. Government/Municipal(6)", 
                "31. Healthcare", "32. Immigration", "33. Insurance Defense"
            };

            String[] rightCol = {
                "34. International", "35. Investment Counseling", "36. Juvenile or Guardianship",
                "37. Labor Management", "38. Labor Union", "39. Litigation Other - Defense", 
                "40. Litigation Other - Plaintiff(7)", "41. Mass Tort Lit - Defense", "42. Mass Tort Lit - Plaintiff(7)",
                "43. Medical Malpractice - Def", "44. Medical Malpractice - Plain(7)", "45. Mergers and Acquisitions",
                "46. Natural Resources", "47. Non-Medical Malpractice - Def", "48. Non-Medical Malpractice - Plain(7)",
                "49. Non-Profit / Charities", "50. Patent", "51. Personal Injury Lit - Defense",
                "52. Personal Injury Lit - Plaintiff(7)", "53. Product Liability Lit - Defense", 
                "54. Product Liability Lit - Plaintiff(7)", "55. Real Estate Commercial(8)", "56. Real Estate Residential(8)",
                "57. Securities Litigation", "58. Social Security / Disability", "59. Tax(9)", 
                "60. Traffic or DUI/DWI Defense", "61. Trusts/Estates/Wills(10)", "62. Utilities", 
                "63. Workers Compensation Def", "64. Workers Compensation Plain", "65. Other", "Total (must equal 100%)"
            };

            float startY = y;

            // DRAW LEFT COLUMN
            for (int i = 0; i < leftCol.length; i++) {
                addText(document, page, leftCol[i], x, y + 2, false);
                addField(acroForm, page, "rev_left_" + i, "0%", x + 200, y, 40, 15);
                y -= 16;
            }

            // DRAW RIGHT COLUMN
            y = startY; // Reset Y for the right column
            for (int i = 0; i < rightCol.length; i++) {
                addText(document, page, rightCol[i], x + 290, y + 2, false);
                addField(acroForm, page, "rev_right_" + i, i == rightCol.length - 1 ? "100%" : "0%", x + 490, y, 40, 15);
                y -= 16;
            }

            y -= 8;
            y = addWrappedText(document, page,
                    "If you practice in any area(s) above with a numerical notation(s), complete the associated Supplement: (1) Bankruptcy, (2) Collections / Repossession, (3) Copyright / Trademark, (4) Family Law, (5) Financial Institution, (6) Government, (7) Plaintiff Litigation, (8) Real Estate, (9) Tax, (10) Trusts, Wills, Estate, Probate, (11) Corporate/Commercial/Business.",
                    x, y, 560, italicFont, 7.2f, 8.5f);

            // CANNABIS QUESTION
            y -= 25;
            addText(document, page, "6. b. Does any aspect of your practice or professional services relate to cannabis or the cannabis", x, y, false);
            y -= 12;
            addText(document, page, "industry in any way?", x + 15, y, false);
            
            addYesNoButtons(document, acroForm, page, "area_of_practice_cannabis", "N", x + 150, y - 2);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
    private static void drawAboutYourFirmAndPracticeManagementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            // ABOUT YOUR FIRM HEADER
            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "ABOUT YOUR FIRM", x, y, 570, 15, x + 5, y + 4);

            y -= 25;
            addText(document, page, "7. What year was your firm established?", x, y + 2, false);
            addField(acroForm, page, "yearEstablished", "2001", x + 250, y, 60, 15);

            y -= 25;
            addText(document, page, "8. What was your estimated revenue for last year?", x, y + 2, false);
            
            y -= 20;
            // Simulated Radio Buttons for Revenue Bracket
            addCheckBox(document, acroForm, page, "revBracket1", false, x + 15, y);
            addText(document, page, "$0 - $100,000", x + 35, y + 4, false);
            addCheckBox(document, acroForm, page, "revBracket2", false, x + 150, y);
            addText(document, page, "$100,000 - $250,000", x + 170, y + 4, false);
            addCheckBox(document, acroForm, page, "revBracket3", true, x + 300, y);
            addText(document, page, "$250,000 - $500,000", x + 320, y + 4, false);
            
            y -= 25;
            addText(document, page, "9. What is the number of non attorney support staff?", x, y + 2, false);
            addField(acroForm, page, "supportStaffCount", "45", x + 280, y, 40, 15);

            y -= 25;
            addText(document, page, "10. Are there any other entities under which you provide professional services?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q10_entities", "Y", x + 450, y);
            
            y -= 15;
            addText(document, page, "If 'Yes', please list:", x + 15, y + 2, false);
            addField(acroForm, page, "otherEntitiesList", "kllkj", x + 120, y, 350, 15);

            y -= 25;
            addText(document, page, "11. If solo practitioner, do you have a backup attorney?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q11_backup", "N", x + 450, y);

            y -= 25;
            addText(document, page, "12. Have you acquired or merged with another firm in the past 10 years?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q12_merged", "Y", x + 450, y);

            y -= 20;
            addText(document, page, "a. If \"Yes\", were you the majority successor in interest to the financial assets and liabilities of the", x + 15, y + 2, false);
            y -= 13;
            addText(document, page, "acquired or merged firm?", x + 25, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q12a_majority_successor", "N", x + 450, y);

            y -= 20;
            addText(document, page, "b. If \"Yes\", do you desire coverage for this entity as a predecessor firm?", x + 15, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q12b_predecessor_coverage", "N", x + 450, y);

            y -= 16;
            addPlaceHolderText(document, page, "If \"Yes\" to a or b above, complete the Predecessor Firm Supplement.", x + 15, y);

            y -= 30;
            
            // PRACTICE MANAGEMENT HEADER
            drawRect(document, page, color, rect, true, "PRACTICE MANAGEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 25;
            addText(document, page, "13. Do you maintain a central docket control or diary system?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q13_docket", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "14. Procedures for identifying conflicts of interest?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q14_conflicts", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "15. Do you use engagement letters / fee agreements?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q15_engagement", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "16. Are declinations or non-engagement letters issued?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q16_declinations", "Y", x + 450, y);
            
            y -= 25;
            addText(document, page, "17. Moved to withdraw at request of client in past 2 years?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q17_withdraw", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "18. Initiated lawsuits to collect unpaid fees in past 3 years?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q18_feesuit", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "19. Provide investment advice / control client funds?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q19_investments", "Y", x + 450, y);
            
            y -= 25;
            addText(document, page, "20. Any client represent more than 50% of annual revenue?", x, y + 2, false);
            addYesNoButtons(document, acroForm, page, "q20_majorityClient", "Y", x + 450, y);

            // Q20 Sub-Table
            y -= 25;
            addText(document, page, "Client Name:", x + 15, y + 2, false);
            addField(acroForm, page, "q20_client1", "jkkljkl", x + 85, y, 100, 15);
            addText(document, page, "Services:", x + 195, y + 2, false);
            addField(acroForm, page, "q20_services1", "jlkjkl", x + 245, y, 100, 15);
            addText(document, page, "%:", x + 355, y + 2, false);
            addField(acroForm, page, "q20_pct1", "10", x + 375, y, 30, 15);
            addText(document, page, "Year:", x + 415, y + 2, false);
            addField(acroForm, page, "q20_year1", "2001", x + 445, y, 50, 15);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    // Helper method to quickly generate Yes/No radio groups to save space
    private static void addYesNoButtons(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName, String defaultValue, float x, float y) {
        addRadioButtons(document, acroForm, page, groupName, createYesNoButtons(), defaultValue, x, y);
    }
    private static void drawSecuritiesAndSharedOfficePage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            addText(document, page, "21. Do you have public figures as clients? (e.g. Entertainment, Politics or Sports)", x, y, false);
            addYesNoButtons(document, acroForm, page, "q21_public_figures", "N", x + 450, y);

            y -= 25;
            addText(document, page, "If \"Yes\": a. Are you acting as an agent for such clients?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q21a_agent", "N", x + 450, y);

            y -= 25;
            y = addWrappedText(document, page,
                    "b. Are you providing business management or negotiation of performance or professional contracts for such clients?",
                    x + 15, y, 410, false);
            addYesNoButtons(document, acroForm, page, "q21b_management", "N", x + 450, y + 13);

            y -= 8;
            y = addWrappedText(document, page,
                    "c. Are you providing money management or investment advice services to such clients?",
                    x + 15, y, 410, false);
            addYesNoButtons(document, acroForm, page, "q21c_money_management", "N", x + 450, y + 13);

            y -= 22;
            addText(document, page, "22. At any time in the past five years, have you provided legal services related to publically traded", x, y, false);
            y -= 15;
            addText(document, page, "securities transactions or securities that are not exempt from registration, investment vehicles or", x + 15, y, false);
            y -= 15;
            addText(document, page, "ventures, hedge or other investment funds?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q22_securities", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "If \"Yes\", please identify and explain the relevant legal services.", x + 15, y, false);
            y -= 20;
            addField(acroForm, page, "q22_explanation", "hkjkjh", x + 15, y, 550, 15);

            y -= 35;
            addText(document, page, "23. In the past five years have you served as general counsel, CEO, chairman, president, officer,", x, y, false);
            y -= 15;
            addText(document, page, "director or member of an internal committee for a publically traded company or any financial", x + 15, y, false);
            y -= 15;
            addText(document, page, "institution?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q23_officer", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "24. Is your office or suite shared with attorneys who are not members of your firm?", x, y, false);
            addYesNoButtons(document, acroForm, page, "q24_sharedOffice", "Y", x + 450, y);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawUnderwritingInformationPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "UNDERWRITING INFORMATION", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "25. Does your current policy exclude coverage for any attorney, predecessor firms, firm affiliates,", x, y, false);
            y -= 15;
            addText(document, page, "clients, specific engagements or other circumstances?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q25_exclude", "Y", x + 450, y);
            
            y -= 25;
            addText(document, page, "If \"Yes\", please describe:", x + 15, y, false);
            addField(acroForm, page, "q25_explanation", "kjhjk", x + 150, y - 2, 415, 15);

            y -= 35;
            addText(document, page, "26. Does your current policy include lateral hire coverage for any of the firm's current attorneys?", x, y, false);
            addYesNoButtons(document, acroForm, page, "q26_lateral", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "27. Do you have care, custody or control over any funds or accounts of any of your clients, including", x, y, false);
            y -= 15;
            addText(document, page, "but not limited to escrow or trust accounts?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q27_escrow", "N", x + 450, y);

            y -= 25;
            addText(document, page, "If \"Yes\": a. In the past year, approximately how many disbursement transactions have you executed", x + 15, y, false);
            y -= 15;
            addText(document, page, "from your client funds account?", x + 25, y, false);
            addField(acroForm, page, "q27a_disbursement_transactions", "", x + 245, y - 2, 80, 15);

            y -= 25;
            addText(document, page, "b. How many people at your firm have the authority to disburse funds out of your client", x + 15, y, false);
            y -= 15;
            addText(document, page, "accounts, or to change payment instructions, payment accounts or addresses?", x + 25, y, false);
            addField(acroForm, page, "q27b_disbursement_authority_count", "", x + 430, y - 2, 60, 15);

            y -= 25;
            y = addYesNoQuestion(document, acroForm, page, "q27c_authenticate_changes", "N",
                    "c. Do you authenticate all changes to payment instructions, account numbers and addresses via outbound phone call to the documented receiving party?",
                    x + 15, y);

            y -= 8;
            y = addYesNoQuestion(document, acroForm, page, "q27d_protocols", "N",
                    "d. Do you have documented protocols and authority level sign-off for all changes to payment instructions, account numbers and addresses of clients, vendors and third parties?",
                    x + 15, y);

            y -= 35;
            addText(document, page, "28. Do you have a fraud security awareness program that all employees are briefed on?", x, y, false);
            addYesNoButtons(document, acroForm, page, "q28_fraud", "N", x + 450, y);

            y -= 45;
            addText(document, page, "29. If your firm has three or more attorneys, please provide your professional liability insurance history", x, y, false);
            y -= 15;
            addText(document, page, "for the past three years:", x + 15, y, false);

            y -= 25;
            // Draw Insurance History Table Headers
            String[] headers = {"Insurance Carrier", "Policy Period", "Limit / Deductible", "Number of Attorneys", "Premium"};
            int[] widths = {120, 100, 150, 100, 100};
            float currentX = x;
            for (int i = 0; i < headers.length; i++) {
                addTextInBox(document, page, headers[i], currentX + 3, y, widths[i] - 6, true);
                currentX += widths[i];
            }

            y -= 20;
            // Row 1
            currentX = x;
            addField(acroForm, page, "hist_carrier_1", "kljljkljik", currentX, y, widths[0] - 5, 15);
            currentX += widths[0];
            addField(acroForm, page, "hist_period_1", "2001-2002", currentX, y, widths[1] - 5, 15);
            currentX += widths[1];
            addField(acroForm, page, "hist_limit_1", "122222/112312132", currentX, y, widths[2] - 5, 15);
            currentX += widths[2];
            addField(acroForm, page, "hist_attys_1", "5", currentX, y, widths[3] - 5, 15);
            currentX += widths[3];
            addField(acroForm, page, "hist_premium_1", "5656", currentX, y, widths[4] - 5, 15);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawPastClaimsPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            PDRectangle rect = new PDRectangle();
            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, rect, true, "PAST CLAIMS", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "30. After inquiry of all attorneys and staff of the firm, within the past five years have any past or present personnel:", x, y, false);
            
            y -= 25;
            addText(document, page, "a. been the subject of any regulatory investigation or inquiry; suspended or disbarred from practice;", x + 15, y, false);
            y -= 15;
            addText(document, page, "or charged, indicted or been convicted of any criminal charge?", x + 25, y, false);
            addYesNoButtons(document, acroForm, page, "q30a_investigation", "N", x + 450, y);

            y -= 22;
            addText(document, page, "If \"Yes\", please provide details and dates:", x + 25, y, false);
            addField(acroForm, page, "q30a_details", "", x + 245, y - 2, 300, 15);

            y -= 35;
            addText(document, page, "b. know of any professional liability claims made against the firm, its affiliates or its personnel?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q30b_claims", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "c. become aware of any act, error or omission or fee dispute which might become the basis of", x + 15, y, false);
            y -= 15;
            addText(document, page, "a claim against the firm or its personnel?", x + 25, y, false);
            addYesNoButtons(document, acroForm, page, "q30c_potentialClaims", "N", x + 450, y);

            y -= 35;
            addText(document, page, "NOTE: THE POLICY FOR WHICH THIS APPLICATION IS BEING MADE SHALL NOT APPLY TO ANY INCIDENTS", x, y, true);
            y -= 15;
            addText(document, page, "OR CLAIMS DETAILED OR WHICH SHOULD HAVE BEEN DETAILED IN QUESTION 30 a, b or c ABOVE.", x, y, true);

            y -= 22;
            addWrappedText(document, page,
                    "If \"Yes\" to 30 b or c above, complete the CLAIM SUPPLEMENT for each claim or potential claim.",
                    x, y, 550, false);
            
            y -= 35;
            addText(document, page, "31. Within the past five years has the firm or its attorneys been declined, canceled, or non-renewed", x, y, false);
            y -= 15;
            addText(document, page, "for professional liability insurance for any reason? (Not applicable to Missouri firms)", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "q31_declined", "N", x + 450, y);

            y -= 22;
            addText(document, page, "If \"Yes\", please provide dates and reasons:", x + 15, y, false);
            addField(acroForm, page, "q31_details", "", x + 245, y - 2, 300, 15);

            y -= 38;
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "CONTACT INFORMATION", x, y, 570, 15, x + 5, y + 4);

            y -= 28;
            addText(document, page, "32. Primary Contact Name:", x, y, false);
            addField(acroForm, page, "primaryContactName", "", x + 145, y - 2, 135, 15);
            addText(document, page, "Secondary Contact Name:", x + 300, y, false);
            addField(acroForm, page, "secondaryContactName", "", x + 440, y - 2, 130, 15);

            y -= 22;
            addText(document, page, "Phone Number:", x, y, false);
            addField(acroForm, page, "primaryPhone", "(544)554-4545", x + 145, y - 2, 135, 15);
            addText(document, page, "Secondary Phone Number:", x + 300, y, false);
            addField(acroForm, page, "secondaryPhone", "", x + 450, y - 2, 120, 15);

            y -= 22;
            addText(document, page, "Email:", x, y, false);
            addField(acroForm, page, "primaryEmail", "test1@abc.com", x + 145, y - 2, 135, 15);
            addText(document, page, "Secondary Email:", x + 300, y, false);
            addField(acroForm, page, "secondaryEmail", "", x + 415, y - 2, 155, 15);

            y -= 22;
            addText(document, page, "Website Address:", x, y, false);
            addField(acroForm, page, "websiteAddress", "", x + 145, y - 2, 220, 15);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawContactInformationPage(PDAcroForm acroForm, PDDocument document) {
        // Contact information is rendered at the bottom of drawPastClaimsPage to match the reference layout.
    }

    private static void drawFraudWarningsAndSignaturePage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = createPage(document);

            y = addWrappedText(document, page,
                    "ANY PERSON WHO KNOWINGLY AND WITH INTENT TO DEFRAUD ANY INSURANCE COMPANY OR OTHER PERSON FILES AN APPLICATION FOR INSURANCE OR STATEMENT OF CLAIM CONTAINING ANY MATERIALLY FALSE INFORMATION OR CONCEALS FOR THE PURPOSE OF MISLEADING, INFORMATION CONCERNING ANY FACT MATERIAL THERETO COMMITS A FRAUDULENT INSURANCE ACT, WHICH IS A CRIME AND SUBJECTS SUCH PERSON TO CRIMINAL AND CIVIL PENALTIES. (Not applicable in AL, AR, CO, DC, FL, KS, KY, LA, MD, ME, NJ, NM, NY, OH, OK, OR, RI, TN, VA, VT, WA or WV - see Additional Fraud Notices for these States below).",
                    x, y, 560, boldFont, 8f, 9f);

            y -= 8;
            addText(document, page, "ADDITIONAL FRAUD NOTICES", x, y, true);
            y -= 14;

            String[] notices = {
                    "NOTICE TO ALABAMA, ARKANSAS, LOUISIANA, NEW MEXICO, RHODE ISLAND AND WEST VIRGINIA APPLICANTS: Any person who knowingly presents a false or fraudulent claim for payment of a loss or benefit or knowingly presents false information in an application for insurance is guilty of a crime and may be subject to fines and confinement in prison.",
                    "NOTICE TO COLORADO APPLICANTS: It is unlawful to knowingly provide false, incomplete, or misleading facts or information to an insurance company for the purpose of defrauding or attempting to defraud the company. Penalties may include imprisonment, fines, denial of insurance, and civil damages.",
                    "NOTICE TO DISTRICT OF COLUMBIA APPLICANTS: WARNING: It is a crime to provide false or misleading information to an insurer for the purpose of defrauding the insurer or any other person. Penalties include imprisonment and/or fines. In addition, an insurer may deny insurance benefits if false information materially related to a claim was provided by the applicant.",
                    "NOTICE TO FLORIDA APPLICANTS: Any person who knowingly and with intent to injure, defraud, or deceive any insurer files a statement of claim or an application containing any false, incomplete, or misleading information is guilty of a felony of the third degree.",
                    "NOTICE TO KANSAS APPLICANTS: Any person who knowingly and with intent to defraud presents, causes to be presented or prepares with knowledge or belief that it will be presented to or by an insurer, purported insurer, broker or any agent thereof, any written, electronic, facsimile, magnetic, oral, or telephonic communication or statement as part of, or in support of, an application for the issuance of, or the rating of an insurance policy, or a claim for payment or other benefit pursuant to an insurance policy which such person knows to contain materially false information commits a fraudulent insurance act.",
                    "NOTICE TO KENTUCKY APPLICANTS: Any person who knowingly and with intent to defraud any insurance company or other person files an application for insurance containing any materially false information or conceals, for the purpose of misleading, information concerning any fact material thereto commits a fraudulent insurance act, which is a crime.",
                    "NOTICE TO MAINE APPLICANTS: It is a crime to knowingly provide false, incomplete or misleading information to an insurance company for the purpose of defrauding the company. Penalties may include imprisonment, fines or denial of insurance benefits.",
                    "NOTICE TO MARYLAND APPLICANTS: Any person who knowingly or willfully presents a false or fraudulent claim for payment of a loss or benefit or who knowingly or willfully presents false information in an application for insurance is guilty of a crime and may be subject to fines and confinement in prison.",
                    "NOTICE TO NEW JERSEY APPLICANTS: Any person who includes any false or misleading information on an application for an insurance policy is subject to criminal and civil penalties.",
                    "NOTICE TO NEW YORK APPLICANTS: Any person who knowingly and with intent to defraud any insurance company or other person files an application for insurance or statement of claim containing any materially false information, or conceals for the purpose of misleading, information concerning any fact material thereto, commits a fraudulent insurance act, which is a crime, and shall also be subject to a civil penalty not to exceed five thousand dollars and the stated value of the claim for each such violation.",
                    "NOTICE TO OHIO APPLICANTS: Any person who, with intent to defraud or knowing that he is facilitating a fraud against an insurer, submits an application or files a claim containing a false or deceptive statement is guilty of insurance fraud.",
                    "NOTICE TO OKLAHOMA APPLICANTS: WARNING: Any person who knowingly, and with intent to injure, defraud or deceive any insurer, makes any claim for the proceeds of an insurance policy containing any false, incomplete or misleading information is guilty of a felony.",
                    "NOTICE TO OREGON APPLICANTS: Any person who knowingly and with intent to defraud or solicit another to defraud the insurer by submitting an application containing a false statement as to any material fact may be violating state law.",
                    "NOTICE TO TENNESSEE, VIRGINIA AND WASHINGTON APPLICANTS: It is a crime to knowingly provide false, incomplete, or misleading information to an insurance company for the purpose of defrauding the company. Penalties include imprisonment, fines, and denial of insurance benefits.",
                    "NOTICE TO VERMONT APPLICANTS: Any person who knowingly presents a false statement in an application for insurance may be guilty of a criminal offense and subject to penalties under state law."
            };

            for (String notice : notices) {
                if (y < 85) {
                    page = createPage(document);
                    y = 740;
                }
                y = addWrappedText(document, page, notice, x, y, 560, regularFont, 7.2f, 8.5f);
                y -= 4;
            }

            if (y < 250) {
                page = createPage(document);
                y = 740;
            }

            y = addWrappedText(document, page,
                    "Completion and/or signing of this application does not bind the firm to purchase, nor the Insurer to provide, any insurance policy; however, no policy can be issued unless the application is properly completed, signed and dated.",
                    x, y, 560, false);
            y -= 6;
            y = addWrappedText(document, page,
                    "The signatory declares that (s)he is authorized by the firm to sign this application on behalf of all prospective Insureds and that to the best of his/her knowledge the statements herein are true. The signatory agrees that if the information supplied in this application and the materials submitted therewith should change between the date this application is signed and the effective date of the proposed insurance, the signatory shall immediately notify the Insurer.",
                    x, y, 560, false);
            y -= 6;
            y = addWrappedText(document, page,
                    "ALL WRITTEN STATEMENTS, SUPPLEMENTAL APPLICATION AND MATERIALS FURNISHED TO THE INSURER IN CONJUNCTION WITH THIS APPLICATION ARE INCORPORATED BY REFERENCE INTO THIS APPLICATION AND MADE A PART THEREOF, AND DEEMED ATTACHED HERETO.",
                    x, y, 560, boldFont, 8.5f, 10f);

            y -= 25;
            addText(document, page, "SIGNATURE*", x, y, true);
            addField(acroForm, page, "signatureField", "", x + 100, y - 2, 180, 15);
            addText(document, page, "PRINTED NAME*", x + 300, y, true);
            addField(acroForm, page, "printedNameField", "", x + 405, y - 2, 150, 15);

            y -= 28;
            addText(document, page, "TITLE OF SIGNATORY:", x, y, true);
            addField(acroForm, page, "titleField", "", x + 125, y - 2, 150, 15);
            addText(document, page, "DATE SIGNED:", x + 300, y, true);
            addField(acroForm, page, "dateSigned", "MM/DD/YYYY", x + 390, y - 2, 100, 15);

            y -= 22;
            addText(document, page, "*MUST BE SIGNED BY A DULY AUTHORIZED OFFICER OF THE FIRM ON BEHALF OF ALL INSUREDS", x, y, true);
            y -= 24;
            addText(document, page, "FLORIDA FIRMS ONLY:", x, y, true);
            addText(document, page, "Producer's Name", x + 130, y, false);
            addField(acroForm, page, "fl_producer_name", "", x + 225, y - 2, 130, 15);
            addText(document, page, "Producer's Florida License Number", x + 365, y, false);
            addField(acroForm, page, "fl_producer_license", "", x + 520, y - 2, 50, 15);
            y -= 22;
            addText(document, page, "IOWA FIRMS ONLY: Producer's Name:", x, y, true);
            addField(acroForm, page, "ia_producer_name", "", x + 205, y - 2, 180, 15);

        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private static void drawSupplementPages(PDAcroForm acroForm, PDDocument document) {
        LayoutCursor cursor = new LayoutCursor(document);
        drawPredecessorSupplementSection(acroForm, document, cursor);
        drawBankruptcySupplementSection(acroForm, document, cursor);
        drawCopyrightTrademarkSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawCollectionsSupplementSection(acroForm, document, cursor);
        drawCorporateSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawFamilyLawSupplementSection(acroForm, document, cursor);
        drawFinancialInstitutionSupplementSection(acroForm, document, cursor);
        drawGovernmentSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawPlaintiffLitigationSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawRealEstateSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawTaxSupplementSection(acroForm, document, cursor);
        drawTrustsSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawCannabisSupplementSection(acroForm, document, cursor);
        drawFeeSuitSupplementSection(acroForm, document, cursor);

        cursor.newPage();
        drawClaimSupplementSection(acroForm, document, cursor);
    }

    private static void drawSupplementHeader(PDDocument document, LayoutCursor cursor, String title) {
        cursor.ensure(32);
        drawRect(document, cursor.page, Color.LIGHT_GRAY, new PDRectangle(), true, title, 20, cursor.y, 570, 15, 25, cursor.y + 4);
        cursor.y -= 26;
    }

    private static void drawPredecessorSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "PREDECESSOR FIRM SUPPLEMENT (as required in Question 12)");
        String[] headers = {"Firm Name", "Acq/Merger Date", "Legal Entity", "# Attys Diss.", "# Attys Coverage",
                "Insurer", "ERP Bought?", "ERP Exp Date"};
        int[] widths = {105, 75, 70, 65, 75, 75, 60, 55};
        float currentX = 20;
        for (int i = 0; i < headers.length; i++) {
            addTextInBox(document, cursor.page, headers[i], currentX + 2, cursor.y, widths[i] - 4, true);
            currentX += widths[i];
        }
        cursor.y -= 19;
        for (int row = 1; row <= 2; row++) {
            currentX = 20;
            addField(acroForm, cursor.page, "grp_pred_firm_" + row, "", currentX, cursor.y, widths[0] - 5, 13);
            currentX += widths[0];
            addField(acroForm, cursor.page, "grp_pred_date_" + row, "", currentX, cursor.y, widths[1] - 5, 13);
            currentX += widths[1];
            addField(acroForm, cursor.page, "grp_pred_entity_" + row, "", currentX, cursor.y, widths[2] - 5, 13);
            currentX += widths[2];
            addField(acroForm, cursor.page, "grp_pred_dissolved_" + row, "", currentX, cursor.y, widths[3] - 5, 13);
            currentX += widths[3];
            addField(acroForm, cursor.page, "grp_pred_coverage_" + row, "", currentX, cursor.y, widths[4] - 5, 13);
            currentX += widths[4];
            addField(acroForm, cursor.page, "grp_pred_insurer_" + row, "", currentX, cursor.y, widths[5] - 5, 13);
            currentX += widths[5];
            addCompactYesNoButtons(document, acroForm, cursor.page, "grp_pred_erp_" + row, "N", currentX, cursor.y - 1);
            currentX += widths[6];
            addField(acroForm, cursor.page, "grp_pred_erp_date_" + row, "", currentX, cursor.y, widths[7] - 5, 13);
            cursor.y -= 22;
        }
        cursor.y -= 8;
    }

    private static void drawBankruptcySupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "BANKRUPTCY SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR BANKRUPTCY IN THE AREA OF PRACTICE TABLE IS GREATER THAN 35%.",
                20, cursor.y, 560, true);
        cursor.y -= 8;
        addSmallText(document, cursor.page, "1. Please indicate the percentage of bankruptcy cases which are:", 20, cursor.y, false);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "Personal Bankruptcies", 35, cursor.y, false);
        addField(acroForm, cursor.page, "grp_bankruptcy_personal_pct", "", 160, cursor.y - 2, 35, 13);
        addSmallText(document, cursor.page, "%", 200, cursor.y, false);
        addSmallText(document, cursor.page, "Commercial Bankruptcies", 235, cursor.y, false);
        addField(acroForm, cursor.page, "grp_bankruptcy_commercial_pct", "", 380, cursor.y - 2, 35, 13);
        addSmallText(document, cursor.page, "%", 420, cursor.y, false);
        addSmallText(document, cursor.page, "Total (must equal 100%)", 450, cursor.y, false);
        addField(acroForm, cursor.page, "grp_bankruptcy_total_pct", "", 555, cursor.y - 2, 30, 13);

        cursor.y -= 24;
        addSmallText(document, cursor.page, "2. How much of your bankruptcy practice involves the following:", 20, cursor.y, false);
        cursor.y -= 16;
        addSmallText(document, cursor.page, "Practice Type", 35, cursor.y, true);
        addSmallText(document, cursor.page, "Percentage", 320, cursor.y, true);
        addSmallText(document, cursor.page, "Average Case Value", 430, cursor.y, true);
        cursor.y -= 16;
        String[] rows = {"Bankruptcy Representation - Consumer", "Bankruptcy Representation - Commercial",
                "Bankruptcy Trustee - Consumer", "Bankruptcy Trustee - Commercial"};
        for (int i = 0; i < rows.length; i++) {
            addSmallText(document, cursor.page, rows[i], 35, cursor.y, false);
            addField(acroForm, cursor.page, "grp_bankruptcy_pct_" + i, "", 320, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 360, cursor.y, false);
            addSmallText(document, cursor.page, "$", 430, cursor.y, false);
            addField(acroForm, cursor.page, "grp_bankruptcy_value_" + i, "", 445, cursor.y - 2, 80, 13);
            cursor.y -= 16;
        }

        cursor.y -= 6;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q3", "N",
                "3. Do you use any third-party or outside company to finance bankruptcy litigation?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q4", "N",
                "4. Have you ever represented debtors in a bankruptcy proceeding where total debt exceeded $10 million?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q5", "N",
                "5. Do you have any affiliations, or referral arrangements with third party entities or other attorneys that offer services in debt settlement, debt resolution, debt consolidation, debt relief, credit counseling or attorneys fee financing?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q6", "N",
                "6. Do you have a due diligence process for certifying the truthfulness and accuracy of the debtors bankruptcy schedule?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q7", "N",
                "7. Do you use a review procedure for certification of the debtor's ability to pay?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q8", "N",
                "8. Do you use a uniform disclosure statement explaining the duties of the debtor in bankruptcy which is disseminated to all clients?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_bankruptcy_q9", "N",
                "9. Do you include a conspicuous statement in all advertising stating that the firm is acting as a debt relief agency and containing required disclosures?", 20, cursor.y);
        cursor.y -= 8;
    }

    private static void drawCopyrightTrademarkSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "COPYRIGHT / TRADEMARK SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_copy_q1", "N",
                "1. Do you provide services other than searches and filings?", 20, cursor.y);
        addSmallText(document, cursor.page, "If \"Yes\", please describe:", 35, cursor.y, false);
        addField(acroForm, cursor.page, "grp_copy_desc", "", 155, cursor.y - 2, 405, 13);
        cursor.y -= 26;
    }

    private static void drawCollectionsSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "COLLECTIONS SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        addSmallText(document, cursor.page, "1. Over the past three years what is the average number of cases the firm has handled per year?", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_col_cases", "", 500, cursor.y - 2, 50, 13);
        cursor.y -= 22;
        addSmallText(document, cursor.page, "2. What percentage of your collections practice are:", 20, cursor.y, false);
        cursor.y -= 16;
        addSmallText(document, cursor.page, "Consumer Collections?", 35, cursor.y, false);
        addField(acroForm, cursor.page, "grp_col_consumer", "", 160, cursor.y - 2, 35, 13);
        addSmallText(document, cursor.page, "%", 200, cursor.y, false);
        addSmallText(document, cursor.page, "Commercial Collections?", 240, cursor.y, false);
        addField(acroForm, cursor.page, "grp_col_commercial", "", 380, cursor.y - 2, 35, 13);
        addSmallText(document, cursor.page, "%", 420, cursor.y, false);
        addSmallText(document, cursor.page, "Total (must equal 100%)", 450, cursor.y, false);
        addField(acroForm, cursor.page, "grp_col_total", "", 555, cursor.y - 2, 30, 13);
        cursor.y -= 22;
        addSmallText(document, cursor.page, "3. What is the average debt amount for individual collections accounts?", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_col_debt_amount", "", 380, cursor.y - 2, 80, 13);
        cursor.y -= 20;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_col_q4", "N", "4. Do you use non-lawyer personnel to collect debts?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_col_q5", "N", "5. Do you own or provide any services to purchasers of debt or debt consolidators?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_col_q6", "N", "6. Within the past three years have you been a party to any claims or suits under the FDCPA?", 20, cursor.y);
        cursor.y -= 10;
    }

    private static void drawCorporateSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "CORPORATE / COMMERCIAL / BUSINESS SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_corp_q1", "N",
                "1. Do you provide corporate services other than general counsel/corporate governance, contract drafting and review, legal entity formations, employment contracts, partnership agreements, ERISA and employment benefit consulting?", 20, cursor.y);
        cursor.y = addWrappedSmallText(document, cursor.page,
                "If \"Yes\", provide a brief description of those corporate services not named above and, for each service, the percent of total income derived from such services in the past year.",
                35, cursor.y, 530, false);
        cursor.y -= 8;
        addSmallText(document, cursor.page, "Description", 45, cursor.y, true);
        addSmallText(document, cursor.page, "% of Total Income", 430, cursor.y, true);
        cursor.y -= 16;
        for (int i = 1; i <= 3; i++) {
            addField(acroForm, cursor.page, "grp_corp_desc_" + i, "", 45, cursor.y - 2, 350, 13);
            addField(acroForm, cursor.page, "grp_corp_pct_" + i, "", 430, cursor.y - 2, 45, 13);
            addSmallText(document, cursor.page, "%", 480, cursor.y, false);
            cursor.y -= 15;
        }
        cursor.y -= 5;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_corp_q2", "N",
                "2. Does the firm render services to publicly traded clients? (If \"Yes\", please explain below)", 20, cursor.y);
        addField(acroForm, cursor.page, "grp_corp_q2_desc", "", 35, cursor.y - 2, 520, 13);
        cursor.y -= 22;
        addSmallText(document, cursor.page, "3. With regard to corporate clients, does the firm or any member of the firm:", 20, cursor.y, false);
        cursor.y -= 16;
        String[] questions = {"a. Have a business relationship other than the rendering of legal services?",
                "b. Have authority to disburse funds for any corporate clients?",
                "c. Accept compensation on a commission basis or based on dollar value of sale?",
                "d. Accept securities in payment for legal services in lieu of legal fees?",
                "e. Perform due diligence on behalf of a prospective buyer of a business?"};
        for (int i = 0; i < questions.length; i++) {
            cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_corp_q3_" + i, "N", questions[i], 35, cursor.y);
        }
        addSmallText(document, cursor.page, "If \"Yes\" to any in a. through e. above, please provide a detailed explanation.", 35, cursor.y, false);
        addField(acroForm, cursor.page, "grp_corp_q3_desc", "", 35, cursor.y - 18, 520, 13);
        cursor.y -= 38;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_corp_q4", "N",
                "4. Has the firm or any member of the firm provided legal services or advice to a client who subsequently went insolvent, bankrupt, or into liquidation or receivership during the past two years?", 20, cursor.y);
    }

    private static void drawFamilyLawSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "FAMILY LAW SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR FAMILY LAW IN THE AREA OF PRACTICE TABLE IS GREATER THAN 35%.",
                20, cursor.y, 560, true);
        cursor.y -= 8;
        addSmallText(document, cursor.page, "1. Please complete the chart below for the past fiscal year for the Family Law services that you provide:", 20, cursor.y, false);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "% of Revenue", 200, cursor.y, true);
        addSmallText(document, cursor.page, "% of Revenue", 465, cursor.y, true);
        cursor.y -= 16;
        String[] left = {"a. Adoption", "b. Assisted Reproductive Technology", "c. Child Support", "d. Custody"};
        String[] right = {"e. Divorce - assets under $5M", "f. Divorce - assets over $5M", "g. Surrogacy", "h. Other (please describe):"};
        float startY = cursor.y;
        for (int i = 0; i < left.length; i++) {
            addSmallText(document, cursor.page, left[i], 35, cursor.y, false);
            addField(acroForm, cursor.page, "grp_family_left_" + i, "", 200, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 240, cursor.y, false);
            cursor.y -= 16;
        }
        cursor.y = startY;
        for (int i = 0; i < right.length; i++) {
            addSmallText(document, cursor.page, right[i], 305, cursor.y, false);
            addField(acroForm, cursor.page, "grp_family_right_" + i, "", 465, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 505, cursor.y, false);
            cursor.y -= 16;
        }
        cursor.y -= 4;
        addSmallText(document, cursor.page, "TOTAL (must equal 100%)", 305, cursor.y, true);
        addField(acroForm, cursor.page, "grp_family_total", "", 465, cursor.y - 2, 35, 13);
        addSmallText(document, cursor.page, "%", 505, cursor.y, false);
        cursor.y -= 26;
    }

    private static void drawFinancialInstitutionSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "FINANCIAL INSTITUTION SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        addSmallText(document, cursor.page, "1. With regard to any financial institution client(s) within the past five years, has any current or former attorney of the firm:", 20, cursor.y, false);
        cursor.y -= 18;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_fin_q1a", "N",
                "a. had any equity interest in or a loan commitment in or from said financial institution other than a mortgage on a personal residence?", 35, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_fin_q1b", "N",
                "b. performed services related to regulatory compliance, opinion letters, preferred loan documentation, foreclosure or loan workout?", 35, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_fin_q2", "N",
                "2. Is any institution which you have represented within the past five years currently or been previously under regulatory review by any state or government agency or had action taken against them?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_fin_q3", "N",
                "3. Has any financial institution for which you have done work in the past five years become bankrupt or insolvent?", 20, cursor.y);
        cursor.y -= 8;
    }

    private static void drawGovernmentSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "GOVERNMENT SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        addSmallText(document, cursor.page, "1. Please complete the information below for each city, town, county or municipality to whom you provide services:", 20, cursor.y, false);
        cursor.y -= 17;
        addSmallText(document, cursor.page, "Name", 35, cursor.y, true);
        addSmallText(document, cursor.page, "Services Provided", 230, cursor.y, true);
        cursor.y -= 16;
        for (int i = 1; i <= 2; i++) {
            addField(acroForm, cursor.page, "grp_gov_name_" + i, "", 35, cursor.y - 2, 170, 13);
            addField(acroForm, cursor.page, "grp_gov_services_" + i, "", 230, cursor.y - 2, 320, 13);
            cursor.y -= 16;
        }
        cursor.y -= 5;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_gov_q2", "N",
                "2. Are you providing bond work as part of your services?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_gov_q3", "N",
                "3. Are you providing services related to eminent domain?", 20, cursor.y);
    }

    private static void drawPlaintiffLitigationSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "PLAINTIFF LITIGATION SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "1. Please complete the following plaintiff litigation chart providing the approximate largest case size for the past fiscal year for each area of the firm's plaintiff litigation practice:",
                20, cursor.y, 560, false);
        cursor.y -= 8;
        addSmallText(document, cursor.page, "AREA OF LITIGATION", 35, cursor.y, true);
        addSmallText(document, cursor.page, "Largest Case Size", 380, cursor.y, true);
        cursor.y -= 16;
        String[] areas = {"a. Civil", "b. Construction", "c. Corporate / Commercial / Business",
                "d. Mass Tort Litigation / Class Action / Toxic Tort", "e. Medical Malpractice",
                "f. Personal Injury / Property Damage", "g. Products Liability", "h. Professional Liability (non-medical)", "i. Other"};
        for (int i = 0; i < areas.length; i++) {
            addSmallText(document, cursor.page, areas[i], 35, cursor.y, false);
            addSmallText(document, cursor.page, "$", 380, cursor.y, false);
            addField(acroForm, cursor.page, "grp_pl_size_" + i, "", 395, cursor.y - 2, 110, 13);
            cursor.y -= 15;
        }
        cursor.y -= 6;
        addSmallText(document, cursor.page, "2. Number of support staff devoted to plaintiff work:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_pl_support_staff", "", 310, cursor.y - 2, 45, 13);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "3. Total number of plaintiff cases during the past 12 months:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_pl_case_count", "", 360, cursor.y - 2, 45, 13);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "4. Percentage of cases settled prior to trial:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_pl_settled_pct", "", 280, cursor.y - 2, 45, 13);
        addSmallText(document, cursor.page, "%", 330, cursor.y, false);
        cursor.y -= 18;
        float plaintiffLitigationRadioX = 485f;
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q5", "N", "5. Do you accept referrals from other firms?", 20, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q5a", "N", "If \"Yes\", are written referral agreements used?", 35, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q6", "N", "6. Do you refer cases to other law firms?", 20, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q6a", "N", "a. If \"Yes\", are written referral agreements used?", 35, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q6b", "N", "b. If \"Yes\", do you confirm that firms to which referrals are made carry professional liability insurance?", 35, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q7", "N", "7. Are written authorizations for settlement always obtained from clients when settlements are reached?", 20, cursor.y, plaintiffLitigationRadioX);
        cursor.y = addCompactYesNoQuestionInColumn(document, acroForm, cursor.page, "grp_pl_q8", "N", "8. In the past five years have you been lead counsel or co-lead counsel on any mass tort or class action matter?", 20, cursor.y, plaintiffLitigationRadioX);
    }

    private static void drawRealEstateSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "REAL ESTATE SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "1. Please complete the following chart, providing a breakdown of the firm's Residential real estate practice based on revenue for the past fiscal year:",
                20, cursor.y, 560, false);
        cursor.y -= 8;
        String[] areas = {"a. Purchase and Sale", "b. Title Opinions", "c. Foreclosures / Loan Workouts",
                "d. Property Valuation / Real Estate Tax Abatement", "e. Eminent Domain", "f. Landlord Tenant",
                "g. Condominiums, Cooperatives or Homeowner Associations", "h. Leases", "i. Land Use / Development",
                "j. Speculative Real Estate, Limited Partnerships, Real Estate Syndications", "k. Real Estate Trusts", "l. Other"};
        addSmallText(document, cursor.page, "RESIDENTIAL REAL ESTATE AREA OF SPECIALTY", 20, cursor.y, true);
        addSmallText(document, cursor.page, "%", 280, cursor.y, true);
        addSmallText(document, cursor.page, "COMMERCIAL REAL ESTATE AREA OF SPECIALTY", 330, cursor.y, true);
        addSmallText(document, cursor.page, "%", 575, cursor.y, true);
        cursor.y -= 15;
        for (int i = 0; i < areas.length; i++) {
            String compact = areas[i].length() > 38 ? areas[i].substring(0, 35) + "..." : areas[i];
            addSmallText(document, cursor.page, compact, 20, cursor.y, false);
            addField(acroForm, cursor.page, "grp_re_res_" + i, "", 280, cursor.y - 2, 30, 13);
            addSmallText(document, cursor.page, "%", 315, cursor.y, false);
            addSmallText(document, cursor.page, compact, 330, cursor.y, false);
            addField(acroForm, cursor.page, "grp_re_com_" + i, "", 575, cursor.y - 2, 30, 13);
            cursor.y -= 15;
        }
        cursor.y -= 8;
        addSmallText(document, cursor.page, "Residential", 370, cursor.y, true);
        addSmallText(document, cursor.page, "Commercial", 455, cursor.y, true);
        cursor.y -= 16;
        addSmallText(document, cursor.page, "2. Approximate number of transactions handled in the past 12 months:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_re_q2_res", "", 370, cursor.y - 2, 55, 13);
        addField(acroForm, cursor.page, "grp_re_q2_com", "", 455, cursor.y - 2, 55, 13);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "3. Largest real estate transaction in the past 12 months:", 20, cursor.y, false);
        addSmallText(document, cursor.page, "$", 360, cursor.y, false);
        addField(acroForm, cursor.page, "grp_re_q3_res", "", 370, cursor.y - 2, 55, 13);
        addSmallText(document, cursor.page, "$", 445, cursor.y, false);
        addField(acroForm, cursor.page, "grp_re_q3_com", "", 455, cursor.y - 2, 55, 13);
        cursor.y -= 20;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_re_q4", "N", "4. Do non-attorney staff members ever attend closings on behalf of the firm in lieu of attorneys?", 20, cursor.y);
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_re_q5", "N", "5. Does the firm's practice include securing financing for its clients?", 20, cursor.y);
        cursor.y = addYesNoNAQuestion(document, acroForm, cursor.page, "grp_re_q6", "N/A", "6. If you act in a dual capacity in the same real estate transaction, do you always use a disclosure form signed by both parties?", 20, cursor.y);
    }

    private static void drawTaxSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "TAX SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR TAX IN THE AREA OF PRACTICE TABLE IS GREATER THAN 25%.",
                20, cursor.y, 560, true);
        cursor.y -= 8;
        addSmallText(document, cursor.page, "1. Please complete the following chart, providing a breakdown of the firm's tax practice based on revenue for the past fiscal year:", 20, cursor.y, false);
        cursor.y -= 18;
        String[] left = {"a. Personal", "b. Corporate", "c. Estate Tax Returns", "d. Investment Counselor Services", "e. Subchapter S Elections"};
        String[] right = {"f. Liquidation of Corporations", "g. Opinions on Tax Shelters", "h. Opinions Involving Private Placement Memoranda", "i. Other (please describe):"};
        addSmallText(document, cursor.page, "AREA OF TAX PRACTICE", 35, cursor.y, true);
        addSmallText(document, cursor.page, "%", 260, cursor.y, true);
        addSmallText(document, cursor.page, "AREA OF TAX PRACTICE", 325, cursor.y, true);
        addSmallText(document, cursor.page, "%", 575, cursor.y, true);
        cursor.y -= 16;
        float startY = cursor.y;
        for (int i = 0; i < left.length; i++) {
            addSmallText(document, cursor.page, left[i], 35, cursor.y, false);
            addField(acroForm, cursor.page, "grp_tax_left_" + i, "", 260, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 300, cursor.y, false);
            cursor.y -= 16;
        }
        cursor.y = startY;
        for (int i = 0; i < right.length; i++) {
            String label = right[i].length() > 38 ? right[i].substring(0, 35) + "..." : right[i];
            addSmallText(document, cursor.page, label, 325, cursor.y, false);
            addField(acroForm, cursor.page, "grp_tax_right_" + i, "", 575, cursor.y - 2, 30, 13);
            cursor.y -= 16;
        }
        cursor.y -= 4;
        addSmallText(document, cursor.page, "TOTAL (must equal 100%)", 325, cursor.y, true);
        addField(acroForm, cursor.page, "grp_tax_total", "", 575, cursor.y - 2, 30, 13);
        cursor.y -= 28;
    }

    private static void drawTrustsSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "TRUSTS, WILLS, ESTATE, PROBATE SUPPLEMENT (as required in Question 6, Area of Practice Table)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "1. Please complete the following chart, providing a breakdown of the firm's trusts, wills, estate and probate practice based on revenue for the past fiscal year:",
                20, cursor.y, 560, false);
        cursor.y -= 8;
        String[] left = {"a. Preparation of Wills", "b. Estate Planning", "c. Probate", "d. Trust Administration", "e. Guardianship", "f. Medical Planning", "g. Trust Creation"};
        String[] right = {"h. Corporation Formation", "i. Taxation", "j. Tax Opinions", "k. Asset Protection", "l. Litigation", "m. Other (please describe):"};
        float startY = cursor.y;
        for (int i = 0; i < left.length; i++) {
            addSmallText(document, cursor.page, left[i], 35, cursor.y, false);
            addField(acroForm, cursor.page, "grp_trust_left_" + i, "", 210, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 250, cursor.y, false);
            cursor.y -= 15;
        }
        cursor.y = startY;
        for (int i = 0; i < right.length; i++) {
            addSmallText(document, cursor.page, right[i], 315, cursor.y, false);
            addField(acroForm, cursor.page, "grp_trust_right_" + i, "", 510, cursor.y - 2, 35, 13);
            addSmallText(document, cursor.page, "%", 550, cursor.y, false);
            cursor.y -= 15;
        }
        cursor.y -= 8;
        addSmallText(document, cursor.page, "TOTAL (must equal 100%)", 315, cursor.y, true);
        addField(acroForm, cursor.page, "grp_trust_total", "", 510, cursor.y - 2, 35, 13);
        cursor.y -= 22;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_trust_q2", "N",
                "2. Does any attorney currently serve as Personal Representative/Administrator or Trustee?", 20, cursor.y);
        cursor.y = addYesNoNAQuestion(document, acroForm, cursor.page, "grp_trust_q2a", "N/A",
                "If \"Yes\": a. If acting as Trustee, do your activities include authority to make decisions resulting in the purchase or sale of securities, real estate or other investments?", 35, cursor.y);
        cursor.y = addYesNoNAQuestion(document, acroForm, cursor.page, "grp_trust_q2b", "N/A",
                "b. If you make investment decisions, are all investment decisions made in accord with advice from a certified investment professional?", 35, cursor.y);
        cursor.y -= 3;
        addSmallText(document, cursor.page, "3. During your professional practice, how many will, trust or estate matters are valued at:", 20, cursor.y, false);
        cursor.y -= 16;
        addSmallText(document, cursor.page, "$1,000,000 - $4,999,999", 35, cursor.y, false);
        addField(acroForm, cursor.page, "grp_trust_value_1", "", 190, cursor.y - 2, 45, 13);
        addSmallText(document, cursor.page, "$5,000,000 - $9,999,999", 255, cursor.y, false);
        addField(acroForm, cursor.page, "grp_trust_value_2", "", 420, cursor.y - 2, 45, 13);
        addSmallText(document, cursor.page, "$10,000,000 and over", 35, cursor.y - 16, false);
        addField(acroForm, cursor.page, "grp_trust_value_3", "", 190, cursor.y - 18, 45, 13);
        cursor.y -= 36;
        addSmallText(document, cursor.page, "4. For how many will, estate, trust or probate matters did you provide professional services in the past year?", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_trust_q4", "", 520, cursor.y - 2, 45, 13);
        cursor.y -= 18;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_trust_q5", "N",
                "5. Do you have a beneficiary interest in any of the wills, trusts, probate and/or estates for which you provide services?", 20, cursor.y);
    }

    private static void drawCannabisSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "CANNABIS SUPPLEMENT (as required in Question 6b)");
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_can_q1", "N",
                "1. Is your firm currently handling, previously handled or intending to handle any cases/files/transactions directly related to the distribution, warehousing, growing, manufacturing or selling of cannabis?", 20, cursor.y);
        addSmallText(document, cursor.page, "2. Please confirm any involvement in the following:", 20, cursor.y, false);
        cursor.y -= 18;
        String[] qs = {"a. Licensing", "b. Services related to private offerings, investments, business valuations, or purchase or sale of cannabis enterprises",
                "c. Federal, state or local compliance", "d. Intellectual property including trademark matters",
                "e. Negotiating real estate purchase contracts for cannabis enterprises",
                "f. Representing clients in litigation matters involving complex issues related to the cannabis industry",
                "g. Other (If \"Yes\" please explain below)"};
        for (int i = 0; i < qs.length; i++) {
            cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_can_q2_" + i, "N", qs[i], 35, cursor.y);
        }
        addField(acroForm, cursor.page, "grp_can_other_desc", "", 35, cursor.y - 2, 520, 13);
        cursor.y -= 26;
    }

    private static void drawFeeSuitSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "FEE SUIT SUPPLEMENT (as required in Question 18)");
        cursor.y = addWrappedSmallText(document, cursor.page,
                "1. Please complete the following for each suit the firm has filed within the past three years against a client for collection of fees due:",
                20, cursor.y, 560, false);
        cursor.y -= 8;
        String[] headers = {"Amount of Fees Sued For", "Date Fee Suit Filed", "Counter Claim or Legal Malpractice?", "Disposition of Fee Suit"};
        int[] widths = {130, 115, 180, 135};
        float currentX = 20;
        for (int i = 0; i < headers.length; i++) {
            addTextInBox(document, cursor.page, headers[i], currentX + 2, cursor.y, widths[i] - 4, true);
            currentX += widths[i];
        }
        cursor.y -= 18;
        for (int row = 1; row <= 3; row++) {
            currentX = 20;
            addText(document, cursor.page, "$", currentX, cursor.y, regularFont, 8.5f);
            addField(acroForm, cursor.page, "grp_fee_amount_" + row, "", currentX + 12, cursor.y - 2, widths[0] - 17, 13);
            currentX += widths[0];
            addField(acroForm, cursor.page, "grp_fee_date_" + row, "", currentX, cursor.y - 2, widths[1] - 5, 13);
            currentX += widths[1];
            addCompactYesNoButtons(document, acroForm, cursor.page, "grp_fee_counter_" + row, "N", currentX + 25, cursor.y - 2);
            currentX += widths[2];
            addField(acroForm, cursor.page, "grp_fee_disposition_" + row, "", currentX, cursor.y - 2, widths[3] - 5, 13);
            cursor.y -= 18;
        }
        cursor.y -= 2;
        addWrappedSmallText(document, cursor.page,
                "*P = Fees paid in full, NS = Negotiated Settlement, JP = Judgment Plaintiff, JD = Judgment Defense, O = Open",
                20, cursor.y, 560, false);
    }

    private static void drawClaimSupplementSection(PDAcroForm acroForm, PDDocument document, LayoutCursor cursor) {
        drawSupplementHeader(document, cursor, "CLAIM SUPPLEMENT (as required in Question 30)");
        addSmallText(document, cursor.page, "1. Full name of claimant or potential claimant:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claimant_name", "", 245, cursor.y - 2, 190, 13);
        addRadioButtons(document, acroForm, cursor.page, "grp_claimant_type",
                createButtonList(createButton("Client", "CLIENT"), createButton("Non-Client", "NON_CLIENT")),
                "CLIENT", 450, cursor.y - 3);
        cursor.y -= 28;
        addSmallText(document, cursor.page, "2. Is the claim in suit?", 20, cursor.y, false);
        addYesNoNAButtons(document, acroForm, cursor.page, "grp_claim_q2", "N/A", 180, cursor.y - 3);
        cursor.y -= 28;
        addSmallText(document, cursor.page, "3. Date you were notified of claim or became aware of error/incident:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_notice_date", "MM/DD/YY", 370, cursor.y - 2, 75, 13);
        addSmallText(document, cursor.page, "Date of alleged error:", 455, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_error_date", "MM/DD/YY", 555, cursor.y - 2, 45, 13);
        cursor.y -= 24;
        addSmallText(document, cursor.page, "4. Names of firm personnel involved in the claim or potential claim:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_personnel", "", 360, cursor.y - 2, 200, 13);
        cursor.y -= 24;
        addSmallText(document, cursor.page, "5. Description of claim or potential claim:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_desc_1", "", 20, cursor.y - 18, 540, 13);
        addField(acroForm, cursor.page, "grp_claim_desc_2", "", 20, cursor.y - 34, 540, 13);
        cursor.y -= 52;
        cursor.y = addCompactYesNoQuestion(document, acroForm, cursor.page, "grp_claim_q6", "N",
                "6. Has this claim or potential claim been reported to the firm's professional liability insurer?", 20, cursor.y);
        addSmallText(document, cursor.page, "7. Name of insurance company:", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_insurer", "", 170, cursor.y - 2, 170, 13);
        addSmallText(document, cursor.page, "Date reported to insurance company:", 350, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_report_date", "MM/DD/YY", 520, cursor.y - 2, 70, 13);
        cursor.y -= 24;
        addSmallText(document, cursor.page, "8. If claim is now open, provide:", 20, cursor.y, false);
        addSmallText(document, cursor.page, "Insurer's loss reserve $", 210, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_loss_reserve", "", 325, cursor.y - 2, 70, 13);
        addSmallText(document, cursor.page, "Claimant's last demand $", 410, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_last_demand", "", 540, cursor.y - 2, 50, 13);
        cursor.y -= 18;
        addSmallText(document, cursor.page, "Current Status:", 45, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_status", "", 135, cursor.y - 2, 420, 13);
        cursor.y -= 24;
        addSmallText(document, cursor.page, "9. If closed, provide: date closed", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_date_closed", "MM/DD/YY", 205, cursor.y - 2, 80, 13);
        addSmallText(document, cursor.page, "Total amount paid (including damages and defense expenses): $", 300, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_total_paid", "", 570, cursor.y - 2, 30, 13);
        cursor.y -= 28;
        addSmallText(document, cursor.page, "10. What steps have you taken to prevent similar allegations from being made in future claims/incidents?", 20, cursor.y, false);
        addField(acroForm, cursor.page, "grp_claim_prevention_1", "", 20, cursor.y - 18, 540, 13);
        addField(acroForm, cursor.page, "grp_claim_prevention_2", "", 20, cursor.y - 34, 540, 13);
    }

    private static void drawPredecessorFirmSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20;
            float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER);
            document.addPage(page);

            Color color = Color.LIGHT_GRAY;
            drawRect(document, page, color, new PDRectangle(), true, "PREDECESSOR FIRM SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            String[] headers = {"Firm Name", "Acq/Merger Date", "Legal Entity", "# Attys Dissolved", "# Attys Coverage", "Insurer", "ERP Purchased?", "ERP Exp Date"};
            int[] widths = {100, 70, 70, 70, 70, 70, 60, 60};
            
            float currentX = x;
            for (int i = 0; i < headers.length; i++) {
                addTextInBox(document, page, headers[i], currentX + 2, y, widths[i] - 4, true);
                currentX += widths[i];
            }

            y -= 20;
            for (int row = 1; row <= 2; row++) {
                currentX = x;
                addField(acroForm, page, "pred_firm_" + row, "", currentX, y, widths[0] - 5, 15);
                currentX += widths[0];
                addField(acroForm, page, "pred_date_" + row, "", currentX, y, widths[1] - 5, 15);
                currentX += widths[1];
                addField(acroForm, page, "pred_entity_" + row, "", currentX, y, widths[2] - 5, 15);
                currentX += widths[2];
                addField(acroForm, page, "pred_attys_diss_" + row, "", currentX, y, widths[3] - 5, 15);
                currentX += widths[3];
                addField(acroForm, page, "pred_attys_cov_" + row, "", currentX, y, widths[4] - 5, 15);
                currentX += widths[4];
                addField(acroForm, page, "pred_insurer_" + row, "", currentX, y, widths[5] - 5, 15);
                currentX += widths[5];
                addCompactYesNoButtons(document, acroForm, page, "pred_erp_" + row, "N", currentX, y);
                currentX += widths[6];
                addField(acroForm, page, "pred_erp_exp_" + row, "", currentX, y, widths[7] - 5, 15);
                y -= 25;
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawBankruptcySupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = createPage(document);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true,
                    "BANKRUPTCY SUPPLEMENT (as required in Question 6, Area of Practice Table)", x, y, 570, 15, x + 5, y + 4);

            y -= 28;
            y = addWrappedText(document, page,
                    "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR BANKRUPTCY IN THE AREA OF PRACTICE TABLE IS GREATER THAN 35%.",
                    x, y, 560, true);

            y -= 12;
            addText(document, page, "1. Please indicate the percentage of bankruptcy cases which are:", x, y, false);
            y -= 22;
            addText(document, page, "Personal Bankruptcies", x + 15, y, false);
            addField(acroForm, page, "bankruptcy_personal_pct", "", x + 145, y - 2, 40, 15);
            addText(document, page, "%", x + 190, y, false);
            addText(document, page, "Commercial Bankruptcies", x + 230, y, false);
            addField(acroForm, page, "bankruptcy_commercial_pct", "", x + 375, y - 2, 40, 15);
            addText(document, page, "%", x + 420, y, false);
            addText(document, page, "Total (must equal 100%)", x + 445, y, false);
            addField(acroForm, page, "bankruptcy_total_pct", "", x + 560, y - 2, 30, 15);

            y -= 32;
            addText(document, page, "2. How much of your bankruptcy practice involves the following:", x, y, false);
            y -= 22;
            addText(document, page, "Practice Type", x + 15, y, true);
            addText(document, page, "Percentage", x + 310, y, true);
            addText(document, page, "Average Case Value", x + 410, y, true);
            y -= 20;
            String[] rows = {
                    "Bankruptcy Representation - Consumer",
                    "Bankruptcy Representation - Commercial",
                    "Bankruptcy Trustee - Consumer",
                    "Bankruptcy Trustee - Commercial"
            };
            for (int i = 0; i < rows.length; i++) {
                addText(document, page, rows[i], x + 15, y + 2, false);
                addField(acroForm, page, "bankruptcy_practice_pct_" + i, "", x + 310, y, 50, 15);
                addText(document, page, "%", x + 365, y + 2, false);
                addText(document, page, "$", x + 410, y + 2, false);
                addField(acroForm, page, "bankruptcy_average_value_" + i, "", x + 425, y, 100, 15);
                y -= 20;
            }

            y -= 10;
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q3_finance", "N",
                    "3. Do you use any third-party or outside company to finance bankruptcy litigation?", x, y);
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q4_large_debt", "N",
                    "4. Have you ever represented debtors in a bankruptcy proceeding where total debt exceeded $10 million?", x, y);
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q5_affiliations", "N",
                    "5. Do you have any affiliations, or referral arrangements with third party entities or other attorneys that offer any services in debt settlement, debt resolution, debt consolidation, debt relief, credit counseling or attorneys fee financing?", x, y);
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q6_due_diligence", "N",
                    "6. Do you have a due diligence process for certifying the truthfulness and accuracy of the debtors bankruptcy schedule?", x, y);
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q7_ability_to_pay", "N",
                    "7. Do you use a review procedure for certification of the debtor's ability to pay?", x, y);
            y = addYesNoQuestion(document, acroForm, page, "bankruptcy_q8_disclosure", "N",
                    "8. Do you use a uniform disclosure statement explaining the duties of the debtor in bankruptcy which is disseminated to all clients?", x, y);
            addYesNoQuestion(document, acroForm, page, "bankruptcy_q9_advertising", "N",
                    "9. Do you include a conspicuous statement in all advertising stating that the firm is acting as a debt relief agency and containing all required disclosures?", x, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawCollectionsSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "COLLECTIONS SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Over the past three years what is the average number of cases the firm has handled per year?", x, y, false);
            addField(acroForm, page, "col_q1", "12", x + 470, y - 2, 50, 15);

            y -= 35;
            addText(document, page, "2. What percentage of your collections practice are:", x, y, false);
            y -= 20;
            addText(document, page, "Consumer Collections?", x + 15, y, false);
            addField(acroForm, page, "col_consumer_pct", "80%", x + 150, y - 2, 40, 15);
            addText(document, page, "Commercial Collections?", x + 220, y, false);
            addField(acroForm, page, "col_commercial_pct", "20%", x + 350, y - 2, 40, 15);

            y -= 35;
            addText(document, page, "3. What is the average debt amount for individual collections accounts?", x, y, false);
            addField(acroForm, page, "col_q3", "$10", x + 370, y - 2, 60, 15);

            y -= 35;
            addText(document, page, "4. Do you use non-lawyer personnel to collect debts?", x, y, false);
            addYesNoButtons(document, acroForm, page, "col_q4", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "5. Do you own or provide any services to purchasers of debt or debt consolidators?", x, y, false);
            addYesNoButtons(document, acroForm, page, "col_q5", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "6. Within the past three years have you been a party to any claims or suits under the FDCPA?", x, y, false);
            addYesNoButtons(document, acroForm, page, "col_q6", "Y", x + 450, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawCopyrightTrademarkSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "COPYRIGHT/TRADEMARK SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Do you provide services other than searches and filings?", x, y, false);
            addYesNoButtons(document, acroForm, page, "copy_q1", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "If \"Yes\", please describe:", x + 15, y, false);
            addField(acroForm, page, "copy_q1_desc", "kjhjkjkh", x + 150, y - 2, 400, 15);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawCorporateCommercialBusinessSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = createPage(document);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true,
                    "CORPORATE / COMMERCIAL / BUSINESS SUPPLEMENT (as required in Question 6, Area of Practice Table)",
                    x, y, 570, 15, x + 5, y + 4);

            y -= 30;
            y = addYesNoQuestion(document, acroForm, page, "corp_q1_other_services", "N",
                    "1. Do you provide corporate services other than the following: general counsel/corporate governance, contract drafting and review, legal entity formations, employment contracts, partnership agreements, ERISA and employment benefit consulting?",
                    x, y);

            y -= 6;
            y = addWrappedText(document, page,
                    "If \"Yes\", please provide a brief description of those corporate services not named above and, for each service, the percent of total income derived from such services in the past year.",
                    x + 15, y, 540, false);
            y -= 10;
            addText(document, page, "Description", x + 20, y, true);
            addText(document, page, "% of Total Income", x + 430, y, true);
            y -= 20;
            for (int i = 1; i <= 3; i++) {
                addField(acroForm, page, "corp_other_service_desc_" + i, "", x + 20, y, 380, 15);
                addField(acroForm, page, "corp_other_service_pct_" + i, "", x + 430, y, 45, 15);
                addText(document, page, "%", x + 480, y + 2, false);
                y -= 20;
            }

            y -= 10;
            y = addYesNoQuestion(document, acroForm, page, "corp_q2_public_clients", "N",
                    "2. Does the firm render services to publicly traded clients? (If \"Yes\", please explain below)", x, y);
            addField(acroForm, page, "corp_q2_explanation", "", x + 20, y, 520, 15);
            y -= 28;

            addText(document, page, "3. With regard to corporate clients, does the firm or any member of the firm:", x, y, false);
            y -= 20;
            String[] questions = {
                    "a. Have a business relationship other than the rendering of legal services?",
                    "b. Have authority to disburse funds for any corporate clients?",
                    "c. Accept compensation on a commission basis or based on dollar value of sale?",
                    "d. Accept securities in payment for legal services in lieu of legal fees?",
                    "e. Perform due diligence on behalf of a prospective buyer of a business?"
            };
            for (int i = 0; i < questions.length; i++) {
                y = addYesNoQuestion(document, acroForm, page, "corp_q3_" + i, "N", questions[i], x + 15, y);
            }

            y -= 4;
            addText(document, page, "If \"Yes\" to any in a. through e. above, please provide a detailed explanation.", x + 15, y, false);
            addField(acroForm, page, "corp_q3_explanation", "", x + 20, y - 22, 520, 15);
            y -= 48;

            addYesNoQuestion(document, acroForm, page, "corp_q4_insolvent_client", "N",
                    "4. Has the firm or any member of the firm provided any kind of legal services or advice to a client who subsequently went insolvent, bankrupt, or into liquidation or receivership during the past two years?",
                    x, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawFamilyLawSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = createPage(document);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true,
                    "FAMILY LAW SUPPLEMENT (as required in Question 6, Area of Practice Table)",
                    x, y, 570, 15, x + 5, y + 4);

            y -= 28;
            y = addWrappedText(document, page,
                    "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR FAMILY LAW IN THE AREA OF PRACTICE TABLE IS GREATER THAN 35%.",
                    x, y, 560, true);

            y -= 14;
            addText(document, page, "1. Please complete the chart below for the past fiscal year for the Family Law services that you provide:", x, y, false);
            y -= 25;
            addText(document, page, "% of Revenue", x + 190, y, true);
            addText(document, page, "% of Revenue", x + 460, y, true);
            y -= 20;

            String[] left = {
                    "a. Adoption", "b. Assisted Reproductive Technology", "c. Child Support", "d. Custody"
            };
            String[] right = {
                    "e. Divorce - assets under $5M", "f. Divorce - assets over $5M", "g. Surrogacy", "h. Other (please describe):"
            };
            float startY = y;
            for (int i = 0; i < left.length; i++) {
                addText(document, page, left[i], x + 15, y + 2, false);
                addField(acroForm, page, "family_left_pct_" + i, "", x + 190, y, 45, 15);
                addText(document, page, "%", x + 240, y + 2, false);
                y -= 22;
            }

            y = startY;
            for (int i = 0; i < right.length; i++) {
                addText(document, page, right[i], x + 285, y + 2, false);
                addField(acroForm, page, "family_right_pct_" + i, "", x + 460, y, 45, 15);
                addText(document, page, "%", x + 510, y + 2, false);
                y -= 22;
            }

            y -= 20;
            addText(document, page, "TOTAL (must equal 100%)", x + 285, y + 2, true);
            addField(acroForm, page, "family_total_pct", "", x + 460, y, 45, 15);
            addText(document, page, "%", x + 510, y + 2, false);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawFinancialInstitutionSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "FINANCIAL INSTITUTION SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. With regard to any financial institution client(s) within the past five years, has any current or former attorney:", x, y, false);
            
            y -= 25;
            addText(document, page, "a. had any equity interest in or a loan commitment in or from said financial institution other", x + 15, y, false);
            y -= 15;
            addText(document, page, "than a mortgage on a personal residence?", x + 25, y, false);
            addYesNoButtons(document, acroForm, page, "fin_q1a", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "b. performed services related to regulatory compliance, opinion letters, preferred loan", x + 15, y, false);
            y -= 15;
            addText(document, page, "documentation, foreclosure or loan workout?", x + 25, y, false);
            addYesNoButtons(document, acroForm, page, "fin_q1b", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "2. Is any institution which you have represented within the past five years currently or been", x, y, false);
            y -= 15;
            addText(document, page, "previously under regulatory review by any state or government agency?", x + 15, y, false);
            addYesNoButtons(document, acroForm, page, "fin_q2", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "3. Has any financial institution for which you have done work in the past five years become bankrupt?", x, y, false);
            addYesNoButtons(document, acroForm, page, "fin_q3", "Y", x + 450, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawGovernmentSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "GOVERNMENT SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Please complete the information below for each city, town, county or municipality to whom you provide services:", x, y, false);
            
            y -= 25;
            addText(document, page, "Name", x + 5, y, true);
            addText(document, page, "Services Provided", x + 205, y, true);
            
            y -= 20;
            for (int i = 1; i <= 3; i++) {
                addField(acroForm, page, "gov_name_" + i, i==1?"kkhkjhjk":"", x, y, 190, 15);
                addField(acroForm, page, "gov_service_" + i, i==1?"jhhjhjhj":"", x + 200, y, 350, 15);
                y -= 20;
            }

            y -= 15;
            addText(document, page, "2. Are you providing bond work as part of your services?", x, y, false);
            addYesNoButtons(document, acroForm, page, "gov_q2", "Y", x + 450, y);

            y -= 35;
            addText(document, page, "3. Are you providing services related to eminent domain?", x, y, false);
            addYesNoButtons(document, acroForm, page, "gov_q3", "Y", x + 450, y);
        } catch (Exception e) { e.printStackTrace(); }
    }
    private static void drawPlaintiffLitigationSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "PLAINTIFF LITIGATION SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Please complete the following plaintiff litigation on providing the approximate largest case size:", x, y, false);
            y -= 25;
            addText(document, page, "AREA OF LITIGATION", x, y, true);
            addText(document, page, "Largest Plaintiff Case Size", x + 350, y, true);
            
            y -= 20;
            String[] areas = { "a. Civil", "b. Construction", "c. Corporate/Commercial/ Business", "d. Mass Tort/Class Action", "e. Medical Malpractice", "f. Personal Injury", "g. Products Liability", "h. Professional Liability", "i. Other:" };
            String[] sizes = {"$100", "$0", "$0", "$0", "$0", "$0", "$0", "$0", "$564,565,656"};
            
            for (int i = 0; i < areas.length; i++) {
                addText(document, page, areas[i], x, y + 2, false);
                addField(acroForm, page, "pl_size_" + i, sizes[i], x + 350, y, 150, 15);
                y -= 20;
            }

            y -= 10;
            addText(document, page, "2. Number of support staff devoted to plaintiff work:", x, y, false);
            addField(acroForm, page, "pl_q2", "55", x + 350, y - 2, 50, 15);

            y -= 25;
            addText(document, page, "3. Total number of plaintiff cases during the past 12 months:", x, y, false);
            addField(acroForm, page, "pl_q3", "55", x + 350, y - 2, 50, 15);

            y -= 25;
            addText(document, page, "4. Percentage of cases settled prior to trial:", x, y, false);
            addField(acroForm, page, "pl_q4", "55%", x + 350, y - 2, 50, 15);

            y -= 25;
            addText(document, page, "5. Do you accept referrals from other law firms?", x, y, false);
            addYesNoButtons(document, acroForm, page, "pl_q5", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "6. Do you refer cases to other law firms?", x, y, false);
            addYesNoButtons(document, acroForm, page, "pl_q6", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "7. Are written authorizations for settlement always obtained from clients?", x, y, false);
            addYesNoButtons(document, acroForm, page, "pl_q7", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "8. In the past five years have you been lead counsel on any mass tort?", x, y, false);
            addYesNoButtons(document, acroForm, page, "pl_q8", "Y", x + 450, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawRealEstateSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "REAL ESTATE SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            String[] areas = { "a. Purchase and Sale", "b. Title Opinions", "c. Foreclosures", "d. Property Valuation", "e. Eminent Domain", "f. Landlord Tenant", "g. Condos/HOA", "h. Leases", "i. Land Use/Dev", "j. Speculative/Syndications", "k. Real Estate Trusts", "l. Other" };
            
            // Residential
            addText(document, page, "RESIDENTIAL REAL ESTATE", x, y, true);
            addText(document, page, "% of Rev", x + 220, y, true);
            float startY = y - 20;
            float currentY = startY;
            for (int i = 0; i < areas.length; i++) {
                addText(document, page, areas[i], x, currentY + 2, false);
                addField(acroForm, page, "re_res_pct_" + i, i==0?"100%":"0%", x + 220, currentY, 40, 15);
                currentY -= 18;
            }

            // Commercial
            addText(document, page, "COMMERCIAL REAL ESTATE", x + 290, y, true);
            addText(document, page, "% of Rev", x + 510, y, true);
            currentY = startY;
            for (int i = 0; i < areas.length; i++) {
                addText(document, page, areas[i], x + 290, currentY + 2, false);
                addField(acroForm, page, "re_com_pct_" + i, "0%", x + 510, currentY, 40, 15);
                currentY -= 18;
            }

            y = currentY - 25;
            addText(document, page, "2. Approx number of transactions in past 12 months:", x, y, false);
            addField(acroForm, page, "re_q2_res", "54665", x + 350, y - 2, 60, 15);
            addField(acroForm, page, "re_q2_com", "0", x + 430, y - 2, 60, 15);

            y -= 25;
            addText(document, page, "3. Largest real estate transaction in past 12 months:", x, y, false);
            addField(acroForm, page, "re_q3_res", "$664", x + 350, y - 2, 60, 15);
            addField(acroForm, page, "re_q3_com", "$0", x + 430, y - 2, 60, 15);

            y -= 35;
            addText(document, page, "4. Do non-attorney staff attend closings on behalf of firm?", x, y, false);
            addYesNoButtons(document, acroForm, page, "re_q4", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "5. Does the firm's practice include securing financing for clients?", x, y, false);
            addYesNoButtons(document, acroForm, page, "re_q5", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "6. If dual capacity, do you use disclosure signed by both parties?", x, y, false);
            addYesNoNAButtons(document, acroForm, page, "re_q6", "N/A", x + 400, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawTaxSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = createPage(document);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true,
                    "TAX SUPPLEMENT (as required in Question 6, Area of Practice Table)",
                    x, y, 570, 15, x + 5, y + 4);

            y -= 28;
            y = addWrappedText(document, page,
                    "NOTE: THIS SUPPLEMENT IS ONLY REQUIRED TO BE COMPLETED IF THE PERCENTAGE FOR TAX IN THE AREA OF PRACTICE TABLE IS GREATER THAN 25%.",
                    x, y, 560, true);

            y -= 14;
            addText(document, page, "1. Please complete the following chart, providing a breakdown of the firm's tax practice based on revenue for the past fiscal year:", x, y, false);
            y -= 25;
            addText(document, page, "AREA OF TAX PRACTICE", x + 15, y, true);
            addText(document, page, "% of Revenue", x + 230, y, true);
            addText(document, page, "AREA OF TAX PRACTICE", x + 305, y, true);
            addText(document, page, "% of Revenue", x + 515, y, true);
            y -= 20;

            String[] left = {
                    "a. Personal", "b. Corporate", "c. Estate Tax Returns", "d. Investment Counselor Services", "e. Subchapter S Elections"
            };
            String[] right = {
                    "f. Liquidation of Corporations", "g. Opinions on Tax Shelters", "h. Opinions Involving Private Placement Memoranda", "i. Other (please describe):"
            };
            float startY = y;
            for (int i = 0; i < left.length; i++) {
                addText(document, page, left[i], x + 15, y + 2, false);
                addField(acroForm, page, "tax_left_pct_" + i, "", x + 230, y, 45, 15);
                addText(document, page, "%", x + 280, y + 2, false);
                y -= 22;
            }

            y = startY;
            for (int i = 0; i < right.length; i++) {
                addTextInBox(document, page, right[i], x + 305, y + 2, 200, false);
                addField(acroForm, page, "tax_right_pct_" + i, "", x + 515, y, 45, 15);
                addText(document, page, "%", x + 565, y + 2, false);
                y -= 22;
            }

            y -= 25;
            addText(document, page, "TOTAL (must equal 100%)", x + 305, y + 2, true);
            addField(acroForm, page, "tax_total_pct", "", x + 515, y, 45, 15);
            addText(document, page, "%", x + 565, y + 2, false);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawTrustsWillsEstateProbateSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "TRUSTS, WILLS, ESTATE, PROBATE SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            String[] left = {"a. Prep of Wills", "b. Estate Planning", "c. Probate", "d. Trust Admin", "e. Guardianship", "f. Medical Planning", "g. Trust Creation"};
            String[] right = {"h. Corp Formation", "i. Taxation", "j. Tax Opinions", "k. Asset Protection", "l. Litigation", "m. Other"};
            
            float currentY = y;
            for (int i = 0; i < left.length; i++) {
                addText(document, page, left[i], x, currentY + 2, false);
                addField(acroForm, page, "trust_pct_left_" + i, i==0?"100%":"0%", x + 150, currentY, 40, 15);
                currentY -= 20;
            }
            float rightY = y;
            for (int i = 0; i < right.length; i++) {
                addText(document, page, right[i], x + 250, rightY + 2, false);
                addField(acroForm, page, "trust_pct_right_" + i, "0%", x + 400, rightY, 40, 15);
                rightY -= 20;
            }

            y = currentY - 25;
            addText(document, page, "2. Does any attorney currently serve as Personal Rep/Administrator or Trustee?", x, y, false);
            addYesNoButtons(document, acroForm, page, "trust_q2", "Y", x + 450, y);

            y -= 25;
            addText(document, page, "a. If Trustee, do activities include authority to make purchase/sale decisions?", x + 15, y, false);
            addYesNoNAButtons(document, acroForm, page, "trust_q2a", "Y", x + 400, y);

            y -= 25;
            addText(document, page, "b. Are investment decisions made with certified investment professional advice?", x + 15, y, false);
            addYesNoNAButtons(document, acroForm, page, "trust_q2b", "N", x + 400, y);

            y -= 35;
            addText(document, page, "3. How many matters are valued at the following amounts?", x, y, false);
            y -= 20;
            addText(document, page, "$1M - $4.99M:", x + 15, y, false);
            addField(acroForm, page, "trust_val_1", "54655", x + 150, y - 2, 60, 15);
            addText(document, page, "$5M - $9.99M:", x + 250, y, false);
            addField(acroForm, page, "trust_val_2", "0", x + 350, y - 2, 60, 15);
            
            y -= 35;
            addText(document, page, "4. For how many will/estate matters did you provide services in past year?", x, y, false);
            addField(acroForm, page, "trust_q4", "5664", x + 400, y - 2, 60, 15);

            y -= 35;
            addText(document, page, "5. Do you have a beneficiary interest in any of the estates/trusts?", x, y, false);
            addYesNoButtons(document, acroForm, page, "trust_q5", "Y", x + 450, y);
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawFeeSuitSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "FEE SUIT SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            String[] headers = {"Amount Sued For", "Date Filed", "Malpractice Allegation?", "Disposition"};
            int[] widths = {120, 100, 150, 150};
            
            float currentX = x;
            for (int i = 0; i < headers.length; i++) {
                addTextInBox(document, page, headers[i], currentX + 3, y, widths[i] - 6, true);
                currentX += widths[i];
            }

            y -= 25;
            String[][] data = {{"$8,778,687", "12/12/2020", "Y", "Judgment Defense"}, {"$545,656", "12/12/2026", "Y", "Judgment Plaintiff"}};
            
            for (int row = 0; row < data.length; row++) {
                currentX = x;
                addField(acroForm, page, "fee_amt_" + row, data[row][0], currentX, y, widths[0] - 5, 15);
                currentX += widths[0];
                addField(acroForm, page, "fee_date_" + row, data[row][1], currentX, y, widths[1] - 5, 15);
                currentX += widths[1];
                addYesNoButtons(document, acroForm, page, "fee_mal_" + row, data[row][2], currentX + 20, y);
                currentX += widths[2];
                addField(acroForm, page, "fee_disp_" + row, data[row][3], currentX, y, widths[3] - 5, 15);
                y -= 25;
            }
        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawCannabisSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = new PDPage(PDPage.PAGE_SIZE_LETTER); document.addPage(page);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true, "CANNABIS SUPPLEMENT", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Is your firm handling cases directly related to the distribution, growing, or selling of cannabis?", x, y, false);
            addYesNoButtons(document, acroForm, page, "can_q1", "Y", x + 480, y);

            y -= 35;
            addText(document, page, "2. Please confirm any involvement in the following:", x, y, false);
            y -= 25;

            String[] q2 = {
                "a. Licensing", 
                "b. Services related to private offerings, investments, valuations",
                "c. Federal, state or local compliance",
                "d. Intellectual property including trademark matters",
                "e. Negotiating real estate purchase contracts for cannabis",
                "f. Representing clients in litigation involving cannabis issues",
                "g. Other"
            };
            String[] defaults = {"Y", "N", "N", "N", "Y", "Y", "Y"};

            for (int i = 0; i < q2.length; i++) {
                addText(document, page, q2[i], x + 15, y, false);
                addYesNoButtons(document, acroForm, page, "can_q2_" + i, defaults[i], x + 480, y);
                y -= 25;
            }

            addText(document, page, "If 'Other', explain:", x + 30, y, false);
            addField(acroForm, page, "can_other_desc", "khjkjhk", x + 130, y - 2, 350, 15);

        } catch (Exception e) { e.printStackTrace(); }
    }

    private static void drawClaimSupplementPage(PDAcroForm acroForm, PDDocument document) {
        try {
            float x = 20; float y = 740;
            PDPage page = createPage(document);
            drawRect(document, page, Color.LIGHT_GRAY, new PDRectangle(), true,
                    "CLAIM SUPPLEMENT (as required in Question 30)", x, y, 570, 15, x + 5, y + 4);

            y -= 35;
            addText(document, page, "1. Full name of claimant or potential claimant:", x, y, false);
            addField(acroForm, page, "claimant_name", "", x + 245, y - 2, 180, 15);
            addRadioButtons(document, acroForm, page, "claimant_type",
                    createButtonList(createButton("Client", "CLIENT"), createButton("Non-Client", "NON_CLIENT")),
                    "CLIENT", x + 335, y - 4);

            y -= 45;
            addText(document, page, "2. Is the claim in suit?", x, y, false);
            addYesNoNAButtons(document, acroForm, page, "claim_q2_in_suit", "N/A", x + 180, y - 4);

            y -= 32;
            addText(document, page, "3. Date you were notified of claim or became aware of error/incident:", x, y, false);
            addField(acroForm, page, "claim_notice_date", "MM/DD/YY", x + 365, y - 2, 80, 15);
            y -= 22;
            addText(document, page, "Date of alleged error:", x, y, false);
            addField(acroForm, page, "claim_error_date", "MM/DD/YY", x + 125, y - 2, 80, 15);

            y -= 30;
            y = addLabeledField(document, acroForm, page,
                    "4. Names of firm personnel involved in the claim or potential claim:",
                    "claim_personnel", x, y, x + 365, 190);

            y -= 5;
            addText(document, page, "5. Description of claim or potential claim:", x, y, false);
            addField(acroForm, page, "claim_description_1", "", x, y - 24, 550, 15);
            addField(acroForm, page, "claim_description_2", "", x, y - 44, 550, 15);
            y -= 70;

            y = addYesNoQuestion(document, acroForm, page, "claim_q6_reported", "N",
                    "6. Has this claim or potential claim been reported to the firm's professional liability insurer?", x, y);

            y -= 8;
            addText(document, page, "7. Name of insurance company:", x, y, false);
            addField(acroForm, page, "claim_insurance_company", "", x + 165, y - 2, 170, 15);
            addText(document, page, "Date reported to insurance company:", x + 345, y, false);
            addField(acroForm, page, "claim_report_date", "MM/DD/YY", x + 520, y - 2, 70, 15);

            y -= 32;
            addText(document, page, "8. If claim is now open, provide:", x, y, false);
            addText(document, page, "Insurer's loss reserve $", x + 185, y, false);
            addField(acroForm, page, "claim_loss_reserve", "", x + 300, y - 2, 70, 15);
            addText(document, page, "Claimant's last demand $", x + 385, y, false);
            addField(acroForm, page, "claim_last_demand", "", x + 510, y - 2, 70, 15);
            y -= 24;
            addText(document, page, "Current Status:", x + 20, y, false);
            addField(acroForm, page, "claim_current_status", "", x + 110, y - 2, 450, 15);

            y -= 32;
            addText(document, page, "9. If closed, provide: date closed", x, y, false);
            addField(acroForm, page, "claim_date_closed", "MM/DD/YY", x + 190, y - 2, 80, 15);
            addText(document, page, "Total amount paid (including damages and defense expenses): $", x + 285, y, false);
            addField(acroForm, page, "claim_total_paid", "", x + 560, y - 2, 30, 15);

            y -= 35;
            addText(document, page, "10. What steps have you taken to prevent similar allegations from being made in future claims/incidents?", x, y, false);
            addField(acroForm, page, "claim_prevention_steps_1", "", x, y - 24, 550, 15);
            addField(acroForm, page, "claim_prevention_steps_2", "", x, y - 44, 550, 15);
        } catch (Exception e) { e.printStackTrace(); }
    }

    // Helper for Yes/No/NA groups
    private static void addYesNoNAButtons(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName, String defaultValue, float x, float y) {
        addRadioButtons(document, acroForm, page, groupName, createYesNoNAButtons(), defaultValue, x, y);
    }

    private static void addCompactYesNoButtons(PDDocument document, PDAcroForm acroForm, PDPage page, String groupName, String defaultValue, float x, float y) {
        addRadioButtons(document, acroForm, page, groupName, createCompactYesNoButtons(), defaultValue, x, y);
    }

    private static class Button {
        private String name = "";
        private String value = "";

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public String getValue() {
            return value;
        }

        public void setValue(String value) {
            this.value = value;
        }
    }
}
