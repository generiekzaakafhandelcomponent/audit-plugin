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
import { expect, test } from '@playwright/test';
import { findTask } from '../support/api';
import { config, users } from '../support/config';
import { classify } from '../support/contract';
import { Gzac } from '../support/gzac';
import { AuditPayload, StoredEvent, openViewerForCase, rejectedSince, waitForEvents } from '../support/viewer';

/**
 * Works one example case in the GZAC frontend as admin and checks what reaches the audit log viewer:
 * the expected actions with their values, the Auditlog-event fields on every event, and no free text.
 */
test.describe.serial('audit events of a case worked in GZAC', () => {
  const since = new Date(Date.now() - 1_000);
  const run = `e2e-${Date.now().toString(36)}`;
  const toelichting = `Vrije tekst ${run} die niet in het auditlog mag`;
  const note = `Notitie ${run} met een BSN 123456782`;
  let documentId = '';
  let events: StoredEvent[] = [];

  const ofCase = (p: AuditPayload) => p.object?.id === documentId;
  const find = (action: string, extra: (p: AuditPayload) => boolean = () => true) =>
    events.map((e) => e.payload).filter((p) => p.action === action && extra(p));

  test('work a case in the GZAC frontend', async ({ page }) => {
    const gzac = new Gzac(page);
    await gzac.login(users.admin.username);

    await test.step('start a case with the start form', async () => {
      documentId = await gzac.startCase(`Audit ${run}`);
      test.info().annotations.push({ type: 'case', description: documentId });
    });
    await test.step('open the tabs Gegevens and Notes, add a note', async () => {
      await gzac.openTab('Gegevens', /\/api\/v1\/process-link\/form-definition\/gegevens\?documentId=/);
      await gzac.openTab('Notes', new RegExp(`/api/v1/document/${documentId}/note`));
      await gzac.addNote(note);
    });
    await test.step('assign the case to a colleague, then open it again', async () => {
      await gzac.assignCase(users.developer.name);
      await gzac.openCase(documentId);
      await gzac.openTab('Audit', new RegExp(`/api/v1/process-document/instance/document/${documentId}/audit`));
    });
    await test.step('pick up the task from the task list and complete it', async () => {
      const task = await findTask(documentId, 'beoordelen-aanvraag');
      await gzac.openTaskFromTaskList(task.id);
      await gzac.assignOpenTask(`${users.admin.name} (mij)`);
      await gzac.completeBeoordelenAanvraag('Toekennen', toelichting);
    });
  });

  test('the viewer has the expected events with their values', async () => {
    test.skip(!documentId, 'no case was started');
    events = await waitForEvents(
      { since, documentId },
      (all) => all.some((p) => p.action === 'taak.afgerond' && p.object?.id === documentId) &&
        all.some((p) => p.action === 'tab.geopend' && p.tab === 'audit' && p.object?.id === documentId),
      `taak.afgerond and tab.geopend (audit) for case ${documentId}`,
    );
    // Events without the case id in them (start form, lists) by the same actor in the same period.
    const byActor = await waitForEvents({ since, actor: users.admin.email }, (all) => all.some((p) => p.action === 'formulier.ingediend'), 'formulier.ingediend');
    events = [...new Map([...events, ...byActor].map((e) => [e.eventId, e])).values()];

    const admin = users.admin;
    const object = { type: 'zaak', id: documentId, case_definition: config.caseDefinition };
    const expectOne = (action: string, fields: Record<string, unknown>, where: (p: AuditPayload) => boolean = ofCase) =>
      expect(find(action, where), `${action} ${JSON.stringify(fields)}`).toContainEqual(expect.objectContaining(fields));

    expectOne('formulier.ingediend', { actor: admin.email, result: 'success', formulier: 'start-form-example' }, () => true);
    expectOne('zaaklijst.bekeken', { actor: admin.email, result: 'success', case_definition: config.caseDefinition, pagina: 1 }, () => true);
    expectOne('dossier.geopend', { actor: admin.email, result: 'success', object });
    expectOne('tab.geopend', { object, tab: 'summary', tab_label: 'Summary' });
    expectOne('tab.geopend', { object, tab: 'gegevens', tab_label: 'Gegevens' });
    expectOne('tab.geopend', { object, tab: 'notes', tab_label: 'Notes' });
    expectOne('notitie.toegevoegd', { actor: admin.email, result: 'success', object, tab: 'notes' });
    expectOne('dossier.toewijzing.gewijzigd', { object, toewijzing: { van: null, naar: users.developer.username } });
    // After the assignment the case belongs to a colleague: opening it is a signal (toegewezen_aan).
    expectOne('dossier.geopend', { object, toegewezen_aan: users.developer.username });
    expectOne('tab.geopend', { object, tab: 'audit', tab_label: 'Audit', toegewezen_aan: users.developer.username });
    expectOne('taaklijst.bekeken', { actor: admin.email, result: 'success', filter: expect.objectContaining({ assigneeFilter: 'ALL' }) }, () => true);
    expectOne('taak.geopend', { object, task: 'Beoordelen aanvraag', formulier: 'beoordelen-aanvraag' });
    expectOne('taak.toewijzing.gewijzigd', { object, task: 'Beoordelen aanvraag', toewijzing: { van: users.developer.username, naar: admin.username } });
    expectOne('taak.afgerond', { actor: admin.email, result: 'success', object, task: 'Beoordelen aanvraag', uitkomst: { Besluit: 'Toekennen' } });

    for (const p of find('dossier.geopend').concat(find('taak.afgerond'))) {
      expect(p.roles, 'roles of the actor').toEqual(expect.arrayContaining(['ROLE_ADMIN', 'ROLE_USER']));
      expect(p.client?.ip, 'client.ip').toBeTruthy();
      expect(p.client?.user_agent, 'client.user_agent').toContain('Mozilla');
    }
  });

  test('every event has the Auditlog-event fields', async () => {
    test.skip(!events.length, 'no events read');
    const unknown: string[] = [];
    const known = new Map<string, number>();
    for (const { eventId, payload } of events) {
      const issues = classify(payload);
      issues.known.forEach((k) => known.set(`${payload.action} ${k}`, (known.get(`${payload.action} ${k}`) ?? 0) + 1));
      if (issues.unknown.length) unknown.push(`${payload.action} (${eventId}): ${issues.unknown.join(', ')}`);
    }
    const summary = [...known.entries()].map(([k, n]) => `${k} (${n})`).sort();
    test.info().annotations.push({ type: 'known deviations', description: summary.join('; ') || 'none' });
    console.log(`${events.length} events checked; known deviations:\n  ${summary.join('\n  ') || 'none'}`);
    expect(unknown, 'deviations from Auditlog-event.pdf that are not in KNOWN_DEVIATIONS').toEqual([]);
  });

  test('no free text and no rejected records', async () => {
    test.skip(!events.length, 'no events read');
    const text = JSON.stringify(events.map((e) => e.payload));
    expect(text, 'task explanation (free text)').not.toContain(toelichting);
    expect(text, 'note content').not.toContain(note);
    expect(text, 'BSN').not.toContain('123456782');
    expect(await rejectedSince(since), 'records the viewer rejected').toEqual([]);
  });

  test('an auditor sees the case in the viewer', async ({ page }) => {
    test.skip(!documentId, 'no case was started');
    await openViewerForCase(page, users.auditor.username, documentId);
    const rows = page.locator('[data-test-id="regel-rij"]');
    await expect(rows.filter({ hasText: 'Dossier geopend' }).first()).toBeVisible();
    await expect(rows.filter({ hasText: 'Tabblad Gegevens geopend' }).first()).toBeVisible();
    await expect(rows.filter({ hasText: 'Beoordelen aanvraag' }).first()).toBeVisible();
    await rows.filter({ hasText: 'Dossier geopend' }).first().locator('[data-test-id="regel-link"]').click();
    await expect(page.getByText(documentId).first()).toBeVisible();
  });
});
