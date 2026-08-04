package cn.cordys.crm.health.domain;

import cn.cordys.common.domain.BaseModel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.persistence.Table;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Table(name = "health_remark")
public class HealthRemark extends BaseModel {

    @Schema(description = "客户ID（可空）")
    private String customerId;

    @Schema(description = "标题")
    private String title;

    @Schema(description = "内容")
    private String content;

    @Schema(description = "提醒时间（时间戳毫秒）")
    private Long remindTime;

    @Schema(description = "状态 PENDING/REMINDED/DONE")
    private String status;

    @Schema(description = "组织ID")
    private String organizationId;

    @Schema(description = "来源 MANUAL/PHONE_FOLLOW")
    private String source;
}
