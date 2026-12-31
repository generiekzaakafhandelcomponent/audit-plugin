/*
 * Copyright 2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
import { Locator, Page, Response, expect } from '@playwright/test';
import { config } from './config';

/** Drives the GZAC frontend (Valtimo 13.58) like a medewerker. Every action waits for the request it makes. */
export class Gzac {
  constructor(private readonly page: Page) {}

  async login(username: string): Promise<void> {
    await this.page.goto('/');
    await this.page.locator('#username').fill(username);
    await this.page.locator('#password').fill(username);
    await this.page.locator('#kc-login').click();
    await this.page.waitForURL(new RegExp(`^${config.gzacUrl}`));
  }

  /** Starts a case through the start form of the case list; returns its document id. */
  async startCase(name: string): Promise<string> {
    const caseList = this.waitFor('POST', new RegExp(`/api/v1/case/${config.caseDefinition}/search`));
    await this.page.goto(`/cases/${config.caseDefinition}`);
    await caseList;
    await this.page.getByRole('button', { name: 'Nieuw dossier aanmaken' }).click();
    const dialog = this.page.getByRole('dialog').filter({ hasText: 'Start - Example Process' });
    await dialog.getByRole('textbox', { name: 'Name' }).fill(name);
    const submission = this.waitFor('POST', /\/api\/v1\/process-link\/[^/]+\/form\/submission/);
    await dialog.getByRole('button', { name: 'Start' }).click();
    const documentId = ((await (await submission).json()) as { documentId: string }).documentId;
    expect(documentId, 'document id of the new case').toMatch(/^[0-9a-f-]{36}$/);
    await this.page.waitForURL(new RegExp(`/document/${documentId}/`));
    await expect(this.caseTab('Summary')).toHaveAttribute('aria-selected', 'true');
    return documentId;
  }

  async openCase(documentId: string): Promise<void> {
    const tabs = this.waitFor('GET', new RegExp(`/api/v1/document/${documentId}/tab$`));
    await this.page.goto(`/cases/${config.caseDefinition}/document/${documentId}/summary`);
    await tabs;
    await expect(this.caseTab('Summary')).toBeVisible();
  }

  /** Clicks a case tab and waits for the request that loads it. */
  async openTab(label: string, request: RegExp): Promise<void> {
    const loaded = this.waitFor('GET', request);
    await this.caseTab(label).click();
    await loaded;
  }

  async addNote(text: string): Promise<void> {
    await this.page.getByRole('button', { name: 'Notitie toevoegen' }).first().click();
    const dialog = this.page.getByRole('dialog').filter({ hasText: 'Notitie toevoegen' });
    await dialog.getByRole('textbox', { name: 'Notitie' }).fill(text);
    const saved = this.waitFor('POST', /\/api\/v1\/document\/[^/]+\/note$/);
    await dialog.getByRole('button', { name: 'Notitie toevoegen' }).click();
    await saved;
  }

  /** Assigns the open case with the "Dossier toewijzen" control. */
  async assignCase(userLabel: string): Promise<void> {
    await this.openAssignment(this.page.locator('main').locator('.assignment-container').first());
    await this.chooseUser(userLabel, /\/api\/v1\/document\/[^/]+\/assign$/);
  }

  /**
   * Opens a task from the global task list ("Alle taken", newest first). The list shows no case, so the row is found
   * by the task's position in the list response, and the opened task id is checked against `taskId`.
   */
  async openTaskFromTaskList(taskId: string): Promise<void> {
    // The table shows the last list response; the tab and the sort header can each fire more than one request, so
    // track the last one instead of assuming an order.
    let rendered: string[] = [];
    const track = async (r: Response) => {
      if (r.request().method() === 'POST' && /\/api\/v3\/task\?.*filter=ALL/.test(r.url()) && r.ok()) {
        rendered = ((await r.json()) as { content: Array<{ id: string }> }).content.map((t) => t.id);
      }
    };
    this.page.on('response', track);
    try {
      await this.page.goto('/tasks');
      await this.page.waitForLoadState('networkidle');
      await this.page.getByRole('tab', { name: 'Alle taken' }).click();
      await this.page.waitForLoadState('networkidle');
      // Sort on creation date; a second click flips the direction if the new task is not on the first page.
      for (let attempt = 0; attempt < 2 && !rendered.includes(taskId); attempt++) {
        await this.page.getByRole('button', { name: /^Aangemaakt op/ }).click();
        await this.page.waitForLoadState('networkidle');
      }
    } finally {
      this.page.off('response', track);
    }
    const index = rendered.indexOf(taskId);
    expect(index, `task ${taskId} on the first page of "Alle taken"`).toBeGreaterThanOrEqual(0);
    await expect(this.page.locator('table tbody tr')).toHaveCount(rendered.length);
    const opened = this.waitFor('GET', new RegExp(`/api/v2/process-link/task/${taskId}$`));
    await this.page.locator('table tbody tr').nth(index).locator('td').nth(2).click();
    await opened;
    await expect(this.taskDialog()).toBeVisible();
  }

  /** Assigns the open task with the "Taak toewijzen" control in the task dialog. */
  async assignOpenTask(userLabel: string): Promise<void> {
    await this.openAssignment(this.taskDialog().locator('.assignment-container'));
    await this.chooseUser(userLabel, /\/api\/v1\/task\/([^/]+\/assign|assign\/batch-assign)$/);
  }

  /** Fills and submits the form of the open task "Beoordelen aanvraag". */
  async completeBeoordelenAanvraag(besluit: 'Toekennen' | 'Afwijzen', toelichting: string): Promise<void> {
    const form = this.taskDialog();
    await form.getByRole('radio', { name: besluit }).check();
    await form.getByRole('textbox', { name: 'Toelichting' }).fill(toelichting);
    const submitted = this.waitFor('POST', /\/api\/v1\/process-link\/[^/]+\/form\/submission/);
    await form.getByRole('button', { name: 'Afronden' }).click();
    await submitted;
  }

  private caseTab(label: string) {
    return this.page.getByRole('tablist', { name: 'List of tabs' }).first().getByRole('tab', { name: label, exact: true });
  }

  private taskDialog() {
    return this.page.getByRole('dialog').filter({ has: this.page.getByRole('button', { name: 'Afronden' }) });
  }

  /**
   * Opens the assignment popover: "Dossier toewijzen" / "Taak toewijzen" when nobody is assigned, otherwise the
   * assignee with "Klik om te bewerken", which only shows on hover.
   */
  private async openAssignment(container: Locator): Promise<void> {
    await container.hover();
    // Both buttons are in the DOM; only the one that matches the current assignment is visible.
    await container.locator('button[cdstoggletipbutton]').filter({ visible: true }).click();
  }

  private async chooseUser(userLabel: string, request: RegExp): Promise<void> {
    const combobox = this.page.getByRole('combobox', { name: 'Selecteer een gebruiker' }).filter({ visible: true });
    await combobox.click();
    await this.page.getByRole('option', { name: userLabel }).filter({ visible: true }).click();
    const assigned = this.waitFor('POST', request);
    // "Bevestigen" for a first assignment, "Bijwerken" when someone is already assigned.
    await this.page.getByRole('button', { name: /^(Bevestigen|Bijwerken)$/ }).filter({ visible: true }).click();
    await assigned;
  }

  /** Waits for a successful API response; fails with the status otherwise. */
  private async waitFor(method: string, url: RegExp): Promise<Response> {
    const response = await this.page.waitForResponse((r) => r.request().method() === method && url.test(r.url()));
    expect(response.status(), `${method} ${response.url()}`).toBeLessThan(400);
    return response;
  }
}
