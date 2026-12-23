package cn.cordys.crm.health.service;

import cn.cordys.crm.health.domain.HealthArchive;
import cn.cordys.crm.health.domain.HealthExamination;
import cn.cordys.crm.health.util.AbnormalEvaluator;
import cn.cordys.mybatis.BaseMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 历史体检数据服务
 * 调用体检系统按身份证号查询接口（/health/physical/ai/get/history/exam），
 * 将历次体检落库并修正既有记录的体检日期，供前端按指标做历次数值对比。
 */
@Service
@Slf4j
public class HealthHistoryService {

    @Value("${health.api.base-url:http://newreport.jkhaopy.com:9002}")
    private String apiBaseUrl;

    @Value("${health.api.app-id:166660309689670637991}")
    private String appId;

    @Value("${health.api.secret:}")
    private String secret;

    @Resource
    private BaseMapper<HealthExamination> examMapper;

    @Resource
    private BaseMapper<HealthArchive> archiveMapper;

    @Resource
    private ObjectMapper objectMapper;

    @Resource
    private HealthSyncService healthSyncService;

    private final RestTemplate restTemplate = createRestTemplate();

    private static RestTemplate createRestTemplate() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(30));
        return new RestTemplate(factory);
    }

    // 整串为数值（允许 < > ≤ ≥ ~ ≈ 前缀和 % 后缀）才可进柱状图，避免从描述文本里抠数字
    private static final Pattern STRICT_NUMERIC =
        Pattern.compile("^[<>≤≥~≈]?\\s*\\d+(?:\\.\\d+)?\\s*%?$");

    /**
     * 同步客户历史体检数据（按身份证号拉全量，examNo+项目名幂等去重）
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> syncHistory(String archiveId) {
        HealthArchive archive = archiveMapper.selectByPrimaryKey(archiveId);
        if (archive == null) {
            throw new IllegalArgumentException("档案不存在");
        }
        String idcardNo = archive.getIdcardNo();
        if (StringUtils.isBlank(idcardNo) || idcardNo.startsWith("UNKNOWN")) {
            throw new IllegalArgumentException("档案缺少身份证号，无法查询历史体检");
        }

        JsonNode examList = fetchHistory(idcardNo);

        HealthExamination example = new HealthExamination();
        example.setCustomerId(archiveId);
        List<HealthExamination> existing = examMapper.select(example);
        Map<String, HealthExamination> existingByKey = new HashMap<>();
        for (HealthExamination e : existing) {
            if (StringUtils.isNotBlank(e.getExamNo()) && StringUtils.isNotBlank(e.getExamItem())) {
                existingByKey.put(e.getExamNo() + "|" + normalizeItem(e.getExamItem()), e);
            }
        }

        int examCount = 0, inserted = 0, updated = 0, skipped = 0;
        long now = System.currentTimeMillis();
        Map<String, Long> examDateByNo = new HashMap<>();
        Set<String> historyExamNos = new HashSet<>();
        if (examList != null && examList.isArray()) {
            for (JsonNode examNode : examList) {
                String examNo = examNode.path("examNo").asText("");
                if (StringUtils.isBlank(examNo)) continue;
                examCount++;
                long examDate = parseDateMs(examNode.path("examDate").asText(""));
                if (examDate > 0) {
                    examDateByNo.put(examNo, examDate);
                    historyExamNos.add(examNo);
                }
                for (JsonNode item : examNode.path("items")) {
                    String itemName = normalizeItem(item.path("itemName").asText(""));
                    if (itemName.isBlank()) continue;
                    String value = item.path("resultValue").asText("");
                    if (StringUtils.isBlank(value)) continue;
                    String code = item.path("itemCode").asText("");
                    String unit = item.path("unit").asText("");
                    String ref = item.path("textRef").asText("");
                    String flag = item.path("resultFlag").asText("");

                    HealthExamination exist = existingByKey.get(examNo + "|" + itemName);
                    if (exist != null) {
                        boolean changed = false;
                        // 修正按 workNo 前缀误解析出的 8026 年体检日期
                        if (examDate > 0 && !Long.valueOf(examDate).equals(exist.getExamDate())) {
                            exist.setExamDate(examDate);
                            changed = true;
                        }
                        if (StringUtils.isNotBlank(code) && !code.equals(exist.getItemCode())) {
                            exist.setItemCode(code);
                            changed = true;
                        }
                        if (StringUtils.isNotBlank(unit) && !unit.equals(exist.getUnit())) {
                            exist.setUnit(unit);
                            changed = true;
                        }
                        if (StringUtils.isNotBlank(ref) && !ref.equals(exist.getReferenceRange())) {
                            exist.setReferenceRange(ref);
                            changed = true;
                        }
                        if (StringUtils.isNotBlank(flag) && !flag.equals(exist.getResultFlag())) {
                            exist.setResultFlag(flag);
                            changed = true;
                        }
                        Boolean abnormal = AbnormalEvaluator.isAbnormal(itemName, value, ref, flag);
                        if (!Objects.equals(abnormal, exist.getIsAbnormal())) {
                            exist.setIsAbnormal(abnormal);
                            changed = true;
                        }
                        if (changed) {
                            exist.setUpdateTime(now);
                            examMapper.updateById(exist);
                            updated++;
                        } else {
                            skipped++;
                        }
                    } else {
                        String key = examNo + "|" + itemName;
                        HealthExamination e = new HealthExamination();
                        e.setId(healthSyncService.nextIdSafe());
                        e.setCustomerId(archiveId);
                        e.setExamNo(examNo);
                        e.setExamDate(examDate);
                        e.setExamItem(itemName);
                        e.setItemCode(code);
                        e.setUnit(unit);
                        e.setResultValue(value);
                        e.setReferenceRange(ref);
                        e.setIsAbnormal(AbnormalEvaluator.isAbnormal(itemName, value, ref, flag));
                        e.setResultFlag(flag);
                        e.setCreateTime(now);
                        try {
                            examMapper.insert(e);
                            inserted++;
                            existingByKey.put(key, e);
                        } catch (org.springframework.dao.DuplicateKeyException dup) {
                            skipped++;
                        }
                    }
                }
            }
        }

        // 兜底：history 中 value 为空或名称不一致导致未匹配的库内旧行，按 examNo 统一修正体检日期
        int dateHealed = 0;
        for (HealthExamination e : existing) {
            String no = e.getExamNo();
            Long correct = no == null ? null : examDateByNo.get(no);
            if (correct != null && !correct.equals(e.getExamDate())) {
                e.setExamDate(correct);
                e.setUpdateTime(now);
                examMapper.updateById(e);
                dateHealed++;
            }
        }

        log.info("[HistorySync] archive={} exams={} inserted={} updated={} skipped={} dateHealed={}",
            archiveId, examCount, inserted, updated, skipped, dateHealed);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("examCount", examCount);
        result.put("inserted", inserted);
        result.put("updated", updated);
        result.put("skipped", skipped);
        return result;
    }

    /**
     * 按指标聚合历次数据（时间升序），供柱状图对比
     */
    public List<Map<String, Object>> getTrend(String archiveId) {
        HealthExamination example = new HealthExamination();
        example.setCustomerId(archiveId);
        List<HealthExamination> exams = examMapper.select(example);
        if (exams == null || exams.isEmpty()) {
            return List.of();
        }

        Map<String, List<HealthExamination>> byItem = new TreeMap<>();
        for (HealthExamination e : exams) {
            String name = normalizeItem(e.getExamItem());
            if (name.isBlank()) continue;
            byItem.computeIfAbsent(name, k -> new ArrayList<>()).add(e);
        }

        List<Map<String, Object>> result = new ArrayList<>();
        for (Map.Entry<String, List<HealthExamination>> entry : byItem.entrySet()) {
            List<HealthExamination> rows = entry.getValue();
            rows.sort(Comparator.comparing(HealthExamination::getExamDate,
                Comparator.nullsFirst(Comparator.naturalOrder())));

            List<Map<String, Object>> points = new ArrayList<>();
            int numericCount = 0;
            Map<String, Integer> unitCounts = new HashMap<>();
            for (HealthExamination e : rows) {
                Double numeric = parseStrictNumeric(e.getResultValue());
                if (numeric != null) numericCount++;
                if (StringUtils.isNotBlank(e.getUnit())) {
                    unitCounts.merge(e.getUnit(), 1, Integer::sum);
                }
                Map<String, Object> p = new LinkedHashMap<>();
                p.put("examDate", e.getExamDate());
                p.put("examNo", e.getExamNo());
                p.put("resultValue", e.getResultValue());
                p.put("numeric", numeric);
                p.put("unit", e.getUnit());
                p.put("referenceRange", e.getReferenceRange());
                p.put("resultFlag", e.getResultFlag());
                p.put("isAbnormal", e.getIsAbnormal());
                points.add(p);
            }

            String unit = unitCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("");
            double[] bounds = latestRefBounds(rows);

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("itemName", entry.getKey());
            item.put("unit", unit);
            item.put("refLow", bounds != null && !Double.isNaN(bounds[0]) ? bounds[0] : null);
            item.put("refHigh", bounds != null && !Double.isNaN(bounds[1]) ? bounds[1] : null);
            item.put("numericCount", numericCount);
            item.put("points", points);
            result.add(item);
        }

        // 可出柱状图的（≥2 个数值点）排前面
        result.sort((a, b) -> {
            int na = (int) a.get("numericCount"), nb = (int) b.get("numericCount");
            boolean ca = na >= 2, cb = nb >= 2;
            if (ca != cb) return ca ? -1 : 1;
            return Integer.compare(nb, na);
        });
        return result;
    }

    private double[] latestRefBounds(List<HealthExamination> rows) {
        for (int i = rows.size() - 1; i >= 0; i--) {
            double[] bounds = AbnormalEvaluator.parseReferenceRange(rows.get(i).getReferenceRange());
            if (bounds != null) return bounds;
        }
        return null;
    }

    private JsonNode fetchHistory(String idcardNo) {
        try {
            Map<String, String> signParams = new LinkedHashMap<>();
            signParams.put("appId", appId);
            signParams.put("idcardNo", idcardNo);
            String sign = healthSyncService.generateSign(signParams, secret);

            Map<String, Object> params = new HashMap<>();
            params.put("appId", appId);
            params.put("idcardNo", idcardNo);
            params.put("sign", sign);

            String response = restTemplate.postForObject(
                apiBaseUrl + "/health/physical/ai/get/history/exam", params, String.class);
            JsonNode root = objectMapper.readTree(response == null ? "" : response);
            if (root.path("errno").asInt(-1) != 0) {
                throw new IllegalStateException("体检系统返回失败: " + root.path("errmsg").asText());
            }
            return root.path("data").path("examList");
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("[HistorySync] Failed to fetch history for idcard={}", idcardNo, e);
            throw new IllegalStateException("查询历史体检数据失败: " + e.getMessage(), e);
        }
    }

    private long parseDateMs(String date) {
        try {
            return LocalDate.parse(date.trim())
                .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (Exception e) {
            return 0L;
        }
    }

    private static String normalizeItem(String name) {
        if (name == null) return "";
        return name.trim().replaceFirst("^▲", "").trim();
    }

    private static Double parseStrictNumeric(String value) {
        if (value == null) return null;
        String v = value.trim().replaceFirst("^[<>≤≥~≈]\\s*", "").trim();
        if (!STRICT_NUMERIC.matcher(value.trim()).matches()) return null;
        try {
            return Double.parseDouble(v.replace("%", ""));
        } catch (Exception e) {
            return null;
        }
    }
}
