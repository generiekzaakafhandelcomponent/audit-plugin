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
import { config as env } from './config';

/** Access token through the console client's password grant (local Keycloak only). */
export async function token(username: string): Promise<string> {
  const response = await fetch(`${env.keycloakRealmUrl}/protocol/openid-connect/token`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
    body: new URLSearchParams({ grant_type: 'password', client_id: env.keycloakClientId, username, password: username }),
  });
  if (!response.ok) throw new Error(`Keycloak token for ${username}: HTTP ${response.status}`);
  return ((await response.json()) as { access_token: string }).access_token;
}

export async function api<T>(method: string, path: string, accessToken: string, body?: unknown): Promise<T> {
  const response = await fetch(`${env.apiUrl}${path}`, {
    method,
    headers: { Authorization: `Bearer ${accessToken}`, ...(body === undefined ? {} : { 'Content-Type': 'application/json' }) },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) throw new Error(`${method} ${path}: HTTP ${response.status}`);
  const text = await response.text();
  return (text ? JSON.parse(text) : undefined) as T;
}

interface PluginConfiguration {
  id: string;
  title: string;
  properties: { active?: boolean };
  pluginDefinition: { key: string };
}

/** Makes sure there is exactly one active Audit plugin configuration. */
export async function ensureAuditPluginActive(): Promise<void> {
  const admin = await token('admin');
  const configurations = await api<PluginConfiguration[]>('GET', '/v1/plugin/configuration', admin);
  const audit = configurations.find((c) => c.pluginDefinition.key === 'audit');
  if (!audit) {
    await api('POST', '/v1/plugin/configuration', admin, { definitionKey: 'audit', title: 'Audit', properties: { active: true } });
  } else if (audit.properties.active !== true) {
    await api('PUT', `/v1/plugin/configuration/${audit.id}`, admin, { title: audit.title, properties: { ...audit.properties, active: true } });
  }
}

interface TaskPage {
  content: Array<{ id: string; businessKey: string; taskDefinitionKey: string; processInstanceId: string }>;
}

/** The open task of a case, by task definition key. */
export async function findTask(documentId: string, taskDefinitionKey: string): Promise<TaskPage['content'][number]> {
  const admin = await token('admin');
  const page = await api<TaskPage>('POST', '/v3/task?page=0&size=200&filter=ALL', admin, {});
  const task = page.content.find((t) => t.businessKey === documentId && t.taskDefinitionKey === taskDefinitionKey);
  if (!task) throw new Error(`No open task ${taskDefinitionKey} for case ${documentId}`);
  return task;
}
