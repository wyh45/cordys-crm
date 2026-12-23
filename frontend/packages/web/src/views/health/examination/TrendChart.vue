<template>
  <div ref="chartRef" style="width: 100%; height: 600px"></div>
</template>

<script setup lang="ts">
  import { onBeforeUnmount, onMounted, ref, watch } from 'vue';
  import dayjs from 'dayjs';
  import * as echarts from 'echarts';

  import type { ExamTrendItem, ExamTrendPoint } from '@/api/modules';

  const props = defineProps<{ item: ExamTrendItem | null }>();
  const chartRef = ref<HTMLDivElement | null>(null);
  let instance: echarts.ECharts | null = null;

  function cssVar(name: string, fallback: string): string {
    const v = getComputedStyle(document.body).getPropertyValue(name).trim();
    return v || fallback;
  }

  function render() {
    if (!chartRef.value || !props.item) return;
    if (chartRef.value.clientWidth === 0) return;
    if (!instance) instance = echarts.init(chartRef.value);

    const { item } = props;
    const points = item.points.filter((p: ExamTrendPoint) => p.numeric != null);
    if (points.length === 0) return;

    const primary = cssVar('--primary-color', '#2a5ad8');
    const errorColor = cssVar('--error-color', '#d03050');
    const textColor = cssVar('--text-color-1', '#333333');
    const subText = cssVar('--text-color-3', '#999999');
    const borderColor = cssVar('--border-color', '#e0e0e6');
    const unitSuffix = item.unit ? `（${item.unit}）` : '';
    const hasRef = item.refLow != null || item.refHigh != null;
    const dates = points.map((p) => dayjs(p.examDate).format('YYYY-MM-DD'));
    const labelFormatter = (p: any) => {
      const pt = points[p.dataIndex];
      const flag = pt?.resultFlag === '↑' || pt?.resultFlag === '↓' ? pt.resultFlag : '';
      return `${pt?.resultValue ?? ''}${flag}`;
    };
    const categoryAxis = (gridIndex: number, showLabel: boolean) => ({
      type: 'category' as const,
      gridIndex,
      data: dates,
      axisLine: { lineStyle: { color: borderColor } },
      axisTick: { show: false },
      axisLabel: { show: showLabel, color: subText, rotate: showLabel && points.length > 5 ? 30 : 0, fontSize: 12 },
    });
    const valueAxis = (gridIndex: number) => ({
      type: 'value' as const,
      gridIndex,
      min: 0,
      axisLabel: { color: subText },
      splitLine: { lineStyle: { color: borderColor, type: 'dashed' as const } },
    });
    const seriesData = points.map((p) => ({
      value: p.numeric as number,
      itemStyle: p.isAbnormal ? { color: errorColor, borderRadius: [4, 4, 0, 0] } : undefined,
    }));
    const label = { show: true, position: 'top' as const, color: textColor, fontSize: 12, formatter: labelFormatter };
    const markArea = hasRef
      ? {
          silent: true,
          itemStyle: {
            color: 'rgba(24, 160, 88, 0.10)',
            borderColor: 'rgba(24, 160, 88, 0.45)',
            borderWidth: 1,
            borderType: 'dashed' as const,
          },
          data: [[{ name: '参考范围', yAxis: item.refLow ?? 0 }, { yAxis: item.refHigh ?? undefined }]],
        }
      : undefined;

    instance.setOption(
      {
        title: {
          text: `${item.itemName}${unitSuffix}`,
          left: 8,
          top: 4,
          textStyle: { color: textColor, fontSize: 15, fontWeight: 600 },
        },
        tooltip: {
          trigger: 'item',
          formatter: (p: any) => {
            const pt = points[p.dataIndex];
            if (!pt) return '';
            const lines = [dayjs(pt.examDate).format('YYYY-MM-DD'), `结果：${pt.resultValue}${item.unit || ''}`];
            if (pt.referenceRange) lines.push(`参考：${pt.referenceRange}`);
            if (pt.resultFlag && pt.resultFlag !== '-' && pt.resultFlag !== '') lines.push(`标记：${pt.resultFlag}`);
            return lines.join('<br/>');
          },
        },
        grid: [
          { left: 52, right: 24, top: 58, height: 226 },
          { left: 52, right: 24, top: 318, height: 222 },
        ],
        xAxis: [categoryAxis(0, false), categoryAxis(1, true)],
        yAxis: [
          { ...valueAxis(0), name: item.unit || '', nameTextStyle: { color: subText, fontSize: 11 } },
          valueAxis(1),
        ],
        series: [
          {
            type: 'bar',
            xAxisIndex: 0,
            yAxisIndex: 0,
            barMaxWidth: 44,
            itemStyle: { color: primary, borderRadius: [4, 4, 0, 0] },
            data: seriesData,
            label,
            markArea: markArea
              ? { ...markArea, label: { show: true, position: 'insideTopRight', color: subText, fontSize: 11 } }
              : undefined,
          },
          {
            type: 'line',
            xAxisIndex: 1,
            yAxisIndex: 1,
            symbol: 'circle',
            symbolSize: 8,
            lineStyle: { color: primary, width: 2 },
            itemStyle: { color: primary },
            data: seriesData,
            label,
            markArea: markArea ? { ...markArea, label: { show: false } } : undefined,
          },
        ],
      },
      true
    );
  }

  function handleResize() {
    instance?.resize();
    render();
  }

  onMounted(() => {
    render();
    window.addEventListener('resize', handleResize);
  });
  watch(
    () => props.item,
    () => render()
  );
  onBeforeUnmount(() => {
    window.removeEventListener('resize', handleResize);
    instance?.dispose();
    instance = null;
  });
</script>
