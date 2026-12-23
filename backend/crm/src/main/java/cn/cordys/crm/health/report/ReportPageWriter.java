package cn.cordys.crm.health.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 趋势报告的分页与版式：从第 1 页起放基本信息和影像检查记录，其后每页 2 列 × 3 行放指标小图。
 */
final class ReportPageWriter {

    private static final float PAGE_WIDTH = PDRectangle.A4.getWidth();
    private static final float PAGE_HEIGHT = PDRectangle.A4.getHeight();
    private static final float MARGIN = 45.35f;
    private static final float BOTTOM_MARGIN = 39.7f;
    private static final int COLUMNS = 2;
    private static final int ROWS = 3;
    private static final float COLUMN_GAP = 14;
    private static final float ROW_GAP = 10;

    private static final String NO_LINE_START = "，。、；：？！）》」』】〕〉”’…%‰℃";
    private static final String NO_LINE_END = "（《「『【〔〈“‘";
    private static final DateTimeFormatter GENERATED_AT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private static final float IMAGING_HEAD_HEIGHT = 24 + 2 + 14 * 2 + 8;
    private static final float TABLE_DATE_WIDTH = 72;
    private static final float TABLE_ITEM_WIDTH = 92;
    private static final float TABLE_HEAD_HEIGHT = 22;
    private static final float TABLE_SIZE = 9.5f;
    private static final float TABLE_LEADING = 14.5f;
    private static final float TABLE_PADDING = 5;
    private static final float NOTE_HEIGHT = 6 + 9 + 12 + 14 + 2 + 14;
    private static final String IMAGING_NOTE =
        "仅列出历年出现过异常的影像检查项目（超声、放射），按检查项目分组、时间升序排列；"
            + "内容为体检系统的原始报告文字，红色表示该次检查结果异常。";

    private static final float[] DARK = rgb(0x0b, 0x3d, 0x33);
    private static final float[] HEADING = rgb(0x0e, 0x7c, 0x66);
    private static final float[] GREY = rgb(0x5a, 0x6b, 0x66);
    private static final float[] BODY = rgb(0x22, 0x22, 0x22);
    private static final float[] WHITE = {1, 1, 1};
    private static final float[] CELL_TINT = rgb(0xe8, 0xf5, 0xf0);
    private static final float[] GRID = rgb(0xc8, 0xd8, 0xd3);
    private static final float[] CARD_BORDER = rgb(0xe3, 0xec, 0xe9);
    private static final float[] ABNORMAL = rgb(0xd6, 0x30, 0x31);

    private final PDDocument document;
    private final PDType0Font font;
    private final List<PDPage> pages = new ArrayList<>();
    private final TrendChartDrawer chartDrawer = new TrendChartDrawer();
    private PdfCanvas canvas;
    private float top;
    private boolean imagingHeaderDrawn;
    private int imagingRowsDrawn;

    ReportPageWriter(PDDocument document, PDType0Font font) {
        this.document = document;
        this.font = font;
    }

    void writeSummaryPage(TrendReportPdfBuilder.Report report) throws IOException {
        openPage();
        text(TrendReportPdfBuilder.TITLE, 22, 30, DARK, 2);
        text(describeCustomer(report), 13, 20, GREY, 14);
        drawSummaryTable(report);

        List<TrendReportPdfBuilder.ImagingRecord> records = report.imagingRecords();
        if (!records.isEmpty()) {
            if (top + IMAGING_HEAD_HEIGHT + TABLE_HEAD_HEIGHT + TABLE_LEADING + TABLE_PADDING * 2
                > PAGE_HEIGHT - BOTTOM_MARGIN) {
                newPage();
            }
            text("影像检查记录", 12.5f, 24, HEADING, 2);
            text(IMAGING_NOTE, 9, 14, GREY, 8);
            writeImagingTable(records);
            top += 14;
        }

        if (top + NOTE_HEIGHT > PAGE_HEIGHT - BOTTOM_MARGIN) {
            newPage();
        }
        String chartHint = report.chartItems().isEmpty()
            ? report.abnormalCount() == 0 ? "—— 历年体检未发现异常指标 ——" : "—— 异常指标暂无历次数值对比，未生成趋势图 ——"
            : "—— " + report.customerName() + " 异常指标趋势图见后页 ——";
        centered(chartHint, 9, GREY, 6, 12);
        if (!report.chartItems().isEmpty()) {
            text("图例：红色为异常值，蓝色为正常值，绿色带为参考范围。", 9, 14, GREY, 2);
        }
        String uncovered = describeItemsWithoutChart(report);
        if (!uncovered.isEmpty()) {
            text(uncovered, 9, 14, GREY, 2);
        }
        text("报告内容仅供参考，如有异常请及时到体检中心复查，具体诊疗请以医生意见为准。", 9, 14, GREY, 0);
        canvas.close();
    }

