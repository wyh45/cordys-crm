package cn.cordys.crm.health.service;

import cn.cordys.crm.health.domain.HealthArchive;
import cn.cordys.mybatis.BaseMapper;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 指标趋势 AI 解读：组装历次数据直连 Qwen3.8-27B（OpenAI 兼容网关），
 * 输出趋势总结/健康提示/复查建议，服务引导客户回检。
 */
@Service
@Slf4j
public class HealthTrendAiService {

    @Value("${health.ai.trend.base-url:http://172.16.34.12:31000}")
    private String baseUrl;

    @Value("${health.ai.trend.api-key:}")
    private String apiKey;

    @Value("${health.ai.trend.model:Qwen3.8-27B}")
    private String model;

    @Resource
    private BaseMapper<HealthArchive> archiveMapper;

    @Resource
    private HealthHistoryService healthHistoryService;

    @Resource
    private HealthAiService healthAiService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    public Map<String, Object> interpretTrend(String archiveId, String itemName) {
        if (archiveId == null || archiveId.isBlank() || itemName == null || itemName.isBlank()) {
            throw new IllegalArgumentException("缺少档案ID或指标名");
        }

        List<Map<String, Object>> trend = healthHistoryService.getTrend(archiveId);
        Map<String, Object> target = trend.stream()
            .filter(it -> itemName.equals(it.get("itemName")))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("未找到指标「" + itemName + "」的趋势数据"));

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> points = (List<Map<String, Object>>) target.get("points");
        if (points == null || points.isEmpty()) {
            throw new IllegalArgumentException("指标「" + itemName + "」无历次数据");
        }

        HealthArchive archive = archiveMapper.selectByPrimaryKey(archiveId);
        String customerName = archive != null && archive.getCustomerName() != null ? archive.getCustomerName() : "客户";
        String gender = normalizeGender(archive != null ? archive.getGender() : null);
        Integer age = archive != null ? archive.getAge() : null;

        String prompt = buildPrompt(customerName, gender, age, itemName, target, points);
        String interpretation = callModel(prompt, TREND_SYSTEM_PROMPT, 1024);

        try {
            healthAiService.saveInterpretRecord(archiveId, archiveId, customerName,
                "趋势解读", interpretation, null, null);
        } catch (Exception e) {
            log.warn("[TrendAi] Failed to save interpret record: {}", e.getMessage());
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("itemName", itemName);
        result.put("interpretation", interpretation);
        return result;
    }

    private static final int ABNORMAL_ITEM_LIMIT = 25;
    private static final String MISSING_API_KEY = "AI 解读失败: 未配置模型接口密钥 health.ai.trend.api-key";
    private static final String ABNORMAL_SYSTEM_PROMPT =
        "你是体检中心的资深健康顾问，擅长综合解读客户历年体检异常指标的变化趋势，给出严肃专业的身体评估与风险警告，涉及复查时引导客户到体检中心。";
    private static final String TREND_SYSTEM_PROMPT =
        "你是体检中心的资深健康顾问，擅长用通俗语言解读体检指标历年变化，所有建议以客户健康为先，涉及复查时引导客户到体检中心。";

    public void streamInterpretAbnormalTrend(String archiveId, SseEmitter emitter) {
        new Thread(() -> {
            try {
                doStreamInterpretAbnormalTrend(archiveId, emitter);
            } catch (Exception e) {
                log.error("[TrendAi] abnormal trend stream failed: {}", e.getMessage());
                try {
                    emitter.send(SseEmitter.event().name("error").data("历年异常对比解读失败: " + e.getMessage()));
                    emitter.complete();
                } catch (Exception ignored) {}
            }
        }, "trend-ai-abnormal").start();
    }

