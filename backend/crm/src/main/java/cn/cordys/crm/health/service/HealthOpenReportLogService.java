package cn.cordys.crm.health.service;

import cn.cordys.common.uid.IDGenerator;
import cn.cordys.crm.health.domain.HealthOpenReportLog;
import cn.cordys.crm.health.dto.HealthOpenReportLogPageRequest;
import cn.cordys.crm.health.mapper.ExtHealthOpenReportLogMapper;
import cn.cordys.mybatis.BaseMapper;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class HealthOpenReportLogService {

    private static final String SUCCESS = "SUCCESS";
    private static final String FAILED = "FAILED";

    @Value("${health.open.report.app-id:}")
    private String appId;

    @Resource
    private BaseMapper<HealthOpenReportLog> logMapper;

    @Resource
    private ExtHealthOpenReportLogMapper extHealthOpenReportLogMapper;

    public Map<String, Object> page(HealthOpenReportLogPageRequest request) {
        int pageNum = request.getPage() != null ? request.getPage() : 1;
        int pageSize = request.getPageSize() != null ? request.getPageSize() : 20;
        Page<HealthOpenReportLog> page = PageHelper.startPage(pageNum, pageSize);
        List<HealthOpenReportLog> list = extHealthOpenReportLogMapper.selectByCondition(request);

        Map<String, Object> result = new HashMap<>();
        result.put("list", list);
        result.put("total", page.getTotal());
        result.put("current", pageNum);
        result.put("pageSize", pageSize);
        return result;
    }

    public void recordSuccess(String requestAppId, HealthOpenReportService.TrendReport report, String idcardNo,
                              boolean delivered, int costMillis, String clientIp) {
        if (!isTrackedCaller(requestAppId)) {
            return;
        }
        HealthOpenReportLog entry = baseEntry(idcardNo, costMillis, clientIp);
        entry.setArchiveId(report.archiveId());
        entry.setCustomerName(StringUtils.abbreviate(report.customerName(), 100));
        entry.setResult(SUCCESS);
        entry.setDelivered(delivered);
        entry.setExamCount(report.examCount());
        entry.setFileSize((long) report.pdf().length);
        insertQuietly(entry);
    }

    public void recordFailure(String requestAppId, String name, String idcardNo, String reason, int costMillis,
                              String clientIp) {
        if (!isTrackedCaller(requestAppId)) {
            return;
        }
        HealthOpenReportLog entry = baseEntry(idcardNo, costMillis, clientIp);
        entry.setCustomerName(StringUtils.abbreviate(StringUtils.trimToEmpty(name), 100));
        entry.setResult(FAILED);
        entry.setDelivered(false);
        entry.setFailReason(StringUtils.abbreviate(StringUtils.defaultIfBlank(reason, "系统异常"), 500));
        insertQuietly(entry);
    }

    private boolean isTrackedCaller(String requestAppId) {
        return StringUtils.isNotBlank(appId) && appId.trim().equals(StringUtils.trimToEmpty(requestAppId));
    }

    private HealthOpenReportLog baseEntry(String idcardNo, int costMillis, String clientIp) {
        long now = System.currentTimeMillis();
        HealthOpenReportLog entry = new HealthOpenReportLog();
        entry.setId(IDGenerator.nextStr());
        entry.setAppId(appId.trim());
        entry.setIdcardNo(HealthOpenReportService.mask(idcardNo));
        entry.setCostMillis(costMillis);
        entry.setClientIp(StringUtils.abbreviate(clientIp, 64));
        entry.setCreateTime(now);
        entry.setUpdateTime(now);
        return entry;
    }

    // 调用记录只是留痕，写库失败不能影响 PDF 主流程
    private void insertQuietly(HealthOpenReportLog entry) {
        try {
            logMapper.insert(entry);
        } catch (RuntimeException e) {
            log.warn("[OpenReport] 调用记录写入失败", e);
        }
    }
}
