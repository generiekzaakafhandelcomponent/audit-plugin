# HTTP requests: fire every audit action

IntelliJ HTTP Client requests that drive the example application's REST API like the frontend does, so that every
action in [What is recorded](../../../documentation/plugin.md#what-is-recorded) is sent at least once.

## Use

1. Start the example application (`./gradlew :backend:app:composeUp`, then `:backend:app:bootRun`) and add an
   **Audit** plugin configuration.
2. Select the `dev` environment (`http-client.env.json`).
3. Run the files in order with **Run all requests in file**. `01-start-case.http` starts a new case and stores its ids
   (`documentId`, `processInstanceId`, user ids) as global variables; the other files use them. Every file fetches its
   own token first: tokens live 5 minutes.

Run `01` again for a fresh case. `05-inspection.http` must run before `06-tasks.http`: completing the second task ends
the process, and the variable requests need a running process.

| File | Actions |
|---|---|
| `01-start-case.http` | `formulier.ingediend`, `api.geraadpleegd`, `taaklijst.bekeken` |
| `02-lists.http` | `zaaklijst.bekeken` (3 routes), `taaklijst.bekeken` (2 routes) |
| `03-dossier.http` | `dossier.geopend`, `tab.geopend` (6 routes), `notitie.toegevoegd`, `api.gewijzigd`, `document.geopend` (3 routes) |
| `04-case-assignment.http` | `dossier.toewijzing.gewijzigd` (assign, batch, unassign), `toegewezen_aan` on `dossier.geopend` / `tab.geopend` |
| `05-inspection.http` | `inspectie.geopend`, `inspectie.tab.geopend`, `inspectie.onderdeel.bekeken`, `inspectie.document.gewijzigd`, `inspectie.variabele.*`, `inspectie.logs.gezocht` |
| `06-tasks.http` | `taak.geopend` (3 routes), `taak.toewijzing.gewijzigd` (assign, unassign, batch), `taak.afgerond` (form with `uitkomst`, `/complete`) |
| `07-other.http` | `applicatielog.gezocht`, `api.geraadpleegd`, `dossier.geopend` by another actor, denied inspection requests |

## Requests that fail on purpose

The example case has no zaak, no case definition group and no view-model forms. These requests fail, and the event is
still sent, marked as failed: the case-definition-group search (404), the documents tab and the document
preview/downloads (500/403), `zgw/zaakobject/resolve` without a zaakobject (400) and the task view model (404). The
intermediate submission returns 404 ("no draft yet"), which counts as success.

## Not covered

The example case has no form flow, URL or external-plugin task forms, external-plugin tabs or building blocks. So
there are no requests for the form-flow routes, `process-link/url`, `external-plugin-task-form/submission`,
`external-plugin-tab`, `form/view-model/submit/user-task` or a building-block document.
