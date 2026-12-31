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

/** Local defaults match backend/app/docker-compose.yml (profile audit-viewer) and the example application. */
export const config = {
  gzacUrl: process.env.GZAC_URL ?? 'http://localhost:4200',
  apiUrl: process.env.GZAC_API_URL ?? 'http://localhost:8080/api',
  keycloakRealmUrl: process.env.KEYCLOAK_REALM_URL ?? 'http://localhost:8081/auth/realms/valtimo',
  keycloakClientId: process.env.KEYCLOAK_CLIENT_ID ?? 'valtimo-console',
  rabbitManagementUrl: process.env.RABBITMQ_MANAGEMENT_URL ?? 'http://localhost:15672',
  auditQueue: process.env.AUDIT_QUEUE ?? 'valtimo-audit',
  viewerUrl: process.env.VIEWER_URL ?? 'http://localhost:8097',
  viewerHealthUrl: process.env.VIEWER_HEALTH_URL ?? 'http://127.0.0.1:8098/actuator/health',
  // Read-only: the viewer's application role may only SELECT and INSERT.
  viewerDatabaseUrl: process.env.VIEWER_DATABASE_URL ?? 'postgres://auditlog_app:auditlog@localhost:54330/auditlog',
  caseDefinition: 'example',
  // Waiting for an event: outbox polling (2 s) + bridge + collector + viewer.
  eventTimeoutMs: Number(process.env.EVENT_TIMEOUT_MS ?? 60_000),
};

/** Keycloak test users of the example realm and the viewer setup (password = username). */
export const users = {
  admin: { username: 'admin', email: 'admin@example.com', name: 'Asha Miller' },
  developer: { username: 'developer', email: 'developer@example.com', name: 'Morgan Finch' },
  auditor: { username: 'auditor' },
};
