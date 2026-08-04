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
  import { NButton, NDataTable, NEmpty, NH3, NIcon, NSpace, NSpin, NTabPane, NTabs, NTag, useMessage } from 'naive-ui';
  import { ArrowBackOutline } from '@vicons/ionicons5';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import CrmCard from '@/components/pure/crm-card/index.vue';

  import type { HealthArchive, HealthExamination } from '@/api/modules';
  import { getHealthArchive, getHealthExaminations } from '@/api/modules';

  import { HealthRouteEnum } from '@/enums/routeEnum';

  const message = useMessage();
  const { t } = useI18n();
  const route = useRoute();
  const router = useRouter();

  const loading = ref(false);
  const archive = ref<HealthArchive | null>(null);
  const exams = ref<HealthExamination[]>([]);
  const activeTab = ref<number>(0);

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
    if (gs.length > 0 && !gs.some((g) => g.date === activeTab.value)) {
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

  fetchData();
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
  .new-abnormal-tip {
    margin-top: 8px;
    font-size: 13px;
    color: #d03050;
  }
  :deep(.row-new-abnormal td) {
    background-color: rgba(208, 48, 80, 0.08) !important;
  }
</style>
