<script setup lang="ts">
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
</script>

<template>
  <div class="mx-auto max-w-6xl">
    <div>
      <h1 class="text-xl font-semibold tracking-tight">今日概览</h1>
      <p class="mt-1 text-sm text-text-secondary">Meridian 工程骨架已准备完成，可进入后续认证与权限里程碑。</p>
    </div>

    <div class="mt-5 grid gap-4 md:grid-cols-3">
      <Card>
        <CardHeader><CardTitle>后端服务</CardTitle></CardHeader>
        <CardContent>
          <p class="text-2xl font-semibold">Spring Boot 3</p>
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
    </div>
  </div>
</template>
