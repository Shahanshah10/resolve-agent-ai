import { expect, test } from '@playwright/test';

test('rejects invalid backend credentials and recovers after valid login', async ({ page }) => {
  await page.addInitScript(() => sessionStorage.clear());
  await page.goto('/');

  await expect(page.getByRole('heading', { name: /^Overview\./ })).toBeVisible();

  await page.getByRole('button', { name: /^Repositories/ }).click();
  await page.getByRole('button', { name: 'Connect', exact: true }).click();
  await page.getByLabel('Repository URL').fill('https://github.com/shahanshah10/sport-managment-system');
  await page.getByLabel('Backend username').fill('local-admin');
  await page.getByLabel('Backend password').fill('invalid-password');
  const dialog = page.getByRole('dialog');
  await dialog.getByRole('button', { name: 'Connect repository', exact: true }).click();

  await expect(dialog.getByText(/401|Unauthorized|invalid/i).first()).toBeVisible();
  await page.getByLabel('Backend password').fill('YourStrongPassword123!');
  await dialog.getByRole('button', { name: 'Connect repository', exact: true }).click();

  await expect(dialog.getByText(/already registered/i)).toBeVisible();
  await dialog.getByRole('button', { name: 'Close' }).click();
  await expect(dialog).not.toBeVisible();
  await page.getByRole('button', { name: 'Refresh' }).click();
  await expect(page.getByText('sport-managment-system').first()).toBeVisible();

  const stored = await page.evaluate(() => sessionStorage.getItem('codeagent.basicCredentials'));
  expect(stored).not.toBeNull();
  expect(stored).toContain('local-admin');
});
