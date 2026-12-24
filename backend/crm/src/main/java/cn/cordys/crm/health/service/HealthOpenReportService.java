package cn.cordys.crm.health.service;

import cn.cordys.common.exception.GenericException;
import cn.cordys.common.response.result.CrmHttpResultCode;
import cn.cordys.crm.health.domain.HealthArchive;
import cn.cordys.crm.health.report.TrendReportPdfBuilder;
import cn.cordys.mybatis.BaseMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@Slf4j
public class HealthOpenReportService {

    private static final long SIGN_VALID_MILLIS = 5 * 60 * 1000L;
    private static final Pattern ID_CARD = Pattern.compile("(\\d{15}|\\d{17}[\\dX])");
    private static final Pattern IGNORABLE = Pattern.compile("[\\s\\p{Cf}]+");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final String ARCHIVE_MISMATCH_MESSAGE = "姓名与身份证号不匹配或未找到体检档案";
    private static final String IMAGING_MODALITY =
        "(^|[^A-Z])(CT|MR|MRI|DR|DSA)($|[^A-Z])|超声|彩超|B超|钼靶|磁共振|造影|X线|X光|正侧位|正位片|侧位片|摄片";
    private static final String IMAGING_PARTS =
        "肝|胆|胰|脾|双肾|肾|甲状腺|甲状旁腺|前列腺|颈动脉|椎动脉|乳腺|子宫|附件|卵巢|心脏|颈部淋巴|腋窝淋巴|腹股沟淋巴"
            + "|三支静脉|下肢血管|下肢静脉|肾上腺|输尿管|膀胱|腮腺|颌下腺|涎腺|胃部|颈椎|胸部|冠脉";
    // 子宫(妇科)、甲状腺(外科) 是外科或妇科的手触诊项目，括号里写到超声才算影像
    private static final Pattern IMAGING_ITEM = Pattern.compile(
        IMAGING_MODALITY + "|^(?:" + IMAGING_PARTS + ")(\\([^)]*(超声|彩超|B超)[^)]*\\))?$");

    @Value("${health.open.report.app-id:}")
    private String appId;

    @Value("${health.open.report.app-secret:}")
    private String appSecret;

    @Resource
    private BaseMapper<HealthArchive> archiveMapper;

    @Resource
    private HealthHistoryService healthHistoryService;

    @Resource
    private HealthSyncService healthSyncService;

    public record TrendReport(String fileName, byte[] pdf, String archiveId, int examCount, String customerName) {
    }

