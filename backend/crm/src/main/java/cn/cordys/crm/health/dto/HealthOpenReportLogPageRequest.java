package cn.cordys.crm.health.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
public class HealthOpenReportLogPageRequest {

    @Schema(description = "页码", example = "1")
    private Integer page;

    @Schema(description = "每页条数", example = "20")
    private Integer pageSize;

    @Schema(description = "客户姓名/身份证号关键字")
    private String keyword;

    @Schema(description = "结果: SUCCESS/FAILED")
    private String result;

    @Schema(description = "开始时间（时间戳，含）")
    private Long startTime;

    @Schema(description = "结束时间（时间戳，含）")
    private Long endTime;
}
