# End-to-end test: GZAC → audit plugin → audit log viewer

A Playwright suite that works a case in the GZAC frontend and then checks the audit events that end up in the
audit log viewer.

The events take this path: audit plugin → outbox (RabbitMQ `valtimo-audit`) → Redpanda Connect bridge → OTel
collector → viewer. The suite reads the viewer's database and also checks the viewer UI.

## What it does

`tests/case-audit-events.spec.ts` runs these tests in order:

1. **Work a case in the GZAC frontend** (as `admin`):
   - start an `example` case with the start form;
   - open the Gegevens and Notes tabs;
   - add a note that contains a BSN;
   - assign the case to `developer`;
   - reopen the case and open the Audit tab;
   - pick up the task "Beoordelen aanvraag" from the task list ("Alle taken"), assign it to yourself and complete it.
2. **The viewer has the expected events with their values.** Each step must produce its event with the right values:
   `zaaklijst.bekeken`, `formulier.ingediend`, `dossier.geopend`, `tab.geopend`, `notitie.toegevoegd`,
   `dossier.toewijzing.gewijzigd`, `taaklijst.bekeken`, `taak.geopend`, `taak.toewijzing.gewijzigd` and
   `taak.afgerond`. The checks include:
   - `object`, `task`, `formulier` and `uitkomst`;
   - `toewijzing` (`van`/`naar`);
   - `toegewezen_aan` on a case that belongs to someone else;
   - roles, client IP and user agent.
3. **Every event has the Auditlog-event fields.** Each stored event is checked against the field spec in
   `support/contract.ts`, which is taken from the Auditlog-event document:
   - the required base fields;
   - the per-action context fields;
   - `object` when the action has one;
   - the allowed `result` values.

   Deviations listed in `KNOWN_DEVIATIONS` are deliberate or known. They are printed and attached to the report.
   Any other deviation fails the test.
4. **No free text and no rejected records.** The task explanation, the note text and the BSN must not appear in any
   event, and the viewer must not have rejected any record.
5. **An auditor sees the case in the viewer.** The test logs in as `auditor`, filters on the case, checks the rows
   and opens one.

Every UI action waits for its API call and fails on an HTTP error. A failure therefore points at the step that broke,
not at a missing event later on.

## Prerequisites

Start these from the repository root:

```bash
# docker stack plus the audit log viewer, bridge and collector (profile audit-viewer)
(cd backend/app && docker compose -p gzac-docker-compose --profile audit-viewer up -d)

# backend with the outbox, so events go to RabbitMQ (bootRun also runs composeUp for the base stack)
SPRING_PROFILES_ACTIVE=dev,outbox ./gradlew :backend:app:bootRun

# frontend
cd frontend && npm start
```

The global setup checks that the frontend, the backend, the viewer, the viewer database and the bridge (a consumer on
the `valtimo-audit` queue) are up. If something is missing, it says what. The setup also makes sure the audit plugin
configuration exists and is active.

## Running

Use Node 22 or newer.

```bash
cd e2e
npm install
npm run install:browsers   # once: Playwright's Chromium
npm test                   # or: npm run test:headed
npm run report             # HTML report, with a trace and screenshot of failures
```

The defaults point at the local setup: GZAC on `:4200`/`:8080`, Keycloak on `:8081`, the viewer on `:8097` and its
database on `:54330`. Each default can be overridden with an environment variable; see `support/config.ts`.

The suite starts a new case on every run and only reads events from after the start of the run, so it can run
repeatedly against the same stack.

## Layout

| File                       | What                                                                   |
|----------------------------|------------------------------------------------------------------------|
| `global-setup.ts`          | Checks the stack is up; activates the audit plugin configuration       |
| `support/gzac.ts`          | GZAC page actions; each one waits for its API response                 |
| `support/api.ts`           | Keycloak token, REST calls, plugin configuration, finding the task     |
| `support/viewer.ts`        | Reads the viewer database; opens the viewer as a user                  |
| `support/contract.ts`      | Field spec from the Auditlog-event document, plus `KNOWN_DEVIATIONS`   |
| `support/config.ts`        | URLs and users                                                         |

## Notes on the Valtimo frontend

- Assigning a case also assigns its open task to that user. The task therefore isn't in "Niet toegewezen taken", and
  its assignment goes from the case assignee to you.
- The task list has no case column. The test finds the task's row from the list response the table rendered.
- The assignment control's confirm button reads "Bevestigen" for a first assignment and "Bijwerken" when someone is
  already assigned.
