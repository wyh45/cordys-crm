<template>
  <div class="health-remark">
    <CrmCard no-content-padding hide-footer>
      <div class="px-[16px] pb-[16px] pt-[20px]">
        <n-space align="center" :size="12" class="filter-bar" wrap>
          <n-select
            v-model:value="filterCustomerId"
            :options="customerOptions"
            :loading="customerLoading"
            placeholder="搜索关联客户（清空=全部）"
            filterable
            clearable
            style="width: 320px"
            @update:value="load"
          />
          <n-button type="primary" @click="openAdd">+ 新增待办</n-button>
          <n-button @click="load">刷新</n-button>
          <span class="filter-hint">到点后右上角铃铛会红点提醒</span>
        </n-space>

        <n-spin :show="loading">
          <n-empty v-if="!remarks.length" description="暂无待办事项" style="padding: 40px 0" />
          <div v-else class="remark-list">
            <div
              v-for="r in remarks"
              :key="r.id"
              class="remark-item"
              :class="{ 'remark-clickable': r.source === 'PHONE_FOLLOW' }"
              @click="onItemClick($event, r)"
            >
              <div class="remark-head">
                <span class="remark-title">{{ r.title }}</span>
                <n-tag v-if="r.source === 'PHONE_FOLLOW'" size="tiny" type="warning" :bordered="false"
                  >随访未接通</n-tag
                >
                <n-tag size="tiny" :type="statusType(r.status)">{{ statusLabel(r.status) }}</n-tag>
                <n-tag v-if="customerNameOf(r.customerId)" size="tiny" type="info" :bordered="false">{{
                  customerNameOf(r.customerId)
                }}</n-tag>
                <n-button text size="tiny" type="success" style="margin-left: auto" @click.stop="handleDone(r)"
                  >完成</n-button
                >
                <n-button text size="tiny" type="error" @click.stop="handleDelete(r)">删除</n-button>
              </div>
              <p v-if="r.content" class="remark-content">{{ r.content }}</p>
              <div class="remark-meta">
                <span v-if="r.remindTime">提醒：{{ formatTime(r.remindTime) }}</span>
                <span v-if="r.createTime">创建：{{ formatTime(r.createTime) }}</span>
              </div>
            </div>
          </div>
        </n-spin>
      </div>
    </CrmCard>

    <n-modal v-model:show="addVisible" preset="card" title="新增待办提醒" style="max-width: 560px">
      <n-form label-placement="top" size="small">
        <n-form-item label="标题" required>
          <n-input v-model:value="form.title" placeholder="如：张三约好周五 14:00 来复查血压" />
        </n-form-item>
        <n-form-item label="关联客户">
          <n-select
            v-model:value="form.customerId"
            :options="customerOptions"
            :loading="customerLoading"
            placeholder="搜索选择客户（可选）"
            filterable
            clearable
          />
        </n-form-item>
        <n-form-item label="内容">
          <n-input v-model:value="form.content" type="textarea" :rows="3" placeholder="备注详情（到点提醒时显示）" />
        </n-form-item>
        <n-form-item label="提醒时间" required>
          <n-date-picker v-model:value="form.remindTime" type="datetime" clearable style="width: 100%" />
        </n-form-item>
      </n-form>
      <template #footer>
        <n-space justify="end">
          <n-button @click="addVisible = false">取消</n-button>
          <n-button type="primary" :loading="saving" :disabled="!form.title || !form.remindTime" @click="handleSave"
            >保存</n-button
          >
        </n-space>
      </template>
    </n-modal>
  </div>
</template>

