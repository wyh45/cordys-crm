package cn.cordys.crm.health.controller;

import cn.cordys.common.exception.GenericException;
import cn.cordys.common.response.result.CrmHttpResultCode;
import cn.cordys.crm.health.service.HealthOpenReportService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/health/open")
public class HealthOpenController {

    // RequestParamTrimConfig 会去掉 JSON 字符串首尾空格，签名必须用原样传入的值
    private static final ObjectMapper RAW_JSON = new ObjectMapper();

    @Resource
    private HealthOpenReportService healthOpenReportService;

    @PostMapping("/trend-report")
    public ResponseEntity<byte[]> trendReport(
        @RequestHeader(value = "X-App-Id", required = false) String appId,
        @RequestHeader(value = "X-Timestamp", required = false) String timestamp,
        @RequestHeader(value = "X-Sign", required = false) String sign,
        @RequestBody(required = false) byte[] body) {
        JsonNode root = parseBody(body);
        HealthOpenReportService.TrendReport report = healthOpenReportService.generateTrendReport(
            appId, timestamp, sign, root.path("name").asText(""), root.path("idcardNo").asText(""));
        return ResponseEntity.ok()
            .contentType(MediaType.APPLICATION_PDF)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(report.fileName(), StandardCharsets.UTF_8).build().toString())
            .header(HttpHeaders.CACHE_CONTROL, "no-store")
            .contentLength(report.pdf().length)
            .body(report.pdf());
    }

    private static JsonNode parseBody(byte[] body) {
        JsonNode root = null;
        try {
            if (body != null) {
                root = RAW_JSON.readTree(new String(body, StandardCharsets.UTF_8));
            }
        } catch (JsonProcessingException ignored) {
            root = null;
        }
        if (root == null || !root.isObject()) {
            throw new GenericException(CrmHttpResultCode.VALIDATE_FAILED, "请求体格式不正确");
        }
        return root;
    }
}
