package cn.cordys.crm.health.mapper;

import cn.cordys.crm.health.domain.HealthOpenReportLog;
import cn.cordys.crm.health.dto.HealthOpenReportLogPageRequest;

import java.util.List;

public interface ExtHealthOpenReportLogMapper {

    List<HealthOpenReportLog> selectByCondition(HealthOpenReportLogPageRequest request);
}