    void writeChartPages(TrendReportPdfBuilder.Report report) throws IOException {
        List<Map<String, Object>> items = report.chartItems();
        if (items.isEmpty()) {
            return;
        }
        int perPage = COLUMNS * ROWS;
        int pageCount = (items.size() + perPage - 1) / perPage;
        for (int start = 0, number = 1; start < items.size(); start += perPage, number++) {
            openPage();
            canvas.text(report.customerName() + " · 异常指标历年趋势", MARGIN, top, 13, DARK);
            canvas.textRight("第 " + number + "/" + pageCount + " 页", MARGIN + contentWidth(), top, 9, GREY);
            top += 26;

            float cellWidth = (contentWidth() - COLUMN_GAP) / COLUMNS;
            float cellHeight = (PAGE_HEIGHT - BOTTOM_MARGIN - top - ROW_GAP * (ROWS - 1)) / ROWS;
            int end = Math.min(items.size(), start + perPage);
            for (int i = start; i < end; i++) {
                float cellX = MARGIN + (i - start) % COLUMNS * (cellWidth + COLUMN_GAP);
                float cellTop = top + (i - start) / COLUMNS * (cellHeight + ROW_GAP);
                canvas.strokeRect(cellX, cellTop, cellWidth, cellHeight, CARD_BORDER, 0.5f);
                chartDrawer.draw(canvas, cellX + 6, cellTop + 5, cellWidth - 12, cellHeight - 10, items.get(i));
            }
            canvas.close();
        }
    }

    void writeFooters(LocalDateTime generatedAt) throws IOException {
        for (int i = 0; i < pages.size(); i++) {
            PDPageContentStream content = new PDPageContentStream(document, pages.get(i),
                PDPageContentStream.AppendMode.APPEND, true, true);
            try (PdfCanvas footer = new PdfCanvas(content, font, PAGE_HEIGHT)) {
                float baselineTop = PAGE_HEIGHT - 27;
                footer.text("生成时间 " + generatedAt.format(GENERATED_AT), MARGIN, baselineTop, 8, GREY);
                footer.textCentered("报告内容仅供参考，具体诊疗请以医生意见为准", PAGE_WIDTH / 2, baselineTop, 8, GREY);
                footer.textRight("第 " + (i + 1) + " 页 / 共 " + pages.size() + " 页", MARGIN + contentWidth(),
                    baselineTop, 8, GREY);
            }
        }
    }

    private void writeImagingTable(List<TrendReportPdfBuilder.ImagingRecord> records) throws IOException {
        float limit = PAGE_HEIGHT - BOTTOM_MARGIN;
        float textWidth = contentWidth() - TABLE_DATE_WIDTH - TABLE_ITEM_WIDTH;
        String group = null;
        for (TrendReportPdfBuilder.ImagingRecord record : records) {
            boolean groupStart = !record.itemName().equals(group);
            group = record.itemName();
            List<String> lines = wrapLines(record.text(), textWidth - TABLE_PADDING * 2);
            int from = 0;
            while (true) {
                if (!imagingHeaderDrawn) {
                    drawImagingHead(textWidth);
                    imagingHeaderDrawn = true;
                }
                List<String> itemLines = wrap(from > 0 ? record.itemName() + "（续）" : record.itemName(),
                    TABLE_SIZE, TABLE_ITEM_WIDTH - TABLE_PADDING * 2);
                // 表格在页首时整页可用，仍放不下说明这一行比一页还长，只能拆开续写
                boolean tableAtPageTop = top == MARGIN + TABLE_HEAD_HEIGHT;
                int remaining = lines.size() - from;
                int fit = (int) ((limit - top - TABLE_PADDING * 2) / TABLE_LEADING);
                if (remaining > fit && !tableAtPageTop) {
                    newPage();
                    continue;
                }
                int count = Math.min(remaining, fit);
                float rowHeight = Math.max(count, itemLines.size()) * TABLE_LEADING + TABLE_PADDING * 2;
                if (top + rowHeight > limit) {
                    newPage();
                    continue;
                }
                if (groupStart && from == 0 && imagingRowsDrawn > 0) {
                    canvas.strokeLine(MARGIN, top + 1, MARGIN + contentWidth(), top + 1, HEADING, 1, null);
                }
                drawImagingRow(record, lines.subList(from, from + count), itemLines, rowHeight, textWidth);
                from += count;
                imagingRowsDrawn++;
                if (from >= lines.size()) {
                    break;
                }
                newPage();
            }
        }
    }

