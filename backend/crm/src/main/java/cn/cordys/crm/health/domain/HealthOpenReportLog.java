package cn.cordys.crm.health.domain;

import cn.cordys.common.domain.BaseModel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Table(name = "health_open_report_log")
public class HealthOpenReportLog extends BaseModel {

    @Schema(description = "档案ID")
    private String archiveId;

    @Schema(description = "客户姓名")
    private String customerName;

    @Schema(description = "身份证号（脱敏）")
    private String idcardNo;

    @Schema(description = "调用方 appId")
    private String appId;

    @Schema(description = "结果: SUCCESS/FAILED")
    private String result;

    @Schema(description = "失败原因")
    private String failReason;

    @Schema(description = "PDF 是否完整送达")
    private Boolean delivered;

    @Schema(description = "体检次数")
    private Integer examCount;

    @Schema(description = "PDF 文件大小（字节）")
    private Long fileSize;

    @Schema(description = "耗时（毫秒）")
    private Integer costMillis;

    @Schema(description = "来源 IP")
    private String clientIp;
}
