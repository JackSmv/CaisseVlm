# Caisse VLM — Google Sheet setup

The app works offline; this Apps Script turns the association's Google Sheet into the shared
copy of the cash book that every committee phone syncs with.

## 1. Put the cash book in Google Sheets

The current file is an Excel file stored in Drive. Open it, then **File › Save as Google Sheets**.
Work in that new Google Sheets copy from now on (the old tabs "Caisse 31déc2023", "Caisse triée"
and "Recap" stay as they are).

Check **File › Settings › Time zone** = (GMT+03:00) Antananarivo.

## 2. Install the script

1. **Extensions › Apps Script**, replace the content of `Code.gs` with the [Code.gs](Code.gs) of this
   folder, save.
2. **Deploy › New deployment › Web app**: "Execute as: **Me**", "Who has access: **Anyone**".
   Authorize when Google asks. Copy the URL ending in `/exec`.
3. Reload the sheet: a **Caisse VLM** menu appears.

## 3. Import the old cash book (once)

**Caisse VLM › Importer l'ancien journal**: copies every line of the chronological tab ("Caisse …")
into the app's `mouvements` tab, with the classifications found in "Caisse triée", and the balance
carried over ("Solde au 31/12/2022"). It reports the final balance (it must equal the old sheet's)
and the dates that look like typos. Running it again adds nothing.

## 4. Connect the phones

**Caisse VLM › Connecter un téléphone**: creates the tabs and a secret key, then shows a QR code.
In the app: **Réglages › Feuille Google partagée › Scanner le QR code**. A connected phone can
then show the same QR code to the others (**Partager**).

## Tabs written by the script

| Tab | Content |
| --- | --- |
| `mouvements` | date, libelle, type (IN / OUT / OPENING), entree, sortie, classification, activite… |
| `classifications` | nom, type (IN / OUT / BOTH), ordre |
| `activites` | nom, date, cloturee |
| `simulations` | planned budgets of activities: nom, activite, entrees, depenses, gain (totals of the lines). Shared between phones, **never part of the cash book** |
| `simulation_lignes` | each planned income (IN) or expense (OUT) of a simulation: simulation, libelle, prix_unitaire, quantite, total |
| `journal` | who changed what, when (one line per change) |

Each row also has `supprime`, `maj_ms`, `modifie_le`, `appareil` (phone name), `appareil_id`, `rev`.
Column names are the data contract with the app: do not rename them. Edit the data from the app
(changes made by hand in these tabs are not sent to the phones).

When `Code.gs` changes: paste it again (needed once to share the simulations: until then the app keeps them queued and says so in Settings), then **Deploy › Manage deployments › Edit › New version**
(the URL stays the same).

## Tests (no Google account needed)

```
cd google-sheets/test
node test.js          # script tests
node server.js 8787 k # local server; on the phone: adb reverse tcp:8787 tcp:8787
```
