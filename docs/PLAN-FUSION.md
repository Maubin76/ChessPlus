# Plan de fusion d'AnalyzePlus dans ChessPlus

Copie du plan rédigé dans le dépôt AnalyzePlus (`https://github.com/Maubin76/AnalyzePlus`, commit `ca598cf`, fichier `PLAN-FUSION.md`), reprise ici le 2026-12-10 pour que ChessPlus garde ses références une fois AnalyzePlus archivé. Il fait foi pour la fusion ; l'avancement est suivi dans `docs/PROGRESS.md`.

> **Mise à jour du 2026-12-18.** Fusion publiée en 3.0.0 le 2026-12-11. Mathieu a finalement **supprimé** le dépôt AnalyzePlus au lieu de l'archiver (décision du 2026-12-11) : le lien ci-dessus ne mène plus nulle part et l'historique git d'AnalyzePlus n'est plus consultable en ligne (décision 6). ChessPlus garde le code repris, les données de calibrage et ce plan.

Rédigé le 10 décembre 2026. Objectif : une seule application, **ChessPlus**, qui garde tout ce qu'elle fait
(puzzles hors connexion) et gagne l'analyse des parties Chess.com d'AnalyzePlus. AnalyzePlus est archivé à la fin (finalement supprimé, voir la mise à jour ci-dessus).

## 1. Pourquoi ChessPlus accueille AnalyzePlus

| | ChessPlus | AnalyzePlus |
| --- | --- | --- |
| État | Version 2.0.0 publiée, CI avec release automatique | Prototype, 7 étapes, jamais testé sur téléphone |
| Architecture | Kotlin Multiplatform : `:core`, `:data` (Room), `:puzzle-builder`, `:app` | Un seul module `:app` |
| Modèle des échecs | `core.model` (Square, Piece, Move, Color) derrière `ChessRules` | chesslib directement, cases en `Int`, pièces en `Char` |
| Données | Room (base des puzzles + base utilisateur v5), sauvegarde et import | Fichier JSON (historique), SharedPreferences |
| Design | Design system d'origine | Copie à l'identique de celui de ChessPlus |
| Textes | Ressources Android (`strings*.xml`) | En dur dans le code |
| Réseau | Aucun : l'application est entièrement hors connexion | Chess.com (API publique et adresse interne) |

ChessPlus a l'architecture la plus solide, les données, la CI et la release : c'est lui qui reçoit le code.
Comme AnalyzePlus reprend déjà le design de ChessPlus, l'interface change peu ; l'essentiel du travail est de
ranger le code d'analyse dans l'architecture multiplateforme et dans la base Room.

## 2. Décisions (prises par Mathieu le 10 décembre 2026)

1. **Navigation : un quatrième onglet « Analyse »** dans la barre flottante (Accueil, Analyse, Stats,
   Réglages). Il reprend l'accueil d'AnalyzePlus : dernières parties, autre partie, parties analysées.
2. **Réseau : permission Internet pour Chess.com seulement.** Les puzzles et l'analyse d'une partie déjà
   chargée restent 100 % hors connexion. La spécification de ChessPlus est mise à jour en ce sens.
