<template>
  <div class="exam-detail">
    <CrmCard no-content-padding hide-footer>
      <div class="h-full px-[16px] pb-[16px] pt-[20px]">
        <n-space align="center" class="header-bar">
          <n-button text @click="goBack">
            <template #icon
              ><n-icon><ArrowBackOutline /></n-icon
            ></template>
            {{ t('common.back') }}
          </n-button>
          <n-h3 style="margin: 0">{{ archive?.customerName || t('health.examDetail') }}</n-h3>
          <n-space>
            <n-button type="primary" :disabled="!exams.length" @click="handleAiInterpret">
              {{ t('health.aiInterpret') }}
            </n-button>
          </n-space>
        </n-space>

        <div v-if="recallInfo" class="recall-card">
          <span class="recall-days">{{ recallInfo.daysInfo }}</span>
          <span :class="['recall-abn', { bad: recallInfo.abnormal > 0 }]">{{ recallInfo.suggest }}</span>
        </div>

        <n-spin :show="loading">
          <n-tabs v-if="examGroups.length > 0" v-model:value="activeTab" type="line" style="margin-top: 16px">
            <n-tab-pane name="trend" :tab="t('health.trendCompare')">
              <div v-if="activeTab === 'trend'" class="trend-pane">
                <n-space align="center" :size="12" style="margin-bottom: 12px">
                  <n-select
                    v-model:value="selectedTrendItem"
                    filterable
                    :options="trendOptions"
                    :placeholder="t('health.trendSelectItem')"
                    :loading="trendLoading"
                    style="width: 280px"
                  />
                  <n-space align="center" :size="6">
                    <n-switch v-model:value="onlyAbnormalTrend" size="small" />
                    <span class="trend-filter-label">{{ t('health.trendOnlyAbnormal') }}</span>
                  </n-space>
                  <n-button type="warning" :loading="syncingHistory" @click="handleSyncHistory">
                    {{ t('health.syncHistory') }}
                  </n-button>
                  <n-button
                    type="primary"
                    ghost
                    :disabled="!currentTrendItem"
                    :loading="interpreting"
                    @click="handleInterpretTrend"
                  >
                    {{ t('health.trendAiInterpret') }}
                  </n-button>
                </n-space>
                <TrendChart v-if="currentTrendItem" :key="selectedTrendItem" :item="currentTrendItem" />
                <n-empty v-else :description="t('health.trendNoData')" style="margin-top: 40px" />
                <div v-if="trendInterpretation" class="trend-interpret-card">
                  <div class="trend-interpret-title">
                    {{ t('health.trendAiInterpret') }}{{ currentTrendItem ? ` · ${currentTrendItem.itemName}` : '' }}
                  </div>
                  <div class="trend-interpret-body">{{ trendInterpretation }}</div>
                  <div class="trend-interpret-disclaimer">{{ t('health.trendAiDisclaimer') }}</div>
                </div>
                <TrendImagingTable :items="trendItems" :loading="trendLoading" />
              </div>
            </n-tab-pane>
            <n-tab-pane v-for="(g, idx) in examGroups" :key="g.date" :name="g.date" :tab="g.label">
              <n-data-table
                :columns="columns"
                :data="g.exams"
                :bordered="false"
                :single-line="false"
                size="small"
                :row-class-name="rowClassName"
              />
              <div v-if="idx === 0 && g.newAbnormal.size > 0" class="new-abnormal-tip">
                本次新发异常 {{ g.newAbnormal.size }} 项：{{ Array.from(g.newAbnormal).join('、') }}
              </div>
            </n-tab-pane>
          </n-tabs>
          <n-empty v-else :description="t('health.noExamData')" style="margin-top: 40px" />
        </n-spin>
      </div>
    </CrmCard>
  </div>
</template>

