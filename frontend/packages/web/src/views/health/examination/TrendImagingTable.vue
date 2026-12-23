<template>
  <div class="trend-imaging">
    <div class="trend-imaging-title">{{ t('health.trendImagingTitle') }}</div>
    <div class="trend-imaging-note">{{ t('health.trendImagingNote') }}</div>
    <n-data-table
      v-if="rows.length > 0 || loading"
      :columns="columns"
      :data="rows"
      :loading="loading && rows.length === 0"
      :row-class-name="rowClassName"
      size="small"
    />
    <n-empty v-else :description="t('health.trendImagingEmpty')" style="margin-top: 16px" />
  </div>
</template>

<script setup lang="ts">
  import { computed, h } from 'vue';
  import { NDataTable, NEmpty, NTag } from 'naive-ui';
  import dayjs from 'dayjs';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import type { ExamTrendItem } from '@/api/modules';

  import type { DataTableColumns } from 'naive-ui';

  interface ImagingRow {
    key: string;
    examDate: string;
    itemName: string;
    text: string;
    abnormal: boolean;
    groupStart: boolean;
  }

  // 口径与小程序 PDF 的影像记录表一致：只列历年出现过异常的影像项目，同一天同项目同原文只保留一条
  const props = defineProps<{ items: ExamTrendItem[]; loading?: boolean }>();

  const { t } = useI18n();

  const rows = computed<ImagingRow[]>(() => {
    const seen = new Set<string>();
    const list: ImagingRow[] = [];
    props.items
      .filter((item) => item.imaging && item.points.some((p) => p.isAbnormal))
      .forEach((item) => {
        item.points.forEach((point) => {
          const text = (point.resultValue || '').trim();
          if (!text) return;
          const examDate = point.examDate ? dayjs(point.examDate).format('YYYY-MM-DD') : '—';
          const abnormal = Boolean(point.isAbnormal);
          const key = `${examDate}|${item.itemName}|${text}|${abnormal}`;
          if (seen.has(key)) return;
          seen.add(key);
          list.push({
            key,
            examDate,
            itemName: item.itemName,
            text,
            abnormal,
            groupStart: list.length > 0 && list[list.length - 1].itemName !== item.itemName,
          });
        });
      });
    return list;
  });

  const columns = computed<DataTableColumns<ImagingRow>>(() => [
    { title: t('health.trendImagingDate'), key: 'examDate', width: 120 },
    {
      title: t('health.trendImagingItem'),
      key: 'itemName',
      width: 220,
      render: (row) =>
        row.abnormal
          ? [
              h('span', { class: 'imaging-abnormal' }, row.itemName),
              h(NTag, { type: 'error', size: 'small' }, { default: () => t('health.trendImagingAbnormal') }),
            ]
          : row.itemName,
    },
    { title: t('health.trendImagingText'), key: 'text', className: 'imaging-text' },
  ]);

  function rowClassName(row: ImagingRow) {
    return row.groupStart ? 'imaging-group-start' : '';
  }
</script>

<style lang="less" scoped>
  .trend-imaging {
    margin-top: 16px;
    padding: 16px;
    border: 1px solid var(--border-color, #e0e0e6);
    border-radius: 6px;
    background-color: var(--card-color, #fafafc);
  }
  .trend-imaging-title {
    font-size: 15px;
    font-weight: 600;
  }
  .trend-imaging-note {
    margin: 4px 0 10px;
    font-size: 12px;
    color: var(--text-color-3, #999);
  }
  :deep(.n-data-table-td) {
    vertical-align: top;
  }
  :deep(.imaging-abnormal) {
    margin-right: 8px;
    color: #d03050;
  }
  :deep(.imaging-text) {
    white-space: pre-wrap;
    word-break: break-word;
  }
  :deep(.imaging-group-start > td) {
    border-top: 2px solid var(--border-color, #e0e0e6);
  }
</style>
