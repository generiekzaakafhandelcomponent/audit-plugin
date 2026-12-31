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
import { AuditPayload } from './viewer';

/**
 * The Auditlog-event contract (Auditlog-event.pdf): base fields, object fields and the context fields per action.
 * `context` must be present, `optional` may be present; any other field is reported as `extra:<field>`.
 */
interface ActionSpec {
  object: boolean;
  context: string[];
  optional?: string[];
  results: string[];
}

const SUCCESS_DENIED = ['success', 'denied'];
const SUCCESS_DENIED_ERROR = ['success', 'denied', 'error'];

export const ACTIONS: Record<string, ActionSpec> = {
  'zaaklijst.bekeken': { object: false, context: ['filter', 'pagina', 'aantal_resultaten', 'getoonde_zaken'], results: SUCCESS_DENIED },
  'taaklijst.bekeken': { object: false, context: ['filter', 'pagina', 'aantal_resultaten', 'getoonde_zaken'], results: SUCCESS_DENIED },
  'dossier.geopend': { object: true, context: ['tab', 'tab_label'], optional: ['toegewezen_aan'], results: SUCCESS_DENIED },
  'tab.geopend': { object: true, context: ['tab', 'tab_label'], optional: ['toegewezen_aan'], results: SUCCESS_DENIED },
  'document.geopend': { object: true, context: ['tab', 'document_titel'], results: SUCCESS_DENIED_ERROR },
  'notitie.toegevoegd': { object: true, context: ['tab'], results: SUCCESS_DENIED_ERROR },
  'dossier.toewijzing.gewijzigd': { object: true, context: ['toewijzing'], results: SUCCESS_DENIED_ERROR },
  'taak.geopend': { object: true, context: ['task'], results: SUCCESS_DENIED },
  'taak.afgerond': { object: true, context: ['task'], optional: ['uitkomst'], results: SUCCESS_DENIED_ERROR },
  'taak.toewijzing.gewijzigd': { object: true, context: ['task', 'toewijzing'], results: SUCCESS_DENIED_ERROR },
  'inspectie.geopend': { object: true, context: ['inspectie_tab'], optional: ['aanleiding', 'toegewezen_aan'], results: SUCCESS_DENIED },
  'inspectie.tab.geopend': { object: true, context: ['inspectie_tab'], results: SUCCESS_DENIED_ERROR },
  'inspectie.onderdeel.bekeken': { object: true, context: ['inspectie_tab', 'onderdeel'], results: SUCCESS_DENIED_ERROR },
  'inspectie.logs.gezocht': { object: true, context: ['log_filter', 'aantal_resultaten'], results: SUCCESS_DENIED },
  'inspectie.document.gewijzigd': { object: true, context: ['onderdeel', 'gewijzigde_paden', 'versie'], optional: ['aanleiding'], results: SUCCESS_DENIED_ERROR },
  'inspectie.variabele.toegevoegd': { object: true, context: ['onderdeel', 'variabele'], optional: ['aanleiding'], results: SUCCESS_DENIED_ERROR },
  'inspectie.variabele.gewijzigd': { object: true, context: ['onderdeel', 'variabele'], optional: ['aanleiding'], results: SUCCESS_DENIED_ERROR },
  'inspectie.variabele.verwijderd': { object: true, context: ['onderdeel', 'variabele'], optional: ['aanleiding'], results: SUCCESS_DENIED_ERROR },
};

const BASE = ['time', 'actor', 'roles', 'client', 'source', 'action', 'result', 'trace_id'];
/** Added on the way to the viewer (bridge, viewer), not by the plugin. */
const TRANSPORT = ['event_id', 'schema_version', 'request_id'];
const INSPECTIE_TABS = ['document', 'processen', 'bouwblokken', 'logs', 'zgw', 'metadata'];

/**
 * Known deviations from Auditlog-event.pdf, each with its reason. They are accepted so the test stays green on
 * today's plugin, and reported in the test output. Remove an entry once the plugin follows the PDF.
 */