<script setup lang="ts">
  import { computed, h, ref, watch } from 'vue';
  import { useRoute, useRouter } from 'vue-router';
  import {
    NButton,
    NDataTable,
    NEmpty,
    NH3,
    NIcon,
    NSelect,
    NSpace,
    NSpin,
    NSwitch,
    NTabPane,
    NTabs,
    NTag,
    useMessage,
  } from 'naive-ui';
  import { ArrowBackOutline } from '@vicons/ionicons5';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import CrmCard from '@/components/pure/crm-card/index.vue';
  import TrendChart from './TrendChart.vue';
  import TrendImagingTable from './TrendImagingTable.vue';

  import type { ExamTrendItem, HealthArchive, HealthExamination } from '@/api/modules';
  import {
    getHealthArchive,
    getHealthExaminations,
    getHealthExamTrend,
    interpretTrendExam,
    syncHealthHistory,
  } from '@/api/modules';

  import { HealthRouteEnum } from '@/enums/routeEnum';

  const message = useMessage();
  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();

  const loading = ref(false);
  const archive = ref<HealthArchive | null>(null);
  const exams = ref<HealthExamination[]>([]);
  const activeTab = ref<string | number>('trend');
  const trendItems = ref<ExamTrendItem[]>([]);
  const trendLoading = ref(false);
  const syncingHistory = ref(false);
  const selectedTrendItem = ref<string | null>(null);
  const onlyAbnormalTrend = ref(false);
  const interpreting = ref(false);
  const trendInterpretation = ref('');

  watch(selectedTrendItem, () => {
    trendInterpretation.value = '';
  });

  const trendOptions = computed(() =>
    trendItems.value
      .filter((it) => it.numericCount >= 2)
      .filter((it) => !onlyAbnormalTrend.value || it.points.some((p) => p.isAbnormal))
      .map((it) => ({ label: `${it.itemName}（${it.numericCount}次）`, value: it.itemName }))
  );

  watch(onlyAbnormalTrend, () => {
    if (selectedTrendItem.value && !trendOptions.value.some((o) => o.value === selectedTrendItem.value)) {
      selectedTrendItem.value = trendOptions.value[0]?.value ?? null;
    }
  });

  const currentTrendItem = computed(
    () => trendItems.value.find((it) => it.itemName === selectedTrendItem.value) || null
  );

  interface ExamGroup {
    date: number;
    label: string;
    exams: HealthExamination[];
    newAbnormal: Set<string>;
  }

  const examGroups = computed<ExamGroup[]>(() => {
    const map = new Map<number, HealthExamination[]>();
    (exams.value || []).forEach((e) => {
      const d = e.examDate || 0;
      if (!map.has(d)) map.set(d, []);
      map.get(d)!.push(e);
    });
    const sorted = Array.from(map.entries())
      .map(([date, list]) => ({ date, list }))
      .sort((a, b) => b.date - a.date);
    return sorted.map((g, idx) => {
      const earlierAbnormal = new Set<string>();
      sorted.slice(idx + 1).forEach((eg) => {
        eg.list.forEach((e) => {
          if (e.isAbnormal && e.examItem) earlierAbnormal.add(e.examItem);
        });
      });
      const newAbnormal = new Set<string>();
      g.list.forEach((e) => {
        if (e.isAbnormal && e.examItem && !earlierAbnormal.has(e.examItem)) newAbnormal.add(e.examItem);
      });
      const abnormalCount = g.list.filter((e) => e.isAbnormal).length;
      const dateLabel = g.date ? new Date(g.date).toLocaleDateString() : '未知日期';
      return {
        date: g.date,
        label: `${dateLabel}（异常 ${abnormalCount}）`,
        exams: g.list,
        newAbnormal,
      };
    });
  });

  const recallInfo = computed(() => {
    const gs = examGroups.value;
    if (gs.length === 0) return null;
    const latest = gs[0];
    const abnormal = latest.exams.filter((e) => e.isAbnormal).length;
    const newAbn = latest.newAbnormal.size;
    let daysInfo = '';
    if (gs.length >= 2 && latest.date && gs[1].date) {
      const days = Math.round((latest.date - gs[1].date) / 86400000);
      daysInfo = `距上次体检 ${days} 天。`;
    }
    const suggest =
      abnormal > 0
        ? `本次 ${abnormal} 项异常${newAbn > 0 ? `（新发 ${newAbn} 项）` : ''}，建议尽快到体检中心复查。`
        : '本次体检各项指标正常。';
    return { daysInfo, abnormal, suggest };
  });

  watch(examGroups, (gs) => {
    if (gs.length > 0 && activeTab.value !== 'trend' && !gs.some((g) => g.date === activeTab.value)) {
      activeTab.value = gs[0].date;
    }
  });

  function groupOf(row: HealthExamination): ExamGroup | undefined {
    return examGroups.value.find((x) => x.date === (row.examDate || 0));
  }

  function rowClassName(row: HealthExamination) {
    const g = groupOf(row);
    return g && row.examItem && g.newAbnormal.has(row.examItem) ? 'row-new-abnormal' : '';
  }

  const columns = [
    { title: '体检号', key: 'examNo', width: 180, render: (row: HealthExamination) => row.examNo || '-' },
    { title: '检查项目', key: 'examItem', width: 140 },
    { title: '检查值', key: 'resultValue', width: 120 },
    { title: '参考范围', key: 'referenceRange', width: 160 },
    {
      title: '结果标记',
      key: 'resultFlag',
      width: 80,
      render: (row: HealthExamination) => {
        if (row.resultFlag === '↑') return h(NTag, { type: 'error', size: 'small' }, { default: () => '↑ 偏高' });
        if (row.resultFlag === '↓') return h(NTag, { type: 'info', size: 'small' }, { default: () => '↓ 偏低' });
        return '-';
      },
    },
    {
      title: '趋势',
      key: 'trend',
      width: 90,
      render: (row: HealthExamination) => {
        if (!row.isAbnormal) return '-';
        const g = groupOf(row);
        if (g && row.examItem && g.newAbnormal.has(row.examItem)) {
          return h(NTag, { type: 'error', size: 'small' }, { default: () => '新发异常' });
        }
        return h(NTag, { type: 'warning', size: 'small' }, { default: () => '持续异常' });
      },
    },
    {
      title: '异常',
      key: 'isAbnormal',
      width: 80,
      render: (row: HealthExamination) =>
        row.isAbnormal
          ? h(NTag, { type: 'error', size: 'small' }, { default: () => '异常' })
          : h(NTag, { type: 'success', size: 'small' }, { default: () => '正常' }),
    },
  ];

  function goBack() {
    router.push({ name: HealthRouteEnum.HEALTH_EXAMINATION });
  }

  function handleAiInterpret() {
    router.push({ name: HealthRouteEnum.HEALTH_AI, query: { archiveId: route.params.archiveId as string } });
  }

  async function fetchData() {
    loading.value = true;
    try {
      const archiveId = route.params.archiveId as string;
      const [archiveData, examData] = await Promise.all([
        getHealthArchive(archiveId),
        getHealthExaminations(archiveId),
      ]);
      archive.value = archiveData;
      exams.value = Array.isArray(examData) ? examData : [];
    } catch (error: any) {
      message.error(error?.message || t('common.loadFailed'));
    } finally {
      loading.value = false;
    }
  }

  async function fetchTrend() {
    trendLoading.value = true;
    try {
      const data = await getHealthExamTrend(route.params.archiveId as string);
      trendItems.value = Array.isArray(data) ? data : [];
      if (!selectedTrendItem.value && trendOptions.value.length > 0) {
        selectedTrendItem.value = trendOptions.value[0].value;
      }
    } catch (error: any) {
      message.error(error?.message || t('common.loadFailed'));
    } finally {
      trendLoading.value = false;
    }
  }

  async function handleSyncHistory() {
    syncingHistory.value = true;
    try {
      const res = await syncHealthHistory(route.params.archiveId as string);
      message.success(`${t('health.syncHistoryDone')}：${res.examCount}次 / 新增${res.inserted} / 更新${res.updated}`);
      selectedTrendItem.value = null;
      await Promise.all([fetchData(), fetchTrend()]);
    } catch (error: any) {
      message.error(error?.message || t('health.syncHistoryFailed'));
    } finally {
      syncingHistory.value = false;
    }
  }

  async function handleInterpretTrend() {
    if (!selectedTrendItem.value) return;
    interpreting.value = true;
    try {
      const res = await interpretTrendExam(route.params.archiveId as string, selectedTrendItem.value);
      trendInterpretation.value = res.interpretation;
    } catch (error: any) {
      message.error(error?.message || t('health.trendAiFailed'));
    } finally {
      interpreting.value = false;
    }
  }

  fetchData();
  fetchTrend();