    private void doStreamInterpretAbnormalTrend(String archiveId, SseEmitter emitter) throws Exception {
        if (archiveId == null || archiveId.isBlank()) {
            throw new IllegalArgumentException("缺少档案ID");
        }

        String prompt;
        try {
            prompt = prepareAbnormalTrendPrompt(archiveId);
        } catch (IllegalArgumentException e) {
            emitter.send(SseEmitter.event().name("error").data(e.getMessage()));
            emitter.complete();
            return;
        }
        String fullText = callModelStream(prompt, emitter);

        HealthArchive archive = archiveMapper.selectByPrimaryKey(archiveId);
        String customerName = archive != null && archive.getCustomerName() != null ? archive.getCustomerName() : "客户";

        try {
            healthAiService.saveInterpretRecord(archiveId, archiveId, customerName,
                "历年异常对比", fullText, null, null);
        } catch (Exception e) {
            log.warn("[TrendAi] Failed to save abnormal trend record: {}", e.getMessage());
        }

        emitter.send(SseEmitter.event().name("done").data("all_complete"));
        emitter.complete();
    }

    private String prepareAbnormalTrendPrompt(String archiveId) {
        List<Map<String, Object>> abnormalItems = selectAbnormalTrendItems(healthHistoryService.getTrend(archiveId));
        if (abnormalItems.isEmpty()) {
            throw new IllegalArgumentException("该客户历年体检无异常指标");
        }
        int omitted = 0;
        if (abnormalItems.size() > ABNORMAL_ITEM_LIMIT) {
            omitted = abnormalItems.size() - ABNORMAL_ITEM_LIMIT;
            abnormalItems = abnormalItems.subList(0, ABNORMAL_ITEM_LIMIT);
        }

        HealthArchive archive = archiveMapper.selectByPrimaryKey(archiveId);
        String customerName = archive != null && archive.getCustomerName() != null ? archive.getCustomerName() : "客户";
        String gender = normalizeGender(archive != null ? archive.getGender() : null);
        Integer age = archive != null ? archive.getAge() : null;
        return buildAbnormalTrendPrompt(customerName, gender, age, abnormalItems, omitted);
    }

    static List<Map<String, Object>> selectAbnormalTrendItems(List<Map<String, Object>> trend) {
        return trend.stream()
            .filter(it -> {
                Object points = it.get("points");
                return points instanceof List<?> list && list.stream()
                    .anyMatch(p -> p instanceof Map<?, ?> m && Boolean.TRUE.equals(m.get("isAbnormal")));
            })
            .toList();
    }

    @SuppressWarnings("unchecked")
    private String buildAbnormalTrendPrompt(String customerName, String gender, Integer age,
                                            List<Map<String, Object>> abnormalItems, int omitted) {
        StringBuilder sb = new StringBuilder();
        sb.append("客户：").append(customerName);
        if (gender != null) sb.append("，").append(gender);
        if (age != null) sb.append("，").append(age).append("岁");
        sb.append("。以下是该客户历年体检中出现过异常的 ").append(abnormalItems.size()).append(" 项指标的完整历史数据：\n\n");

        for (Map<String, Object> item : abnormalItems) {
            Object unit = item.get("unit");
            String unitStr = unit != null && !unit.toString().isBlank() ? " " + unit : "";
            List<Map<String, Object>> points = (List<Map<String, Object>>) item.get("points");
            String refRange = points.stream()
                .map(p -> p.get("referenceRange"))
                .filter(r -> r != null && !r.toString().isBlank())
                .findFirst().map(Object::toString).orElse("未提供");
            sb.append("【").append(item.get("itemName")).append("】参考范围: ").append(refRange).append("\n");
            for (Map<String, Object> p : points) {
                long ts = p.get("examDate") instanceof Number n ? n.longValue() : 0L;
                String date = ts > 0 ? LocalDate.ofInstant(java.time.Instant.ofEpochMilli(ts), ZoneId.systemDefault()).toString() : "日期未知";
                sb.append("  ").append(date).append("：").append(p.get("resultValue")).append(unitStr);
                if (Boolean.TRUE.equals(p.get("isAbnormal"))) {
                    Object flag = p.get("resultFlag");
                    if (flag != null && !flag.toString().isBlank() && !"-".equals(flag.toString())) {
                        sb.append("（异常").append(flag).append("）");
                    } else {
                        sb.append("（异常）");
                    }
                }
                sb.append("\n");
            }
        }
        if (omitted > 0) {
            sb.append("\n（另有 ").append(omitted).append(" 项异常指标因数量较多未列出）");
        }

        sb.append("\n请基于上述所有异常指标的历年变化，输出一份身体评估与警告报告：\n");
        sb.append("1. 整体健康评估：综合所有异常指标的历年变化趋势，评估整体健康状况\n");
        sb.append("2. 风险警告：按风险程度排序，重点警示恶化、持续异常、新发异常的指标，说明健康风险（通俗但严肃）\n");
        sb.append("3. 好转项：较前改善的指标（简要肯定）\n");
        sb.append("4. 复查与行动建议：建议复查的项目与频率，引导客户到体检中心复查\n");
        sb.append("\n要求：600字以内，分点输出，语气专业，风险警告部分醒目。");
        return sb.toString();
    }

