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
import { Page, expect } from '@playwright/test';
import { Client } from 'pg';
import { config } from './config';

/** An audit event as the viewer stored it: the event body plus the fields the bridge adds. */
export type AuditPayload = Record<string, any> & { action: string; result: string };

export interface StoredEvent {
  eventId: string;
  eventTime: Date;
  payload: AuditPayload;
}

export async function withViewerDatabase<T>(work: (db: Client) => Promise<T>): Promise<T> {
  const db = new Client({ connectionString: config.viewerDatabaseUrl });
  await db.connect();
  try {
    return await work(db);
  } finally {
    await db.end();
  }
}

/** Events from GZAC in the viewer since `since`, about the case `documentId` or by `actor`, oldest first. */
export async function storedEvents(filter: { since: Date; documentId?: string; actor?: string }): Promise<StoredEvent[]> {
  return withViewerDatabase(async (db) => {
    const result = await db.query(
      `select event_id, event_time, payload from audit_record
        where application = 'gzac' and event_time >= $1
          and (($2::text is not null and (object_id = $2 or payload::text like '%' || $2 || '%'))
               or ($3::text is not null and actor = $3))
        order by event_time, event_id`,
      [filter.since, filter.documentId ?? null, filter.actor ?? null],
    );
    return result.rows.map((row) => ({ eventId: row.event_id, eventTime: row.event_time, payload: row.payload }));
  });
}

/** Polls the viewer until `done` holds for the stored events, then returns them. */
export async function waitForEvents(
  filter: { since: Date; documentId?: string; actor?: string },
  done: (events: AuditPayload[]) => boolean,
  description: string,
): Promise<StoredEvent[]> {
  let events: StoredEvent[] = [];
  await expect
    .poll(async () => {
      events = await storedEvents(filter);
      return done(events.map((e) => e.payload));
    }, { message: `audit events in the viewer: ${description}`, timeout: config.eventTimeoutMs, intervals: [1_000, 2_000] })
    .toBe(true);
  return events;
}

export async function rejectedSince(since: Date): Promise<string[]> {
  return withViewerDatabase(async (db) =>
    (await db.query('select reason from audit_record_rejected where received_at >= $1', [since])).rows.map((r) => r.reason),
  );
}

/** Logs in to the viewer (Keycloak) and opens the list for one case. */
export async function openViewerForCase(page: Page, username: string, documentId: string): Promise<void> {
  await page.goto(`${config.viewerUrl}/`);
  await page.locator('#username').fill(username);
  await page.locator('#password').fill(username);
  await page.locator('#kc-login').click();
  await page.waitForURL(new RegExp(`^${config.viewerUrl}`));
  await page.goto(`${config.viewerUrl}/?dossier=${documentId}&periode=alles&grootte=100`);
}
