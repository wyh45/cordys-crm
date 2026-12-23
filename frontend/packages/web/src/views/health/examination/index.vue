<template>
  <div class="health-examination">
    <CrmCard no-content-padding hide-footer>
      <div class="px-[16px] pb-[16px] pt-[20px]">
        <div class="stat-row">
          <div class="stat-card stat-primary">
            <div class="stat-label">体检客户数</div>
            <div class="stat-value">{{ statData?.totalCustomers ?? '-' }}</div>
            <div class="stat-sub">共 {{ statData?.totalExamRecords ?? 0 }} 条检查记录</div>
          </div>
          <div class="stat-card stat-warning">
            <div class="stat-label">异常客户数</div>
            <div class="stat-value">{{ statData?.abnormalExamRecords ?? '-' }}</div>
          </div>
          <div class="stat-card stat-info">
            <div class="stat-label">异常率</div>
            <div class="stat-value">{{ statData?.abnormalRate ?? 0 }}%</div>
          </div>
          <div class="stat-card stat-sync">
            <div class="stat-label">每日同步客户数（近 {{ statData?.dailySync?.length ?? 0 }} 天）</div>
            <div class="stat-sync-list">
              <n-tag v-for="d in statData?.dailySync ?? []" :key="d.date" size="small" type="info">
                {{ d.date.slice(5) }}：{{ d.customerCount }}人
              </n-tag>
              <span v-if="!statData?.dailySync?.length" class="text-[var(--text-color-3)]">暂无</span>
            </div>
          </div>
        </div>

        <n-space align="center" :size="12" class="filter-bar" wrap>
          <n-input
            v-model:value="keyword"
            placeholder="姓名/手机/身份证/单位"
            clearable
            style="width: 200px"
            @keyup.enter="fetchData"
          />
          <span class="filter-label">年龄</span>
          <n-input-number v-model:value="ageMin" placeholder="最小" :min="0" style="width: 90px" />
          <span>-</span>
          <n-input-number v-model:value="ageMax" placeholder="最大" :min="0" style="width: 90px" />
          <span class="filter-label">风险分</span>
          <n-input-number v-model:value="riskMin" placeholder="最小" :min="0" :max="100" style="width: 90px" />
          <span>-</span>
          <n-input-number v-model:value="riskMax" placeholder="最大" :min="0" :max="100" style="width: 90px" />
          <n-date-picker
            v-model:value="dateRange"
            type="daterange"
            clearable
            style="width: 260px"
            :is-date-disabled="(ts) => ts > Date.now()"
            @update:value="fetchData"
          />
          <n-select v-model:value="sortBy" :options="sortOptions" style="width: 200px" @update:value="fetchData" />
          <n-button type="primary" :loading="loading" @click="fetchData">{{ t('common.search') }}</n-button>
          <n-date-picker
            v-model:value="syncRange"
            type="daterange"
            clearable
            style="width: 260px"
            :is-date-disabled="(ts) => ts > Date.now()"
          />
          <n-button type="warning" :loading="syncing" @click="handleSync">同步数据</n-button>
        </n-space>

        <n-data-table
          :columns="columns"
          :data="pagedCustomers"
          :loading="loading"
          :bordered="false"
          :single-line="false"
          size="small"
          :row-props="() => ({ style: 'cursor: pointer' })"
          @row-click="handleRowClick"
        >
          <template #empty>
            <n-empty description="暂无异常客户数据" />
          </template>
        </n-data-table>

        <div v-if="customers.length > 0" style="display: flex; justify-content: flex-end; margin-top: 16px">
          <n-pagination
            v-model:page="page"
            v-model:page-size="pageSize"
            :item-count="customers.length"
            show-size-picker
            :page-sizes="[10, 20, 50]"
            show-quick-jumper
          />
        </div>
      </div>
    </CrmCard>

    <n-modal v-model:show="interpretModalVisible" preset="card" title="AI解读详情" style="max-width: 700px">
      <n-spin :show="interpretModalLoading">
        <div
          v-if="interpretModalData"
          style="max-height: 500px; overflow: auto; white-space: pre-wrap; font-size: 14px; line-height: 1.8"
        >
          <div style="margin-bottom: 12px; font-size: 13px; color: var(--text-color-2)">
            客户：{{ interpretModalData.customerName }} | 建议类型：{{ interpretModalData.type }}
          </div>
          <n-divider style="margin: 8px 0" />
          {{ interpretModalData.content }}
        </div>
      </n-spin>
      <template #footer>
        <n-space justify="end">
          <n-button @click="interpretModalVisible = false">关闭</n-button>
          <n-button type="primary" @click="copyInterpretContent">复制</n-button>
        </n-space>
      </template>
    </n-modal>
  </div>
