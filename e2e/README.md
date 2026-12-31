# End-to-end test: GZAC → audit plugin → audit log viewer

Een Playwright-suite die een dossier behandelt in de GZAC-frontend en daarna de audit-events controleert die in de
audit log viewer terechtkomen.

De events volgen dit pad: audit plugin → outbox (RabbitMQ `valtimo-audit`) → Redpanda Connect-bridge → OTel
collector → viewer. De suite leest de database van de viewer en controleert ook de UI van de viewer.

## Wat de suite doet

`tests/case-audit-events.spec.ts` voert deze tests op volgorde uit:

1. **Een dossier behandelen in de GZAC-frontend** (als `admin`):
   - start een `example`-dossier met het startformulier;
   - open de tabbladen Gegevens en Notes;
   - voeg een notitie toe met een BSN erin;
   - wijs het dossier toe aan `developer`;
   - open het dossier opnieuw en open het tabblad Audit;
   - pak de taak "Beoordelen aanvraag" op uit de takenlijst ("Alle taken"), wijs die aan jezelf toe en rond hem af.
2. **De viewer heeft de verwachte events met hun waarden.** Elke stap moet zijn event opleveren met de juiste waarden:
   `zaaklijst.bekeken`, `formulier.ingediend`, `dossier.geopend`, `tab.geopend`, `notitie.toegevoegd`,
   `dossier.toewijzing.gewijzigd`, `taaklijst.bekeken`, `taak.geopend`, `taak.toewijzing.gewijzigd` en
   `taak.afgerond`. De controles omvatten:
   - `object`, `task`, `formulier` en `uitkomst`;
   - `toewijzing` (`van`/`naar`);
   - `toegewezen_aan` bij een dossier dat van iemand anders is;
   - rollen, IP-adres van de client en user agent.
3. **Elk event heeft de velden uit Auditlog-event.** Elk opgeslagen event wordt gecontroleerd tegen de veldspecificatie
   in `support/contract.ts`, die is overgenomen uit het document Auditlog-event:
   - de verplichte basisvelden;
   - de contextvelden per actie;
   - `object` als de actie er een heeft;
   - de toegestane waarden van `result`.

   Afwijkingen in `KNOWN_DEVIATIONS` zijn bewust of bekend. Ze worden geprint en aan het rapport toegevoegd. Elke
   andere afwijking laat de test falen.
4. **Geen vrije tekst en geen afgewezen records.** De toelichting bij de taak, de tekst van de notitie en het BSN mogen
   in geen enkel event voorkomen, en de viewer mag geen record hebben afgewezen.
5. **Een auditor ziet het dossier in de viewer.** De test logt in als `auditor`, filtert op het dossier, controleert de
   rijen en opent er een.

Elke UI-actie wacht op zijn API-call en faalt bij een HTTP-fout. Een fout wijst daardoor naar de stap die misging, niet
naar een ontbrekend event verderop.

## Vereisten

Start deze vanuit de root van de repository:

```bash
# docker-stack plus de audit log viewer, bridge en collector (profiel audit-viewer)
(cd backend/app && docker compose -p gzac-docker-compose --profile audit-viewer up -d)

# backend met de outbox, zodat events naar RabbitMQ gaan (bootRun voert ook composeUp uit voor de basisstack)
SPRING_PROFILES_ACTIVE=dev,outbox ./gradlew :backend:app:bootRun

# frontend
cd frontend && npm start
```

De global setup controleert of de frontend, de backend, de viewer, de database van de viewer en de bridge (een
consumer op de queue `valtimo-audit`) draaien. Als er iets ontbreekt, meldt hij wat. De setup zorgt er ook voor dat de
configuratie van de audit plugin bestaat en actief is.

## Uitvoeren

Gebruik Node 22 of nieuwer.

```bash
cd e2e
npm install
npm run install:browsers   # eenmalig: Chromium van Playwright
npm test                   # of: npm run test:headed
npm run report             # HTML-rapport, met een trace en screenshot van fouten
```

De standaardwaarden wijzen naar de lokale setup: GZAC op `:4200`/`:8080`, Keycloak op `:8081`, de viewer op `:8097` en
de database daarvan op `:54330`. Elke standaardwaarde is te overschrijven met een omgevingsvariabele; zie
`support/config.ts`.

De suite start bij elke run een nieuw dossier en leest alleen events van na de start van de run, dus hij kan
herhaaldelijk tegen dezelfde stack draaien.

## Opbouw

| Bestand                    | Wat                                                                            |
|----------------------------|--------------------------------------------------------------------------------|
| `global-setup.ts`          | Controleert of de stack draait; activeert de configuratie van de audit plugin  |
| `support/gzac.ts`          | Pagina-acties in GZAC; elke actie wacht op zijn API-response                   |
| `support/api.ts`           | Keycloak-token, REST-calls, pluginconfiguratie, de taak vinden                 |
| `support/viewer.ts`        | Leest de database van de viewer; opent de viewer als gebruiker                 |
| `support/contract.ts`      | Veldspecificatie uit het document Auditlog-event, plus `KNOWN_DEVIATIONS`      |
| `support/config.ts`        | URL's en gebruikers                                                            |

## Opmerkingen over de Valtimo-frontend

- Een dossier toewijzen wijst ook de openstaande taak toe aan die gebruiker. De taak staat daardoor niet in "Niet
  toegewezen taken", en de toewijzing gaat van de behandelaar van het dossier naar jou.
- De takenlijst heeft geen dossierkolom. De test vindt de rij van de taak via de list-response die de tabel heeft
  getoond.
- De bevestigknop van de toewijzing heet "Bevestigen" bij een eerste toewijzing en "Bijwerken" als er al iemand is
  toegewezen.