3. **« Réessayer ses erreurs » devient un nouveau mode de jeu de la partie puzzles**, à côté d'Arcade, Rush,
   Survie, Entraînement et Révision (voir l'étape 5). L'écran d'AnalyzePlus disparaît au profit de l'écran de
   jeu de ChessPlus.
4. **Licence GPLv3 pour ChessPlus.** Fait : fichier `LICENSE` (texte officiel de la GPLv3) et section
   « Licence » du `README.md`, commit `2f605c4` sur la branche `fusion-analyse` de ChessPlus, pas encore dans
   `main`. Toutes les ressources tierces sont compatibles (cburnett GPLv2+, polices OFL, chesslib Apache 2.0,
   puzzles Lichess CC0). Il restera à citer Stockfish dans « À propos » et dans les ressources tierces.
5. **Taille de l'APK : accepté**, environ 110 Mo au lieu de 27 Mo, Stockfish inclus.
6. **Historique git d'AnalyzePlus : non importé (option A).** Le code d'AnalyzePlus est copié dans ChessPlus et
   adapté ; le premier commit qui le reprend cite le dépôt d'origine (`https://github.com/Maubin76/AnalyzePlus`)
   et le commit de départ. À la fin, le dépôt AnalyzePlus est archivé sur GitHub (lecture seule) : tout son
   historique y reste consultable. *(Finalement, dépôt supprimé : historique non conservé.)*
7. **Version : ChessPlus passe en 3.0** à la fusion dans `main` de la branche d'implémentation de l'analyse
   (`fusion-analyse`), en changeant `chessplus.version` à la main juste avant ; la CI publie alors la 3.0
   telle quelle.

## 3. Architecture cible

```
:core            (KMP, inchangé, quelques ajouts)
  commonMain     modèle, règles, notation ; + décodage TCN, références de parties
  jvmSharedMain  chesslib ; + rejeu d'une partie (SAN, positions)
:analysis        (nouveau module KMP, sans Android)
  commonMain     Score, UciInfo, protocole UCI (Engine), WinChances, Accuracy, GameReviewer,
                 MoveClass, MoveComments, Retry (logique), modèle Game / Player / GameMove
  jvmSharedMain  OpeningBook, Material (chesslib), UciEngine (processus), client Chess.com
                 (HttpURLConnection + parseur JSON, voir risques)
  jvmTest        calibrage (Stockfish natif), tests d'intégration optionnels
:data            (KMP, Room)
  user v6        + tables analyzed_game, analyzed_position, retry_solved (migration 5 → 6)
:app             écrans, navigation, ViewModels, lancement de Stockfish (Android), téléchargement du binaire
```

Règles de placement, celles de ChessPlus : `commonMain` sans bibliothèque Java ni API Android ; ce qui utilise
chesslib va dans `jvmShared` ; tout ce qui n'est pas propre à Android vit dans un module multiplateforme
(une version desktop reste possible, et y lancer Stockfish serait même plus simple).

## 4. Correspondance des fichiers

| AnalyzePlus | Destination dans ChessPlus | Travail |
| --- | --- | --- |
| `chesscom/GameReference.kt`, `Tcn.kt` | `:core` commonMain (`chesscom/`) | Déplacer, cases en `core.model.Square` |
| `chesscom/ChessComClient.kt`, `ArchiveGame.kt` | `:analysis` jvmShared | Remplacer `org.json` (absent hors Android, voir risques) |
| `game/Game.kt` (GameReplay) | `:analysis` + `ChessRules` | Rejouer par `ChessRules` au lieu de chesslib direct |
| `engine/*` (Score, UciInfo, UciEngine) | `:analysis` | Déplacer ; `Stockfish.kt` (Android) reste dans `:app` |
| `analysis/*` | `:analysis` | Déplacer ; `OpeningBook` et `Material` en jvmShared |
| `retry/Retry.kt` | `:analysis` | Choix des positions, validation d'un coup |
| `retry/RetryState.kt`, `RetryScreen.kt` | mode « Mes erreurs » (`PuzzleSession`, écran de jeu) | Remplacés par la machinerie des puzzles |
| `history/HistoryStore.kt` | `:data` (Room, base utilisateur v6) | Réécrire en entités + DAO, migration |
| `settings/SettingsStore.kt` | `SettingsStore` de ChessPlus | Ajouter `chessComUsername` et `analysisSpeed` ; le reste existe déjà |
| `board/AnalysisBoard.kt` | `ChessBoard` de ChessPlus | Étendre : flèches, pastille du dernier coup, barre d'évaluation ; supprimer le doublon |
| `board/PieceStyle.kt`, polices, icônes, jetons | déjà dans ChessPlus | Supprimer (ajouter seulement `ic_badge_*`, `ic_ln_share`, `ic_ln_user`) |
| `ui/theme/Theme.kt` | `ChessPlusTheme` | Ajouter `MoveClassColors` et `ChessPlusTheme.moveClasses` |
| `ui/components/Components.kt` | `Components.kt` de ChessPlus | Ajouter seulement `InputField` |
| `game/*Screen.kt`, `ReviewViews.kt`, `Notation.kt` | `:app` (`analysis/`) | Textes vers `strings_analysis.xml` ; écrans branchés sur la navigation |
| `app/build.gradle.kts` (téléchargement de Stockfish) | `app/build.gradle.kts` de ChessPlus | Reprendre la tâche, cache aussi en CI |
| `assets/openings/*.tsv` | `:analysis` ou `app/src/main/assets` | Déplacer (Lichess, CC0) |
| Tests (58) et ressources de test | modules correspondants | Adapter aux nouveaux paquets et modèles |
| `DESIGN.md`, `PRODUCT.md`, `CLAUDE.md` | `docs/DESIGN.md`, `docs/SPEC.md`, `CLAUDE.md` | Fusionner les sections |

## 5. Étapes

Chaque étape se fait sur une branche de ChessPlus. **Rien n'est fusionné dans `main` de ChessPlus sans accord
explicite**, car toute mise à jour de `main` publie une release par la CI. Une branche d'intégration
`fusion-analyse` reçoit les étapes ; elle n'est fusionnée dans `main` qu'à la fin.

### Étape 0 : préparation (0,5 jour)

- Décisions de la section 2 : toutes prises.
- Branche `fusion-analyse` créée dans ChessPlus, avec la licence GPLv3 (fait).
- Mettre à jour `docs/SPEC.md` (le moteur Stockfish et Chess.com sortent du « hors périmètre »), `docs/PROGRESS.md`.

### Étape 1 : Stockfish dans ChessPlus (0,5 jour)

- Reprendre la tâche Gradle de téléchargement et de vérification de Stockfish 19 (bibliothèque native
  `libstockfish.so`, `useLegacyPackaging`).
- CI : mettre l'archive en cache comme la base des puzzles ; le test de fumée sur émulateur x86_64 ne lance pas
  le moteur (binaire ARM64), il vérifie seulement que l'application démarre.
- Contrôle : l'APK release contient le moteur et démarre.

### Étape 2 : module `:analysis` (2 jours)

- Créer le module KMP, déplacer le code d'analyse, l'adapter à `core.model` et à `ChessRules`.
- Remplacer `org.json` dans le client Chess.com (voir risques).
- Déplacer les tests ; le calibrage doit redonner exactement les mêmes chiffres (3,6 points chez les joueurs
  forts, 6,1 vers 1200) : c'est le contrôle que rien n'a changé dans la logique.

### Étape 3 : données et réglages (1 jour)

- Base utilisateur v6 : parties analysées (partie, analyse de chaque position, précisions), erreurs retrouvées.
  Migration 5 → 6, testée comme les précédentes ; la sauvegarde et l'import de la progression couvrent les
  nouvelles tables.
- Réglages : pseudo Chess.com et vitesse d'analyse dans le `SettingsStore` de ChessPlus.
- Pas de reprise des données d'AnalyzePlus (aucune partie importante n'y est gardée) ; si besoin, import
  ponctuel du fichier `history.json`.