export const KNOWN_DEVIATIONS: Record<string, string> = {
  // Open (not decided): see the contract check of 31-12-2026.
  'missing:trace_id': 'open: the plugin leaves trace_id out without tracing; the PDF wants it always (null allowed)',
  'inspectie_tab=document-of-metadata': 'open: one request serves the document and metadata tabs',
  // Decided in plan-option-5 / the route table.
  'dossier.geopend missing:tab': 'decided: the first tab is its own tab.geopend; the viewer joins them',
  'dossier.geopend missing:tab_label': 'decided: see missing:tab',
  'missing:getoonde_zaken': 'decided: no zaaknummer source; getoonde_documenten instead',
  'extra:getoonde_documenten': 'decided: see missing:getoonde_zaken',
  'extra:case_definition': 'decided: TP 165259 wants the case type of every list query',
  'extra:formulier': 'decided: TP 165259 AC 6/7 want the form name',
  'taak.geopend extra:toegewezen_aan': 'decided: route table',
  'missing:document_titel': 'decided: decision 25, the title is only in the Documenten API',
  'extra:document_id': 'decided: decision 25',
  'extra:inspectie_tab': 'decided: route table',
  'inspectie.logs.gezocht extra:pagina': 'decided: route table',
  'extra:team': 'decided: route table (team.naar on assignments)',
};

const has = (o: unknown, key: string) => o !== null && typeof o === 'object' && Object.prototype.hasOwnProperty.call(o, key);

/** All deviations of one event from the PDF, as `issue` strings (`missing:x`, `extra:x`, ...). */
export function contractIssues(p: AuditPayload): string[] {
  const issues: string[] = [];
  BASE.filter((k) => !has(p, k)).forEach((k) => issues.push(`missing:${k}`));
  if (has(p, 'client')) {
    if (!p.client.ip) issues.push('missing:client.ip');
    if (!p.client.user_agent) issues.push('missing:client.user_agent');
  }
  if (has(p, 'roles') && !Array.isArray(p.roles)) issues.push('roles-not-a-list');
  if (p.source !== 'gzac') issues.push('source!=gzac');
  if (!/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(\.\d+)?Z$/.test(p.time ?? '')) issues.push('time-not-iso-utc');
  if (has(p, 'trace_id') && p.trace_id !== null && !/^[0-9a-f]{32}$/.test(p.trace_id)) issues.push('trace_id-format');
  if (!['success', 'denied', 'error'].includes(p.result)) issues.push(`result=${p.result}`);
  if (p.result === 'denied' && !p.reden) issues.push('missing:reden');
  if (p.result === 'error' && !p.detail) issues.push('missing:detail');

  const spec = ACTIONS[p.action];
  if (!spec) return [...issues, 'action-not-in-pdf'];
  if (spec.object) {
    if (!has(p, 'object')) issues.push('missing:object');
    else {
      if (p.object.type !== 'zaak') issues.push('object.type!=zaak');
      if (!p.object.id) issues.push('missing:object.id');
      if (!p.object.case_definition) issues.push('missing:object.case_definition');
    }
  } else if (has(p, 'object')) {
    issues.push('object-on-list-action');
  }
  spec.context.filter((k) => !has(p, k)).forEach((k) => issues.push(`missing:${k}`));
  if (!spec.results.includes(p.result)) issues.push(`result-${p.result}-not-allowed`);
  if (p.inspectie_tab && !INSPECTIE_TABS.includes(p.inspectie_tab)) issues.push(`inspectie_tab=${p.inspectie_tab}`);
  if (has(p, 'toewijzing') && (!has(p.toewijzing, 'van') || !has(p.toewijzing, 'naar'))) issues.push('toewijzing-incomplete');
  const allowed = new Set([...BASE, ...TRANSPORT, 'object', 'reden', 'detail', ...spec.context, ...(spec.optional ?? [])]);
  Object.keys(p).filter((k) => !allowed.has(k)).forEach((k) => issues.push(`extra:${k}`));
  return issues;
}

/** Splits the issues of one event into known (with reason) and unknown deviations. */
export function classify(p: AuditPayload): { known: string[]; unknown: string[] } {
  const known: string[] = [];
  const unknown: string[] = [];
  for (const issue of contractIssues(p)) {
    if (issue === 'action-not-in-pdf' && EXTRA_ACTIONS.includes(p.action)) {
      known.push(issue);
      continue;
    }
    const key = KNOWN_DEVIATIONS[`${p.action} ${issue}`] ? `${p.action} ${issue}` : issue;
    (KNOWN_DEVIATIONS[key] ? known : unknown).push(issue);
  }
  return { known, unknown };
}

/** Actions outside the PDF that the plugin sends on purpose (route table). */
export const EXTRA_ACTIONS = ['formulier.ingediend', 'applicatielog.gezocht', 'api.geraadpleegd', 'api.gewijzigd'];
