<script setup lang="ts">
import { reactive } from 'vue';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';

const form = reactive({ username: '', password: '' });
</script>

<template>
  <Card>
    <CardHeader><CardTitle>登录</CardTitle></CardHeader>
    <CardContent>
      <form class="space-y-4" @submit.prevent>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">用户名</span>
          <Input v-model="form.username" required placeholder="请输入用户名" />
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">密码</span>
          <Input v-model="form.password" required type="password" placeholder="请输入密码" />
        </label>
        <Button type="submit" class="w-full">登录</Button>
      </form>
    </CardContent>
  </Card>
</template>