### Étape 4 : interface (2 jours)

- Thème : `MoveClassColors` dans `ChessPlusTheme`, pastilles et icônes de badges.
- `ChessBoard` : flèche du meilleur coup, pastille de classification, barre d'évaluation à côté ; l'écran
  d'analyse utilise l'échiquier de ChessPlus (ses styles de pièces, ses animations, ses coordonnées).
- Navigation : destinations `AnalysisHome` (onglet) et `Analysis(gameId)` dans `Destination`, avec leur
  codage pour la sauvegarde de la pile ; onglet « Analyse » (décision 1) ; réception des liens partagés depuis
  l'application Chess.com (filtre d'intention `SEND`).
- Textes dans `strings_analysis.xml`, au ton de ChessPlus (tutoiement, « classement », pas de point
  d'exclamation, espace fine insécable).
- Captures de référence clair, sombre et grande police, comme les autres écrans de ChessPlus.

### Étape 5 : mode de jeu « Mes erreurs » (1,5 jour)

Nouveau mode de la partie puzzles (décision 3), dans la liste « Modes de jeu » de l'accueil, après Révision :

- **Contenu** : les gaffes, erreurs et occasions manquées du joueur dans ses parties analysées (son camp est
  celui de son pseudo Chess.com). Chaque erreur est une position avec un seul coup à trouver.
- **Ligne de l'accueil** : tuile d'icône, « Mes erreurs », description « Les positions où tu t'es trompé dans
  tes parties », et à droite le nombre d'erreurs pas encore retrouvées.
- **Déroulé** : l'écran de jeu de ChessPlus tel quel (chrono, carte de retour, Indice puis Solution, Passer,
  sons, vibrations, éclat de la case, bilan de la session). Au lieu du numéro et du classement du puzzle :
  « Coup 14 » et le coup joué dans la partie avec sa pastille (« ?? Fxf3 »).
