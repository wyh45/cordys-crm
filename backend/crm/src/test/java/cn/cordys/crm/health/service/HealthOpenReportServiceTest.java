package cn.cordys.crm.health.service;

import cn.cordys.crm.health.report.TrendReportPdfBuilder;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HealthOpenReportServiceTest {

    @Test
    void recognizesUltrasoundAndRadiologyItems() {
        for (String name : List.of("肝", "▲甲状腺", " 双肾 ", "胸部CT", "MR颅脑", "附件(超声)", "子宫(超声)",
            "腰椎正侧位", "乳腺钼靶", "颈椎", "冠脉")) {
            assertTrue(HealthOpenReportService.isImagingItem(name), name);
        }
        for (String name : List.of("心电图", "子宫(妇科)", "甲状腺(外科)", "身高", "经颅多普勒", "骨密度",
            "外科既往史", "")) {
            assertFalse(HealthOpenReportService.isImagingItem(name), name);
        }
        assertFalse(HealthOpenReportService.isImagingItem(null));
    }

    @Test
    void listsEveryRecordOfImagingItemsThatWereEverAbnormal() {
        List<Map<String, Object>> trend = List.of(
            item("身高", point("2023-07-07", "170", true)),
            item("肝", point("2023-07-07", " 肝脏形态大小正常。 ", true), point("2024-05-25", "肝脏实质回声均匀。", false)),
            item("甲状腺", point("2023-07-07", "甲状腺未见明显异常。", false)),
            item("▲胸部CT", point("2023-07-07", "两肺纹理增多。", true), point("2023-07-07", "两肺纹理增多。", true),
                point("2025-03-01", "  ", true)),
            item("心电图", point("2023-07-07", "窦性心律。", true)),
            item("子宫(妇科)", point("2023-07-07", "子宫大小正常。", true)));

        assertEquals(List.of(
                new TrendReportPdfBuilder.ImagingRecord("2023-07-07", "肝", "肝脏形态大小正常。", true),
                new TrendReportPdfBuilder.ImagingRecord("2024-05-25", "肝", "肝脏实质回声均匀。", false),
                new TrendReportPdfBuilder.ImagingRecord("2023-07-07", "▲胸部CT", "两肺纹理增多。", true)),
            HealthOpenReportService.selectImagingRecords(trend));
    }

    @Test
    void masksOnlyWellFormedIdCardNumbers() {
        assertEquals("530102********1234", HealthOpenReportService.mask("530102199001011234"));
        assertEquals("530102********3", HealthOpenReportService.mask("530102900101123"));
        assertEquals("", HealthOpenReportService.mask("5301021990010112"));
        assertEquals("", HealthOpenReportService.mask(null));
    }

    private static Map<String, Object> item(String name, Map<String, Object>... points) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("itemName", name);
        item.put("points", List.of(points));
        return item;
    }

    private static Map<String, Object> point(String date, String value, boolean abnormal) {
        Map<String, Object> point = new LinkedHashMap<>();
        point.put("examDate", LocalDateTime.parse(date + "T00:00:00").atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        point.put("resultValue", value);
        point.put("isAbnormal", abnormal);
        return point;
    }
}
