import { expect, test } from '@playwright/test';

test('signs in in-app and reuses credentials for the current tab session', async ({ page }) => {
  let infoRequests = 0;
  let requestsWithCredentials = 0;
  await page.route('**/api/v1/**', async (route) => {
    const request = route.request();
    expect(request.headers()['x-requested-with']).toBe('XMLHttpRequest');
    if (request.headers().authorization) requestsWithCredentials += 1;
    const path = new URL(request.url()).pathname;

    if (path === '/api/v1/info') {
      infoRequests += 1;
      expect(request.headers().authorization).toMatch(/^Basic /);
      if (infoRequests === 1) {
        await route.fulfill({ status: 401, contentType: 'text/plain', body: 'Unauthorized' });
        return;
      }
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: JSON.stringify({ application: 'CodeAgent AI', status: 'READY', timestamp: '', message: '' }),
      });
      return;
    }

    await route.fulfill({ status: 200, contentType: 'application/json', body: '[]' });
  });

  await page.goto('/');

  const dialog = page.getByRole('dialog', { name: 'Sign in to ResolveAgent AI' });
  await expect(dialog).toBeVisible();
  await page.getByLabel('Backend username').fill('test-user');
  await page.getByLabel('Backend password').fill('invalid-password');
  await dialog.getByRole('button', { name: 'Sign in' }).click();
  await expect(dialog.getByRole('alert')).toHaveText('Unauthorized');

  await page.getByLabel('Backend password').fill('test-password');
  await dialog.getByRole('button', { name: 'Sign in' }).click();
  await expect(dialog).not.toBeVisible();

  const stored = await page.evaluate(() => sessionStorage.getItem('codeagent.basicCredentials'));
  expect(stored).not.toBeNull();
  expect(stored).toContain('test-user');

  const requestsBeforeReload = requestsWithCredentials;
  await page.reload();
  await expect(page.getByRole('dialog', { name: 'Sign in to ResolveAgent AI' })).not.toBeVisible();
  await expect.poll(() => requestsWithCredentials).toBeGreaterThan(requestsBeforeReload);
});
