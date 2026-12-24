<p align="center">
  <img src="docs/icon.png" width="112" alt="Better GovJobs: Search &amp; Changes (Unofficial) App-Symbol">
</p>

<h1 align="center">Better GovJobs: Search &amp; Changes (Unofficial)</h1>

<p align="center">
  <b>Auf einen Blick sehen, welche öffentlichen Stellenangebote in Luxemburg neu, geändert oder verschwunden sind.</b><br>
  Änderungserkennung · Favoriten · Lokale Suche & Filter · TXT/PDF-Export · 11 Sprachen
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 6.0" src="https://img.shields.io/badge/Version-6.0-success"></a>
  <img alt="Internet: govjobs.public.lu only" src="https://img.shields.io/badge/Internet-govjobs.public.lu%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <a href="README.fr.md">Français</a> ·
  <b>Deutsch</b> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Eine unabhängige Android-App für **govjobs.public.lu**, das luxemburgische Portal für Stellen im öffentlichen Dienst. Sie liest alle Angebote, speichert sie auf dem Handy und vergleicht jeden Scan mit dem letzten vollständigen – so siehst du nur, was neu, geändert, wieder erschienen oder verschwunden ist. In der App heißt sie **GovJobs (Unofficial)**.

**Download:** Die APK liegt auf der [Releases-Seite](../../releases/latest). Benötigt Android 8.0 oder neuer.

## Bildschirmfotos

<p align="center">
  <img src="docs/screenshots/de/1-home.png" width="200" alt="Startseite">
  <img src="docs/screenshots/de/2-jobs.png" width="200" alt="Liste der neuen Stellen">
  <img src="docs/screenshots/de/3-favorites.png" width="200" alt="Favoriten">
  <img src="docs/screenshots/de/4-detail.png" width="200" alt="Stellendetails">
</p>

<p align="center"><sub>Bildschirmfotos mit erfundenen Beispieldaten.</sub></p>

## Funktionen

- **Verlässlicher Vergleich** – Stellen werden an ihren GovJobs-Referenznummern und einem Inhalts-Hash erkannt. Ein fehlgeschlagener oder unvollständiger Scan verändert nie deine Daten, und eine geänderte Website-Struktur wird gemeldet, statt alle Stellen als verschwunden anzuzeigen.
- **Reiter** Neu · Geändert · Wieder erschienen · Verschwunden · Alle aktuellen, dazu eine lokale, akzentunabhängige Suche.
- **Favoriten** – ein Tipp auf den Stern sammelt eine Stelle in einer eigenen Liste mit eigener Suche, eigenen Filtern, eigener Sortierung und Export. Favoriten bleiben dort, auch wenn die Stelle auf GovJobs verschwunden ist.
- **Filter**, die bleiben, bis du sie änderst: Laufbahn-/Gehaltsgruppe, Voll- oder Teilzeit, Abschlussniveau, **Fachrichtung des Abschlussdiploms** (aus der Detailseite abgeleitet), Ministerium, Verwaltung oder Gemeinde, Kategorie, Status, Vertragsart, Nationalität, Region.
- **Stellendetails** mit allen Feldern und Abschnitten der Detailseite, Gesehen-Markierung und Knopf zum Öffnen auf GovJobs.
- **Export** der angezeigten Liste als TXT oder PDF, kompakt oder mit allen Details.
- **Fortschrittsleiste** mit Prozent, vergangener Zeit und Restzeit; ein Scan lässt sich jederzeit abbrechen.
- **Arbeitet im Hintergrund**: Ein Scan läuft weiter, wenn du die App verlässt, und ein optionaler täglicher Scan meldet neue Stellen (innerhalb der 6-Stunden-Grenze von Android).
- **11 Sprachen**: Englisch, Deutsch, Mandarin, Hindi, Spanisch, Französisch, Arabisch, Bengali, Portugiesisch, Russisch, Urdu – Auswahl beim ersten Start.
- **Debug-Protokoll** als .txt-Datei (Menü ⋮), Knöpfe **Eingaben zurücksetzen** und **Beenden** in der oberen Leiste.

## So funktioniert es

Die App lädt die Ergebnisseiten von govjobs.public.lu direkt per HTTPS, nacheinander mit höflicher Pause, und prüft, ob die Zahl der Stellen mit der Angabe von GovJobs übereinstimmt. Detailseiten werden nur für neue, wieder erschienene und geänderte Stellen geladen. „Neu entdeckt“ ist der Zeitpunkt, an dem die App eine Stelle zum ersten Mal gesehen hat – nicht das offizielle Veröffentlichungsdatum. GovJobs-Feldnamen wie *Ministère* oder *Niveau d'études* bleiben französisch wie auf der Website.

## Datenschutz

Kein Konto, kein Tracking, keine Werbung, keine Cloud. Die App spricht nur mit govjobs.public.lu; alle Stellen, Verlauf, Protokolle und Einstellungen bleiben auf deinem Gerät.

## Berechtigungen

Internet und Netzwerkstatus (GovJobs laden), Benachrichtigungen (Fortschritt und neue Stellen), Vordergrunddienst und Wakelock (Scan im Hintergrund).

## Aus dem Quellcode bauen

Benötigt JDK 17+ und das Android SDK (Platform 36, Build-Tools 36.0.0). Signieren ist optional: einen Keystore und `github-signing.properties` (Schlüssel `storeFile`, `storePassword`, `keyAlias`, `keyPassword`) in einen Ordner `signing/` legen; ohne ihn bleibt die Release-APK unsigniert.

```
./gradlew assembleGithubRelease      # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest
```

## Lizenz

[Apache License 2.0](LICENSE).

## Haftungsausschluss

Dies ist ein inoffizielles Projekt. Es ist nicht mit GovJobs, dem Centre de gestion du personnel et de l'organisation de l'État oder dem luxemburgischen Staat verbunden und verwendet keine GovJobs-Logos oder offiziellen Gestaltungselemente. Prüfe vor einer Bewerbung immer das offizielle Angebot auf govjobs.public.lu.
