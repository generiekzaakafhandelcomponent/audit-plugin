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
import { ensureAuditPluginActive } from './support/api';
import { config as env } from './support/config';
import { withViewerDatabase } from './support/viewer';

/** Fails fast, with what to start, when a part of the chain is missing. */
export default async function globalSetup(): Promise<void> {
  const problems: string[] = [];
  const check = async (what: string, hint: string, probe: () => Promise<boolean>) => {
    try {
      if (!(await probe())) problems.push(`${what}: ${hint}`);
    } catch {
      problems.push(`${what}: ${hint}`);
    }
  };
  const up = (url: string, init?: RequestInit) => async () => (await fetch(url, init)).ok;
  const compose = 'cd backend/app && docker compose -p gzac-docker-compose --profile audit-viewer up -d';

  await check('GZAC frontend', `start it: cd frontend && npm start (${env.gzacUrl})`, up(env.gzacUrl));
  await check('GZAC backend', 'start it with the outbox profile: SPRING_PROFILES_ACTIVE=dev,outbox ./gradlew :backend:app:bootRun',
    async () => (await fetch(`${env.apiUrl}/v1/ping`)).status < 500);
  await check('Audit log viewer', compose, async () => {
    const health = (await (await fetch(env.viewerHealthUrl)).json()) as { status: string };
    return health.status === 'UP';
  });
  await check('Audit log viewer database', compose, () => withViewerDatabase(async (db) => (await db.query('select 1')).rowCount === 1));
  await check(`Bridge consuming queue ${env.auditQueue}`, `${compose} (service audit-bridge)`, async () => {
    const response = await fetch(`${env.rabbitManagementUrl}/api/queues/%2F/${env.auditQueue}`, {
      headers: { Authorization: `Basic ${Buffer.from('guest:guest').toString('base64')}` },
    });
    return response.ok && ((await response.json()) as { consumers: number }).consumers > 0;
  });
  if (problems.length) {
    throw new Error(`The test stack is not complete:\n- ${problems.join('\n- ')}\nSee e2e/README.md.`);
  }
  await ensureAuditPluginActive();
}