    private void drawImagingHead(float textWidth) throws IOException {
        float itemX = MARGIN + TABLE_DATE_WIDTH;
        float textX = itemX + TABLE_ITEM_WIDTH;
        cell("体检日期", MARGIN, top, TABLE_DATE_WIDTH, TABLE_HEAD_HEIGHT, DARK, WHITE);
        cell("检查项目", itemX, top, TABLE_ITEM_WIDTH, TABLE_HEAD_HEIGHT, DARK, WHITE);
        cell("报告原文", textX, top, textWidth, TABLE_HEAD_HEIGHT, DARK, WHITE);
        top += TABLE_HEAD_HEIGHT;
    }

    private void drawImagingRow(TrendReportPdfBuilder.ImagingRecord record, List<String> textLines,
                                List<String> itemLines, float rowHeight, float textWidth) throws IOException {
        float textTop = top + TABLE_PADDING;
        float[] labelColor = record.abnormal() ? ABNORMAL : BODY;
        float itemX = MARGIN + TABLE_DATE_WIDTH;
        float textX = itemX + TABLE_ITEM_WIDTH;
        canvas.text(record.examDate(), MARGIN + TABLE_PADDING, textTop, TABLE_SIZE, labelColor);
        for (int i = 0; i < itemLines.size(); i++) {
            canvas.text(itemLines.get(i), itemX + TABLE_PADDING, textTop + i * TABLE_LEADING, TABLE_SIZE, labelColor);
        }
        for (int i = 0; i < textLines.size(); i++) {
            canvas.text(textLines.get(i), textX + TABLE_PADDING, textTop + i * TABLE_LEADING, TABLE_SIZE, BODY);
        }
        canvas.strokeRect(MARGIN, top, TABLE_DATE_WIDTH, rowHeight, GRID, 0.4f);
        canvas.strokeRect(itemX, top, TABLE_ITEM_WIDTH, rowHeight, GRID, 0.4f);
        canvas.strokeRect(textX, top, textWidth, rowHeight, GRID, 0.4f);
        top += rowHeight;
    }

    private List<String> wrapLines(String value, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        for (String paragraph : value.split("\\R")) {
            if (!paragraph.isBlank()) {
                lines.addAll(wrap(paragraph.strip(), TABLE_SIZE, maxWidth));
            }
        }
        return lines;
    }

    private void drawSummaryTable(TrendReportPdfBuilder.Report report) throws IOException {
        String[] heads = {"体检次数", "检查指标", "异常指标", "数据跨度"};
        String[] values = {
            report.examCount() + " 次",
            report.itemCount() + " 项",
            report.abnormalCount() + " 项",
            report.firstExamDate() + " ~ " + report.lastExamDate()};
        float[] shares = {0.2f, 0.2f, 0.2f, 0.4f};
        float rowHeight = 21;
        for (int row = 0; row < 2; row++) {
            String[] cells = row == 0 ? heads : values;
            float cellX = MARGIN;
            for (int column = 0; column < cells.length; column++) {
                float cellWidth = contentWidth() * shares[column];
                cell(cells[column], cellX, top, cellWidth, rowHeight,
                    row == 0 ? DARK : column == 0 ? CELL_TINT : WHITE,
                    row == 0 ? WHITE : column == 0 ? HEADING : BODY);
                cellX += cellWidth;
            }
            top += rowHeight;
        }
        top += 10;
    }

    private void cell(String value, float x, float top, float width, float height, float[] background,
                      float[] foreground) throws IOException {
        canvas.fillRect(x, top, width, height, background);
        canvas.textCentered(value, x + width / 2, top + (height - 10.5f) / 2, 10.5f, foreground);
        canvas.strokeRect(x, top, width, height, GRID, 0.4f);
    }

