package cn.cordys.crm.health.controller;

import cn.cordys.common.uid.IDGenerator;
import cn.cordys.context.OrganizationContext;
import cn.cordys.crm.health.domain.HealthFollowRecord;
import cn.cordys.crm.health.domain.HealthRemark;
import cn.cordys.security.SessionUtils;
import cn.cordys.mybatis.BaseMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Tag(name = "健康管理-备注事项")
@RestController
@RequestMapping("/health/remark")
public class HealthRemarkController {

    @Resource
    private BaseMapper<HealthRemark> remarkMapper;

    @Resource
    private BaseMapper<HealthFollowRecord> followRecordMapper;

    @PostMapping("/by-customer/{customerId}")
    @Operation(summary = "按客户查询备注列表（all=全部）")
    public List<HealthRemark> listByCustomer(@PathVariable String customerId) {
        HealthRemark example = new HealthRemark();
        if (customerId != null && !"all".equals(customerId) && !customerId.isBlank()) {
            example.setCustomerId(customerId);
        }
        List<HealthRemark> all = remarkMapper.select(example);
        all.sort((a, b) -> Long.compare(
                b.getCreateTime() != null ? b.getCreateTime() : 0,
                a.getCreateTime() != null ? a.getCreateTime() : 0));
        return all;
    }

    @PostMapping("/save")
    @Operation(summary = "新增/更新备注")
    public HealthRemark save(@RequestBody HealthRemark remark) {
        long now = System.currentTimeMillis();
        if (remark.getId() == null || remark.getId().isBlank()) {
            remark.setId(IDGenerator.nextStr());
            remark.setCreateUser(SessionUtils.getUserId());
            remark.setOrganizationId(OrganizationContext.getOrganizationId());
            remark.setCreateTime(now);
            if (remark.getStatus() == null) {
                remark.setStatus("PENDING");
            }
            remark.setUpdateTime(now);
            remarkMapper.insert(remark);
        } else {
            remark.setUpdateTime(now);
            remarkMapper.updateById(remark);
        }
        return remark;
    }

    @PostMapping("/delete")
    @Operation(summary = "删除备注")
    public void delete(@RequestBody Map<String, String> params) {
        String id = params.get("id");
        if (id != null && !id.isBlank()) {
            remarkMapper.deleteByPrimaryKey(id);
        }
    }

    @PostMapping("/done")
    @Operation(summary = "标记备注为已处理")
    public void done(@RequestBody Map<String, String> params) {
        String id = params.get("id");
        if (id == null || id.isBlank()) {
            return;
        }
        HealthRemark r = remarkMapper.selectByPrimaryKey(id);
        if (r == null) {
            return;
        }
        r.setStatus("DONE");
        r.setUpdateTime(System.currentTimeMillis());
        remarkMapper.updateById(r);

        if ("PHONE_FOLLOW".equals(r.getSource()) && r.getCustomerId() != null && !r.getCustomerId().isBlank()) {
            long now = System.currentTimeMillis();
            HealthFollowRecord rec = new HealthFollowRecord();
            rec.setId(IDGenerator.nextStr());
            rec.setCustomerId(r.getCustomerId());
            rec.setFollowDate(now);
            rec.setFollowType("PHONE_FOLLOW");
            rec.setContactStatus("CONTACTED");
            rec.setFollowResult("电话随访(完成待办)");
            rec.setCreateUser(SessionUtils.getUserId());
            rec.setCreateTime(now);
            rec.setUpdateTime(now);
            followRecordMapper.insert(rec);
        }
    }

    @PostMapping("/pending-count")
    @Operation(summary = "当前用户待办数量")
    public Map<String, Object> pendingCount() {
        String userId = SessionUtils.getUserId();
        HealthRemark example = new HealthRemark();
        example.setCreateUser(userId);
        List<HealthRemark> all = remarkMapper.select(example);
        long count = all == null ? 0 : all.stream()
                .filter(r -> "PENDING".equals(r.getStatus()) || "REMINDED".equals(r.getStatus()))
                .count();
        Map<String, Object> result = new HashMap<>();
        result.put("count", count);
        return result;
    }
}