    private String callModelStream(String prompt, SseEmitter emitter) throws Exception {
        if (apiKey.isBlank()) {
            throw new IllegalStateException(MISSING_API_KEY);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", List.of(
            Map.of("role", "system", "content", ABNORMAL_SYSTEM_PROMPT),
            Map.of("role", "user", "content", prompt)
        ));
        body.put("max_tokens", 2048);
        body.put("temperature", 0.3);
        body.put("stream", true);
        body.put("chat_template_kwargs", Map.of("enable_thinking", false));

        java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
            .uri(java.net.URI.create(baseUrl + "/v1/chat/completions"))
            .timeout(java.time.Duration.ofMinutes(3))
            .header("Content-Type", "application/json")
            .header("Authorization", "Bearer " + apiKey)
            .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(
                objectMapper.writeValueAsBytes(body)))
            .build();
        java.net.http.HttpResponse<java.io.InputStream> response = java.net.http.HttpClient.newBuilder()
            .version(java.net.http.HttpClient.Version.HTTP_1_1)
            .connectTimeout(java.time.Duration.ofSeconds(10))
            .build()
            .send(request, java.net.http.HttpResponse.BodyHandlers.ofInputStream());

        if (response.statusCode() != 200) {
            String err = new String(response.body().readAllBytes());
            throw new IllegalStateException("模型接口返回 " + response.statusCode() + ": "
                + err.substring(0, Math.min(200, err.length())));
        }

        StringBuilder fullText = new StringBuilder();
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(response.body(), java.nio.charset.StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.startsWith("data:")) continue;
                String json = line.substring(5).trim();
                if (json.isEmpty() || "[DONE]".equals(json)) continue;
                JsonNode delta = objectMapper.readTree(json).path("choices").path(0).path("delta").path("content");
                if (!delta.isMissingNode() && !delta.asText().isEmpty()) {
                    String chunk = delta.asText();
                    fullText.append(chunk);
                    emitter.send(SseEmitter.event().name("abnormalTrend").data(chunk));
                }
            }
        }
        if (fullText.isEmpty()) {
            throw new IllegalStateException("模型返回内容为空");
        }
        return fullText.toString();
    }

    private String buildPrompt(String customerName, String gender, Integer age, String itemName,
                               Map<String, Object> item, List<Map<String, Object>> points) {
        Object unit = item.get("unit");
        String unitStr = unit != null && !unit.toString().isBlank() ? " " + unit : "";
        Object refLow = item.get("refLow");
        Object refHigh = item.get("refHigh");
        String refText = refLow != null || refHigh != null
            ? (refLow != null ? refLow : "") + "-" + (refHigh != null ? refHigh : "")
            : "未提供";

        StringBuilder sb = new StringBuilder();
        sb.append("客户：").append(customerName);
        if (gender != null) sb.append("，").append(gender);
        if (age != null) sb.append("，").append(age).append("岁");
        sb.append("。以下是历年体检中「").append(itemName).append("」的检查结果：\n");

        for (Map<String, Object> p : points) {
            long ts = p.get("examDate") instanceof Number n ? n.longValue() : 0L;
            String date = ts > 0 ? LocalDate.ofInstant(java.time.Instant.ofEpochMilli(ts), ZoneId.systemDefault()).toString() : "日期未知";
            String value = String.valueOf(p.get("resultValue"));
            Object pRef = p.get("referenceRange");
            Object flag = p.get("resultFlag");
            Boolean abnormal = (Boolean) p.get("isAbnormal");
            sb.append("- ").append(date).append("：").append(value).append(unitStr);
            sb.append("（参考范围 ").append(pRef != null && !pRef.toString().isBlank() ? pRef : refText);
            if (flag != null && !flag.toString().isBlank() && !"-".equals(flag.toString())) {
                sb.append("，").append("↑".equals(flag) ? "偏高↑" : "↓".equals(flag) ? "偏低↓" : flag);
            } else if (Boolean.TRUE.equals(abnormal)) {
                sb.append("，异常");
            }
            sb.append("）\n");
        }

        sb.append("\n请输出：\n");
        sb.append("1. 趋势总结：数值变化趋势与参考范围对比\n");
        sb.append("2. 健康提示：该趋势可能的健康含义（通俗语言，不过度诊断，不作确诊结论）\n");
        sb.append("3. 行动建议：是否建议复查、复查什么项目、生活方式建议\n");
        sb.append("\n要求：300字以内，分点输出，语气亲和专业，如建议复查请引导客户到体检中心。");
        return sb.toString();
    }

    private String callModel(String prompt, String systemPrompt, int maxTokens) {
        try {
            if (apiKey.isBlank()) {
                throw new IllegalStateException(MISSING_API_KEY);
            }
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("model", model);
            body.put("messages", List.of(
                Map.of("role", "system", "content", systemPrompt),
                Map.of("role", "user", "content", prompt)
            ));
            body.put("max_tokens", maxTokens);
            body.put("temperature", 0.3);
            body.put("chat_template_kwargs", Map.of("enable_thinking", false));

            // 网关链路不接受 chunked 请求，必须显式 byte[] 让 JDK HttpClient 带 Content-Length
            java.net.http.HttpRequest request = java.net.http.HttpRequest.newBuilder()
                .uri(java.net.URI.create(baseUrl + "/v1/chat/completions"))
                .timeout(java.time.Duration.ofMinutes(3))
                .header("Content-Type", "application/json")
                .header("Authorization", "Bearer " + apiKey)
                .POST(java.net.http.HttpRequest.BodyPublishers.ofByteArray(
                    objectMapper.writeValueAsBytes(body)))
                .build();
            java.net.http.HttpResponse<String> response = java.net.http.HttpClient.newBuilder()
                .version(java.net.http.HttpClient.Version.HTTP_1_1)
                .connectTimeout(java.time.Duration.ofSeconds(10))
                .build()
                .send(request, java.net.http.HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new IllegalStateException("模型接口返回 " + response.statusCode() + ": "
                    + response.body().substring(0, Math.min(200, response.body().length())));
            }
            JsonNode root = objectMapper.readTree(response.body() == null ? "" : response.body());
            JsonNode content = root.path("choices").path(0).path("message").path("content");
            if (content.isMissingNode() || content.asText().isBlank()) {
                throw new IllegalStateException("模型返回内容为空");
            }
            return content.asText();
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.error("[TrendAi] model call failed: {}", e.getMessage());
            throw new IllegalStateException("AI 解读失败: " + e.getMessage(), e);
        }
    }

    static String normalizeGender(String gender) {
        if (gender == null) return null;
        return switch (gender) {
            case "MALE", "男" -> "男";
            case "FEMALE", "女" -> "女";
            default -> null;
        };
    }
}
