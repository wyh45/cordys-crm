package cn.cordys.crm.health.controller;

import cn.cordys.common.exception.GenericException;
import cn.cordys.common.response.result.CrmHttpResultCode;
import cn.cordys.crm.health.service.HealthOpenReportLogService;
import cn.cordys.crm.health.service.HealthOpenReportService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/health/open")
@Slf4j
public class HealthOpenController {

    // RequestParamTrimConfig 会去掉 JSON 字符串首尾空格，签名必须用原样传入的值
    private static final ObjectMapper RAW_JSON = new ObjectMapper();

    @Resource
    private HealthOpenReportService healthOpenReportService;

    @Resource
    private HealthOpenReportLogService healthOpenReportLogService;

    @PostMapping("/trend-report")
    public void trendReport(
        HttpServletRequest request,
        HttpServletResponse response,
        @RequestHeader(value = "X-App-Id", required = false) String appId,
        @RequestHeader(value = "X-Timestamp", required = false) String timestamp,
        @RequestHeader(value = "X-Sign", required = false) String sign,
        @RequestBody(required = false) byte[] body) {
        long start = System.currentTimeMillis();
        String name = "";
        String idcardNo = "";
        boolean delivered = false;
        HealthOpenReportService.TrendReport report;
        try {
            JsonNode root = parseBody(body);
            name = root.path("name").asText("");
            idcardNo = root.path("idcardNo").asText("");
            report = healthOpenReportService.generateTrendReport(appId, timestamp, sign, name, idcardNo);
            delivered = writePdf(response, report);
        } catch (RuntimeException e) {
            healthOpenReportLogService.recordFailure(
                appId, name, idcardNo, e.getMessage(), elapsed(start), clientIp(request));
            throw e;
        }
        healthOpenReportLogService.recordSuccess(
            appId, report, idcardNo, delivered, elapsed(start), clientIp(request));
    }

    private static boolean writePdf(HttpServletResponse response, HealthOpenReportService.TrendReport report) {
        response.setContentType(MediaType.APPLICATION_PDF_VALUE);
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(report.fileName(), StandardCharsets.UTF_8).build().toString());
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentLength(report.pdf().length);
        try {
            response.getOutputStream().write(report.pdf());
            response.flushBuffer();
        } catch (IOException e) {
            log.warn("[OpenReport] PDF 未完整送达: archive={} {}", report.archiveId(), e.getMessage());
            return false;
        }
        return true;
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

    private static int elapsed(long start) {
        return (int) (System.currentTimeMillis() - start);
    }

    private static String clientIp(HttpServletRequest request) {
        return StringUtils.defaultIfBlank(request.getHeader("X-Real-IP"), request.getRemoteAddr());
    }
}