</template>

<script setup lang="ts">
  import { computed, h, ref } from 'vue';
  import { useRouter } from 'vue-router';
  import {
    NButton,
    NDataTable,
    NDatePicker,
    NDivider,
    NEmpty,
    NInput,
    NInputNumber,
    NModal,
    NPagination,
    NSelect,
    NSpace,
    NSpin,
    NTag,
    useMessage,
  } from 'naive-ui';
  import dayjs from 'dayjs';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import CrmCard from '@/components/pure/crm-card/index.vue';

  import type { CustomerAbnormalDetail, HealthExamAbnormalStat } from '@/api/modules';
  import {
    batchInterpretationStatus,
    getHealthExamAbnormalCustomers,
    getHealthExamAbnormalStat,
    getInterpretationHistory,
  } from '@/api/modules';

  import { HealthRouteEnum } from '@/enums/routeEnum';

  const message = useMessage();
  const { t } = useI18n();
  const router = useRouter();

  const loading = ref(false);
  const dateRange = ref<[number, number] | null>(null);
  const customers = ref<CustomerAbnormalDetail[]>([]);
  const interpretedTypesMap = ref<Record<string, string[]>>({});
  const interpretModalVisible = ref(false);
  const interpretModalLoading = ref(false);
  const interpretModalData = ref<{ customerName: string; type: string; content: string } | null>(null);
  const page = ref(1);
  const pageSize = ref(20);
  const sortBy = ref('abnormalItems');
  const syncing = ref(false);
  const syncRange = ref<[number, number] | null>([Date.now() - 86400000, Date.now()]);
  const keyword = ref<string | null>(null);
  const ageMin = ref<number | null>(null);
  const ageMax = ref<number | null>(null);
  const riskMin = ref<number | null>(null);
  const riskMax = ref<number | null>(null);
  const statData = ref<HealthExamAbnormalStat | null>(null);

  async function fetchStat() {
    try {
      statData.value = await getHealthExamAbnormalStat({});
    } catch {
      // ignore stat load failure
    }
  }

  const sortOptions = [
    { label: '异常数降序（默认）', value: 'abnormalItems' },
    { label: '风险分 高→低', value: 'riskScore:desc' },
    { label: '同步时间 近→远', value: 'syncTime:desc' },
    { label: '同步时间 远→近', value: 'syncTime:asc' },
    { label: '体检时间 近→远', value: 'examDate:desc' },
    { label: '体检时间 远→近', value: 'examDate:asc' },
  ];

  const pagedCustomers = computed(() => {
    const start = (page.value - 1) * pageSize.value;
    return customers.value.slice(start, start + pageSize.value);
  });

  function maskPhone(phone: string | undefined): string {
    if (!phone || phone.length < 7) return '-';
    return `${phone.substring(0, 3)}****${phone.substring(phone.length - 4)}`;
  }

  const columns = [
    {
      title: '客户姓名',
      key: 'customerName',
      width: 120,
      render: (row: CustomerAbnormalDetail) => row.customerName || '-',
    },
    { title: '档案编号', key: 'archiveNo', width: 140, render: (row: CustomerAbnormalDetail) => row.archiveNo || '-' },
    { title: '手机号', key: 'phone', width: 140, render: (row: CustomerAbnormalDetail) => maskPhone(row.phone) },
    { title: '体检号', key: 'examNo', width: 150, render: (row: CustomerAbnormalDetail) => row.examNo || '-' },
    {
      title: '同步状态',
      key: 'synced',
      width: 90,
      render: (row: CustomerAbnormalDetail) => {
        const count = row.syncedCount || 0;
        if (count > 0) return h(NTag, { type: 'success', size: 'small' }, { default: () => `已同步 ${count}条` });
        return '-';
      },
    },
    {
      title: 'AI已解读',
      key: 'interpreted',
      width: 160,
      render: (row: CustomerAbnormalDetail) => {
        const types = interpretedTypesMap.value[row.archiveId || ''] || [];
        if (types.length === 0) return '-';
        return h(
          NSpace,
          { size: 4, wrap: true },
          {
            default: () =>
              types.map((type: string) =>
                h(
                  NButton,
                  {
                    size: 'tiny',
                    type: 'success',
                    ghost: true,
                    onClick: (e: Event) => {
                      e.stopPropagation();
                      openInterpretModal(row, type);
                    },
                  },
                  { default: () => type }
                )
              ),
          }
        );
      },
    },
    {
      title: '异常指标',
      key: 'abnormalItemNames',
      width: 280,
      render: (row: CustomerAbnormalDetail) => {
        const items = row.abnormalItemNames || [];
        if (items.length === 0) return '-';
        const shown = items.slice(0, 3);
        const rest = items.length - shown.length;
        const tags = shown.map((name: string) => h(NTag, { type: 'warning', size: 'small' }, { default: () => name }));
        if (rest > 0) tags.push(h(NTag, { type: 'info', size: 'small' }, { default: () => `+${rest}` }));
        return h(NSpace, { size: 4, wrap: true }, { default: () => tags });
      },
    },
    { title: '异常数', key: 'abnormalItems', width: 80 },
    {
      title: '体检日期',
      key: 'examDate',
      width: 110,
      render: (row: any) => (row.examDate ? dayjs(Number(row.examDate)).format('YYYY-MM-DD') : '-'),
    },
    {
      title: '同步时间',
      key: 'syncTime',
      width: 160,
      render: (row: any) => (row.syncTime ? dayjs(Number(row.syncTime)).format('YYYY-MM-DD HH:mm:ss') : '-'),
    },
    {
      title: '操作',
      key: 'action',
      width: 260,
      render: (row: CustomerAbnormalDetail) =>
        h(
          NSpace,
          { size: 'small' },
          {
            default: () => [
              h(
                NButton,
                {
                  type: 'primary',
                  size: 'small',
                  disabled: !row.archiveId,
                  onClick: () => router.push({ name: HealthRouteEnum.HEALTH_AI, query: { archiveId: row.archiveId } }),
                },
                { default: () => 'AI解读' }
              ),
              h(
                NButton,
                {
                  type: 'info',
                  size: 'small',
                  disabled: !row.archiveId,
                  onClick: () =>
                    router.push({
                      name: HealthRouteEnum.HEALTH_EXAMINATION_DETAIL,
                      params: { archiveId: row.archiveId },
                    }),
                },
                { default: () => '查看详情' }
              ),
            ],
          }
        ),
    },
  ];

  function handleRowClick(row: CustomerAbnormalDetail) {
    if (!row.archiveId) return;
    router.push({
      name: HealthRouteEnum.HEALTH_EXAMINATION_DETAIL,
      params: { archiveId: row.archiveId },
    });
  }

  async function openInterpretModal(row: CustomerAbnormalDetail, type: string) {
    interpretModalVisible.value = true;
    interpretModalLoading.value = true;
    interpretModalData.value = null;
    try {
      const all = await getInterpretationHistory({ page: 1, pageSize: 200 });
      const records = Array.isArray(all)
        ? all.filter((r: any) => r.archiveId === row.archiveId && r.suggestionType === type)
        : [];
      const match = records.length > 0 ? records[0] : null;
      interpretModalData.value = {
        customerName: row.customerName || '-',
        type,
        content: match?.interpretation || '暂无解读内容',
      };
    } catch {
      interpretModalData.value = { customerName: row.customerName || '-', type, content: '加载失败' };
    } finally {
      interpretModalLoading.value = false;
    }
  }

  async function copyInterpretContent() {
    if (!interpretModalData.value?.content) return;
    try {
      await navigator.clipboard.writeText(interpretModalData.value.content);
      message.success('复制成功');
    } catch {
      message.error('复制失败');
    }
  }

  async function fetchData() {
    page.value = 1;
    loading.value = true;
    try {
      const params: any = {};
      if (dateRange.value) {
        const [startDate, endDate] = dateRange.value;
        params.startDate = startDate;
        params.endDate = endDate + 86399999;
      }
      const [sortField, sortOrder] = sortBy.value.split(':');
      params.sortBy = sortField;
      params.sortOrder = sortOrder || 'desc';
      if (keyword.value) params.keyword = keyword.value;
      if (ageMin.value != null) params.ageMin = ageMin.value;
      if (ageMax.value != null) params.ageMax = ageMax.value;
      if (riskMin.value != null) params.riskMin = riskMin.value;
      if (riskMax.value != null) params.riskMax = riskMax.value;
      const res = await getHealthExamAbnormalCustomers(params);
      customers.value = Array.isArray(res) ? res : [];
      const archiveIds = customers.value.map((c) => c.archiveId).filter(Boolean) as string[];
      if (archiveIds.length > 0) {
        const status = await batchInterpretationStatus(archiveIds);
        interpretedTypesMap.value = status || {};
      }
    } catch (error: any) {
      message.error(error?.message || t('common.loadFailed'));
    } finally {
      loading.value = false;
    }
  }

  async function handleSync() {
    if (!syncRange.value) {
      message.warning('请选择同步日期范围');
      return;
    }
    syncing.value = true;
    try {
      const [startTs, endTs] = syncRange.value;
      const start = dayjs(startTs).format('YYYY-MM-DD');
      const end = dayjs(endTs).format('YYYY-MM-DD');
      const base = import.meta.env.VITE_API_BASE_URL || 'api';
      const resp = await fetch(`/${base}/health/sync/sync?startDate=${start}&endDate=${end}`, {
        method: 'POST',
      });
      const json = await resp.json();
      if (json.code === 100200) {
        message.success(`同步完成: ${json.data?.message || 'OK'}`);
        await fetchData();
        fetchStat();
      } else {
        message.error(json.message || '同步失败');
      }
    } catch (e: any) {
      message.error(e?.message || '同步失败');
    } finally {
      syncing.value = false;
    }
  }

  fetchData();
  fetchStat();
</script>

<style lang="less" scoped>
  .health-examination {
    height: 100%;
    overflow: auto;
  }
  .filter-bar {
    margin-bottom: 16px;
  }
  .stat-row {
    display: flex;
    gap: 12px;
    margin-bottom: 16px;
    flex-wrap: wrap;
  }
  .stat-card {
    flex: 1;
    min-width: 140px;
    padding: 12px 16px;
    border-radius: 6px;
    background: var(--text-color-5, #f5f5f5);
    border-left: 3px solid var(--primary-color);
  }
  .stat-card.stat-primary {
    border-left-color: var(--primary-color);
  }
  .stat-card.stat-warning {
    border-left-color: #faad14;
  }
  .stat-card.stat-info {
    border-left-color: #1890ff;
  }
  .stat-card.stat-sync {
    flex: 2.5;
    min-width: 320px;
  }
  .stat-label {
    font-size: 12px;
    color: var(--text-color-3, #999);
    margin-bottom: 6px;
  }
  .stat-value {
    font-size: 24px;
    font-weight: 600;
    color: var(--text-color-1, #333);
  }
  .stat-sub {
    font-size: 12px;
    color: var(--text-color-3, #999);
    margin-top: 4px;
  }
  .stat-sync-list {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
  }
</style>
