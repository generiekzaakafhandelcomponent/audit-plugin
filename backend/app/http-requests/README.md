# HTTP-requests: elke audit-actie afvuren

IntelliJ HTTP Client-requests die de REST API van de voorbeeldapplicatie aansturen zoals de frontend dat doet, zodat
elke actie uit [Wat wordt vastgelegd](../../../documentation/plugin.md#wat-wordt-vastgelegd) minstens één keer wordt
verstuurd.

## Gebruik

1. Start de voorbeeldapplicatie (`./gradlew :backend:app:composeUp`, daarna `:backend:app:bootRun`) en voeg een
   **Audit**-pluginconfiguratie toe.
2. Kies de omgeving `dev` (`http-client.env.json`).
3. Voer de bestanden op volgorde uit met **Run all requests in file**. `01-start-case.http` start een nieuw dossier en
   slaat de id's ervan (`documentId`, `processInstanceId`, gebruikers-id's) op als globale variabelen; de andere
   bestanden gebruiken die. Elk bestand haalt eerst zijn eigen token op: tokens zijn 5 minuten geldig.

Voer `01` opnieuw uit voor een nieuw dossier. `05-inspection.http` moet vóór `06-tasks.http` draaien: het afronden van
de tweede taak beëindigt het proces, en de variabele-requests hebben een lopend proces nodig.

| Bestand | Acties |
|---|---|
| `01-start-case.http` | `formulier.ingediend`, `api.geraadpleegd`, `taaklijst.bekeken` |
| `02-lists.http` | `zaaklijst.bekeken` (3 routes), `taaklijst.bekeken` (2 routes) |
| `03-dossier.http` | `dossier.geopend`, `tab.geopend` (6 routes), `notitie.toegevoegd`, `api.gewijzigd`, `document.geopend` (3 routes) |
| `04-case-assignment.http` | `dossier.toewijzing.gewijzigd` (toewijzen, batch, toewijzing opheffen), `toegewezen_aan` bij `dossier.geopend` / `tab.geopend` |
| `05-inspection.http` | `inspectie.geopend`, `inspectie.tab.geopend`, `inspectie.onderdeel.bekeken`, `inspectie.document.gewijzigd`, `inspectie.variabele.*`, `inspectie.logs.gezocht` |
| `06-tasks.http` | `taak.geopend` (3 routes), `taak.toewijzing.gewijzigd` (toewijzen, toewijzing opheffen, batch), `taak.afgerond` (formulier met `uitkomst`, `/complete`) |
| `07-other.http` | `applicatielog.gezocht`, `api.geraadpleegd`, `dossier.geopend` door een andere actor, geweigerde inspectie-requests |

## Requests die bewust falen

Het voorbeelddossier heeft geen zaak, geen case definition group en geen view-model-formulieren. Deze requests falen,
en het event wordt toch verstuurd, gemarkeerd als mislukt: de zoekopdracht naar de case definition group (404), het
tabblad documenten en de preview/downloads van documenten (500/403), `zgw/zaakobject/resolve` zonder zaakobject (400)
en het view model van de taak (404). De tussentijdse submission geeft 404 ("nog geen concept"), wat als geslaagd telt.

## Niet gedekt

Het voorbeelddossier heeft geen form flow, URL- of external-plugin-taakformulieren, external-plugin-tabbladen of
bouwblokken. Er zijn dus geen requests voor de form-flow-routes, `process-link/url`,
`external-plugin-task-form/submission`, `external-plugin-tab`, `form/view-model/submit/user-task` of een
bouwblokdocument.
