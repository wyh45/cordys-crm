package cn.cordys.crm.health.report;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TrendReportPdfBuilderTest {

    private static final LocalDateTime GENERATED_AT = LocalDateTime.of(2026, 12, 21, 10, 0);

    @Test
    void buildsImagingTableBeforeChartPages() throws Exception {
        List<TrendReportPdfBuilder.ImagingRecord> records = List.of(
            record("2023-07-07", "MR颅脑", "左侧放射冠区见点状缺血灶。\n双侧上颌窦黏膜增厚。", true),
            record("2024-05-25", "MR颅脑", "双侧大脑半球对称，未见异常信号。", false),
            record("2024-05-25", "胸部CT", "两肺纹理增多。", true));

        try (PDDocument document = Loader.loadPDF(build("imaging", "测试甲", records, chartItems(), List.of()))) {
            assertTrue(document.getNumberOfPages() >= 3, "pages=" + document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("体检异常指标趋势报告"), text);
            assertTrue(text.contains("影像检查记录"), text);
            assertTrue(text.contains("报告原文"), text);
            assertTrue(text.contains("左侧放射冠区见点状缺血灶。"), text);
            assertEquals(2, countOf(text, "MR颅脑"), "每一行都写检查项目名");
            assertEquals(1, countOf(text, "胸部CT"), "同一页上换项目时要写出项目名");
            assertTrue(text.contains("影像检查项目的异常见影像检查记录表"), text);
            assertTrue(text.contains("异常指标趋势图见后页"), text);
            assertTrue(text.contains("报告内容仅供参考"), text);
            assertFalse(text.contains("AI"), text);
        }
    }

    @Test
    void repeatsImagingHeaderAndContinuesLongRowsOnNextPage() throws Exception {
        List<TrendReportPdfBuilder.ImagingRecord> records = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            records.add(record("2023-0" + (1 + i % 9) + "-10", "胆囊",
                "大小形态正常，囊壁光滑，腔内胆汁透声好，未见明显异常回声。".repeat(3), i % 3 == 0));
        }
        records.add(record("2025-03-01", "MR颅脑", "两侧大脑半球对称，脑实质内未见异常信号影。".repeat(120), true));
        records.add(record("2025-03-01", "胸部CT", "两肺纹理清晰，走行自然。", false));

        try (PDDocument document = Loader.loadPDF(build("long", "测试甲", records, List.of(), List.of()))) {
            PDFTextStripper stripper = new PDFTextStripper();
            int tablePages = 0;
            boolean lastRow = false;
            for (int page = 1; page <= document.getNumberOfPages(); page++) {
                stripper.setStartPage(page);
                stripper.setEndPage(page);
                String text = stripper.getText(document);
                assertTrue(text.contains("第 " + page + " 页 / 共 " + document.getNumberOfPages() + " 页"), "page " + page);
                if (text.contains("报告原文")) {
                    tablePages++;
                }
                lastRow |= text.contains("两肺纹理清晰，走行自然。");
            }
            String text = new PDFTextStripper().getText(document);
            assertTrue(tablePages >= 3, "tablePages=" + tablePages);
            assertEquals(30, countOf(text, "胆囊"), "每一行都写检查项目名");
            assertEquals(0, countOf(text, "胆囊（续）"), "只有比一页还长的记录才标续");
            assertEquals(1, countOf(text, "MR颅脑（续）"));
            assertEquals(2, countOf(text, "MR颅脑"), "长记录的首段和续段都写项目名");
            assertTrue(lastRow, "长记录后面的行不能丢");
        }
    }

    @Test
    void keepsLineEndPunctuationInsideTheCell() throws Exception {
        String text = "肝".repeat(34) + "，囊。";
        try (PDDocument document = Loader.loadPDF(build("punctuation", "测试甲",
            List.of(record("2023-07-07", "胸部CT", text, false)), List.of(), List.of()))) {
            String content = new PDFTextStripper().getText(document);
            assertEquals(0, countOf(content, "肝".repeat(34)), "标点不能悬到格子外");
            assertTrue(content.contains("肝，囊。"), content);
        }
    }

    @Test
    void chartsEveryNumericItemWithoutCap() throws Exception {
        List<Map<String, Object>> items = new ArrayList<>(chartItems());
        for (int i = 0; i < 8; i++) {
            items.add(item("指标" + i, "U/L", 2, 10 + i, 1, 5, 8));
        }
        items.add(item("骨钙素", "ng/mL", 1, 60, 0, 11, 48));

        try (PDDocument document = Loader.loadPDF(build("many", "测试甲", List.of(), items, List.of("动脉硬化检测")))) {
            assertEquals(5, document.getNumberOfPages(), "21 个指标分 4 页出图，加 1 页概况");
            String text = new PDFTextStripper().getText(document);
            assertFalse(text.contains("未出图"), text);
            assertTrue(text.contains("指标7"), text);
            assertTrue(text.contains("骨钙素（ng/mL）"), "只有一次数值的指标也要出图");
            assertTrue(text.contains("未绘制趋势图：动脉硬化检测。"), text);
        }
    }

    @Test
    void omitsImagingSectionWhenThereIsNoRecord() throws Exception {
        try (PDDocument document = Loader.loadPDF(build("empty", "测试甲", List.of(), List.of(), List.of()))) {
            assertEquals(1, document.getNumberOfPages());
            String text = new PDFTextStripper().getText(document);
            assertFalse(text.contains("影像检查记录"), text);
            assertFalse(text.contains("报告原文"), text);
            assertTrue(text.contains("历年体检未发现异常指标"), text);
        }
        try (PDDocument document = Loader.loadPDF(
            build("no-chart", "测试甲", List.of(), List.of(), List.of("动脉硬化检测")))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("未生成趋势图"), text);
            assertTrue(text.contains("以下 1 项异常指标为文字或定性结果，没有可对比的数值，未绘制趋势图：动脉硬化检测。"), text);
        }
    }

    @Test
    void keepsRareNameGlyphsAndDropsUnsupportedOnes() throws Exception {
        List<TrendReportPdfBuilder.ImagingRecord> records = List.of(
            record("2023-07-07", "甲状腺", "甲状腺左叶结节😀。", true));

        TrendReportPdfBuilder.Report report = new TrendReportPdfBuilder.Report(
            "王喆昶㼆頔😀", null, null, 2, 10, 1, "2021-03-10", "2022-03-15",
            records, List.of(), List.of(), GENERATED_AT);

        try (PDDocument document = Loader.loadPDF(new TrendReportPdfBuilder().build(report))) {
            String text = new PDFTextStripper().getText(document);
            assertTrue(text.contains("王喆昶㼆頔"), text);
            assertFalse(text.contains("王喆昶㼆頔😀"), text);
            assertTrue(text.contains("甲状腺左叶结节。"), text);
        }
    }

    private static int countOf(String text, String part) {
        return text.split(part, -1).length - 1;
    }

    private static byte[] build(String name, String customerName, List<TrendReportPdfBuilder.ImagingRecord> records,
                                List<Map<String, Object>> chartItems, List<String> textOnlyItems) throws Exception {
        long abnormalImaging = records.stream().filter(TrendReportPdfBuilder.ImagingRecord::abnormal)
            .map(TrendReportPdfBuilder.ImagingRecord::itemName).distinct().count();
        TrendReportPdfBuilder.Report report = new TrendReportPdfBuilder.Report(
            customerName, "男", 36, 6, 201, (int) abnormalImaging + textOnlyItems.size() + chartItems.size(),
            "2023-07-07", "2026-05-26", records, chartItems, textOnlyItems, GENERATED_AT);

        byte[] pdf = new TrendReportPdfBuilder().build(report);
        String out = System.getProperty("reportPdfOut");
        if (out != null) {
            Files.write(Path.of(out.replace(".pdf", "-" + name + ".pdf")), pdf);
        }
        return pdf;
    }

    private static TrendReportPdfBuilder.ImagingRecord record(String date, String item, String text,
                                                              boolean abnormal) {
        return new TrendReportPdfBuilder.ImagingRecord(date, item, text, abnormal);
    }

    private static List<Map<String, Object>> chartItems() {
        return List.of(
            item("空腹血糖", "mmol/L", 8, 5.1, 0.28, 3.9, 6.1),
            item("总胆固醇", "mmol/L", 6, 4.2, 0.32, 2.8, 5.2),
            item("甘油三酯", "mmol/L", 5, 1.2, 0.25, 0.45, 1.69),
            item("低密度脂蛋白胆固醇", "mmol/L", 4, 2.6, 0.45, 1.9, 3.4),
            item("尿酸", "μmol/L", 12, 380, 6, 202, 416),
            item("血红蛋白", "g/L", 3, 168, -4, 130, 175),
            item("丙氨酸氨基转移酶", "U/L", 7, 28, 5, 9, 50),
            item("体重指数", "kg/m²", 9, 22.4, 0.6, 18.5, 23.9),
            item("收缩压", "mmHg", 2, 118, 26, 90, 139),
            item("血清铁蛋白", "ng/mL", 2, 96, 0, 30, 400),
            item("促甲状腺激素", "mIU/L", 4, 3.1, 0.02, 0.27, 4.2),
            item("高密度脂蛋白胆固醇", "mmol/L", 3, 1.62, -0.2, 1.16, 1.42));
    }

    private static Map<String, Object> item(String name, String unit, int count, double base, double step,
                                            double refLow, double refHigh) {
        List<Map<String, Object>> points = new ArrayList<>();
        long first = LocalDateTime.of(2021, 3, 10, 0, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        for (int i = 0; i < count; i++) {
            double value = base + step * i;
            boolean abnormal = value < refLow || value > refHigh;
            Map<String, Object> point = new LinkedHashMap<>();
            point.put("examDate", first + i * 370L * 24 * 60 * 60 * 1000);
            point.put("resultValue", String.format(Locale.ROOT, "%.2f", value));
            point.put("numeric", value);
            point.put("resultFlag", abnormal ? (value > refHigh ? "↑" : "↓") : "");
            point.put("isAbnormal", abnormal);
            points.add(point);
        }
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("itemName", name);
        item.put("unit", unit);
        item.put("refLow", refLow);
        item.put("refHigh", refHigh);
        item.put("points", points);
        return item;
    }
}