<script setup lang="ts">
  import { ref } from 'vue';
  import { useRouter } from 'vue-router';
  import {
    NButton,
    NDatePicker,
    NEmpty,
    NForm,
    NFormItem,
    NInput,
    NModal,
    NSelect,
    NSpace,
    NSpin,
    NTag,
    useMessage,
  } from 'naive-ui';

  import { useI18n } from '@lib/shared/hooks/useI18n';

  import CrmCard from '@/components/pure/crm-card/index.vue';

  import type { HealthRemark } from '@/api/modules';
  import {
    deleteHealthRemark,
    doneHealthRemark,
    getHealthAiEligibleArchives,
    getHealthRemarks,
    saveHealthRemark,
  } from '@/api/modules';

  import { HealthRouteEnum } from '@/enums/routeEnum';

  const message = useMessage();
  const { t } = useI18n();
  const router = useRouter();

  function onItemClick(e: MouseEvent, r: HealthRemark) {
    if ((e.target as HTMLElement).closest('button')) return;
    if (r.source === 'PHONE_FOLLOW' && r.customerId) {
      router.push({ name: HealthRouteEnum.HEALTH_FOLLOW, query: { archiveId: r.customerId } });
    }
  }

  const loading = ref(false);
  const saving = ref(false);
  const remarks = ref<HealthRemark[]>([]);
  const filterCustomerId = ref<string | null>(null);
  const customerOptions = ref<{ label: string; value: string; customerName?: string }[]>([]);
  const customerLoading = ref(false);
  const customerMap = ref<Map<string, string>>(new Map());
  const addVisible = ref(false);
  const form = ref<{ title: string; content: string; remindTime: number | null; customerId: string | null }>({
    title: '',
    content: '',
    remindTime: null,
    customerId: null,
  });

  function statusLabel(s?: string) {
    return ({ PENDING: '待提醒', REMINDED: '已提醒', DONE: '已处理' } as Record<string, string>)[s || ''] || s || '-';
  }
  function statusType(s?: string): 'warning' | 'info' | 'success' | 'default' {
    return (
      ({ PENDING: 'warning', REMINDED: 'info', DONE: 'success' } as Record<string, 'warning' | 'info' | 'success'>)[
        s || ''
      ] || 'default'
    );
  }
  function formatTime(ts?: number) {
    if (!ts) return '-';
    return new Date(ts).toLocaleString('zh-CN');
  }
  function customerNameOf(cid?: string) {
    if (!cid) return '';
    return customerMap.value.get(cid) || '';
  }

  async function loadCustomers() {
    customerLoading.value = true;
    try {
      const res = await getHealthAiEligibleArchives({ page: 1, pageSize: 500 });
      const list = res?.list || [];
      customerOptions.value = list.map((item: any) => ({
        label: `${item.customerName || '未知'}${item.archiveNo ? `（${item.archiveNo}）` : ''}${
          item.phone ? ` ${item.phone}` : ''
        }`,
        value: item.customerId || item.id,
        customerName: item.customerName,
      }));
      customerMap.value = new Map(
        list.filter((item: any) => item.customerId).map((item: any) => [item.customerId, item.customerName || ''])
      );
    } catch {
      customerOptions.value = [];
    } finally {
      customerLoading.value = false;
    }
  }

  async function load() {
    loading.value = true;
    try {
      const cid = filterCustomerId.value || 'all';
      const res = await getHealthRemarks(cid);
      remarks.value = Array.isArray(res) ? res.filter((r) => r.status !== 'DONE') : [];
    } catch {
      remarks.value = [];
    } finally {
      loading.value = false;
    }
  }

  function openAdd() {
    form.value = { title: '', content: '', remindTime: null, customerId: filterCustomerId.value };
    addVisible.value = true;
  }

  async function handleSave() {
    if (!form.value.title || !form.value.remindTime) return;
    saving.value = true;
    try {
      await saveHealthRemark({
        title: form.value.title,
        content: form.value.content || undefined,
        remindTime: form.value.remindTime || undefined,
        customerId: form.value.customerId || undefined,
      });
      message.success('已保存');
      addVisible.value = false;
      await load();
      window.dispatchEvent(new CustomEvent('health-remark-changed'));
    } catch {
      message.error('保存失败');
    } finally {
      saving.value = false;
    }
  }

  async function handleDelete(r: HealthRemark) {
    if (!r.id) return;
    try {
      await deleteHealthRemark(r.id);
      message.success('已删除');
      await load();
      window.dispatchEvent(new CustomEvent('health-remark-changed'));
    } catch (e) {
      // eslint-disable-next-line no-console
      console.error('[remark] delete failed:', e?.response?.data ?? e?.message ?? e);
      message.error('删除失败');
    }
  }

  async function handleDone(r: HealthRemark) {
    if (!r.id) return;
    try {
      await doneHealthRemark(r.id);
      message.success('已标记完成');
      await load();
      window.dispatchEvent(new CustomEvent('health-remark-changed'));
    } catch (e) {
      // eslint-disable-next-line no-console
      console.error('[remark] done failed:', e?.response?.data ?? e?.message ?? e);
      message.error('操作失败');
    }
  }

  loadCustomers();
  load();
</script>

<style lang="less" scoped>
  .health-remark {
    height: 100%;
    overflow: auto;
  }
  .filter-bar {
    margin-bottom: 16px;
  }
  .filter-hint {
    font-size: 12px;
    color: var(--text-color-3);
  }
  .remark-list {
    display: flex;
    flex-direction: column;
    gap: 10px;
  }
  .remark-item {
    padding: 12px 14px;
    border: 1px solid var(--divider-color);
    border-radius: 8px;
  }
  .remark-clickable {
    cursor: pointer;
  }
  .remark-clickable:hover {
    border-color: var(--primary-color);
  }
  .remark-head {
    display: flex;
    align-items: center;
    gap: 8px;
  }
  .remark-title {
    font-weight: 600;
    font-size: 14px;
  }
  .remark-content {
    margin: 6px 0 0;
    font-size: 13px;
    color: var(--text-color-2);
    line-height: 1.6;
    white-space: pre-wrap;
  }
  .remark-meta {
    margin-top: 6px;
    font-size: 12px;
    color: var(--text-color-3);
    display: flex;
    gap: 12px;
  }
</style>
