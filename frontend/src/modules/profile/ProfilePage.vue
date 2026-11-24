<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { changePassword, loadProfile, updateProfile } from '@/api/me';
import type { ProfileResponse } from '@/api/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import PageHeader from '@/components/business/PageHeader.vue';
import { useToast } from '@/lib/toast';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const router = useRouter();
const authStore = useAuthStore();
const userStore = useUserStore();
const permissionStore = usePermissionStore();
const toast = useToast();

const profile = ref<ProfileResponse | null>(
  userStore.user as ProfileResponse | null,
);
const loading = ref(false);
const profileSaving = ref(false);
const passwordSaving = ref(false);
const profileError = ref<string | null>(null);
const passwordError = ref<string | null>(null);
const editOpen = ref(false);

const profileForm = reactive({
  nickname: '',
  email: '',
  phone: '',
});

const passwordForm = reactive({
  currentPassword: '',
  newPassword: '',
});

const canUpdateProfile = computed(() => permissionStore.hasPermission('profile:self:update'));
const canChangePassword = computed(() => permissionStore.hasPermission('profile:self:change-password'));
const roles = computed(() => profile.value?.roles.join('、') || '—');

function nullIfEmpty(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length === 0 ? null : trimmed;
}

async function loadCurrentUserProfile() {
  loading.value = true;
  profileError.value = null;

  try {
    const currentProfile = await loadProfile();
    profile.value = currentProfile;
    userStore.setProfile(currentProfile);
    profileForm.nickname = currentProfile.nickname;
    profileForm.email = currentProfile.email ?? '';
    profileForm.phone = currentProfile.phone ?? '';
  } catch (error) {
    profileError.value = error instanceof Error ? error.message : '个人资料加载失败';
  } finally {
    loading.value = false;
  }
}

function openProfileEdit() {
  if (!profile.value || !canUpdateProfile.value) {
    return;
  }

  profileForm.nickname = profile.value.nickname;
  profileForm.email = profile.value.email ?? '';
  profileForm.phone = profile.value.phone ?? '';
  profileError.value = null;
  editOpen.value = true;
}

function closeProfileEdit() {
  editOpen.value = false;
  profileError.value = null;
  if (profile.value) {
    profileForm.nickname = profile.value.nickname;
    profileForm.email = profile.value.email ?? '';
    profileForm.phone = profile.value.phone ?? '';
  }
}

async function submitProfileUpdate() {
  if (!profile.value || !canUpdateProfile.value) {
    return;
  }

  const nickname = profileForm.nickname.trim();
  if (nickname.length === 0) {
    profileError.value = '昵称不能为空';
    return;
  }

  profileSaving.value = true;
  profileError.value = null;

  try {
    const updatedProfile = await updateProfile({
      nickname,
      email: nullIfEmpty(profileForm.email),
      phone: nullIfEmpty(profileForm.phone),
    });
    profile.value = updatedProfile;
    userStore.setProfile(updatedProfile);
    editOpen.value = false;
    toast.success('资料已更新');
  } catch (error) {
    profileError.value = error instanceof Error ? error.message : '个人资料更新失败';
  } finally {
    profileSaving.value = false;
  }
}

async function submitPasswordChange() {
  if (!profile.value || !canChangePassword.value) {
    return;
  }

  const currentPassword = passwordForm.currentPassword;
  const newPassword = passwordForm.newPassword;
  if (currentPassword.length === 0) {
    passwordError.value = '请输入当前密码';
    return;
  }

  if (newPassword.length < 8) {
    passwordError.value = '新密码至少需要 8 个字符';
    return;
  }

  if (newPassword === profile.value.username) {
    passwordError.value = '新密码不能与用户名相同';
    return;
  }

  passwordSaving.value = true;
  passwordError.value = null;

  try {
    await changePassword({ currentPassword, newPassword });
    authStore.clearSession();
    userStore.clearUser();
    permissionStore.clear();
    await router.replace('/login');
  } catch (error) {
    passwordError.value = error instanceof Error ? error.message : '密码修改失败';
  } finally {
    passwordSaving.value = false;
  }
}

onMounted(loadCurrentUserProfile);
</script>