</script>

<style lang="less" scoped>
  .exam-detail {
    height: 100%;
    overflow: auto;
  }
  .header-bar {
    display: flex;
    justify-content: space-between;
    width: 100%;
  }
  .recall-card {
    margin-top: 16px;
    padding: 12px 16px;
    background-color: rgba(240, 160, 32, 0.1);
    border-left: 4px solid #f0a020;
    border-radius: 4px;
    font-size: 14px;
    line-height: 1.8;
  }
  .recall-days {
    font-weight: 600;
    margin-right: 8px;
  }
  .recall-abn.bad {
    color: #d03050;
    font-weight: 600;
  }
  .trend-filter-label {
    font-size: 13px;
    color: var(--text-color-3, #999);
  }
  .trend-interpret-card {
    margin-top: 16px;
    padding: 16px;
    border: 1px solid var(--border-color, #e0e0e6);
    border-radius: 6px;
    background-color: var(--card-color, #fafafc);
  }
  .trend-interpret-title {
    font-size: 15px;
    font-weight: 600;
    margin-bottom: 10px;
  }
  .trend-interpret-body {
    font-size: 14px;
    line-height: 1.9;
    white-space: pre-wrap;
  }
  .trend-interpret-disclaimer {
    margin-top: 10px;
    font-size: 12px;
    color: var(--text-color-3, #999);
  }
  .new-abnormal-tip {
    margin-top: 8px;
    font-size: 13px;
    color: #d03050;
  }
  :deep(.row-new-abnormal td) {
    background-color: rgba(208, 48, 80, 0.08) !important;
  }
</style>
