import { test, type Page } from '@playwright/test';

export async function seedBackendCredentials(page: Page) {
  const username = process.env.CODE_AGENT_SECURITY_USERNAME ?? 'local-admin';
  const password = process.env.CODE_AGENT_SECURITY_PASSWORD;
  test.skip(!password, 'Set CODE_AGENT_SECURITY_PASSWORD to run backend-dependent browser tests.');

  await page.addInitScript((credentials) => {
    sessionStorage.setItem('codeagent.basicCredentials', JSON.stringify(credentials));
  }, { username, password: password ?? '' });
}