    private void text(String value, float size, float leading, float[] color, float spaceAfter) throws IOException {
        text(wrap(value, size, contentWidth()), size, leading, color, spaceAfter);
    }

    private void text(List<String> lines, float size, float leading, float[] color, float spaceAfter)
        throws IOException {
        for (String line : lines) {
            if (top + size > PAGE_HEIGHT - BOTTOM_MARGIN) {
                newPage();
            }
            canvas.text(line, MARGIN, top, size, color);
            top += leading;
        }
        top += spaceAfter;
    }

    private void centered(String value, float size, float[] color, float spaceBefore, float spaceAfter)
        throws IOException {
        top += spaceBefore;
        if (top + size > PAGE_HEIGHT - BOTTOM_MARGIN) {
            newPage();
        }
        canvas.textCentered(value, PAGE_WIDTH / 2, top, size, color);
        top += size + spaceAfter;
    }

    private List<String> wrap(String value, float size, float maxWidth) throws IOException {
        List<String> lines = new ArrayList<>();
        int[] codePoints = value.codePoints().toArray();
        int start = 0;
        while (start < codePoints.length) {
            int end = lineEnd(codePoints, start, size, maxWidth);
            lines.add(new String(codePoints, start, end - start));
            start = end;
            while (start < codePoints.length && codePoints[start] == ' ') {
                start++;
            }
        }
        return lines;
    }

    private int lineEnd(int[] codePoints, int start, float size, float maxWidth) throws IOException {
        float width = 0;
        int lastSpaceEnd = -1;
        int i = start;
        while (i < codePoints.length) {
            float charWidth = canvas.width(new String(Character.toChars(codePoints[i])), size);
            if (i > start && width + charWidth > maxWidth) {
                break;
            }
            width += charWidth;
            i++;
            if (codePoints[i - 1] == ' ') {
                lastSpaceEnd = i;
            }
        }
        if (i == codePoints.length) {
            return i;
        }
        if (lastSpaceEnd > start && isWordChar(codePoints[i - 1]) && isWordChar(codePoints[i])) {
            return lastSpaceEnd;
        }
        // 标点不能落在行首，也不能悬到格子边线外：连同前面的字一起挪到下一行
        if (NO_LINE_START.indexOf(codePoints[i]) >= 0) {
            int cut = i;
            while (cut > start && NO_LINE_START.indexOf(codePoints[cut - 1]) >= 0) {
                cut--;
            }
            return cut - 1 > start ? cut - 1 : i + 1;
        }
        if (i - 1 > start && NO_LINE_END.indexOf(codePoints[i - 1]) >= 0) {
            return i - 1;
        }
        return i;
    }

    private static boolean isWordChar(int codePoint) {
        return codePoint < 0x2E80 && Character.isLetterOrDigit(codePoint);
    }

    private static String describeItemsWithoutChart(TrendReportPdfBuilder.Report report) {
        List<String> parts = new ArrayList<>();
        if (!report.textOnlyItems().isEmpty()) {
            parts.add("以下 " + report.textOnlyItems().size() + " 项异常指标为文字或定性结果，没有可对比的数值，未绘制趋势图："
                + String.join("、", report.textOnlyItems()) + "。");
        }
        if (!report.imagingRecords().isEmpty()) {
            parts.add("影像检查项目的异常见影像检查记录表，红色表示该次检查结果异常。");
        }
        return String.join("", parts);
    }

    private static String describeCustomer(TrendReportPdfBuilder.Report report) {
        List<String> parts = new ArrayList<>();
        if (report.gender() != null) {
            parts.add(report.gender());
        }
        if (report.age() != null) {
            parts.add(report.age() + "岁");
        }
        return parts.isEmpty() ? report.customerName()
            : report.customerName() + "（" + String.join(" · ", parts) + "）";
    }

    private float contentWidth() {
        return PAGE_WIDTH - MARGIN * 2;
    }

    private void openPage() throws IOException {
        PDPage page = new PDPage(PDRectangle.A4);
        document.addPage(page);
        pages.add(page);
        canvas = new PdfCanvas(new PDPageContentStream(document, page), font, PAGE_HEIGHT);
        top = MARGIN;
        imagingHeaderDrawn = false;
        imagingRowsDrawn = 0;
    }

    private void newPage() throws IOException {
        canvas.close();
        openPage();
    }

    private static float[] rgb(int r, int g, int b) {
        return new float[]{r / 255f, g / 255f, b / 255f};
    }
}
