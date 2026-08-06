<template>
  <div class="h-full w-full px-[16px] pt-[16px]">
    <div class="mb-[12px] flex items-center justify-between">
      <n-button v-if="hasAnyPermission(['MEMBER:ADD'])" type="primary" @click="addOrEdit()">
        {{ t('team.addMember') }}
      </n-button>
      <n-input
        v-model:value="keyword"
        class="w-[240px]"
        :placeholder="t('common.search')"
        allow-clear
        @update:value="searchData"
      />
    </div>
    <n-data-table
      :columns="columns"
      :data="data"
      :loading="loading"
      :pagination="pagination"
      remote
      :row-key="(row: MemberItem) => row.id"
      @update:page="onPage"
      @update:page-size="onPageSize"
    />
    <TeamMemberDrawer v-model:show="showDrawer" :user-id="currentUserId" @brash="brashHandler" @close="cancelHandler" />
  </div>
</template>

<script setup lang="ts">
  import { h, reactive, ref } from 'vue';
  import { DataTableColumns, NButton, NDataTable, NInput, NTag, useDialog, useMessage } from 'naive-ui';

  import { useI18n } from '@lib/shared/hooks/useI18n';
  import type { MemberItem } from '@lib/shared/models/system/org';

  import TeamMemberDrawer from './components/teamMemberDrawer.vue';

  import { deleteTeamMember, getTeamMemberList, resetTeamMemberPassword } from '@/api/modules';
  import useUserStore from '@/store/modules/user/index';
  import { hasAnyPermission } from '@/utils/permission';

  const { t } = useI18n();
  const Message = useMessage();
  const dialog = useDialog();
  const userStore = useUserStore();

  const showDrawer = ref(false);
  const currentUserId = ref('');
  const keyword = ref('');
  const data = ref<MemberItem[]>([]);
  const loading = ref(false);
  const pagination = reactive({
    page: 1,
    pageSize: 10,
    itemCount: 0,
    showSizePicker: true,
    pageSizes: [10, 20, 30],
  });

  /* eslint-disable no-use-before-define */
  const columns: DataTableColumns<MemberItem> = [
    { title: t('org.userName'), key: 'userName', width: 140, ellipsis: { tooltip: true } },
    { title: t('common.phoneNumber'), key: 'phone', width: 140 },
    { title: t('org.userEmail'), key: 'email', width: 200, ellipsis: { tooltip: true } },
    {
      title: t('org.role'),
      key: 'roles',
      width: 150,
      render: (row) => row.roles?.map((r) => r.name).join('、') || '-',
    },
    {
      title: t('common.status'),
      key: 'enable',
      width: 100,
      render: (row) =>
        h(
          NTag,
          { type: row.enable ? 'success' : 'default', bordered: false },
          { default: () => (row.enable ? t('common.enable') : t('common.disable')) }
        ),
    },
    {
      title: t('common.createTime'),
      key: 'createTime',
      width: 170,
      render: (row) => (row.createTime ? new Date(row.createTime).toLocaleString() : '-'),
    },
    {
      title: t('common.operation'),
      key: 'operations',
      width: 200,
      fixed: 'right',
      render: (row) => {
        const btns: Array<ReturnType<typeof h>> = [];
        if (hasAnyPermission(['MEMBER:UPDATE'])) {
          btns.push(
            h(
              NButton,
              { text: true, type: 'primary', onClick: () => addOrEdit(row.id) },
              { default: () => t('common.edit') }
            )
          );
        }
        if (hasAnyPermission(['MEMBER:RESET_PASSWORD'])) {
          btns.push(
            h(
              NButton,
              { text: true, type: 'primary', onClick: () => handleReset(row) },
              { default: () => t('team.resetPassword') }
            )
          );
        }
        if (hasAnyPermission(['MEMBER:DELETE'])) {
          btns.push(
            h(
              NButton,
              {
                text: true,
                type: 'error',
                disabled: row.userId === userStore.userInfo?.id,
                onClick: () => handleDelete(row),
              },
              { default: () => t('common.delete') }
            )
          );
        }
        return h('div', { class: 'flex items-center gap-[8px]' }, btns);
      },
    },
  ];
  /* eslint-enable no-use-before-define */

  async function loadData() {
    loading.value = true;
    try {
      const res = await getTeamMemberList({
        current: pagination.page,
        pageSize: pagination.pageSize,
        keyword: keyword.value,
        departmentIds: [],
      });
      data.value = res.list || [];
      pagination.itemCount = res.total || 0;
    } catch (e) {
      console.error(e);
    } finally {
      loading.value = false;
    }
  }

  function searchData() {
    pagination.page = 1;
    loadData();
  }

  function onPage(page: number) {
    pagination.page = page;
    loadData();
  }

  function onPageSize(pageSize: number) {
    pagination.pageSize = pageSize;
    pagination.page = 1;
    loadData();
  }

  function addOrEdit(id?: string) {
    currentUserId.value = id ?? '';
    showDrawer.value = true;
  }

  function brashHandler() {
    showDrawer.value = false;
    loadData();
  }

  function cancelHandler() {
    showDrawer.value = false;
  }

  function handleReset(row: MemberItem) {
    dialog.warning({
      title: t('team.resetPassword'),
      content: t('team.resetPasswordConfirm'),
      positiveText: t('common.confirm'),
      negativeText: t('common.cancel'),
      onPositiveClick: async () => {
        await resetTeamMemberPassword(row.userId);
        Message.success(t('team.resetSuccess'));
      },
    });
  }

  function handleDelete(row: MemberItem) {
    dialog.warning({
      title: t('common.delete'),
      content: t('team.deleteConfirm'),
      positiveText: t('common.confirm'),
      negativeText: t('common.cancel'),
      onPositiveClick: async () => {
        await deleteTeamMember(row.userId);
        Message.success(t('team.deleteSuccess'));
        loadData();
      },
    });
  }

  onMounted(() => {
    loadData();
  });
</script>

<style scoped></style>
