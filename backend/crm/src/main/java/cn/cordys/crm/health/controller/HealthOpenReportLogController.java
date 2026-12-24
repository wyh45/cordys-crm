package cn.cordys.crm.health.controller;

import cn.cordys.common.constants.PermissionConstants;
import cn.cordys.crm.health.dto.HealthOpenReportLogPageRequest;
import cn.cordys.crm.health.service.HealthOpenReportLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@Tag(name = "健康管理-小程序报告调用记录")
@RestController
@RequestMapping("/health/report-log")
public class HealthOpenReportLogController {

    @Resource
    private HealthOpenReportLogService healthOpenReportLogService;

    @PostMapping("/page")
    @Operation(summary = "调用记录列表（分页）")
    @RequiresPermissions(PermissionConstants.HEALTH_OPEN_REPORT_LOG)
    public Map<String, Object> page(@RequestBody HealthOpenReportLogPageRequest request) {
        return healthOpenReportLogService.page(request);
    }
}
