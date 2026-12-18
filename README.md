<p align="center">
  <img src="docs/images/logo.png" alt="Logo ChessPlus" width="112">
</p>

<h1 align="center">ChessPlus</h1>

<p align="center">
  Des puzzles d'échecs, <b>partout et sans réseau</b>, et l'analyse de tes parties Chess.com.<br>
  Près de 300 000 puzzles tirés de la base Lichess, choisis à ton niveau ; Stockfish 19 dans le téléphone.<br>
  Pas de compte, pas de publicité, pas d'abonnement.
</p>

<p align="center">
  <a href="https://github.com/Maubin76/ChessPlus/actions/workflows/ci.yml"><img src="https://github.com/Maubin76/ChessPlus/actions/workflows/ci.yml/badge.svg" alt="CI"></a>
  <a href="https://github.com/Maubin76/ChessPlus/releases/latest"><img src="https://img.shields.io/github/v/release/Maubin76/ChessPlus?label=version" alt="Dernière version"></a>
  <img src="https://img.shields.io/badge/Android-16%2B-3DDC84" alt="Android 16 et plus">
  <img src="https://img.shields.io/badge/puzzles-hors%20ligne-1F6F5C" alt="Puzzles hors ligne">
  <img src="https://img.shields.io/badge/moteur-Stockfish%2019-1F6F5C" alt="Moteur Stockfish 19">
</p>

<p align="center">
  <img src="docs/images/vitrine-telephone.png" alt="ChessPlus sur le téléphone : l'accueil et un puzzle en cours" width="100%">
</p>

## En bref

ChessPlus est un entraîneur tactique de poche. Le métro, la salle d'attente ou le mode
avion : un puzzle tient toujours dans deux minutes.

- **Toujours à ton niveau** : un classement Glicko-2, comme sur Lichess, s'ajuste après
  chaque puzzle et choisit les suivants dans ta tranche.
- **Hors ligne** : les puzzles sont dans l'application, aucun réseau n'est nécessaire
  pour jouer. Internet ne sert qu'à récupérer tes parties Chess.com.
- **Tes parties analysées** : Stockfish 19 tourne dans le téléphone, juge chaque coup
  à la manière de Chess.com et transforme tes erreurs en puzzles.
- **Tu progresses vraiment** : les puzzles ratés reviennent en révision à intervalles
  croissants, et les statistiques montrent où tu bloques, thème par thème.
- **Un rendez-vous chaque jour** : le puzzle du jour, un objectif quotidien avec son
  rappel, et une série de jours à faire durer.

## Résoudre

<p align="center">
  <img src="docs/images/telephone-resolution.png" alt="Un mauvais coup signalé, l'indice qui montre la pièce à jouer, la revue de la solution coup par coup" width="100%">
</p>

Touche ou fais glisser une pièce : chaque coup est vérifié aussitôt, et l'adversaire
répond tout seul.

- **Un retour franc** : vibration et case qui s'illumine au dernier coup trouvé ; en cas
  d'erreur, l'échiquier tremble et la case vire au rouge.
- **Un indice qui laisse chercher** : il montre la pièce à jouer, pas le coup.
- **La solution, à ton rythme** : à la fin du puzzle, rejoue-la coup par coup, avant ou
  arrière, en notation algébrique.
- **Tous les mats comptent** : un autre mat que celui de la solution est accepté.
- **Sans fausse manœuvre** : confirmation des coups au choix.

## Les modes de jeu

<p align="center">
  <img src="docs/images/telephone-defis.png" alt="Rush en cours, fin d'une Survie, récapitulatif d'une session Arcade" width="100%">
</p>

| Mode | Le principe |
|---|---|
| **Arcade** | Les puzzles s'enchaînent, adaptés à ton classement |
| **Entraînement** | Choisis tes thèmes parmi 73 (fourchette, clouage, mat en 2…) et ta difficulté |
| **Révision** | Tes puzzles ratés reviennent le lendemain, une semaine puis un mois plus tard : trois réussites d'affilée et ils sont acquis |
| **Mes erreurs** | Les positions où tu t'es trompé dans tes parties analysées, à retrouver comme des puzzles |
| **Rush** | Un maximum de puzzles en 3 minutes ; une erreur fait passer au suivant |
| **Survie** | Seulement trois vies, et une difficulté qui part de 400 et monte de 50 à chaque puzzle |
| **Puzzle du jour** | Un nouveau puzzle chaque jour, avec le calendrier des jours résolus |

Rush et Survie ont leurs propres records et ne touchent pas à ton classement. Chaque
session se termine sur un récapitulatif : durée, réussis, ratés, temps moyen, évolution
du classement.

## Analyser tes parties

<p align="center">
  <img src="docs/images/telephone-analyse.png" alt="Onglet Analyse avec la file en arrière-plan, analyse d'une imprécision, mode Mes erreurs" width="100%">
