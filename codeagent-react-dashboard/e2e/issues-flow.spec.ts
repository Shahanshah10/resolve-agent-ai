import { expect, test } from '@playwright/test';

async function authenticate(page: import('@playwright/test').Page) {
  await page.addInitScript(() => {
    sessionStorage.setItem('codeagent.basicCredentials', JSON.stringify({
      username: 'local-admin',
      password: 'YourStrongPassword123!',
    }));
  });
}

test('loads persisted issues and routes repository search to reviewable findings', async ({ page }) => {
  await authenticate(page);
  await page.goto('/');

  await page.getByRole('button', { name: /^Issues/ }).click();
  await expect(page.getByText('Detected issues')).toBeVisible();
  await expect(page.getByText(/Prioritized findings across your repositories/)).toBeVisible();

  await expect(page.getByText('0 issues')).toBeVisible();
  await expect(page.getByText('No matching issues.', { exact: true })).toBeVisible();

  const search = page.getByPlaceholder('Search repositories, issues...');
  await search.fill('UniqueIssueThatCannotExist');
  await expect(page.getByText('No matching issues.', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: /^Patch review/ }).click();
  await expect(page.getByRole('heading', { name: /^Patch review\./ })).toBeVisible();
  await expect(page.getByText(/No patch proposals yet\. Scan a repository to discover issues\./)).toBeVisible();
});
