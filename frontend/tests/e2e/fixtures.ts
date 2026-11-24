import { expect, type Page } from '@playwright/test';

export const adminUsername =
  process.env.MERIDIAN_E2E_USERNAME
  ?? process.env.MERIDIAN_INITIAL_ADMIN_USERNAME
  ?? 'admin';

export const adminPassword =
  process.env.MERIDIAN_E2E_PASSWORD
  ?? process.env.MERIDIAN_INITIAL_ADMIN_PASSWORD
  ?? 'admin-password-123';

export function uniqueSuffix(prefix: string): string {
  return `${prefix}-${Date.now()}-${Math.floor(Math.random() * 10_000)}`;
}

export async function login(
  page: Page,
  username: string = adminUsername,
  password: string = adminPassword,
): Promise<void> {
  await page.goto('/login');
  await page.getByLabel('用户名').fill(username);
  await page.getByLabel('密码').fill(password);
  await page.getByRole('button', { name: '登录' }).click();
  await expect(page.getByTestId('current-user')).toBeVisible();
}

export async function logout(page: Page): Promise<void> {
  await page.getByTestId('logout-button').click();
  await expect(page).toHaveURL(/\/login$/);
}

export async function createTestUser(
  page: Page,
  username: string,
  password: string,
): Promise<void> {
  await page.goto('/system/users');
  await page.getByTestId('create-user').click();
  await page.getByTestId('user-username').fill(username);
  await page.getByTestId('user-nickname').fill(username);
  await page.getByTestId('user-password').fill(password);
  await page.getByTestId('user-email').fill(`${username}@example.com`);
  await page.getByTestId('user-phone').fill('13800000000');
  await page.getByTestId('user-org').selectOption({ index: 1 });
  await page.getByTestId('user-role-select').selectOption(['1']);
  await page.getByTestId('user-form').locator('button[type="submit"]').click();
  await expect(page.getByText(username).first()).toBeVisible();
}