<template>
  <div class="mx-auto max-w-3xl space-y-6">
    <PageHeader
      title="个人中心"
      description="查看并维护当前登录账号资料"
    />

    <p
      v-if="profileError && !editOpen"
      data-testid="profile-error"
      role="alert"
      class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
    >
      {{ profileError }}
    </p>

    <section class="rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]">
      <header class="flex items-center justify-between gap-4 border-b border-border-default px-5 py-4">
        <h2 class="text-base font-semibold text-text-primary">基础资料</h2>
        <Button
          v-if="canUpdateProfile"
          type="button"
          variant="outline"
          data-testid="profile-edit"
          @click="openProfileEdit"
        >
          编辑资料
        </Button>
      </header>

      <div class="px-5 py-4">
        <form
          v-if="editOpen"
          data-testid="profile-form"
          class="space-y-5"
          @submit.prevent="submitProfileUpdate"
        >
          <div>
            <label class="mb-2 block text-sm font-medium text-text-secondary" for="profile-nickname-input">
              昵称
            </label>
            <Input
              id="profile-nickname-input"
              v-model="profileForm.nickname"
              data-testid="profile-nickname-input"
              required
            />
          </div>

          <div>
            <label class="mb-2 block text-sm font-medium text-text-secondary" for="profile-email-input">
              邮箱
            </label>
            <Input
              id="profile-email-input"
              v-model="profileForm.email"
              data-testid="profile-email-input"
              type="email"
            />
          </div>

          <div>
            <label class="mb-2 block text-sm font-medium text-text-secondary" for="profile-phone-input">
              手机号
            </label>
            <Input
              id="profile-phone-input"
              v-model="profileForm.phone"
              data-testid="profile-phone-input"
            />
          </div>

          <p
            v-if="profileError"
            data-testid="profile-error"
            role="alert"
            class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
          >
            {{ profileError }}
          </p>

          <div class="flex justify-end gap-3">
            <Button type="button" variant="outline" @click="closeProfileEdit">
              取消
            </Button>
            <Button type="submit" :disabled="profileSaving">
              {{ profileSaving ? '保存中…' : '保存资料' }}
            </Button>
          </div>
        </form>

        <dl v-else class="divide-y divide-border-default">
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">昵称</dt>
            <dd data-testid="profile-nickname" class="text-sm font-medium text-text-primary">
              {{ profile?.nickname || '—' }}
            </dd>
          </div>
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">用户名</dt>
            <dd data-testid="profile-username" class="text-sm font-medium text-text-primary">
              {{ profile?.username || '—' }}
            </dd>
          </div>
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">用户 ID</dt>
            <dd data-testid="profile-id" class="text-sm font-medium text-text-primary">
              {{ profile?.id || '—' }}
            </dd>
          </div>
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">邮箱</dt>
            <dd data-testid="profile-email" class="text-sm font-medium text-text-primary">
              {{ profile?.email || '—' }}
            </dd>
          </div>
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">手机号</dt>
            <dd data-testid="profile-phone" class="text-sm font-medium text-text-primary">
              {{ profile?.phone || '—' }}
            </dd>
          </div>
          <div class="flex items-center justify-between gap-4 py-4">
            <dt class="text-sm text-text-secondary">角色</dt>
            <dd data-testid="profile-roles" class="text-right text-sm font-medium text-text-primary">
              {{ roles }}
            </dd>
          </div>
        </dl>
      </div>
    </section>

    <section
      v-if="canChangePassword"
      class="rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]"
    >
      <header class="border-b border-border-default px-5 py-4">
        <h2 class="text-base font-semibold text-text-primary">修改密码</h2>
      </header>

      <form
        data-testid="password-form"
        class="space-y-5 px-5 py-4"
        @submit.prevent="submitPasswordChange"
      >
        <div>
          <label class="mb-2 block text-sm font-medium text-text-secondary" for="current-password-input">
            当前密码
          </label>
          <Input
            id="current-password-input"
            v-model="passwordForm.currentPassword"
            data-testid="current-password-input"
            type="password"
            required
          />
        </div>

        <div>
          <label class="mb-2 block text-sm font-medium text-text-secondary" for="new-password-input">
            新密码
          </label>
          <Input
            id="new-password-input"
            v-model="passwordForm.newPassword"
            data-testid="new-password-input"
            type="password"
            required
          />
        </div>

        <p
          v-if="passwordError"
          data-testid="password-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
        >
          {{ passwordError }}
        </p>

        <div class="flex justify-end">
          <Button type="submit" :disabled="passwordSaving">
            {{ passwordSaving ? '提交中…' : '修改密码' }}
          </Button>
        </div>
      </form>
    </section>
  </div>
</template>
