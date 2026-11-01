import { expect, test } from '@playwright/test';

test('batch issue review includes a comment and generates selected patches in one request', async ({ page }) => {
  const included = new Set<string>();
  let reviewRequests = 0;
  let proposalRequests = 0;
  const repository = {
    id: 'repo-1',
    canonicalUrl: 'https://github.com/acme/service',
    owner: 'acme',
    name: 'service',
    defaultBranch: 'main',
    active: true,
    scanScheduleCron: null,
    createdAt: '2026-10-30T00:00:00Z',
    updatedAt: '2026-10-30T00:00:00Z',
    lastScheduledScanAt: null,
  };
  const issue = (id: string, title: string) => ({
    id,
    repositoryId: repository.id,
    ruleId: 'java/security',
    title,
    filePath: 'src/Service.java',
    severity: 'HIGH',
    confidence: 'HIGH',
    evidence: '',
    source: 'pmd',
    fingerprint: `fingerprint-${id}`,
    firstDiscoveredAt: '2026-10-30T00:00:00Z',
    lastDiscoveredAt: '2026-10-30T00:00:00Z',
    occurrenceCount: 1,
    status: 'OPEN',
    description: 'Untrusted input reaches a sensitive operation.',
    lineNumber: 12,
    reviewDecision: included.has(id) ? 'INCLUDE' : 'EXCLUDE',
    reviewComment: included.has(id) ? 'Reviewed' : null,
    locked: false,
  });
  const emptyPage = { content: [], totalElements: 0, totalPages: 0, size: 100, number: 0 };

  await page.addInitScript(() => {
    sessionStorage.setItem('codeagent.basicCredentials', JSON.stringify({
      username: 'test-reviewer',
      password: 'test-only',
    }));
  });
  await page.route('**/api/v1/**', async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();
    if (path === '/api/v1/info') {
      await route.fulfill({ json: { application: 'CodeAgent AI', status: 'READY', timestamp: new Date().toISOString(), message: 'ready' } });
    } else if (path === '/api/v1/repositories' && method === 'GET') {
      await route.fulfill({ json: [repository] });
    } else if (path === '/api/v1/issues' && method === 'GET') {
      await route.fulfill({ json: {
        content: [issue('issue-1', 'Validate the input'), issue('issue-2', 'Check the request')], totalElements: 2, totalPages: 1, size: 100, number: 0,
      } });
    } else if (path === '/api/v1/issues/merged') {
      await route.fulfill({ json: emptyPage });
    } else if (path === '/api/v1/issues/reviews' && method === 'PUT') {
      reviewRequests += 1;
      const request = route.request().postDataJSON() as { decisions: { issueId: string; decision: string; comment?: string }[] };
      expect(request.decisions).toEqual([
        { issueId: 'issue-1', decision: 'INCLUDE', comment: 'Reviewer checked these findings.' },
        { issueId: 'issue-2', decision: 'INCLUDE', comment: 'Reviewer checked these findings.' },
      ]);
      request.decisions.forEach((decision) => included.add(decision.issueId));
      await route.fulfill({ json: request.decisions.map(({ issueId, decision }) => ({ issueId, decision, status: 'APPLIED', error: null })) });
    } else if (path === '/api/v1/issues/proposals' && method === 'POST') {
      proposalRequests += 1;
      const request = route.request().postDataJSON() as { issueIds: string[] };
      expect(request.issueIds).toEqual(['issue-1', 'issue-2']);
      await route.fulfill({ json: request.issueIds.map((issueId) => ({
        issueId, status: 'GENERATED', proposalId: `proposal-${issueId}`, error: null,
      })) });
    } else if (path === '/api/v1/patch-proposals') {
      await route.fulfill({ json: [] });
    } else if (path === '/api/v1/activity') {
      await route.fulfill({ json: emptyPage });
    } else if (path === '/api/v1/issues/pull-requests') {
      await route.fulfill({ json: [] });
    } else {
      await route.fulfill({ status: 404, json: { detail: 'Unexpected test route' } });
    }
  });

  await page.goto('/');
  await page.getByRole('button', { name: 'Issues', exact: true }).click();
  await expect(page.getByText('Validate the input')).toBeVisible();
  await page.getByLabel('Select Validate the input').check();
  await page.getByLabel('Select Check the request').check();
  await page.getByRole('button', { name: 'Include selected' }).click();
  await expect(page.getByRole('dialog', { name: 'Include 2 issues?' })).toBeVisible();
  await page.getByRole('textbox', { name: 'Reviewer comment' }).fill('Reviewer checked these findings.');
  await page.getByRole('button', { name: 'Confirm Include' }).click();
  await expect(page.getByRole('article').filter({ hasText: 'Validate the input' })
    .getByRole('button', { name: 'Included', exact: true })).toBeDisabled();
  expect(reviewRequests).toBe(1);
  await page.getByLabel('Select Validate the input').check();
  await page.getByLabel('Select Check the request').check();
  await page.getByRole('button', { name: 'Generate patches for selected (2)' }).click();
  await expect.poll(() => proposalRequests).toBe(1);
});

