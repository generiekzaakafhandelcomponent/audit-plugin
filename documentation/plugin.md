# Audit plugin

The Audit plugin records what users do in GZAC. Every time a user opens a case, completes a task, changes an
assignment or inspects a case, an audit event is written. The events go to the audit log, where an auditor can look
them up.

## Turning the plugin on

1. Log in as an administrator.
2. Go to **Admin → Plugins** and click **Add configuration**.
3. Choose **Audit**.
4. Enter a configuration name, e.g. `Audit`.
5. Make sure **Active** is set to **On** and click **Save**.

There can be only one Audit configuration. To stop recording, set **Active** to **Off** and save. Changes take effect
within 30 seconds.

The configuration form lists a few environment variables. These are set by whoever hosts GZAC, not in the UI. If
they are missing, events are recorded but never reach the audit log: ask your administrator to check them.

## What is recorded

| Event | When |
|---|---|
| `zaaklijst.bekeken` | A user opens or searches a case list |
| `taaklijst.bekeken` | A user opens or searches a task list |
| `dossier.geopend` | A user opens a case |
| `tab.geopend` | A user opens a tab of a case (widget tab, form tab, documents, notes, audit, timers, ...) |
| `document.geopend` | A user previews or downloads a document of a case |
| `taak.geopend` | A user opens a task |
| `taak.afgerond` | A user completes a task; for choice fields the chosen option is recorded, e.g. "Afwijzen" |
| `formulier.ingediend` | A user submits a start form |
| `dossier.toewijzing.gewijzigd` | A case is assigned to someone else, or unassigned |
| `taak.toewijzing.gewijzigd` | A task is assigned to someone else, or unassigned |
| `notitie.toegevoegd` | A user adds a note to a case |
| `inspectie.geopend`, `inspectie.tab.geopend` | An administrator opens case inspection, or one of its tabs |
| `inspectie.onderdeel.bekeken` | An administrator looks at a building block, process or ZGW section in case inspection |
| `inspectie.logs.gezocht` | An administrator searches the logs of a case in case inspection |
| `inspectie.document.gewijzigd` | An administrator edits a case document in case inspection |
| `inspectie.variabele.toegevoegd`, `.gewijzigd`, `.verwijderd` | An administrator adds, changes or removes a process variable in case inspection |
| `applicatielog.gezocht` | An administrator searches the application logs on the **Logging** screen |
| `api.geraadpleegd`, `api.gewijzigd` | Anything else a user views or changes |

Each event records who did it, when, on which case, and whether it succeeded, was denied (no permission) or failed.

### What is not recorded

- Searches and form values are not stored as typed: free text is replaced with `***`, and only fixed options of
  choice fields are kept. Document edits record which fields changed, not their content.
- Failed logins: those happen in Keycloak, before GZAC.
- Opening a custom tab, or opening a form task from the case page: GZAC makes no request for these.

### Duplicates

- Opening a task from the global task list records `taak.geopend` twice.
- Paging or refreshing a tab records `tab.geopend` again.