</p>

Indique ton pseudo Chess.com : tes dernières parties s'affichent dans l'onglet Analyse.
Touche une partie, colle un lien, ou partage-la directement depuis l'application Chess.com.

- **Stockfish 19 dans le téléphone** : aucune donnée envoyée à un serveur, l'analyse se
  fait sur place.
- **Un bilan en quelques secondes** : une première passe rapide donne un bilan
  provisoire, puis l'analyse s'affine position par position.
- **Explore tes idées** : joue un autre coup sur l'échiquier et Stockfish analyse la
  variante, coup par coup, avec les mêmes jugements que la partie.
- **Chaque coup jugé** : brillant, très bon, meilleur, excellent, bon, théorique,
  imprécision, erreur, manqué ou gaffe, avec le meilleur coup en flèche et la meilleure
  suite.
- **La précision des deux joueurs**, calibrée sur celle de Chess.com, et la courbe de
  l'évaluation tout au long de la partie.
- **En arrière-plan** : mets plusieurs parties dans la file ou touche « Tout analyser »,
  puis fais des puzzles en attendant. Une notification te prévient quand tout est prêt.
- **Pendant la nuit** : choisis une heure, et chaque nuit tes parties des dernières
  24 heures sont téléchargées et analysées sans que tu t'en rendes compte. Au réveil,
  tout est prêt.
- **Mes erreurs** : les positions où tu t'es trompé reviennent comme des puzzles. Trouve
  le meilleur coup, ou un coup presque aussi bon, jusqu'à ne plus te tromper.

## Suivre ta progression

<p align="center">
  <img src="docs/images/telephone-progression.png" alt="Statistiques : classement, activité, réussite selon la longueur et le moment, page d'un thème" width="100%">
</p>

- **Ton classement** sur 7 jours, 30 jours, un an ou depuis le début.
- **Ton activité** sur douze semaines, ta série de jours et tes records.
- **Ta réussite décortiquée** : par thème, par difficulté, par longueur de puzzle, par
  moment de la journée, au premier coup ou plus loin.
- **Une page par thème**, avec son classement, sa tendance et un bouton pour s'y
  entraîner aussitôt.
- **L'historique** de tes puzzles, à rejouer sans effet sur le classement.
- **Tes défis** : l'évolution de tes scores en Rush et en Survie.

## Fait pour toi

<p align="center">
  <img src="docs/images/telephone-sur-mesure.png" alt="Puzzle du jour et son calendrier, choix des thèmes d'entraînement, réglages de l'échiquier" width="100%">
</p>

| Fonctionnalité | Description |
|---|---|
| **Puzzle du jour** | Mention « Résolu » sur l'accueil, calendrier pour rattraper les jours manqués |
| **Objectif quotidien** | Nombre de puzzles par jour, progression sur l'accueil, rappel à l'heure de ton choix s'il n'est pas atteint |
| **Widget** | Objectif du jour et puzzle du jour sur l'écran d'accueil du téléphone, ouvert d'un geste |
| **Échiquiers** | Quatre couleurs : Sauge, Bois, Ardoise, Gris |
| **Pièces** | Trois styles : Classique, Géométrique, Lettres |
| **Confort** | Coordonnées, sons, vibrations, enchaînement automatique, chacun au choix |
| **Difficulté** | Plus facile, normale ou plus dure que ton classement |
| **Apparence** | Thème clair ou sombre, ou celui du téléphone ; grandes polices prises en charge |
| **Sauvegarde** | Export de toute ta progression dans un fichier, import sur un autre téléphone |
| **Mises à jour** | Une nouvelle version publiée est proposée au lancement, téléchargée, vérifiée et installée en un geste |
| **Analyse** | Pseudo Chess.com, analyse automatique chaque nuit à l'heure de ton choix (sautée sous le seuil de batterie choisi, sauf en charge), vitesse de l'analyse (Rapide, Normal, Approfondi) |
| **Premier lancement** | Choisis ton niveau, ou saisis directement ton classement |

## Installation

