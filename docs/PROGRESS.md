# Avancement de ChessPlus

## Détails de l'analyse (2026-12-17, branche `new-features`)

Demandés par Mathieu : classement estimé de chaque joueur sur la partie, flèche bleue de la meilleure réponse de l'adversaire après une faute.
- `:analysis` `RatingEstimate` : estimation ancrée sur le classement (choix de Mathieu ; la précision seule prédit le classement à ± 1 000 points sur les 100 parties de calibrage). Tests `RatingEstimateTest`.
- Bilan (`AccuracyTiles`) : « Classement estimé » sous la précision.
- `ChessBoard` : `inReplyArrows` en bleu (`MoveClassColors.reply`), flèches opposées décalées ; écran d'analyse : réponse de l'adversaire (meilleur coup de la position après le coup joué) sur imprécision, erreur, occasion manquée et gaffe.
- Captures de l'analyse refaites.

Exploration de variantes (demandée par Mathieu le 2026-12-18) :
- `Variant` / `Variants` (app) : une variante est une partie (coups de la partie jusqu'à l'embranchement, puis ceux joués), analysée et classée par les outils de la partie (`GameAnalyzer.analyzePosition`, devenue publique, et `GameReviewer` sur la partie tronquée aux positions analysées).
- `AnalysisViewModel` : sélection, glissement, promotion, coup joué (avance, ouvre, prolonge ou remplace la variante, ou revient à la partie), analyse position par position par un moteur dédié (annulée si la variante change), « Revenir à la partie ».
- Écran : échiquier interactif une fois l'analyse complète, carte « Variante », navigation limitée à la variante, choix de la promotion partagé avec l'écran de jeu (`PromotionDialog` interne).
- Tests `VariantTest` (suivre la partie, ouvrir, prolonger, remplacer, revenir, coup illégal, bilan des coups analysés) ; captures de la variante (clair, sombre, grande police avec pièce sélectionnée).

