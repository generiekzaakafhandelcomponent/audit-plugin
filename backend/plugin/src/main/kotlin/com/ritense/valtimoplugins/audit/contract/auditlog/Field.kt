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

package com.ritense.valtimoplugins.audit.contract.auditlog

/** Field names of the Auditlog-event contract. */
object Field {
    const val TIME = "time"
    const val SOURCE = "source"
    const val ACTION = "action"
    const val RESULT = "result"
    const val REASON = "reden"
    const val DETAIL = "detail"
    const val ROUTE = "route"
    const val PATH_VARIABLES = "path_variables"
    const val LABEL = "label"
    const val CLIENT = "client"
    const val TRACE_ID = "trace_id"
    const val OBJECT = "object"
    const val ENRICHMENT = "enrichment"
    const val TAB = "tab"
    const val TAB_LABEL = "tab_label"
    const val TOEGEWEZEN_AAN = "toegewezen_aan"
    const val TASK = "task"
    const val FORMULIER = "formulier"
    const val UITKOMST = "uitkomst"
    const val TOEWIJZING = "toewijzing"
    const val TEAM = "team"
    const val FILTER = "filter"
    const val PAGINA = "pagina"
    const val AANTAL_RESULTATEN = "aantal_resultaten"
    const val GETOONDE_DOCUMENTEN = "getoonde_documenten"
    const val CASE_DEFINITION = "case_definition"
    const val CASE_DEFINITION_GROUP = "case_definition_group"
    const val DOCUMENTEN = "documenten"
    const val TAKEN = "taken"
    const val AANTAL = "aantal"
    const val INSPECTIE_TAB = "inspectie_tab"
    const val ONDERDEEL = "onderdeel"
    const val LOG_FILTER = "log_filter"
    const val GEWIJZIGDE_PADEN = "gewijzigde_paden"
    const val VERSIE = "versie"
    const val VARIABELE = "variabele"
    const val DOCUMENT_ID = "document_id"
    const val DOCUMENT_BESTANDSNAAM = "document_bestandsnaam"
}
