<template>
  <div class="health-report-log">
    <CrmCard no-content-padding hide-footer>
      <div class="px-[16px] pb-[16px] pt-[20px]">
        <n-space align="center" :size="12" class="filter-bar" wrap>
          <n-input
            v-model:value="keyword"
            placeholder="姓名/身份证号"
            clearable
            style="width: 200px"
            @keyup.enter="search"
          />
          <n-select
            v-model:value="result"
            :options="resultOptions"
            placeholder="结果"
            clearable
            style="width: 140px"
            @update:value="search"
          />
          <n-date-picker
            v-model:value="dateRange"
            type="daterange"
            clearable
            style="width: 260px"
            :is-date-disabled="(ts) => ts > Date.now()"
            @update:value="search"
          />
          <n-button type="primary" :loading="loading" @click="search">{{ t('common.search') }}</n-button>
          <n-button @click="reset">重置</n-button>
        </n-space>

        <n-data-table
          :columns="columns"
          :data="list"
          :loading="loading"
          :bordered="false"
          :single-line="false"
          size="small"
        >
          <template #empty>
            <n-empty description="暂无调用记录" />
          </template>
        </n-data-table>

        <div v-if="total > 0" style="display: flex; justify-content: flex-end; margin-top: 16px">
          <n-pagination
            v-model:page="page"
            v-model:page-size="pageSize"
            :item-count="total"
            show-size-picker
            :page-sizes="[10, 20, 50]"
            show-quick-jumper
            @update:page="fetchData"
            @update:page-size="search"
          />
        </div>
      </div>
    </CrmCard>
  </div>
</template>

<script setup lang="ts">
  import { h, ref } from 'vue';
  import { useRouter } from 'vue-router';
  import {
    NButton,
    NDataTable,
    NDatePicker,
    NEmpty,
    NInput,
    NPagination,
    NSelect,
    NSpace,
    NTag,
    useMessage,
  } from 'naive-ui';
  import dayjs from 'dayjs';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import CrmCard from '@/components/pure/crm-card/index.vue';

  import type { HealthOpenReportLog } from '@/api/modules';
  import { getHealthOpenReportLogPage } from '@/api/modules';

  import { HealthRouteEnum } from '@/enums/routeEnum';

  const { t } = useI18n();
  const message = useMessage();
  const router = useRouter();

  const loading = ref(false);
  const list = ref<HealthOpenReportLog[]>([]);
  const total = ref(0);
  const page = ref(1);
  const pageSize = ref(20);
  const keyword = ref<string | null>(null);
  const result = ref<string | null>(null);
  const dateRange = ref<[number, number] | null>(null);

  const resultOptions = [
    { label: '成功', value: 'SUCCESS' },
    { label: '失败', value: 'FAILED' },
  ];

  function deliveredText(row: HealthOpenReportLog) {
    if (row.result !== 'SUCCESS') return '-';
    return row.delivered ? '已送达' : '未送达';
  }

  const columns = [
    {
      title: '调用时间',
      key: 'createTime',
      width: 160,
      render: (row: HealthOpenReportLog) =>
        row.createTime ? dayjs(row.createTime).format('YYYY-MM-DD HH:mm:ss') : '-',
    },
    {
      title: '客户姓名',
      key: 'customerName',
      width: 90,
      render: (row: HealthOpenReportLog) =>
        row.archiveId
          ? h(
              NButton,
              {
                text: true,
                type: 'primary',
                onClick: () =>
                  router.push({
                    name: HealthRouteEnum.HEALTH_EXAMINATION_DETAIL,
                    params: { archiveId: row.archiveId },
                  }),
              },
              { default: () => row.customerName }
            )
          : row.customerName || '-',
    },
    { title: '身份证号', key: 'idcardNo', width: 150, render: (row: HealthOpenReportLog) => row.idcardNo || '-' },
    {
      title: '结果',
      key: 'result',
      width: 70,
      render: (row: HealthOpenReportLog) =>
        h(
          NTag,
          { type: row.result === 'SUCCESS' ? 'success' : 'error', size: 'small' },
          { default: () => (row.result === 'SUCCESS' ? '成功' : '失败') }
        ),
    },
    {
      title: '失败原因',
      key: 'failReason',
      minWidth: 160,
      render: (row: HealthOpenReportLog) => row.failReason || '-',
    },
    {
      title: '送达状态',
      key: 'delivered',
      width: 80,
      render: deliveredText,
    },
    { title: '体检次数', key: 'examCount', width: 80, render: (row: HealthOpenReportLog) => row.examCount ?? '-' },
    {
      title: '文件大小',
      key: 'fileSize',
      width: 90,
      render: (row: HealthOpenReportLog) => (row.fileSize ? `${Math.ceil(row.fileSize / 1024)} KB` : '-'),
    },
    { title: '耗时', key: 'costMillis', width: 70, render: (row: HealthOpenReportLog) => row.costMillis ?? '-' },
    { title: '来源 IP', key: 'clientIp', width: 140, render: (row: HealthOpenReportLog) => row.clientIp || '-' },
  ];

  async function fetchData() {
    loading.value = true;
    try {
      const res = await getHealthOpenReportLogPage({
        page: page.value,
        pageSize: pageSize.value,
        keyword: keyword.value || undefined,
        result: result.value || undefined,
        startTime: dateRange.value?.[0],
        endTime: dateRange.value ? dateRange.value[1] + 86399999 : undefined,
      });
      list.value = res?.list ?? [];
      total.value = res?.total ?? 0;
    } catch (error: unknown) {
      message.error(error instanceof Error ? error.message : t('common.loadFailed'));
    } finally {
      loading.value = false;
    }
  }

  function search() {
    page.value = 1;
    fetchData();
  }

  function reset() {
    keyword.value = null;
    result.value = null;
    dateRange.value = null;
    search();
  }

  fetchData();
</script>

<style lang="less" scoped>
  .health-report-log {
    height: 100%;
    overflow: auto;
  }
  .filter-bar {
    margin-bottom: 16px;
  }
</style>
