<script setup lang="ts">
import { onMounted, ref } from 'vue';
import { getHealth } from '@/api/health';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';

const serviceStatus = ref('检测中');
const serviceError = ref<string | null>(null);

onMounted(async () => {
  try {
    serviceStatus.value = (await getHealth()).status;
  } catch {
    serviceStatus.value = '不可用';
    serviceError.value = '后端服务暂时无法访问';
  }
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <div>
      <h1 class="text-xl font-semibold tracking-tight">今日概览</h1>
      <p class="mt-1 text-sm text-text-secondary">Meridian 工程骨架已准备完成，可进入后续认证与权限里程碑。</p>
    </div>

    <div class="mt-5 grid gap-4 md:grid-cols-4">
      <Card>
        <CardHeader><CardTitle>后端服务</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Spring Boot 4.1.0</p>
          <p class="mt-1 text-sm text-text-secondary">Maven 多模块</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>前端工程</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Vue 3</p>
          <p class="mt-1 text-sm text-text-secondary">专业工作台风格</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>数据层</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">MySQL 8</p>
          <p class="mt-1 text-sm text-text-secondary">Flyway 迁移</p>
        </CardContent>
      </Card>

      <Card>
        <CardHeader><CardTitle>服务状态</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">{{ serviceStatus }}</p>
          <p v-if="serviceError" class="mt-1 text-sm text-[var(--color-danger)]">{{ serviceError }}</p>
          <p v-else class="mt-1 text-sm text-text-secondary">/api/health</p>
        </CardContent>
      </Card>
    </div>
  </div>
</template>
