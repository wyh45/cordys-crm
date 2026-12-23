package cn.cordys.crm.health.report;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.font.PDType0Font;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 客户历年体检趋势报告 PDF：基本信息、影像检查记录和异常指标趋势图（柱状 + 折线）。
 */
public class TrendReportPdfBuilder {

    static final String TITLE = "体检异常指标趋势报告";

    private static final String FONT_PATH = "/fonts/CordysReportSans-Regular.ttf";

    public record ImagingRecord(String examDate, String itemName, String text, boolean abnormal) {
    }

    public record Report(
        String customerName,
        String gender,
        Integer age,
        int examCount,
        int itemCount,
        int abnormalCount,
        String firstExamDate,
        String lastExamDate,
        List<ImagingRecord> imagingRecords,
        List<Map<String, Object>> chartItems,
        List<String> textOnlyItems,
        LocalDateTime generatedAt) {
    }

    public byte[] build(Report report) {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDType0Font font = loadFont(document);
            document.getDocumentInformation().setTitle(TITLE);
            ReportPageWriter writer = new ReportPageWriter(document, font);
            writer.writeSummaryPage(report);
            writer.writeChartPages(report);
            writer.writeFooters(report.generatedAt());
            document.save(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static PDType0Font loadFont(PDDocument document) throws IOException {
        try (InputStream font = TrendReportPdfBuilder.class.getResourceAsStream(FONT_PATH)) {
            return PDType0Font.load(document, font, true);
        }
    }
}
