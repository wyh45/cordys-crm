package cn.cordys.crm.system.service;

import cn.cordys.common.constants.InternalUser;
import cn.cordys.common.dto.RoleDataScopeDTO;
import cn.cordys.common.exception.GenericException;
import cn.cordys.context.OrganizationContext;
import cn.cordys.crm.system.dto.convert.UserRoleConvert;
import cn.cordys.crm.system.dto.request.UserAddRequest;
import cn.cordys.crm.system.dto.request.UserBatchEnableRequest;
import cn.cordys.crm.system.dto.request.UserPageRequest;
import cn.cordys.crm.system.dto.request.UserUpdateRequest;
import cn.cordys.crm.system.dto.response.UserPageResponse;
import cn.cordys.crm.system.dto.response.UserResponse;
import cn.cordys.crm.system.mapper.ExtOrganizationUserMapper;
import cn.cordys.crm.system.mapper.ExtUserMapper;
import cn.cordys.security.SessionUtils;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;


@Service
@Transactional(rollbackFor = Exception.class)
public class TeamMemberService {

    /** 管理员角色 → 其对应的只读成员角色。管理员可管理自身角色 + 对应成员角色下的账号。 */
    private static final Map<String, String> MANAGER_TO_MEMBER = Map.of(
            "doctor", "doctor_member",
            "demo_sales", "sales_member"
    );

    @Resource
    private OrganizationUserService organizationUserService;
    @Resource
    private ExtOrganizationUserMapper extOrganizationUserMapper;
    @Resource
    private ExtUserMapper extUserMapper;
    @Resource
    private RoleService roleService;

    public List<UserPageResponse> list(UserPageRequest request) {
        List<String> roleIds = managedRoleIds();
        if (!roleIds.isEmpty()) {
            request.setRoleIds(roleIds);
        }
        if (request.getDepartmentIds() == null) {
            request.setDepartmentIds(List.of());
        }
        List<UserPageResponse> list = extOrganizationUserMapper.list(request, "1");
        fillRoles(list);
        return list;
    }

    private void fillRoles(List<UserPageResponse> list) {
        if (list.isEmpty()) {
            return;
        }
        String orgId = list.getFirst().getOrganizationId();
        List<String> userIds = list.stream().map(UserPageResponse::getUserId).toList();
        List<UserRoleConvert> userRoles = extUserMapper.getUserRole(userIds, orgId);
        userRoles.forEach(role -> role.setName(roleService.translateInternalRole(role.getName())));
        Map<String, List<UserRoleConvert>> map = userRoles.stream()
                .collect(Collectors.groupingBy(UserRoleConvert::getUserId));
        list.forEach(u -> {
            if (map.containsKey(u.getUserId())) {
                u.setRoles(map.get(u.getUserId()));
            }
        });
    }

    public void add(UserAddRequest request, String organizationId, String operatorId) {
        forceRoleToCurrent(request);
        organizationUserService.addUser(request, organizationId, operatorId);
    }

    public UserResponse getUserDetail(String id) {
        UserResponse detail = organizationUserService.getUserDetail(id);
        if (detail == null || detail.getUserId() == null) {
            throw new GenericException("用户不存在");
        }
        assertSameRoleScope(detail.getUserId(), OrganizationContext.getOrganizationId());
        return detail;
    }

    public void update(UserUpdateRequest request, String operatorId, String orgId) {
        assertSameRoleScope(request.getId(), orgId);
        forceRoleToCurrent(request);
        organizationUserService.updateUser(request, operatorId, orgId);
    }

    public void resetPassword(String userId, String operatorId, String orgId) {
        assertSameRoleScope(userId, orgId);
        organizationUserService.resetPassword(userId, operatorId, orgId);
    }

    public void enable(UserBatchEnableRequest request, String operatorId, String orgId) {
        request.getIds().forEach(uid -> assertSameRoleScope(uid, orgId));
        organizationUserService.enable(request, operatorId, orgId);
    }

    public void delete(String id, String orgId) {
        assertSameRoleScope(id, orgId);
        organizationUserService.deleteUserById(id, orgId);
    }

    private List<String> currentUserRoleIds() {
        List<RoleDataScopeDTO> roles = SessionUtils.getUser().getRoles();
        if (roles == null) {
            return List.of();
        }
        return roles.stream().map(RoleDataScopeDTO::getId).toList();
    }

    private boolean isAdmin() {
        return InternalUser.ADMIN.getValue().equals(SessionUtils.getUserId());
    }

    /** 当前用户能管理的全部角色：自身角色 + 其管辖的成员角色。 */
    private List<String> managedRoleIds() {
        List<String> myRoles = currentUserRoleIds();
        List<String> all = new ArrayList<>(myRoles);
        myRoles.forEach(r -> {
            String member = MANAGER_TO_MEMBER.get(r);
            if (member != null) {
                all.add(member);
            }
        });
        return all;
    }

    private void forceRoleToCurrent(UserAddRequest request) {
        if (isAdmin()) {
            return;
        }
        List<String> myRoles = currentUserRoleIds();
        List<String> memberRoles = myRoles.stream()
                .map(MANAGER_TO_MEMBER::get)
                .filter(Objects::nonNull)
                .toList();
        request.setRoleIds(memberRoles.isEmpty() ? myRoles : memberRoles);
    }

    private void assertSameRoleScope(String targetUserId, String orgId) {
        if (isAdmin()) {
            return;
        }
        List<String> scope = managedRoleIds();
        if (scope.isEmpty()) {
            throw new GenericException("当前账号无角色，无权操作团队成员");
        }
        List<UserRoleConvert> targetRoles = extUserMapper.getUserRole(List.of(targetUserId), orgId);
        Set<String> targetRoleIds = targetRoles.stream()
                .map(UserRoleConvert::getId)
                .collect(Collectors.toSet());
        boolean overlap = scope.stream().anyMatch(targetRoleIds::contains);
        if (!overlap) {
            throw new GenericException("无权操作非本角色的账号");
        }
    }
}
