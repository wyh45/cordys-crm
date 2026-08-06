<template>
  <CrmDrawer
    v-model:show="showDrawer"
    :width="480"
    :style="{ bottom: '48px' }"
    :title="form.id ? t('team.updateMember') : t('team.addMember')"
    ok-text="common.confirm"
    @confirm="handleSave"
    @cancel="cancelHandler"
  >
    <div class="mr-[20%]">
      <n-form
        ref="formRef"
        :model="form"
        :rules="rules"
        label-placement="left"
        :label-width="100"
        require-mark-placement="left"
      >
        <n-form-item path="name" :label="t('org.userName')">
          <n-input v-model:value="form.name" type="text" :placeholder="t('common.pleaseInput')" :maxlength="255" />
        </n-form-item>
        <n-form-item path="gender" :label="t('org.gender')">
          <n-radio-group v-model:value="form.gender" name="teamGender">
            <n-space>
              <n-radio key="male" :value="false">
                {{ t('org.male') }}
              </n-radio>
              <n-radio key="female" :value="true">
                {{ t('org.female') }}
              </n-radio>
            </n-space>
          </n-radio-group>
        </n-form-item>
        <n-form-item path="phone" :label="t('common.phoneNumber')">
          <n-input v-model:value="form.phone" type="text" :placeholder="t('common.pleaseInput')" />
        </n-form-item>
        <n-form-item path="email" :label="t('org.userEmail')">
          <n-input v-model:value="form.email" type="text" :placeholder="t('common.pleaseInput')" />
        </n-form-item>
        <n-form-item :label="t('org.department')">
          <n-input :value="userStore.userInfo.departmentName || userStore.userInfo.departmentId" disabled />
        </n-form-item>
        <n-form-item :label="t('common.status')">
          <n-switch v-model:value="form.enable" :rubber-band="false" />
        </n-form-item>
        <n-form-item :label="t('org.role')">
          <n-select
            v-model:value="form.roleIds"
            multiple
            disabled
            :options="roleOptions"
            :placeholder="t('team.lockedRoleHint')"
          />
        </n-form-item>
      </n-form>
    </div>
  </CrmDrawer>
</template>

<script setup lang="ts">
  import { computed } from 'vue';
  import {
    FormInst,
    FormItemRule,
    FormRules,
    NForm,
    NFormItem,
    NInput,
    NRadio,
    NRadioGroup,
    NSelect,
    NSpace,
    NSwitch,
    SelectOption,
    useMessage,
  } from 'naive-ui';
  import { cloneDeep } from 'lodash-es';

  import { useI18n } from '@lib/shared/hooks/useI18n';
  import { validateEmail, validatePhone } from '@lib/shared/method/validate';
  import type { MemberParams } from '@lib/shared/models/system/org';

  import CrmDrawer from '@/components/pure/crm-drawer/index.vue';

  import { addTeamMember, getTeamMemberDetail, updateTeamMember } from '@/api/modules';
  import useUserStore from '@/store/modules/user/index';

  const Message = useMessage();
  const { t } = useI18n();
  const userStore = useUserStore();

  const emit = defineEmits<{
    (e: 'brash'): void;
    (e: 'close'): void;
  }>();

  const props = defineProps<{
    userId: string;
  }>();

  const showDrawer = defineModel<boolean>('show', {
    required: true,
    default: false,
  });

  const initUserForm: MemberParams = {
    name: '',
    gender: false,
    phone: '',
    email: '',
    departmentId: '',
    employeeId: '',
    position: '',
    supervisorId: null,
    enable: true,
    employeeType: null,
    workCity: null,
    roleIds: [],
    userGroupIds: [],
    userName: '',
    roles: [],
    onboardingDate: null,
  };

  const form = ref<MemberParams>(cloneDeep(initUserForm));
  const loading = ref(false);
  const formRef = ref<FormInst | null>(null);

  const roleOptions = computed<SelectOption[]>(() => {
    const roles = (userStore.userInfo.roles ?? []) as unknown as Array<{ id: string; name: string }>;
    return roles.map((r) => ({ label: r.name, value: r.id }));
  });

  function validateUserEmail(rule: FormItemRule, value: string) {
    if (!value) {
      return new Error(t('common.notNull', { value: `${t('org.userEmail')}` }));
    }
    if (!validateEmail(value)) {
      return new Error(t('common.emailErrTip'));
    }
    return true;
  }

  function validateUserPhone(rule: FormItemRule, value: string) {
    if (!value) {
      return new Error(t('common.notNull', { value: `${t('common.phoneNumber')}` }));
    }
    if (!validatePhone(value)) {
      return new Error(t('common.userPhoneErrTip'));
    }
    return true;
  }

  const rules: FormRules = {
    name: [
      { required: true, message: t('common.notNull', { value: `${t('org.userName')}` }), trigger: ['input', 'blur'] },
    ],
    phone: [{ required: true, validator: validateUserPhone, trigger: ['input', 'blur'] }],
    email: [{ required: true, validator: validateUserEmail, trigger: ['input', 'blur'] }],
  };

  function cancelHandler() {
    form.value = cloneDeep(initUserForm);
    emit('close');
  }

  function handleSave() {
    formRef.value?.validate(async (error) => {
      if (!error) {
        try {
          loading.value = true;
          if (!form.value.departmentId) {
            form.value.departmentId = userStore.userInfo.departmentId || '';
          }
          if (form.value.id) {
            await updateTeamMember(form.value);
            Message.success(t('common.updateSuccess'));
          } else {
            await addTeamMember(form.value);
            Message.success(t('common.addSuccess'));
          }
          cancelHandler();
          emit('brash');
        } catch (e) {
          console.error(e);
        } finally {
          loading.value = false;
        }
      }
    });
  }

  async function getDetail() {
    try {
      if (props.userId) {
        const detail = await getTeamMemberDetail(props.userId);
        form.value = {
          ...detail,
          name: detail.userName,
          roleIds: (detail.roles ?? []).map((e): string => e.id),
        };
      }
    } catch (error) {
      console.error(error);
    }
  }

  watch(
    () => showDrawer.value,
    (val) => {
      if (val) {
        if (props.userId) {
          getDetail();
        } else {
          form.value = cloneDeep(initUserForm);
        }
      }
    }
  );
</script>

<style scoped></style>