test('approvals page creates one repository PR from all approved issue fixes', async ({ page }) => {
  let createdProposalIds: string[] = [];
  const repository = {
    id: 'repo-1',
    canonicalUrl: 'https://github.com/acme/service',
    owner: 'acme',
    name: 'service',
    defaultBranch: 'main',
    active: true,
    scanScheduleCron: null,
    createdAt: '2026-10-30T00:00:00Z',
    updatedAt: '2026-10-30T00:00:00Z',
    lastScheduledScanAt: null,
  };
  const emptyPage = { content: [], totalElements: 0, totalPages: 0, size: 100, number: 0 };
  await page.addInitScript(() => {
    sessionStorage.setItem('codeagent.basicCredentials', JSON.stringify({
      username: 'test-reviewer',
      password: 'test-only',
    }));
  });
  await page.route('**/api/v1/**', async (route) => {
    const url = new URL(route.request().url());
    const path = url.pathname;
    const method = route.request().method();
    if (path === '/api/v1/info') {
      await route.fulfill({ json: { application: 'CodeAgent AI', status: 'READY', timestamp: new Date().toISOString(), message: 'ready' } });
    } else if (path === '/api/v1/repositories' && method === 'GET') {
      await route.fulfill({ json: [repository] });
    } else if (path === '/api/v1/issues' || path === '/api/v1/issues/merged') {
      await route.fulfill({ json: emptyPage });
    } else if (path === '/api/v1/patch-proposals') {
      await route.fulfill({ json: [
        { proposalId: 'proposal-1', repositoryId: 'repo-1', issueId: 'issue-1', sourceRevision: 'abc',
          title: 'Fix input validation', patchHash: 'hash-1', status: 'APPROVED', createdAt: '2026-10-30T00:00:00Z' },
        { proposalId: 'proposal-2', repositoryId: 'repo-1', issueId: 'issue-2', sourceRevision: 'abc',
          title: 'Fix null handling', patchHash: 'hash-2', status: 'APPROVED', createdAt: '2026-10-30T00:01:00Z' },
      ] });
    } else if (path === '/api/v1/activity') {
      await route.fulfill({ json: emptyPage });
    } else if (path === '/api/v1/issues/pull-requests' && method === 'GET') {
      await route.fulfill({ json: [] });
    } else if (path === '/api/v1/issues/pull-requests' && method === 'POST') {
      const request = route.request().postDataJSON() as { repositoryId: string; proposalIds: string[] };
      expect(request.repositoryId).toBe('repo-1');
      expect(request.proposalIds).toEqual(['proposal-1', 'proposal-2']);
      expect(route.request().headers()['idempotency-key']).toBeTruthy();
      createdProposalIds = request.proposalIds;
      await route.fulfill({ status: 201, json: {
        id: 'pr-lifecycle-1', repositoryId: 'repo-1', issueIds: ['issue-1', 'issue-2'],
        proposalIds: request.proposalIds, status: 'OPEN', number: 42,
        url: 'https://github.com/acme/service/pull/42', mergeCommitSha: null, mergedAt: null,
        createdAt: '2026-10-30T00:02:00Z', failureMessage: null,
        testStatus: 'PASSED', testExitCode: 0, testTimedOut: false,
      } });
    } else {
      await route.fulfill({ status: 404, json: { detail: 'Unexpected test route' } });
    }
  });

  await page.goto('/');
  await page.getByRole('button', { name: 'Approvals', exact: true }).click();
  await expect(page.getByText('2 approved issue fix(es) ready')).toBeVisible();
  await page.getByRole('button', { name: 'Create PR for all approved fixes in acme/service' }).click();
  await expect(page.getByText(/Created PR #42/)).toBeVisible();
  expect(createdProposalIds).toEqual(['proposal-1', 'proposal-2']);
});
