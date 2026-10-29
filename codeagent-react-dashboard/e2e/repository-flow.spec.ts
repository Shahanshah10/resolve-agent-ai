import { expect, test } from '@playwright/test';

async function authenticate(page: import('@playwright/test').Page) {
  await page.addInitScript(() => {
    sessionStorage.setItem('codeagent.basicCredentials', JSON.stringify({
      username: 'local-admin',
      password: 'YourStrongPassword123!',
    }));
  });
}

test('lists, searches, refreshes, and scans a persisted repository', async ({ page }) => {
  await authenticate(page);
  await page.goto('/');

  await page.getByRole('button', { name: /^Repositories/ }).click();
  await expect(page.getByText('Connected repositories')).toBeVisible();
  await expect(page.getByText('sport-managment-system').first()).toBeVisible();

  const search = page.getByPlaceholder('Search repositories, issues...');
  await search.fill('sport-managment');
  await expect(page.getByText('sport-managment-system').first()).toBeVisible();
  await search.fill('repository-that-does-not-exist');
  await expect(page.getByText('No matching repositories.', { exact: true })).toBeVisible();

  await search.fill('sport-managment');
  await expect(page.getByRole('button', { name: 'Scan' })).toBeEnabled();

  await page.getByRole('button', { name: 'Refresh' }).click();
  await expect(page.getByText('sport-managment-system').first()).toBeVisible();
});
