package cn.cordys.crm.system.controller;

import cn.cordys.common.constants.PermissionConstants;
import cn.cordys.common.pager.PageUtils;
import cn.cordys.common.pager.Pager;
import cn.cordys.common.utils.ConditionFilterUtils;
import cn.cordys.context.OrganizationContext;
import cn.cordys.crm.system.dto.request.UserAddRequest;
import cn.cordys.crm.system.dto.request.UserBatchEnableRequest;
import cn.cordys.crm.system.dto.request.UserPageRequest;
import cn.cordys.crm.system.dto.request.UserUpdateRequest;
import cn.cordys.crm.system.dto.response.UserPageResponse;
import cn.cordys.crm.system.dto.response.UserResponse;
import cn.cordys.crm.system.service.TeamMemberService;
import cn.cordys.security.SessionUtils;
import com.github.pagehelper.Page;
import com.github.pagehelper.PageHelper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.annotation.Resource;
import org.apache.shiro.authz.annotation.RequiresPermissions;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping("/team/member")
@Tag(name = "团队成员（按当前用户角色分级管理）")
public class TeamMemberController {

    @Resource
    private TeamMemberService teamMemberService;

    @PostMapping("/list")
    @Operation(summary = "团队成员-列表（仅本角色）")
    @RequiresPermissions(PermissionConstants.MEMBER_READ)
    public Pager<List<UserPageResponse>> list(@Validated @RequestBody UserPageRequest request) {
        ConditionFilterUtils.parseCondition(request);
        Page<Object> page = PageHelper.startPage(request.getCurrent(), request.getPageSize());
        return PageUtils.setPageInfo(page, teamMemberService.list(request));
    }

    @PostMapping("/add")
    @Operation(summary = "团队成员-添加（角色强制为当前用户角色）")
    @RequiresPermissions(PermissionConstants.MEMBER_ADD)
    public void add(@Validated @RequestBody UserAddRequest request) {
        teamMemberService.add(request, OrganizationContext.getOrganizationId(), SessionUtils.getUserId());
    }

    @GetMapping("/detail/{id}")
    @Operation(summary = "团队成员-详情")
    @RequiresPermissions(PermissionConstants.MEMBER_READ)
    public UserResponse detail(@PathVariable String id) {
        return teamMemberService.getUserDetail(id);
    }

    @PostMapping("/update")
    @Operation(summary = "团队成员-更新")
    @RequiresPermissions(PermissionConstants.MEMBER_UPDATE)
    public void update(@Validated @RequestBody UserUpdateRequest request) {
        teamMemberService.update(request, SessionUtils.getUserId(), OrganizationContext.getOrganizationId());
    }

    @GetMapping("/reset-password/{userId}")
    @Operation(summary = "团队成员-重置密码")
    @RequiresPermissions(PermissionConstants.MEMBER_RESET_PASSWORD)
    public void resetPassword(@PathVariable String userId) {
        teamMemberService.resetPassword(userId, SessionUtils.getUserId(), OrganizationContext.getOrganizationId());
    }

    @PostMapping("/batch-enable")
    @Operation(summary = "团队成员-批量启用/禁用")
    @RequiresPermissions(PermissionConstants.MEMBER_UPDATE)
    public void enable(@Validated @RequestBody UserBatchEnableRequest request) {
        teamMemberService.enable(request, SessionUtils.getUserId(), OrganizationContext.getOrganizationId());
    }

    @GetMapping("/delete/{id}")
    @Operation(summary = "团队成员-删除")
    @RequiresPermissions(PermissionConstants.MEMBER_DELETE)
    public void delete(@PathVariable String id) {
        teamMemberService.delete(id, OrganizationContext.getOrganizationId());
    }
}
