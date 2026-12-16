# Caisse VLM

Android app to keep the association's cash book (the "Caisse" Excel / Google sheet): income and
expenses, running balance, classifications, activities and yearly report — shared between the
committee's phones through a Google Sheet, and usable offline.

- **Accueil**: cash balance, this month / this year, latest movements, lines still to classify.
- **Journal**: every movement with the balance after it (like the sheet's "Solde" column), search
  by label or amount, filters by type, year, classification, activity.
- **Bilan**: per year — opening and closing balance, income and expenses by classification, by
  activity, by month, and all years side by side (what the "Recap" tab did by hand).
- **Réglages**: shared sheet connection (QR code), phone name, classifications, activities, language
  (Malagasy / Français / English).

Amounts are whole Ariary. A "Report" movement is the balance carried over from previous books.

## Build

Kotlin, Jetpack Compose, Room, WorkManager. Open the folder in Android Studio, or:

```
JAVA_HOME=/snap/android-studio/256/jbr ./gradlew testDebugUnitTest assembleDebug
```

Optional, in `local.properties` (not in git): `caisse.syncUrl` and `caisse.syncSecret` build the
sheet connection into the app, so new installs connect without scanning.

## Shared sheet

See [google-sheets/README.md](google-sheets/README.md): convert the file to Google Sheets, paste
`Code.gs`, deploy it as a web app, import the old cash book, scan the QR code with each phone.

Sync model: the phone's database is the working copy; changes are queued and sent when online; the
most recent version of a row wins; each change is stamped with the phone's name (sheet tab
`journal`).