    public TrendReport generateTrendReport(String requestAppId, String timestamp, String sign, String name,
                                           String idcardNo) {
        verifySign(requestAppId, timestamp, sign, name, idcardNo);

        String normalizedName = normalize(name);
        String normalizedIdcard = normalize(idcardNo).toUpperCase(Locale.ROOT);
        if (normalizedName.isEmpty()) {
            throw new GenericException(CrmHttpResultCode.VALIDATE_FAILED, "姓名不能为空");
        }
        if (!ID_CARD.matcher(normalizedIdcard).matches()) {
            throw new GenericException(CrmHttpResultCode.VALIDATE_FAILED, "身份证号格式不正确");
        }

        HealthArchive archive = findArchive(normalizedIdcard, normalizedName);
        String archiveId = archive.getId();
        boolean syncFailed = !syncQuietly(archiveId);
        List<Map<String, Object>> trend = healthHistoryService.getTrend(archiveId);

        // 档案表单字段同步会给同一天的每条记录生成独立的 SYNC 体检号，按体检号计数会虚高
        Set<String> examDays = new HashSet<>();
        long firstExamDate = Long.MAX_VALUE;
        long lastExamDate = 0;
        for (Map<String, Object> item : trend) {
            for (Map<?, ?> point : points(item)) {
                if (point.get("examDate") instanceof Number date && date.longValue() > 0) {
                    examDays.add(formatDate(date.longValue()));
                    firstExamDate = Math.min(firstExamDate, date.longValue());
                    lastExamDate = Math.max(lastExamDate, date.longValue());
                } else {
                    examDays.add("no:" + point.get("examNo"));
                }
            }
        }
        if (examDays.isEmpty()) {
            if (syncFailed) {
                throw new GenericException(CrmHttpResultCode.FAILED, "历史体检数据获取失败，请稍后重试");
            }
            throw new GenericException(CrmHttpResultCode.VALIDATE_FAILED, "该客户暂无体检数据");
        }
        if (examDays.size() < 2) {
            throw new GenericException(CrmHttpResultCode.VALIDATE_FAILED, "历史体检不足 2 次，暂无法生成趋势报告");
        }

        List<Map<String, Object>> abnormalItems = HealthTrendAiService.selectAbnormalTrendItems(trend);
        List<TrendReportPdfBuilder.ImagingRecord> imagingRecords = selectImagingRecords(trend);
        Set<String> imagedItems = new HashSet<>();
        for (TrendReportPdfBuilder.ImagingRecord record : imagingRecords) {
            imagedItems.add(record.itemName());
        }
        // 只有一次数值的指标也出图（单根柱子），异常指标都要在报告里看得到
        List<Map<String, Object>> chartItems = new ArrayList<>();
        List<String> textOnlyItems = new ArrayList<>();
        for (Map<String, Object> item : abnormalItems) {
            if (item.get("numericCount") instanceof Number count && count.intValue() >= 1) {
                chartItems.add(item);
            } else if (!imagedItems.contains(String.valueOf(item.get("itemName")))) {
                textOnlyItems.add(String.valueOf(item.get("itemName")));
            }
        }

        String customerName = StringUtils.defaultIfBlank(StringUtils.trim(archive.getCustomerName()), "客户");
        TrendReportPdfBuilder.Report report = new TrendReportPdfBuilder.Report(
            customerName,
            HealthTrendAiService.normalizeGender(archive.getGender()),
            archive.getAge(),
            examDays.size(),
            trend.size(),
            abnormalItems.size(),
            formatDate(lastExamDate == 0 ? 0 : firstExamDate),
            formatDate(lastExamDate),
            imagingRecords,
            chartItems,
            textOnlyItems,
            LocalDateTime.now());
        byte[] pdf;
        try {
            pdf = new TrendReportPdfBuilder().build(report);
        } catch (RuntimeException e) {
            log.error("[OpenReport] PDF 生成失败: archive={}", archiveId, e);
            throw new GenericException(CrmHttpResultCode.FAILED, "报告生成失败，请稍后重试");
        }
        log.info("[OpenReport] 报告生成成功: archive={} exams={} items={} abnormal={} charts={} imaging={} textOnly={}",
            archiveId, examDays.size(), trend.size(), abnormalItems.size(), chartItems.size(), imagingRecords.size(),
            textOnlyItems.size());

        String fileStem = normalize(customerName);
        return new TrendReport(fileStem.isEmpty() ? "体检趋势报告.pdf" : fileStem + "-体检趋势报告.pdf", pdf,
            archiveId, examDays.size(), customerName);
    }

    private void verifySign(String requestAppId, String timestamp, String sign, String name, String idcardNo) {
        String reason;
        if (StringUtils.isAnyBlank(requestAppId, timestamp, sign)) {
            reason = "缺少签名请求头 X-App-Id、X-Timestamp、X-Sign";
        } else if (!isFreshTimestamp(timestamp)) {
            reason = "时间戳无效或已过期";
        } else if (!signMatches(requestAppId, timestamp, sign, name, idcardNo)) {
            reason = "签名校验失败";
        } else {
            return;
        }
        log.warn("[OpenReport] 鉴权失败: {}", reason);
        throw new GenericException(CrmHttpResultCode.UNAUTHORIZED, reason);
    }

