# Audit plugin

De Audit plugin legt vast wat gebruikers in GZAC doen. Elke keer dat een gebruiker een dossier opent, een taak
afrondt, een toewijzing wijzigt of een dossier inspecteert, wordt er een audit-event geschreven. De events gaan naar
het auditlog, waar een auditor ze kan opzoeken.

## De plugin aanzetten

1. Log in als beheerder.
2. Ga naar **Admin → Plugins** en klik op **Add configuration**.
3. Kies **Audit**.
4. Vul een naam voor de configuratie in, bijvoorbeeld `Audit`.
5. Zorg dat **Active** op **On** staat en klik op **Save**.

Er kan maar één Audit-configuratie zijn. Zet **Active** op **Off** en sla op om het vastleggen te stoppen.
Wijzigingen worden binnen 30 seconden actief.

Het configuratieformulier noemt een paar omgevingsvariabelen. Die worden ingesteld door wie GZAC host, niet in de
UI. Als ze ontbreken, worden events wel vastgelegd maar komen ze nooit in het auditlog aan: vraag je beheerder ze na
te kijken.

## Wat wordt vastgelegd

| Event | Wanneer |
|---|---|
| `zaaklijst.bekeken` | Een gebruiker opent of doorzoekt een dossierlijst |
| `taaklijst.bekeken` | Een gebruiker opent of doorzoekt een takenlijst |
| `dossier.geopend` | Een gebruiker opent een dossier |
| `tab.geopend` | Een gebruiker opent een tabblad van een dossier (widget-tab, formulier-tab, documenten, notities, audit, timers, ...) |
| `document.geopend` | Een gebruiker bekijkt of downloadt een document van een dossier |
| `taak.geopend` | Een gebruiker opent een taak |
| `taak.afgerond` | Een gebruiker rondt een taak af; bij keuzevelden wordt de gekozen optie vastgelegd, bijvoorbeeld "Afwijzen" |
| `formulier.ingediend` | Een gebruiker dient een startformulier in |
| `dossier.toewijzing.gewijzigd` | Een dossier wordt aan iemand anders toegewezen, of de toewijzing wordt opgeheven |
| `taak.toewijzing.gewijzigd` | Een taak wordt aan iemand anders toegewezen, of de toewijzing wordt opgeheven |
| `notitie.toegevoegd` | Een gebruiker voegt een notitie toe aan een dossier |
| `inspectie.geopend`, `inspectie.tab.geopend` | Een beheerder opent dossierinspectie, of een van de tabbladen daarvan |
| `inspectie.onderdeel.bekeken` | Een beheerder bekijkt een bouwblok, proces of ZGW-onderdeel in dossierinspectie |
| `inspectie.logs.gezocht` | Een beheerder doorzoekt de logs van een dossier in dossierinspectie |
| `inspectie.document.gewijzigd` | Een beheerder wijzigt een dossierdocument in dossierinspectie |
| `inspectie.variabele.toegevoegd`, `.gewijzigd`, `.verwijderd` | Een beheerder voegt een procesvariabele toe, wijzigt of verwijdert die in dossierinspectie |
| `applicatielog.gezocht` | Een beheerder doorzoekt de applicatielogs op het scherm **Logging** |
| `api.geraadpleegd`, `api.gewijzigd` | Al het andere dat een gebruiker bekijkt of wijzigt |

Bij elk event wordt vastgelegd wie het deed, wanneer, bij welk dossier, en of het gelukt is, geweigerd werd (geen
rechten) of mislukt is.

### Wat niet wordt vastgelegd

- Zoekopdrachten en formulierwaarden worden niet opgeslagen zoals ze zijn ingevoerd: vrije tekst wordt vervangen door
  `***`, en alleen vaste opties van keuzevelden blijven bewaard. Bij wijzigingen van documenten wordt vastgelegd welke
  velden zijn gewijzigd, niet de inhoud.
- Mislukte logins: die vinden plaats in Keycloak, vóór GZAC.
- Het openen van een custom tab, of het openen van een formuliertaak vanaf de dossierpagina: GZAC doet hiervoor geen
  request.

### Dubbele events

- Een taak openen vanuit de algemene takenlijst legt `taak.geopend` twee keer vast.
- Bladeren in of verversen van een tabblad legt `tab.geopend` opnieuw vast.