Télécharge `ChessPlus-X.Y.apk` dans la [dernière version](https://github.com/Maubin76/ChessPlus/releases/latest)
et ouvre-le sur le téléphone (Android autorise une fois l'installation depuis ton
navigateur ou ton gestionnaire de fichiers). Android 16 ou plus récent est nécessaire ;
l'analyse des parties demande un processeur ARM 64 bits, comme presque tous les téléphones
actuels.

Aucune inscription : choisis ton niveau, et c'est parti.

## Pour les développeurs

ChessPlus est écrit en **Kotlin** : Kotlin Multiplatform pour le cœur et les données,
Jetpack Compose pour l'interface.

| Module | Rôle |
|---|---|
| `:core` | Kotlin Multiplatform (Android + JVM) : modèle, codec des coups et des thèmes, règles des échecs, notation, déroulement d'un puzzle, classement Glicko-2 |
| `:data` | Kotlin Multiplatform : bases Room (puzzles, progression, parties analysées), sélection des puzzles, sauvegarde |
| `:analysis` | Kotlin Multiplatform : dialogue UCI avec Stockfish, analyse en deux passes, classification des coups, précision, livre d'ouvertures, client Chess.com |
| `:puzzle-builder` | JVM : génère `app/src/main/assets/puzzles.db` à partir du CSV Lichess |
| `:app` | Android (Jetpack Compose) : écrans, navigation, file d'analyse et son service, rappel, widget |

Prérequis : JDK 21, SDK Android (compileSdk 37). La base des puzzles n'est pas
versionnée : génère-la d'abord à partir de `lichess_db_puzzle.csv.zst`, téléchargeable
sur [database.lichess.org](https://database.lichess.org/#puzzles). Le binaire officiel de
Stockfish pour Android est téléchargé par Gradle au premier build (empreinte vérifiée,
gardé en cache).

```bash
./gradlew :puzzle-builder:run --args="<chemin>/lichess_db_puzzle.csv.zst"   # base des puzzles
./gradlew build                           # tests, captures d'écran de référence et APK
./gradlew :app:updateDebugScreenshotTest  # régénère les captures de référence
./gradlew :app:installRelease             # APK signé sur le téléphone branché
```

- **CI** (`.github/workflows/ci.yml`) : à chaque push sur `main`, tests JVM, génération de
  la base (CSV Lichess mis en cache un mois), APK release installé et lancé sur un
  émulateur Android 16 (`ci/release-smoke-android.sh`), puis APK signé et release GitHub
  `vX.Y`, avec un numéro de version augmenté automatiquement.
- **Signature** : trois secrets du dépôt, `KEYSTORE_BASE64` (`base64 -w0 chessplus.jks`),
  `KEY_ALIAS` et `KEY_PASSWORD` (identique pour le fichier et la clé). Sans eux, la
  release échoue plutôt que d'être signée avec la clé de debug. En local, les mêmes
  valeurs vont dans `~/.gradle/gradle.properties`.
- **Visuels de ce README** : `python ci/vitrines.py` pose les captures de référence
  dans leurs cadres (`docs/images`) ; `python ci/icone.py` génère l'icône de
  l'application.
- **Documentation** : [spécification](docs/SPEC.md), [design](docs/DESIGN.md),
  [avancement et décisions](docs/PROGRESS.md).

## Ressources tierces

| Ressource | Auteur | Licence |
| --- | --- | --- |
| Puzzles d'échecs (base générée, non versionnée) | Lichess | CC0 |
| Pièces « cburnett », style Classique (`app/src/main/res/drawable/piece_w*.xml`, `piece_b*.xml`) | Colin M.L. Burnett, via lichess-org/lila | GPLv2+ / BSD |
| Moteur Stockfish 19 (binaire officiel Android ARM 64 bits, téléchargé au build) | The Stockfish developers | GPLv3 |
| Ouvertures (`app/src/main/assets/openings/*.tsv`) | Lichess, lichess-org/chess-openings | CC0 |
| Pièces des styles Géométrique (`piece_geo_*.xml`) et Lettres | création ChessPlus | — |
| Icône de l'application « Ombre longue » | création ChessPlus | — |
| Sons (`app/src/main/res/raw/sound_*.wav`) | création ChessPlus (synthèse) | — |
| Police Inter (`app/src/main/res/font/inter.ttf`) | The Inter Project Authors | SIL Open Font License 1.1 |
| Police Space Grotesk (`app/src/main/res/font/space_grotesk.ttf`) | The Space Grotesk Project Authors | SIL Open Font License 1.1 |
| Police JetBrains Mono (`app/src/main/res/font/jetbrains_mono.ttf`) | The JetBrains Mono Project Authors | SIL Open Font License 1.1 |
| Icônes au trait (`app/src/main/res/drawable/ic_ln_*.xml`) | design system ChessPlus | — |
| chesslib (dépendance) | Ben-Hur Carlos Vieira Langoni Junior | Apache 2.0 |
| kotlinx-serialization-json (dépendance) | JetBrains | Apache 2.0 |

## Licence

Le code de ChessPlus est publié sous licence **GNU General Public License, version 3** (fichier
[LICENSE](LICENSE)) : tu peux l'utiliser, le modifier et le redistribuer, à condition de publier tes
modifications sous la même licence. Ce choix permet d'embarquer le moteur Stockfish (GPLv3) dans
l'application ; les ressources tierces ci-dessus gardent leur propre licence, toutes compatibles.