    private boolean isFreshTimestamp(String timestamp) {
        try {
            return Math.abs(System.currentTimeMillis() - Long.parseLong(timestamp.trim())) <= SIGN_VALID_MILLIS;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    private boolean signMatches(String requestAppId, String timestamp, String sign, String name, String idcardNo) {
        if (StringUtils.isAnyBlank(appId, appSecret) || !appId.trim().equals(requestAppId.trim())) {
            return false;
        }
        Map<String, String> params = new HashMap<>();
        params.put("appId", requestAppId);
        params.put("idcardNo", idcardNo);
        params.put("name", name);
        params.put("timestamp", timestamp);
        String expected = healthSyncService.generateSign(params, appSecret.trim());
        return !expected.isEmpty() && MessageDigest.isEqual(
            expected.getBytes(StandardCharsets.UTF_8),
            sign.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
    }

    private HealthArchive findArchive(String idcardNo, String name) {
        Set<String> candidates = new LinkedHashSet<>(List.of(idcardNo, idcardNo.toLowerCase(Locale.ROOT)));
        for (String candidate : candidates) {
            HealthArchive criteria = new HealthArchive();
            criteria.setIdcardNo(candidate);
            List<HealthArchive> archives = archiveMapper.select(criteria);
            if (archives == null) {
                continue;
            }
            for (HealthArchive archive : archives) {
                if (name.equals(normalize(archive.getCustomerName()))) {
                    return archive;
                }
            }
        }
        log.warn("[OpenReport] 档案不匹配: idcard={}", mask(idcardNo));
        throw new GenericException(CrmHttpResultCode.FORBIDDEN, ARCHIVE_MISMATCH_MESSAGE);
    }

    private boolean syncQuietly(String archiveId) {
        try {
            healthHistoryService.syncHistory(archiveId);
            return true;
        } catch (RuntimeException e) {
            log.warn("[OpenReport] 同步历史体检失败，改用本地数据: archive={} {}", archiveId, e.getMessage());
            return false;
        }
    }

    public static boolean isImagingItem(String name) {
        if (name == null) {
            return false;
        }
        String normalized = name.replace("▲", "").strip().toUpperCase(Locale.ROOT).replaceAll("\\s+", "");
        return !normalized.isEmpty() && IMAGING_ITEM.matcher(normalized).find();
    }

    static List<TrendReportPdfBuilder.ImagingRecord> selectImagingRecords(List<Map<String, Object>> trend) {
        List<TrendReportPdfBuilder.ImagingRecord> records = new ArrayList<>();
        for (Map<String, Object> item : trend) {
            List<Map<?, ?>> points = points(item);
            boolean everAbnormal = points.stream().anyMatch(point -> Boolean.TRUE.equals(point.get("isAbnormal")));
            String name = String.valueOf(item.get("itemName"));
            if (!everAbnormal || !isImagingItem(name)) {
                continue;
            }
            for (Map<?, ?> point : points) {
                String text = point.get("resultValue") == null ? "" : point.get("resultValue").toString().strip();
                if (text.isEmpty()) {
                    continue;
                }
                long examDate = point.get("examDate") instanceof Number date ? date.longValue() : 0;
                records.add(new TrendReportPdfBuilder.ImagingRecord(formatDate(examDate), name, text,
                    Boolean.TRUE.equals(point.get("isAbnormal"))));
            }
        }
        return records.stream().distinct().toList();
    }

    private static List<Map<?, ?>> points(Map<String, Object> item) {
        if (!(item.get("points") instanceof List<?> points)) {
            return List.of();
        }
        List<Map<?, ?>> matched = new ArrayList<>();
        for (Object point : points) {
            if (point instanceof Map<?, ?> map) {
                matched.add(map);
            }
        }
        return matched;
    }

    private static String normalize(String raw) {
        return raw == null ? "" : IGNORABLE.matcher(Normalizer.normalize(raw, Normalizer.Form.NFKC)).replaceAll("");
    }

    private static String formatDate(long epochMillis) {
        return epochMillis <= 0 ? "—"
            : DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate());
    }

    static String mask(String idcardNo) {
        if (idcardNo == null || (idcardNo.length() != 15 && idcardNo.length() != 18)) {
            return "";
        }
        return idcardNo.substring(0, 6) + "********" + idcardNo.substring(14);
    }
}
