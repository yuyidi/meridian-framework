import { expect, test } from '@playwright/test';
import { createTestUser, login, logout, uniqueSuffix } from './fixtures';

test.describe('profile', () => {
  test('edits the nickname and changes the password', async ({ page }) => {
    const username = uniqueSuffix('profile-user');
    const password = `${uniqueSuffix('password')}-123`;
    const newPassword = `${uniqueSuffix('new-password')}-123`;
    const nickname = `${username}-nickname`;

    await login(page);
    await createTestUser(page, username, password);
    await logout(page);

    await login(page, username, password);
    await page.goto('/profile');

    await page.getByTestId('profile-edit').click();
    await page.getByTestId('profile-nickname-input').fill(nickname);
    await page.getByTestId('profile-form').locator('button[type="submit"]').click();
    await expect(page.getByTestId('profile-nickname')).toHaveText(nickname);
    await expect(page.getByTestId('current-user')).toContainText(nickname);

    await page.getByTestId('current-password-input').fill(password);
    await page.getByTestId('new-password-input').fill(newPassword);
    await page.getByTestId('password-form').locator('button[type="submit"]').click();

    await expect(page).toHaveURL(/\/login$/);
    await expect(page.getByRole('button', { name: '登录' })).toBeVisible();
  });
});