Volets latéraux de l'écran d'analyse (demandés par Mathieu le 2026-12-18) :
- `AnalysisPanels.kt` : `SidePanelsState` (ouverture des deux volets, qui suit le doigt puis s'ouvre ou se referme), geste `panelSwipe` sous l'échiquier, `SidePanels` (voile, volet Bilan à gauche, volet Coups à droite, retour d'Android).
- Écran principal allégé : commentaire, variante, « Réessayer tes erreurs » ; lignes de coups communes à la partie et à la variante (`MoveRow`).
- Toucher un coup ou le graphique dans un volet affiche la position et referme le volet.

Suite du commentaire jouée en variante (demandée par Mathieu le 2026-12-18, option 1) :
- `Variants.bestLine` : position de départ et 4 demi-coups de la suite du moteur ; `kTopClasses` partagé.
- `AnalysisViewModel.playBestLine` : retour à la position de départ, puis un coup par seconde par le chemin des variantes (`play`) ; arrêtée par un nouveau toucher du commentaire, l'échiquier, la navigation ou un coup de la partie, ou par un coup refusé.
- Commentaire touchable une fois la partie analysée ; test `VariantTest.bestLine`.
- Tests `SidePanelsStateTest` (horloge d'images factice pour les animations) ; captures des volets (clair, sombre, grande police).

## Mises à jour depuis GitHub (2026-12-15, branche `mises-a-jour`)

Demandées par Mathieu : même système que PatrimoinePlus.
- `update/Updates.kt` : lecture de la release (tag, APK, empreinte `digest`), comparaison des versions, offre (version ignorée), vérification sans exception, téléchargement vérifié (fichier `.part` renommé une fois complet et vérifié).
- `update/ApkInstaller.kt` : session `PackageInstaller` (sans confirmation quand ChessPlus a installé sa version actuelle), `UpdateInstallReceiver` (confirmation, succès, échec traduit), permission `REQUEST_INSTALL_PACKAGES`.
- `update/UpdateViewModel.kt` : vérification au lancement en release, fenêtre `UpdateDialog` aux composants du design system, autorisation d'installer puis reprise au retour, « Ignorer cette version », « Vérifier maintenant ».
- Réglages `updatesEnabled` et `ignoredUpdate` ; section « Mises à jour ».
- `kotlinx-serialization-json` (déjà validée pour `:analysis`) ajoutée aussi à `:app` pour lire la réponse de GitHub.
- Tests : `UpdatesTest` (versions, lecture, offres, vérification et téléchargement sur un serveur HTTP local) ; captures de la fenêtre (clair, sombre, téléchargement en grande police) et des réglages.

## Fusion d'AnalyzePlus (v3), publiée en 3.0.0

**Fusion d'AnalyzePlus (v3)**, commencée le 2026-12-10 sur la branche `fusion-analyse` : ChessPlus reçoit l'analyse des parties Chess.com avec Stockfish. Plan et décisions de Mathieu : [PLAN-FUSION.md](PLAN-FUSION.md) (copie du plan d'AnalyzePlus, commit `ca598cf`). Chaque étape se termine par une validation de Mathieu ; rien n'est fusionné dans `main` sans son accord (toute mise à jour de `main` publie une release).

| Étape | Contenu | État |
| --- | --- | --- |
| 0 | Préparation : branche `fusion-analyse`, licence GPLv3 (commit `2f605c4`), spécification et suivi | faite, validée le 2026-12-10 |
| 1 | Stockfish dans ChessPlus (téléchargement vérifié, bibliothèque native, cache CI), analyse minimale, test sur le S24 avec accord | faite, validée le 2026-12-10 (S24 : profondeur 20 en 1,7 s) |
| 2 | Module `:analysis` (code d'analyse adapté à `core.model`), remplacement d'`org.json`, calibrage identique (3,6 et 6,1 points) | faite, validée le 2026-12-10 |
| 3 | Base utilisateur v6 (parties analysées, erreurs retrouvées), migration 5 → 6, sauvegarde, réglages | faite, validée le 2026-12-10 |
| 4 | Interface : onglet Analyse, écran d'analyse sur l'échiquier de ChessPlus, partage depuis Chess.com, captures | faite, validée le 2026-12-10 |
| 5 | Mode de jeu « Mes erreurs » | faite, validée le 2026-12-11 |
| 6 | Vérification complète, test sur le téléphone avec accord | faite, validée le 2026-12-11 (build complet vert, test sur le S24 par Mathieu) |
| 7 | README, crédits, version 3.0, fusion dans `main` avec accord, archivage d'AnalyzePlus | README, visuels et crédits faits le 2026-12-11 (nouvelle icône, section « Analyser tes parties », mode « Mes erreurs », Stockfish et ouvertures Lichess) ; version 3.0.0 (code 4) et fusion dans `main` le 2026-12-11 avec l'accord de Mathieu ; dépôt AnalyzePlus supprimé par Mathieu au lieu d'être archivé (son historique n'est plus consultable) |

Version : `chessplus.version` passée à 3.0.0 (trois nombres, comme 2.0.0 ; le plan disait « 3.0 ») et `chessplus.versionCode` à 4 juste avant la fusion de `fusion-analyse` dans `main`.

Étape 1 (2026-12-10) :
- Tâche Gradle `downloadStockfish` reprise d'AnalyzePlus : archive officielle `sf_19` Android ARM64, empreinte SHA-256 vérifiée, gardée dans `~/.gradle/caches/chessplus/stockfish` ; binaire installé comme `lib/arm64-v8a/libstockfish.so` (`useLegacyPackaging`, extrait sur le téléphone), licence dans `assets/stockfish-license.txt`. APK release : 106 Mo (27 Mo avant).
- Module `:analysis` créé dès cette étape avec la partie moteur seulement (`Score`, `Engine`, `UciInfo` en commonMain, `UciEngine` en jvmShared) et ses tests (8 repris d'AnalyzePlus, plus un test facultatif avec le vrai Stockfish, variable `STOCKFISH_COMMAND`, binaire Windows natif). Le reste du code d'analyse arrive à l'étape 2. `kStandardFen` ajouté à `:core`.
- Essai du moteur dans Réglages › À propos (« Moteur d'analyse ») : analyse de la position de départ à la profondeur 20, avec la durée, le meilleur coup et le nombre de cœurs ; « Indisponible sur cet appareil » sans binaire ARM64. Stockfish cité dans les crédits.
- CI : archive de Stockfish en cache. Depuis le 2026-12-11 (demande de Mathieu), elle ne se déclenche plus que sur `main` : les push sur `fusion-analyse` ne la lancent plus (vérification locale par `./gradlew build`, lancement manuel possible depuis l'onglet Actions).
- Essai sur le Galaxy S24 par Mathieu : Stockfish démarre, profondeur 20 en 1,7 s depuis la position de départ.

Étape 2 (2026-12-10) :
- `org.json` remplacé par **kotlinx-serialization-json 1.13.0** (choix de Mathieu ; arbre JSON seulement, sans plugin de compilation).
- `:core` : `chesscom/GameReference` et `chesscom/Tcn` (le décodage TCN rend des `Move` de `core.model`).
- `:analysis` commonMain : modèle de partie (`Game`, `Player`, `GameMove`), `GameReplay` (rejeu par `ChessRules`, notation algébrique de `:core`, lettres anglaises), `WinChances`, `Accuracy`, `GameAnalyzer`, `GameReview` (classification), `OpeningBook`, `MoveComments` (données : l'application composera les phrases avec ses textes), `Retry` (choix des positions et validation ; les coups légaux passent par `ChessRules`), lecture JSON de Chess.com (`ArchiveGame`, `ChessComParser`, erreurs typées sans texte affiché). jvmShared : `UciEngine`, `ChesslibMaterial` (derrière l'interface `MaterialRules`), `OpeningBookLoader`, `ChessComClient` (User-Agent « ChessPlus (Android) » seulement).
- Livre d'ouvertures de Lichess (CC0) dans `app/src/main/assets/openings/`.
- Défaut découvert : un test d'AnalyzePlus jouait un coup illégal (dame d5-d1 à travers le pion d2) que `isMoveLegal` de chesslib acceptait ; les règles de ChessPlus le refusent, le test joue maintenant un vrai échange de dames.
- **Calibrage** : à partir des analyses gardées par AnalyzePlus (50 parties), les trois journaux (pentes, planchers, agrégations) sont identiques octet pour octet ; pente de Lichess et plancher 10 : écart absolu moyen 3,66 chez les joueurs forts et 6,07 vers 1200. Nouvelle analyse complète par le Stockfish Windows natif avec le code de ChessPlus : 3,88 et 6,26 (mêmes 3 629 positions ; 78 % de meilleurs coups identiques, écart médian 6 centièmes : variation normale d'une recherche multifil limitée à 1 s par position).
- **Tests d'AnalyzePlus (58)** : 50 repris dans `:core` et `:analysis` (dont 9 facultatifs : vrai moteur, API Chess.com, calibrage ; tous passés avec le Stockfish natif). Restent pour la suite : 5 tests de textes affichés (notation française, évaluations, fins de partie et cadences, ancienneté, pendules) à l'étape 4 ; la session et les coups de « Réessayer » à l'étape 5 (machinerie des puzzles et règles de `:core`) ; la sauvegarde des erreurs retrouvées à l'étape 3 (Room).
- Notation des coups : lettres anglaises partout, dans l'analyse comme dans les puzzles (décision de Mathieu le 2026-12-10).

Étape 3 (2026-12-10) :
- Base utilisateur **v6** (migration automatique 5 → 6, nouvelles tables) : `analyzed_game` (joueurs, en-têtes, coups UCI, pendules, précisions, date d'analyse), `analyzed_position` (meilleur coup, lignes du moteur tronquées à 8 coups, classification du coup qui mène à la position, pour le mode « Mes erreurs » sans recharger le livre d'ouvertures), `retry_solved` (erreurs retrouvées).
- `AnalysisRepository` (`:data`, qui dépend désormais de `:analysis`) : enregistrement d'une partie analysée et de son bilan dans une transaction, relecture (coups rejoués), liste des parties analysées, erreurs retrouvées ; au plus 50 parties, une partie analysée de nouveau remplace la précédente et garde ses erreurs retrouvées. Pas de reprise des données d'AnalyzePlus.
- Sauvegarde et import : la copie de la base couvre les nouvelles tables ; une sauvegarde de la v2.0.0 (v5) est acceptée et passe en v6 à l'ouverture, sans perte (testé).
- Réglages : pseudo Chess.com (`chessComUsername`) et vitesse d'analyse (`analysisSpeed` : Rapide 16 / 0,4 s, Normal 20 / 1 s, Approfondi 24 / 2,5 s, `AnalysisSpeed` dans `:analysis`) dans le `SettingsStore` ; leur écran vient à l'étape 4.
- Tests : `AnalysisRepositoryTest` (aller-retour, erreurs retrouvées, 50 parties, codage), migration depuis la v5, sauvegarde avec une partie analysée. Le test « solvedSaved » d'AnalyzePlus est ainsi repris : 51 des 58.

Étape 4 (2026-12-10) :
- Thème : `MoveClassColors` (`ChessPlusTheme.moveClasses`), pastilles et icônes de badges d'AnalyzePlus, `InputField`, fond réglable de `Chip`, icône `ic_ln_analysis` (loupe).
- `ChessBoard` : flèches et pastille d'angle (paramètres facultatifs, l'échiquier reste indépendant de l'analyse) ; `EvalBar`.
- Écrans (`app/.../analysis/`) : onglet Analyse (`AnalysisHomeViewModel`, `AnalysisHomeScreen`), écran d'analyse (`AnalysisViewModel` : relecture d'une partie gardée ou analyse avec la vitesse des réglages puis enregistrement ; moteur arrêté quand l'écran est quitté), vues du bilan, textes et formats (`AnalysisTexts`, mots dans `strings_analysis.xml`).
- Navigation : `NavTab.Analysis`, destinations `AnalysisHome` et `Analysis(gameId, kind)` avec leur codage ; partage `SEND` (texte) reçu par `MainActivity` (`launchMode="singleTop"`, `adjustResize`) ; permission `INTERNET`.
- Réglages : section « Analyse » (pseudo Chess.com, vitesse).
- Tests : formats (évaluations, pendules, dates, cadences, ancienneté, issue d'une partie) repris des tests de notation d'AnalyzePlus, navigation ; test de fumée : onglet Analyse. Tests d'AnalyzePlus : 55 des 58 repris ; « frenchNotation » abandonné (notation anglaise), la traduction des fins de partie n'était affichée nulle part ; restent la session et les coups de « Réessayer » pour l'étape 5.
- Captures : onglet Analyse (clair, sombre, sans pseudo, chargement, grande police), analyse (imprécision en clair et en sombre, mat avec l'échiquier retourné, analyse en cours, grande police), réglages entiers.

Étape 5 (2026-12-10) :
- `:core` : `Puzzle.alternatives` (coups acceptés pour le dernier coup du joueur), `PuzzleSession.isAccepted` et `acceptJudgedMove` (coup validé par un juge externe) ; reprise d'un coup accepté.
- `:data` : `AnalysisRepository.mistakeRefs` (erreurs pas encore retrouvées, camp du pseudo, parties récentes d'abord, limitation à une partie) et `observeSolved`.
- `:app` : `GameMode.MyErrors(gameId, white)`, `MistakeStore` (source et juge) et son implémentation `AnalysisMistakeStore` (puzzles construits avec `Retry.items`, juge Stockfish lancé à la demande et arrêté avec l'écran) ; `GameController` : erreurs proposées une fois par session, examen des coups inattendus (`GameHeader.Checking`), rien enregistré dans la progression ; en-tête « Coup 14 » / « Tu as joué » ; ligne de l'accueil ; « Réessayer tes erreurs » dans l'écran d'analyse ; codage de la destination.
- Tests : `PuzzleSessionTest` (coups acceptés, coup jugé), `AnalysisRepositoryTest.mistakeRefs`, `GameControllerTest.myErrors` (en-tête, meilleur coup, deuxième ligne sans juge, coup jugé bon puis mauvais, fin de liste, rien dans la progression), navigation. Les derniers tests d'AnalyzePlus (« moves » et « session » de « Réessayer ») sont couverts par ces tests et par ceux des règles de `:core` : **58 sur 58 repris** (dont « frenchNotation » abandonné par décision).
- Captures : écran de jeu « Mes erreurs » (clair, sombre, examen par le moteur, fin de session, grande police), « Réessayer tes erreurs » dans l'analyse, accueil.
- Option laissée pour plus tard (plan) : verser aussi dans la Révision les erreurs ratées.

Vitesse de l'analyse (demandée par Mathieu le 2026-12-10, solutions 1 et 2 retenues, partition entre plusieurs moteurs écartée) :
- `GameAnalyzer.analyzeInTwoPasses` : passe rapide (profondeur 12, 0,2 s au plus par position) sur toutes les positions, puis passe normale sans les positions légères ; mémoire du moteur gardée entre les deux passes.
- `OpeningBook.lightPositions` : positions de la théorie dont l'analyse rapide suffit (toutes sauf la dernière atteinte par un coup théorique, qui sert à juger le premier coup hors théorie).
- Écran d'analyse : bilan provisoire après la passe rapide, recalculé toutes les 8 positions affinées ; progression « Analyse rapide » puis « Affinage de l'analyse » ; enregistrement à la fin de l'affinage.
- Mesure sur les 50 parties de calibrage (Stockfish natif) : 5,8 % (joueurs forts) et 8,8 % (vers 1200) des positions sont légères ; écart moyen avec Chess.com 3,66 → 3,66 et 6,07 → 6,09. La passe rapide coûte environ 50 ms par position sur PC : la durée totale reste proche de l'analyse en une passe (les positions légères compensent à peu près la passe rapide), mais le premier bilan arrive en quelques secondes au lieu d'une minute et demie.
- Tests : `GameAnalyzerTest.twoPasses`, `OpeningBookTest.lightPositions` ; capture de l'affinage.

Analyse en arrière-plan et file de parties (demandée par Mathieu le 2026-12-10 ; service Android au premier plan et moitié des cœurs retenus) :
- `Engine.setThreads` (UCI `setoption name Threads`), crochet `inBeforePosition` de `analyzeInTwoPasses` pour changer le nombre de fils entre deux positions.
- `AnalysisQueue` (app) : file unique, partie en tête qui interrompt la partie en cours (reprise juste après), retrait, arrêt, erreur du moteur, fin de série annoncée seulement si une partie non affichée a été analysée ; moteur arrêté quand la file se vide. Dépendances derrière `AnalysisQueueHost` (remplacées dans `AnalysisQueueTest`).
- `AnalysisService` : service au premier plan (`specialUse`), notification d'avancement avec « Arrêter », notification « Analyses terminées » qui ouvre l'onglet Analyse ; permissions `FOREGROUND_SERVICE` et `FOREGROUND_SERVICE_SPECIAL_USE`.
- `AnalysisViewModel` ne pilote plus de moteur : il confie la partie à la file et suit son avancement ; l'analyse continue quand l'écran est quitté.
- Onglet Analyse : carte de la file, « + » / horloge / avancement sur chaque dernière partie, « Tout analyser ».
- Tests : `AnalysisQueueTest` (ordre, partie affichée, préemption, retrait, arrêt, erreur), `UciEngineTest.setThreads` ; captures de la file (clair, sombre, grande police).
- À vérifier sur le S24 à l'étape 6 : notification, analyse qui continue application fermée, puzzles fluides pendant l'analyse.

Analyse automatique de la nuit (demandée par Mathieu le 2026-12-11 ; autorisation « Alarmes et rappels », lancement quel que soit l'état de la batterie) :
- Réglages `autoAnalysis` et `autoAnalysisMinutes` (3 h par défaut) ; section « Analyse » : interrupteur, heure, ligne d'autorisation si elle manque.
- `AutoAnalysis` : alarme exacte (`setExactAndAllowWhileIdle`, permission `SCHEDULE_EXACT_ALARM`), `AutoAnalysisReceiver` qui démarre le service (action `AUTO_ANALYSIS`) et programme le lendemain, `AutoAnalysisRescheduler` (redémarrage, mise à jour, changement d'heure, autorisation accordée) ; choix des parties `selectGames` (24 heures, ni analysées ni dans la file, les plus anciennes d'abord).
- `AnalysisService` : recherche des parties avant le suivi de la file, verrou de réveil (`WAKE_LOCK`, aussi utile à l'analyse en arrière-plan écran éteint), canal discret « Analyse de la nuit ».
- `AnalysisQueue` : parties ajoutées sans bruit (`inQuiet`), série annoncée sans bruit si elle n'en contient pas d'autres.
- Tests : `AutoAnalysisTest`, `AnalysisQueueTest.quietBatch` ; captures des réglages (analyse automatique activée, autorisation manquante).
- Batterie minimale (demandée par Mathieu le 2026-12-11) : réglage `autoAnalysisMinBattery` (Aucune, 20, 30, 50, 70 %, 30 % par défaut), vérifié au déclenchement de l'alarme (`AutoAnalysis.batteryAllows` : en charge, ou niveau au moins égal au seuil) ; dialogue de choix commun avec l'objectif quotidien (`ChoiceDialog`) ; test `AutoAnalysisTest.batteryThreshold`.
- À vérifier sur le S24 à l'étape 6 : autorisation « Alarmes et rappels », analyse lancée à l'heure choisie écran éteint, notification discrète au réveil.

**V2 publiée le 2026-11-24 en version 2.0.0** (fusion de `road-to-v2` dans `main`, validée par Mathieu) : nouveau design system, modes Survie, Rush et Révision, puzzle du jour avec calendrier, objectif quotidien et rappel, statistiques détaillées, revue de la solution, sons et retours haptiques, widget, export et import de la progression, suites de l'étude volumétrique (`docs/VOLUMETRIE.md`). La V1 était terminée le 2026-11-23 (release v1.0). Les travaux suivants se font sur une nouvelle branche dédiée.

## Fait

### Phase 1

- Wrapper Gradle 9.8.2, Kotlin DSL, version catalog `gradle/libs.versions.toml`.
- `.editorconfig` (tabulations, largeur 4), `.gitignore` (exclut `*.csv` et `*.csv.zst`).
- Modules :
	- `:core` : KMP, cibles Android et JVM, source set intermédiaire `jvmShared` (Android + JVM) qui dépend de chesslib.
	- `:data` : KMP, cibles Android et JVM, Room KMP + KSP + `sqlite-bundled`, schémas exportés dans `data/schemas`.
	- `:puzzle-builder` : JVM, plugin `application`, dépend de `:core`, `:data` et zstd-jni ; jamais branché sur le build normal.
	- `:app` : Android, Compose Material 3, écran provisoire, thème clair/sombre suivant le système.
- Un test de câblage par module ; le test `jvmShared` (chesslib) tourne à la fois sur la JVM et en test hôte Android.
- `./gradlew build` réussit : tests, lint, APK debug et APK release minifié par R8.
- Validée par Mathieu le 2026-11-20.

### Phase 2

- `model` : `Color`, `PieceType`, `Piece`, `Square` (index 0 = a1 à 63 = h8), `Move` (lecture/écriture UCI), `Theme` (73 thèmes à bit fixe), `ThemeSet` (masque sur deux `Long` : `low` bits 0-63, `high` bits 64-127).
- `codec.MoveCodec` : 2 octets gros-boutistes par coup (départ 6 bits, arrivée 6 bits, promotion 3 bits).
- `puzzle.LichessCsv` : découpage strict (11 champs, champs vides finaux conservés, nombre pair de coups) ; `LichessCsvRow.toPuzzle()` échoue sur un thème inconnu.
- `puzzle.Puzzle` : camp du joueur = inverse du trait de la FEN, URL Lichess.
- `rules` : interfaces `ChessRules`, `PositionView`, `ChessPosition` (types du projet uniquement), `defaultChessRules()` en `expect`/`actual` ; implémentation chesslib dans `jvmShared`.
- `puzzle.PuzzleSession` : déroulement d'un problème (voir décisions), état sérialisable `PuzzleSnapshot` pour la reprise.
- `rating` : interface `RatingSystem`, implémentations `Glicko2RatingSystem` et `EloRatingSystem` (choix en phase de design).
- Tests (`commonTest`, exécutés sur JVM et en test hôte Android) : 50 tests par cible ; 104 tests au total sur le projet, tous verts.
	- codec : encodages connus, aller-retour des 4 problèmes de l'extrait et de toutes les combinaisons case/case/promotion, données invalides ;
	- thèmes : correspondance exacte avec les 73 thèmes du CSV réel, bits uniques, mots haut et bas ;
	- CSV : 4 lignes de l'extrait, champs vides finaux, 10/12 champs, coups impairs, nombres et thèmes invalides ;
	- règles : position initiale, export FEN, roque (et ses interdictions), prise en passant (jouée, depuis la FEN, expirée), promotions et sous-promotion, échec, mat, pat, clouage, annulation, copie ;
	- sessions : déroulement complet des 4 problèmes, mat final de 00sHx, mat alternatif sur un problème réel (00Mgf : d8h8# au lieu de d8g8#), erreur puis nouvel essai, coup illégal, promotion, solution coup par coup, recommencer, ordre des tours, reprise depuis l'état ;
	- cote : exemple de l'article de Glickman, sens des mises à jour, bornes de l'écart de cote, formule Elo.
- Validée par Mathieu le 2026-11-20.

### Phase 3

- `:data`, deux bases Room séparées (liées seulement par l'identifiant Lichess) :
	- `PuzzleDatabase` (`puzzles.db`, embarquée dans les assets, lecture seule) : table `puzzle` (id, fen, moves BLOB, rating, themesLow, themesHigh) et index de sélection couvrant `(rating, themesLow, themesHigh, id)` ;
	- `UserDatabase` (`user.db`) : `attempt` (historique, avec cote et thèmes du problème recopiés pour les statistiques), `puzzle_state` (bilan par problème), `player` (cote), `active_session` (problème en cours, pour la reprise) ;
	- `ProgressRepository.recordResult` : tentative, bilan et cote dans une seule transaction ;
	- `PuzzleSelector` : comptage dans une tranche de cote puis tirage d'un rang aléatoire (pas d'`ORDER BY RANDOM()`), tranche élargie de ±100 à ±600 si besoin, problèmes réussis exclus, échoués reproposés après 24 h ;
	- fabriques `createPuzzleDatabase` / `createUserDatabase` pour Android (copie depuis les assets, recopie si la version change) et pour la JVM.
- `:puzzle-builder` : lecture en flux du `.zst`, en-tête vérifié, seuils de qualité, plafond par tranche de 200 points en deux passes (garde les plus populaires), validation de chaque solution par les règles, insertion Room par lots dans une seule transaction, index supprimés puis recréés à l'identique, `VACUUM`, copie dans `app/src/main/assets/puzzles.db`. Rapport : rejets par motif, répartition par tranche et par thème, durées, taille.
- Tests : 13 pour `:data` (JVM, base en mémoire, dont l'annulation d'une transaction), 12 pour le builder (options, plafond, génération de bout en bout sur un `.zst` créé par le test, index recréés, thème inconnu, ligne mal formée). 126 tests au total, tous verts.

- Validée par Mathieu le 2026-11-20 : seuils de départ retenus comme définitifs, délai de 24 h validé.

### Résultat sur le vrai CSV (seuils définitifs)

Commande : `./gradlew :puzzle-builder:run --args="C:/Users/mau/Downloads/lichess_db_puzzle.csv.zst"`

- Seuils : RD ≤ 80, popularité ≥ 90, parties ≥ 250, plafond 30 000 par tranche.
- 6 193 530 lignes lues → **292 090 problèmes retenus** ; rejets : RD 2 600 916, popularité 1 421 356, parties 221 531, plafond 1 657 637, solution invalide 0.
- Répartition : 30 000 par tranche de 600 à 2399 ; 1 314 en 400-599 ; 20 214 en 2400-2599 ; 562 en 2600-2799.
- Les 73 thèmes sont présents ; les plus rares : balestraMate 28, underPromotion 58, vukovicMate 67, superGM 71, castling 88.
- **Seuils des puzzles faciles** (demandés par Mathieu le 2026-11-24, après l'étude volumétrique) : sous 600, RD ≤ 100, popularité ≥ 85, parties ≥ 100 (options `--low-limit`, `--low-max-rd`, `--low-min-popularity`, `--low-min-plays`). Les seuils généraux n'en gardaient que 1 314 sous 600, dont 23 sous 500 ; le CSV en contient environ 85 000 avec ces seuils entre 350 et 599 (environ 1 300 en 350-399, puis le plafond de 30 000 en 400-599). Les tranches à partir de 600 ne changent pas. Base à régénérer (`./gradlew :puzzle-builder:run`) ; le téléphone recopie désormais la base embarquée à chaque mise à jour de l'application.
- **Durée : 27 à 37 s** selon la charge de la machine (passe 1 ≈ 7 s, passe 2 ≈ 19 à 27 s).
- **Fichier : 36,8 Mo** ; compressé à 20,3 Mo dans l'APK release (25,3 Mo au total).
- Effet des index sur la passe 2 : avec l'index simple sur `rating`, négligeable (< 1 s) ; avec l'index couvrant, 30,2 s en le gardant contre 18,9 s en le supprimant puis recréant (0,3 s) → suppression par défaut, `--keep-indexes` pour l'autre mode.
- Sélection mesurée sur PC (Python/SQLite) dans la tranche 1400-1600 : 2 ms sans filtre, 4 ms avec un filtre de thème (200 ms avec l'index simple, d'où l'index couvrant, +4,4 Mo).

### Statistiques du CSV Lichess (fichier du 2026-11-20)

- 6 193 530 problèmes, aucune ligne mal formée, aucun nombre de coups impair.
- Cotes de 399 à 3330 ; solutions de 2 à 34 demi-coups (2 : 921 479, 4 : 3 132 447, 6 : 1 628 493, 8 : 364 028, au-delà : < 150 000).
- 73 thèmes : masque sur deux colonnes `INTEGER`.

### Phase 4

- Terminée le 2026-11-20 : direction « Accent pleine largeur », maquettes rendues (`docs/design/maquettes/`), `docs/DESIGN.md` complet ; Mathieu a lancé la phase 5.

### Phase 5 — écran de jeu

- `GameController` (logique sans Android, testée) : premier coup de l'adversaire après une pause, toucher-toucher et glisser-déposer, promotion, bon coup / mauvais coup / mat alternatif, indice, recommencer, suivant, enregistrement du résultat dès qu'il est connu (une seule fois), sauvegarde après chaque coup et reprise exacte.
- `GameViewModel`, `GameScreen` (Compose) : échiquier pleine largeur animé (`ui/board/ChessBoard`), orientation selon le camp du joueur, retour haptique (Confirm/Reject), promotion, volet de bilan (cote, thèmes en français, lien Lichess).
- `AppContainer` : injection manuelle ; la base des problèmes est copiée explicitement depuis les assets au premier lancement (`installPuzzleDatabase`, version mémorisée dans `puzzles.db.version`) au lieu de `createFromAsset`.
- Thème de production (`ui/theme`), noms des 73 thèmes en ressources (`res/values/theme_names.xml`, `ui/ThemeNames.kt`, générés).
- Tests : 9 tests de `GameController` ; captures de l'écran réel (`app/src/screenshotTest/.../GameScreenShots.kt`). 177 tests au total, tous verts.

### Phase 5 — autres écrans (à la demande de Mathieu, tous d'un coup)

- Navigation maison (`navigation/Navigation.kt`) : pile d'écrans dans un ViewModel d'activité, sauvegardée dans `SavedStateHandle` (reprise après la mort du processus), un `ViewModelStore` par écran libéré au retour ; barre du bas Accueil / Historique / Statistiques (le retour depuis un onglet ramène à l'accueil). Pas de bibliothèque de navigation (aurait demandé une validation).
- Modes de l'écran de jeu (`GameMode`) : continu (reprend le problème en cours), ciblé (thèmes, plus facile / mon niveau / plus difficile ou tranche précise), rejeu d'un problème de l'historique puis des autres problèmes non réussis (jamais noté).
- Écrans : choix du niveau (premier lancement, ou depuis les réglages), accueil (problèmes résolus, cote, carte « Reprendre »), entraînement ciblé (nombre de problèmes correspondants), historique (par jour, onglets, rejeu), statistiques (courbe par période, réussite par thème, au moins 3 tentatives), réglages (thème, vibration, coordonnées, niveau, crédits ; sons affichés « bientôt disponible »).
- Réglages stockés dans les `SharedPreferences` (`settings/SettingsStore.kt`), sans DataStore.
- Durées écoulées formatées en français quelle que soit la langue du système.
- Chaque écran a un contenu sans état (`HomeContent`, `HistoryContent`…) capturé dans `app/src/screenshotTest/.../AppScreenShots.kt`.
- Tests : 12 tests de `GameController`, 4 tests de navigation ; 203 tests au total, tous verts.
- Non fait : sons (aucun fichier audio), animations de transition entre écrans.

### Phase 5 — retours de Mathieu après le premier essai (2026-11-20)

- Animations : toutes les pièces déplacées glissent (calcul de la différence entre deux positions), prises en fondu, 300 ms.
- Mauvais coup : montré sur l'échiquier avec la pastille d'erreur, puis annulé en glissant (0,9 s) ; le joueur ne peut pas jouer pendant ce temps.
- Bilan : plus de volet par-dessus l'échiquier ; résultat dans le message du haut, détail sous l'échiquier, Recommencer + Suivant en bas.
- Lien « Voir sur Lichess » retiré du bilan à la demande de Mathieu : écart assumé avec la spécification (fonctionnalité « lien pour ouvrir le problème sur Lichess »).

### Phase 5 — validée par Mathieu le 2026-11-20

- Derniers retours appliqués : boutons de l'accueil plus petits (côte à côte, 48 dp), navigation en pilule flottante comme PatrimoinePlus.

### Phase 6 — finitions

- Release : R8 (`isMinifyEnabled`, `isShrinkResources`), signature lue dans `chessplus.keystore` / `chessplus.keyAlias` / `chessplus.keyPassword` (gradle.properties de l'utilisateur ou local.properties), à défaut clé de debug ; bibliothèques natives limitées à `arm64-v8a`.
- Taille : APK release 23,4 Mo (dont la base de problèmes, 38,6 Mo compressés à ~20 Mo) ; APK debug 57 Mo.
- Hors connexion : aucune permission réseau dans le manifeste final (seule `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, interne à AndroidX).
- R8 : constructeurs Room passés explicitement (pas de réflexion) ; chesslib sans réflexion, mais ses énumérations sont gardées (`Square.valueOf` à la lecture des FEN).
- Performance : l'échiquier ne se recompose plus à chaque image pendant une animation ou un glisser (lecture de l'avancement au placement et au dessin).
- Activité verrouillée en portrait (décision de design, oubliée jusque-là).
- Dépôt public https://github.com/Maubin76/ChessPlus (sans licence, à la demande de Mathieu ; commits avec l'adresse noreply GitHub).
- CI GitHub Actions sur le modèle de PatrimoinePlus (`.github/workflows/ci.yml`) : tests, APK debug, base générée depuis le CSV Lichess (cache mensuel), test de fumée de l'APK release sur émulateur Android 16, numéro de version dans `gradle.properties` (`chessplus.version`, `chessplus.versionCode`) augmenté par la CI, APK signé (secrets `KEYSTORE_BASE64`, `KEY_ALIAS`, `KEY_PASSWORD`, créés par Mathieu le 2026-11-23 avec la clé `chessplus.jks`), release GitHub. Les captures des @Preview ne sont pas validées en CI (rendu dépendant du système).
- Retours après le premier test sur le S24 (police agrandie) : libellés raccourcis et sur une ligne (« Ciblé », « Reprendre »), captures en police agrandie de 30 % ajoutées ; transitions entre écrans (`AnimatedContent`, ViewModels des écrans quittés libérés après l'animation) ; enfoncement animé au clic (`ui/components/Press.kt`).

### Phase 6 — validée par Mathieu le 2026-11-23

- Test complet de l'APK release v0.1 (signé avec `chessplus.jks`) sur son Galaxy S24 : hors connexion, reprise après interruption et après la mort du processus, fluidité. Tout est bon.

## Reste à faire

Icône « Halo » intégrée le 2026-11-23 (choix de Mathieu parmi dix propositions, `docs/design/icones/`) ; palette verte B appliquée le même jour (accents et échiquier verts, `docs/design/vert/propositions-vert.png`).

Décisions du 2026-11-24 : la famille « Évaluation et origine » est gardée dans l'Entraînement ; les anciennes maquettes de la phase 4 (`design/preview`) et les icônes Material sont supprimées ; trois styles de pièces.

Points en suspens (à rappeler à Mathieu) :

- sons (réglage retiré avec la refonte ; à réintroduire avec des sons libres de droits) ;
- paramètres Glicko-2 (tau 0,75, écart des problèmes 75, écart du joueur entre 45 et 350) à confirmer à l'usage.

Évolutions envisagées après la V1 (spécification) : séries chronométrées, objectif quotidien, packs de problèmes téléchargeables par tranche de cote, application desktop (`:core` et `:data` sont déjà multiplateformes).

Fonctionnement des releases : chaque mise à jour de `main` publie une nouvelle version, y compris un push forcé sans nouveau commit ; ajouter `[skip ci]` au message d'un commit qui ne doit pas en produire.

Branches (décision de Mathieu le 2026-11-23) : le développement après la V1 se fait sur `road-to-v2`, qui ne déclenche pas la CI ; `main` reste sur la v1.0 (`206d6f7`) jusqu'à ce que Mathieu demande de fusionner. L'icône Halo et la palette verte sont sur `road-to-v2` uniquement.

Refonte graphique (design system fourni par Mathieu le 2026-11-23, dossier local `chessplus-design/` non versionné) : tous les écrans repris sur `road-to-v2` ; nouvelles fonctions déduites des maquettes (puzzle du jour, Solution, Retourner, Passer, confirmation des coups, enchaînement automatique, difficulté, thèmes d'échiquier, notation SAN dans `:core`). Captures à faire valider ; détail et écarts dans `docs/DESIGN.md`.

Modes de jeu (demandés par Mathieu le 2026-11-23) : accueil en groupes Entraînement (Arcade, Ciblé) et Défis (Survie, Rush), défis sans effet sur la cote, records enregistrés (base utilisateur v3). Indice en deux temps (pièce, puis coup). Implémentés sur `road-to-v2`, maquettes à faire valider ; détail dans `docs/DESIGN.md`.

Statistiques (demandées par Mathieu le 2026-11-23, toutes les suggestions retenues) : implémentées sur `road-to-v2` (écran en sections, fiche par thème, tuiles de l'accueil, base utilisateur v2 avec durée et coup de l'échec, migration testée). Maquettes à faire valider par Mathieu (captures `StatsScreenShotsKt`) ; détail dans `docs/DESIGN.md`.

## Décisions prises

### Versions (choisies le 2026-11-20, stables et publiées depuis au moins deux semaines)

| Élément | Version | Remarque |
| --- | --- | --- |
| Gradle | 9.8.2 | 9.9.x trop récent |
| Android Gradle Plugin | 9.5.1 | |
| Kotlin | 2.4.21 | |
| KSP | 2.3.13 | |
| Room | 2.8.5 | |
| androidx.sqlite (bundled) | 2.7.1 | |
| Coroutines | 1.11.0 | |
| Compose BOM | 2026.09.00 | 2026.11.01 trop récent |
| activity-compose | 1.13.0 | |
| lifecycle | 2.11.0 | |
| core-ktx | 1.19.1 | |
| chesslib | 1.3.7 | publié uniquement sur JitPack, licence Apache-2.0 |
| zstd-jni | 1.5.7-25 | |
| JUnit | 4.13.2 | |

### Choix techniques de la phase 1

- **Plugin Android des modules KMP** : AGP 9 n'accepte plus `com.android.library` avec le plugin Kotlin Multiplatform. `:core` et `:data` utilisent donc le plugin `com.android.kotlin.multiplatform.library`, dont la cible se déclare avec `kotlin { android { … } }` au lieu de `androidTarget()`. Le résultat est le même (cibles Android et JVM).
- **Source set `jvmShared`** : créé par le template de hiérarchie Kotlin, avec un filtre sur les compilations JVM et Android (`withAndroidTarget()` ne reconnaît pas la cible du nouveau plugin). Tests associés dans `jvmSharedTest`.
- **Kotlin dans `:app`** : AGP 9 intègre Kotlin, le plugin `org.jetbrains.kotlin.android` n'est pas appliqué.
- **JitPack** : déclaré dans `settings.gradle.kts` en `exclusiveContent`, limité au groupe `com.github.bhlangonijr`.
- **SDK** : application pour Android 16 uniquement (décision de Mathieu) : `minSdk` 36, `targetSdk` 36. `compileSdk` 37, exigé par core-ktx 1.19 et Compose 1.12 (sans effet sur les appareils visés).
- **JVM** : toolchain 21, bytecode cible 17.
- **Console du builder** : la tâche `run` force `stdout.encoding`/`stderr.encoding` en UTF-8, sinon les accents sont corrompus sous Windows.
- **Package** : `com.chessplus` (`.core`, `.data`, `.builder`, `.app`), identifiant `com.chessplus.app` (validé).
- **Spécification** : le prompt d'origine a été déplacé dans `docs/SPEC.md`, référencé depuis `CLAUDE.md`.
- **Paramètres des `override`** : ils gardent le nom du supertype (validé) ; le préfixe `in` s'applique à toutes les autres fonctions.
- **Constantes** : les `val` immuables de `companion object` prennent aussi le préfixe `k` (`Square.kAll`, `ThemeSet.kEmpty`).

### Outils de la phase de design

- Plugin `com.android.compose.screenshot` 0.0.1-alpha16 (validé par Mathieu, développement uniquement) : `./gradlew :app:updateDebugScreenshotTest` rend les `@PreviewTest` de `app/src/screenshotTest` dans `app/src/screenshotTestDebug/reference/`. Il impose `unitTests.isIncludeAndroidResources = true` et des tests unitaires sur la variante release.

- Ressources ajoutées à `:app` pour les maquettes (et réutilisables en phase 5) : police `res/font/inter.ttf` (variable, OFL), pièces cburnett converties en `VectorDrawable` (`res/drawable/piece_*.xml`), icônes Material Symbols Rounded (`res/drawable/ic_*.xml`), générées par un convertisseur SVG jetable.

- Les planches `docs/design/direction-*.png` sont générées par un script Python jetable (Pillow, hors dépôt) : rendu des SVG des pièces Lichess, polices OFL (Playfair Display, Inter, DM Serif Display, DM Sans, Manrope), icônes Material Symbols (Apache 2.0). Les maquettes définitives seront des `@Preview` Compose (étape 4).

### Choix techniques de la phase 3

- **Deux fichiers de base** plutôt que deux groupes de tables dans un même fichier : la base des problèmes est remplacée en bloc depuis les assets (incrémenter `PuzzleDatabase.kVersion`), la base utilisateur n'est jamais touchée.
- **Plafond par tranche** : ajouté parce que les seuils seuls donnent soit des millions de problèmes, soit une répartition très déséquilibrée.
- **Validation par les règles** dans le builder : chaque solution retenue est rejouée avec chesslib (aucun rejet sur le CSV actuel).
- **Thèmes inconnus** : vérifiés sur toutes les lignes, y compris celles rejetées par les seuils.
- **Journal SQLite** en mode `TRUNCATE` pour le builder : fichier autonome, sans `-wal`.
- `puzzles.db` est exclu de git en attendant la décision de Mathieu.
- `-Xexpect-actual-classes` activé dans `:data` (constructeurs Room en `expect object`).

### Choix techniques de la phase 2

- **Thèmes** : chaque thème a un bit fixe déclaré explicitement (pas l'ordinal) ; on n'en change jamais, on en ajoute.
- **Session de problème** :
	- la session ne joue jamais le coup de l'adversaire d'elle-même : l'interface appelle `playOpponentMove()` quand le statut vaut `OpponentToMove`, après son animation ;
	- un mauvais coup légal n'est pas joué sur l'échiquier (l'interface peut l'animer puis le retirer) ; le joueur réessaie depuis la même position ;
	- un coup illégal est refusé sans compter d'erreur ;
	- un autre coup légal qui donne mat termine le problème avec succès ;
	- `result` passe à `Failure` dès la première erreur ou aide et n'en change plus ; `Success` seulement si le problème est terminé sans erreur ni aide ;
	- « recommencer » revient à la FEN de départ en gardant l'échec ;
	- la reprise rejoue les coups à partir de `PuzzleSnapshot` (id, coups joués, mat alternatif, compteurs).
- **Glicko-2** : chaque problème est une période de notation d'une partie ; écart de cote des problèmes fixé à 75 (non stocké en base), tau 0,75, écart du joueur borné entre 45 et 350. L'écart se stabilise vers 60 en pratique. Valeurs provisoires, à confirmer en phase de design avec le choix de l'algorithme.

## Questions ouvertes

- Aucune pour la V1. `puzzles.db` reste hors de git : la CI la génère pour les releases, et le builder la régénère en local. La copie de la base depuis les assets (copie explicite, `installPuzzleDatabase`) est vérifiée sur le téléphone de Mathieu.
