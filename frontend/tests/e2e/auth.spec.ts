import { expect, test } from '@playwright/test';
import { adminPassword, adminUsername, login, logout } from './fixtures';

test.describe('authentication', () => {
  test('shows an error for a wrong password', async ({ page }) => {
    await page.goto('/login');
    await page.getByLabel('用户名').fill(adminUsername);
    await page.getByLabel('密码').fill(`${adminPassword}-wrong`);
    await page.getByRole('button', { name: '登录' }).click();

    await expect(page.getByTestId('login-error')).toBeVisible();
    await expect(page).toHaveURL(/\/login$/);
  });

  test('logs in and enters the workbench', async ({ page }) => {
    await login(page);

    await expect(page.getByRole('heading', { name: '今日概览' })).toBeVisible();
    await expect(page.getByTestId('current-user')).toBeVisible();
  });

  test('logs out and returns to the login page', async ({ page }) => {
    await login(page);
    await logout(page);

    await expect(page.getByRole('button', { name: '登录' })).toBeVisible();
  });
});
