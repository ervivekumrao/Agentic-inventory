/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { test, expect } from '@playwright/test';

const productName = process.env.E2E_PRODUCT_NAME ?? 'Agentic Inventory';

test.describe('Inventory Management E2E Flow', () => {
  test('viewer sees disabled Add Item and Import CSV buttons with role tooltip', async ({ page }) => {
    await page.goto('/');

    await page.getByLabel(/username/i).fill('viewer');
    await page.getByLabel(/password/i).fill('viewer123');
    await page.getByRole('button', { name: /sign in/i }).click();

    await expect(page.getByText(/Operations Telemetry/i)).toBeVisible();

    const storedJwt = await page.evaluate(() => localStorage.getItem('smart_inventory_jwt'));
    const storedUser = await page.evaluate(() => localStorage.getItem('smart_inventory_user'));
    expect(storedJwt).toBeNull();
    expect(storedUser).toBeNull();

    await page.getByRole('tab', { name: /stock operations/i }).click();

    const addButton = page.getByRole('button', { name: /add item/i }).first();
    await expect(addButton).toBeDisabled();
    await expect(addButton).toHaveAttribute('title', /Requires Operator, Manager or Admin/i);

    const importButton = page.getByRole('button', { name: /import csv/i }).first();
    await expect(importButton).toBeDisabled();
    await expect(importButton).toHaveAttribute('title', /Requires Manager or Admin/i);

    // R4-3: Viewer opens About dialog and sees version/build only (no Runtime section)
    await page.getByRole('button', { name: /Project Information/i }).click();
    await expect(page.getByRole('dialog').getByText(new RegExp(`About ${productName}`, 'i'))).toBeVisible();
    await expect(page.getByText(/Application & Build/i)).toBeVisible();
    await expect(page.getByText(/Runtime & JVM/i)).toHaveCount(0);
    await page.getByRole('button', { name: /^Close$/i }).click();
  });

  test('admin opens About dialog and sees Runtime and Database sections', async ({ page }) => {
    await page.goto('/');

    await page.getByLabel(/username/i).fill('admin');
    await page.getByLabel(/password/i).fill('admin123');
    await page.getByRole('button', { name: /sign in/i }).click();

    await expect(page.getByText(/Operations Telemetry/i)).toBeVisible();

    await page.getByRole('button', { name: /Project Information/i }).click();
    await expect(page.getByRole('dialog').getByText(new RegExp(`About ${productName}`, 'i'))).toBeVisible();
    await expect(page.getByText(/Runtime & JVM/i)).toBeVisible();
    await expect(page.getByText(/Database & Reservation Engine/i)).toBeVisible();
    await page.getByRole('button', { name: /^Close$/i }).click();
  });

  test('RBAC T1: admin opens Logging, signs out, viewer signs in and lands on Dashboard without Logging tab or loggers calls', async ({ page }) => {
    let loggerCallMade = false;
    page.on('request', (req) => {
      if (req.url().includes('/api/v1/admin/multi-loggers')) {
        loggerCallMade = true;
      }
    });

    // 1. Admin login & navigate to Logging Admin
    await page.goto('/');
    await page.getByLabel(/username/i).fill('admin');
    await page.getByLabel(/password/i).fill('admin123');
    await page.getByRole('button', { name: /sign in/i }).click();

    await expect(page.getByRole('tab', { name: /Log Admin/i })).toBeVisible();
    await page.getByRole('tab', { name: /Log Admin/i }).click();
    await expect(page.getByText(/Dynamic Log Level Governance/i)).toBeVisible();

    // Reset indicator
    loggerCallMade = false;

    // 2. Sign out
    await page.getByRole('button', { name: /User Account Menu/i }).click();
    await page.getByRole('menuitem', { name: /Sign Out/i }).click();
    await expect(page.getByRole('heading', { name: productName, level: 1 })).toBeVisible();

    // 3. Viewer login
    await page.getByLabel(/username/i).fill('viewer');
    await page.getByLabel(/password/i).fill('viewer123');
    await page.getByRole('button', { name: /sign in/i }).click();

    // 4. Verify viewer lands on Dashboard, Log Admin tab is absent, and no logger endpoint was called
    await expect(page.getByRole('tab', { name: /Dashboard/i })).toBeVisible();
    await expect(page.getByRole('tab', { name: /Log Admin/i })).toHaveCount(0);
    await expect(page.getByText(/Dynamic Log Level Governance/i)).toHaveCount(0);
    expect(loggerCallMade).toBe(false);
  });

  test('operator can login via HttpOnly cookie, survive reload, add item, adjust stock, and view history', async ({ page }) => {
    const pageErrors: string[] = [];
    const apiErrors: string[] = [];
    let sessionEstablished = false;

    page.on('pageerror', (err) => pageErrors.push(err.message));
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        const text = msg.text();
        // Before login, AuthProvider probes /api/v1/auth/me and /refresh which return expected 401s
        if (!sessionEstablished && text.includes('status of 401')) {
          return;
        }
        pageErrors.push(text);
      }
    });
    page.on('response', async (res) => {
      if (res.url().includes('/api/') && res.status() >= 400) {
        const isPreLoginSessionProbe =
          !sessionEstablished &&
          res.status() === 401 &&
          (/\/api\/v1\/auth\/me(?:\?|$)/.test(res.url()) || /\/api\/v1\/auth\/refresh(?:\?|$)/.test(res.url()));
        if (isPreLoginSessionProbe) {
          return;
        }
        let body = '';
        try {
          body = await res.text();
        } catch {
          body = '<unreadable>';
        }
        apiErrors.push(`${res.request().method()} ${res.url()} -> ${res.status()} ${body}`);
      }
    });

    // 1. Navigate to Web UI & Login as operator
    await page.goto('/');

    await page.getByLabel(/username/i).fill('operator');
    await page.getByLabel(/password/i).fill('operator123');
    await page.getByRole('button', { name: /sign in/i }).click();

    // Verify authenticated & navigated to dashboard with zero tokens in localStorage
    await expect(page.getByText(/Operations Telemetry/i)).toBeVisible();
    sessionEstablished = true;
    const tokenInStorage = await page.evaluate(() => localStorage.getItem('smart_inventory_jwt'));
    expect(tokenInStorage).toBeNull();

    // Reload page and confirm HttpOnly cookie session + /api/auth/me keeps user authenticated
    await page.reload();
    await expect(page.getByText(/Operations Telemetry/i)).toBeVisible();

    // Navigate to Stock Operations tab
    await page.getByRole('tab', { name: /stock operations/i }).click();

    // 2. Open Add Item Modal & Add Item
    const addButton = page.getByRole('button', { name: /add item/i }).first();
    await expect(addButton).toBeEnabled();
    await addButton.click();
    await expect(page.getByText('Add New Inventory Item')).toBeVisible();

    const testSku = `E2E-SKU-${Date.now()}`;
    await page.locator('#sku-input').fill(testSku);
    await page.locator('#qty-input').fill('10');
    await page.locator('#reorder-input').fill('5');

    const createResponsePromise = page.waitForResponse(
      (res) =>
        res.request().method() === 'POST' &&
        res.url().includes('/api/v1/inventory'),
      { timeout: 10000 }
    );
    await page.getByRole('button', { name: /create item/i }).click();
    const createResponse = await createResponsePromise;
    const createBody = await createResponse.text();
    expect(createResponse.ok(), `Create item API failed (${createResponse.status()}): ${createBody}`).toBeTruthy();

    // Verify Toast notification
    await expect(page.getByText('Item created successfully!')).toBeVisible({ timeout: 10000 });

    // 3. Search for the newly created item and wait for the debounced search request
    const searchResponsePromise = page.waitForResponse(
      (res) =>
        res.request().method() === 'GET' &&
        res.url().includes('/api/v1/inventory') &&
        res.url().includes(encodeURIComponent(testSku)),
      { timeout: 10000 }
    );
    await page.getByPlaceholder(/filter by sku code/i).fill(testSku);
    const searchResponse = await searchResponsePromise;
    expect(searchResponse.ok()).toBeTruthy();
    await expect(page.getByText(testSku)).toBeVisible();

    // 4. Open Item Drawer
    await page.getByText(testSku).click();
    await expect(page.getByText('Current Stock:')).toBeVisible();

    // Switch to Adjust Stock tab
    await page.getByRole('button', { name: /adjust stock/i }).click();
    await page.locator('#adjust-qty').fill('5');
    await page.locator('#adjust-ref').fill('E2E-PO-900');

    const adjustResponsePromise = page.waitForResponse(
      (res) =>
        res.request().method() === 'POST' &&
        res.url().includes(`/api/v1/inventory/${encodeURIComponent(testSku)}/adjust`),
      { timeout: 10000 }
    );
    await page.getByRole('button', { name: /confirm stock adjustment/i }).click();
    const adjustResponse = await adjustResponsePromise;
    const adjustBody = await adjustResponse.text();
    expect(adjustResponse.ok(), `Adjust stock API failed (${adjustResponse.status()}): ${adjustBody}`).toBeTruthy();
    await expect(page.getByText('Stock adjusted successfully!')).toBeVisible({ timeout: 10000 });

    // 5. Verify History Tab
    await page.getByRole('button', { name: /history/i }).click();
    await expect(page.getByText('+5 units')).toBeVisible();
    await expect(page.getByText(/E2E-PO-900/)).toBeVisible();

    expect(apiErrors, `Unexpected API errors: ${apiErrors.join('; ')}`).toEqual([]);
    expect(pageErrors, `Unexpected page/console errors: ${pageErrors.join('; ')}`).toEqual([]);
  });

  test('custom product name display on login heading when E2E_PRODUCT_NAME is configured', async ({ page }) => {
    test.skip(!process.env.E2E_PRODUCT_NAME, 'E2E_PRODUCT_NAME environment variable is not set');
    await page.goto('/');
    await expect(page.getByRole('heading', { name: process.env.E2E_PRODUCT_NAME!, level: 1 })).toBeVisible();
  });
});
