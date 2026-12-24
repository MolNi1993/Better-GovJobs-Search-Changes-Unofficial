<p align="center">
  <img src="docs/icon.png" width="112" alt="Better GovJobs: Search &amp; Changes (Unofficial) icône de l'app">
</p>

<h1 align="center">Better GovJobs: Search &amp; Changes (Unofficial)</h1>

<p align="center">
  <b>Voyez d'un coup d'œil quelles offres d'emploi public au Luxembourg sont nouvelles, modifiées ou disparues.</b><br>
  Détection des changements · Favoris · Recherche et filtres locaux · Export TXT/PDF · 11 langues
</p>

<p align="center">
  <a href="LICENSE"><img alt="License: Apache-2.0" src="https://img.shields.io/badge/License-Apache--2.0-blue"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84">
  <a href="../../releases/latest"><img alt="Version 6.0" src="https://img.shields.io/badge/Version-6.0-success"></a>
  <img alt="Internet: govjobs.public.lu only" src="https://img.shields.io/badge/Internet-govjobs.public.lu%20only-lightgrey">
</p>

<p align="center">
  <a href="README.md">English</a> ·
  <b>Français</b> ·
  <a href="README.de.md">Deutsch</a> ·
  <a href="README.ru.md">Русский</a> ·
  <a href="README.zh.md">中文</a> ·
  <a href="README.hi.md">हिन्दी</a>
</p>

---

Une app Android indépendante pour **govjobs.public.lu**, le portail luxembourgeois des emplois publics. Elle lit toutes les offres, les conserve sur votre téléphone et compare chaque analyse avec la dernière analyse complète – vous ne regardez ainsi que ce qui est nouveau, modifié, réapparu ou disparu. Dans l'app, elle s'appelle **GovJobs (Unofficial)**.

**Téléchargement :** l'APK se trouve sur la [page des versions](../../releases/latest). Nécessite Android 8.0 ou plus récent.

## Captures d'écran

<p align="center">
  <img src="docs/screenshots/fr/1-home.png" width="200" alt="Écran d'accueil">
  <img src="docs/screenshots/fr/2-jobs.png" width="200" alt="Liste des nouvelles offres">
  <img src="docs/screenshots/fr/3-favorites.png" width="200" alt="Favoris">
  <img src="docs/screenshots/fr/4-detail.png" width="200" alt="Détails d'une offre">
</p>

<p align="center"><sub>Captures d'écran avec des données d'exemple inventées.</sub></p>

## Fonctionnalités

- **Comparaison fiable** – les offres sont reconnues par leurs numéros de référence GovJobs et une empreinte du contenu. Une analyse échouée ou incomplète ne modifie jamais vos données, et un changement de structure du site est signalé au lieu d'afficher toutes les offres comme disparues.
- **Onglets** Nouvelles · Modifiées · Réapparues · Disparues · Toutes les actuelles, et une recherche locale insensible aux accents.
- **Favoris** – touchez l'étoile d'une offre pour la retrouver dans une liste à part, avec sa propre recherche, ses filtres, son tri et son export. Les favoris y restent même après la disparition de l'offre sur GovJobs.
- **Filtres** conservés jusqu'à ce que vous les changiez : groupe de traitement/salaire, temps plein ou partiel, niveau d'études, **domaine d'études du diplôme** (déduit de la page de détail), ministère, administration ou commune, catégorie, statut, type de contrat, nationalité, région.
- **Détails** avec tous les champs et rubriques de la page de détail, un marquage « vue » et un bouton pour ouvrir l'offre sur GovJobs.
- **Export** de la liste affichée en TXT ou PDF, compact ou avec tous les détails.
- **Barre de progression** avec pourcentage, temps écoulé et temps restant ; une analyse peut être annulée à tout moment.
- **Fonctionne en arrière-plan** : l'analyse continue quand vous quittez l'app, et une analyse quotidienne facultative vous signale les nouvelles offres (dans la limite de 6 heures d'Android).
- **11 langues** : anglais, allemand, chinois mandarin, hindi, espagnol, français, arabe, bengali, portugais, russe, ourdou – à choisir au premier démarrage.
- **Journal de débogage** en fichier .txt (menu ⋮), boutons **Réinitialiser les saisies** et **Quitter** dans la barre du haut.

## Fonctionnement

L'app charge les pages de résultats de govjobs.public.lu directement en HTTPS, l'une après l'autre avec une pause courtoise, et vérifie que le nombre d'offres correspond à celui annoncé par GovJobs. Les pages de détail ne sont chargées que pour les offres nouvelles, réapparues et modifiées. « Découverte » indique le moment où l'app a vu une offre pour la première fois – ce n'est pas la date de publication officielle. Les noms de champs GovJobs comme *Ministère* ou *Niveau d'études* restent en français, comme sur le site.

## Confidentialité

Pas de compte, pas de suivi, pas de publicité, pas de cloud. L'app ne communique qu'avec govjobs.public.lu ; toutes les offres, l'historique, les journaux et les paramètres restent sur votre appareil.

## Autorisations

Internet et état du réseau (chargement de GovJobs), notifications (progression et nouvelles offres), service de premier plan et maintien de l'activité (analyse en arrière-plan).

## Compiler depuis les sources

Nécessite le JDK 17+ et le SDK Android (plateforme 36, build tools 36.0.0). La signature est facultative : placez un keystore et `github-signing.properties` (clés `storeFile`, `storePassword`, `keyAlias`, `keyPassword`) dans un dossier `signing/` ; sinon l'APK de release n'est pas signé.

```
./gradlew assembleGithubRelease      # app/build/outputs/apk/github/release/
./gradlew testGithubDebugUnitTest
```

## Licence

[Licence Apache 2.0](LICENSE).

## Avertissement

Ce projet n'est pas officiel. Il n'a aucun lien avec GovJobs, le Centre de gestion du personnel et de l'organisation de l'État ou l'État luxembourgeois, et n'utilise aucun logo GovJobs ni élément graphique officiel. Vérifiez toujours l'offre officielle sur govjobs.public.lu avant de postuler.