- **Validation d'un coup** : le meilleur coup, la deuxième ligne du moteur si elle est presque aussi bonne, ou
  tout autre coup que Stockfish juge à moins d'un coup « excellent » (moins d'une seconde). Cela demande à
  `PuzzleSession` d'accepter plusieurs réponses et un juge externe : c'est la principale adaptation.
- **Classement** : le mode ne compte pas pour le classement des puzzles (comme la Révision : ce ne sont pas des
  puzzles notés).
- **Ordre** : les erreurs pas encore retrouvées d'abord, les plus récentes en premier ; une erreur retrouvée
  sort de la liste, une erreur ratée y reste.
- **Depuis l'écran d'analyse** : la ligne « Réessayer tes erreurs » lance ce mode limité aux erreurs de la
  partie affichée.
- **Option à décider plus tard** : verser aussi dans la Révision (répétition espacée) les erreurs ratées.

### Étape 6 : vérification (1 jour)

- Tous les tests JVM (`:core`, `:data`, `:analysis`, `:puzzle-builder`, `:app`), captures, release.
- **Test sur le téléphone, avec ton accord** : lancement de Stockfish, durée d'une analyse, mode « Mes
  erreurs », partage depuis Chess.com, puzzles toujours hors connexion (mode avion).
- Calibrage sur tes parties récentes.

### Étape 7 : publication et archivage (0,5 jour)

- `README.md` et visuels de ChessPlus mis à jour, crédits (Stockfish, ouvertures Lichess).
- Juste avant la fusion : `chessplus.version=3.0` (et `chessplus.versionCode` + 1) dans `gradle.properties`
  (décision 7).
- Fusion de `fusion-analyse` dans `main` de ChessPlus **avec ton accord** : la CI publie la release 3.0.
- AnalyzePlus : `README.md` qui renvoie vers ChessPlus, puis dépôt archivé sur GitHub *(finalement supprimé par Mathieu)*. Désinstaller
  AnalyzePlus du téléphone (les deux applications ont des identifiants différents et cohabiteraient sinon).

Durée estimée : **9 à 10 jours de travail**, surtout dans les étapes 2, 4 et 5.

## 6. Risques et points d'attention

- **`org.json` hors Android.** Le client Chess.com en dépend ; dans un module KMP (cible JVM), il faut une
  autre solution. Choix : **kotlinx.serialization** (nouvelle dépendance, à valider, mais standard en KMP) ou un
  petit parseur maison limité aux champs utilisés.
- **Deux modèles d'échiquier.** AnalyzePlus manipule des cases `Int` et des pièces `Char` ; tout passe aux types
  de `core.model`. Risque d'erreurs d'orientation ou d'indice : les tests de rejeu sur des parties réelles
  (190 demi-coups, promotions) servent de garde-fou.
- **Stockfish jamais testé sur le téléphone.** Les exécutables dans `nativeLibraryDir` sont autorisés par
  Android, mais rien n'a été vérifié sur le S24. À tester avant l'étape 4, pour ne pas construire l'interface
  sur une hypothèse fausse.
- **Adresse interne de Chess.com.** La recherche par lien ou numéro utilise une adresse non documentée qui
  peut changer ; les dernières parties, elles, passent par l'API officielle. En cas de panne, la recherche par
  lien est la seule touchée.
- **Taille de la base utilisateur.** L'analyse d'une partie fait environ 100 positions avec deux lignes de
  moteur ; garder au plus 50 parties (comme aujourd'hui) ou tronquer les variantes à 8 coups.
- **Sauvegarde de la progression.** L'import d'une ancienne sauvegarde (v5) doit migrer vers v6 sans perte.
- **Batterie et chaleur.** L'analyse tient tous les cœurs sauf un ; ne pas la lancer en tâche de fond, et
  l'arrêter quand l'écran est quitté (déjà le cas dans AnalyzePlus).

## 7. Ce qui ne bouge pas

- Les puzzles, la Révision, les défis, les statistiques, le widget, les sauvegardes de ChessPlus.
- Le design system : AnalyzePlus le reprend déjà ; seuls la palette des classifications, les pastilles et le
  champ de saisie s'ajoutent, et sont décrits dans `docs/DESIGN.md`.
- Les conventions de code, communes aux deux projets.
