import type { CordysAxios } from '@lib/shared/api/http/Axios';
import {
  addTeamMemberUrl,
  batchEnableTeamMemberUrl,
  deleteTeamMemberUrl,
  getTeamMemberDetailUrl,
  getTeamMemberListUrl,
  resetTeamMemberPasswordUrl,
  updateTeamMemberUrl,
} from '@lib/shared/api/requrls/system/team';
import type { CommonList } from '@lib/shared/models/common';
import type { MemberItem, MemberParams, UserTableQueryParams } from '@lib/shared/models/system/org';

export default function useTeamApi(CDR: CordysAxios) {
  // 团队成员-列表（仅本角色）
  function getTeamMemberList(data: UserTableQueryParams) {
    return CDR.post<CommonList<MemberItem>>({ url: getTeamMemberListUrl, data });
  }

  // 团队成员-添加（角色强制为当前用户角色）
  function addTeamMember(data: MemberParams) {
    return CDR.post({ url: addTeamMemberUrl, data });
  }

  // 团队成员-详情
  function getTeamMemberDetail(userId: string) {
    return CDR.get<MemberParams>({ url: `${getTeamMemberDetailUrl}/${userId}` });
  }

  // 团队成员-更新
  function updateTeamMember(data: MemberParams) {
    return CDR.post({ url: updateTeamMemberUrl, data });
  }

  // 团队成员-重置密码
  function resetTeamMemberPassword(userId: string) {
    return CDR.get({ url: `${resetTeamMemberPasswordUrl}/${userId}` });
  }

  // 团队成员-批量启用/禁用
  function batchToggleStatusTeamMember(data: UserTableQueryParams) {
    return CDR.post({ url: batchEnableTeamMemberUrl, data });
  }

  // 团队成员-删除
  function deleteTeamMember(userId: string) {
    return CDR.get({ url: `${deleteTeamMemberUrl}/${userId}` });
  }

  return {
    getTeamMemberList,
    addTeamMember,
    getTeamMemberDetail,
    updateTeamMember,
    resetTeamMemberPassword,
    batchToggleStatusTeamMember,
    deleteTeamMember,
  };
}
