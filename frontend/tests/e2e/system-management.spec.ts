import { expect, test } from '@playwright/test';
import { createTestUser, login, uniqueSuffix } from './fixtures';

const pages = [
  { path: '/system/users', heading: '用户管理' },
  { path: '/system/roles', heading: '角色管理' },
  { path: '/system/menus', heading: '菜单管理' },
  { path: '/system/configs', heading: '系统配置' },
  { path: '/system/login-logs', heading: '登录日志' },
  { path: '/system/operation-logs', heading: '操作日志' },
];

test.describe('system management', () => {
  test('opens all system management pages', async ({ page }) => {
    await login(page);

    for (const target of pages) {
      await page.goto(target.path);
      await expect(page.getByRole('heading', { name: target.heading })).toBeVisible();
    }
  });

  test('updates and restores the site name', async ({ page }) => {
    await login(page);
    await page.goto('/system/configs');

    const row = page.locator('tbody tr', { hasText: 'site.name' });
    const originalValue = (await row.locator('td').nth(2).innerText()).trim();
    const updatedValue = `Meridian E2E ${uniqueSuffix('site')}`;

    await updateSiteName(page, updatedValue);
    await expect(row.locator('td').nth(2)).toHaveText(updatedValue);

    await updateSiteName(page, originalValue);
    await expect(row.locator('td').nth(2)).toHaveText(originalValue);
  });

  test('records a user create operation in the operation log', async ({ page }) => {
    const username = uniqueSuffix('e2e-user');
    const password = `${uniqueSuffix('password')}-123`;

    await login(page);
    await createTestUser(page, username, password);

    await page.goto('/system/operation-logs');
    await page.locator('input[type="search"]').fill(username);
    await page.locator('form').first().submit();

    const row = page.locator('tbody tr', { hasText: username });
    await expect(row).toBeVisible();
    await expect(row).toContainText('用户管理');
    await expect(row).toContainText('创建用户');
  });
});

async function updateSiteName(page: import('@playwright/test').Page, value: string): Promise<void> {
  const row = page.locator('tbody tr', { hasText: 'site.name' });
  await row.getByRole('button', { name: '编辑' }).click();
  await page.getByTestId('config-value').fill(value);
  await page.getByTestId('config-form').locator('button[type="submit"]').click();
  await expect(page.getByTestId('config-form')).toBeHidden();
}
