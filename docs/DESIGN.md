# Design de ChessPlus

Ce document fait foi pour l'implémentation des écrans (phase 5). Il ne contient que des choix validés par Mathieu ; les propositions en attente sont dans `docs/PROGRESS.md`.

## Design system ChessPlus (fourni par Mathieu le 2026-11-23, maquettes à valider sur l'appareil)

Source : dossier local `chessplus-design/` (non versionné, exclu par `.git/info/exclude`) : README, captures `screens/`, consignes `guidelines/`, jetons `tokens/tokens.json`, maquettes HTML `mockups/`. Il remplace l'ambiance « Calm », la direction « Accent pleine largeur », la palette verte B, la typographie Inter seule et les icônes Material Symbols décrites plus bas, qui restent comme historique.

- **Jetons** : `ui/theme/ChessPlusTokens.kt` est le fichier Kotlin généré du design system, repris tel quel (seul le paquet change ; il ne suit donc pas les conventions de nommage du projet). `ChessPlusTheme.colors / .typography / .spacing / .radius` ; aucun écran n'écrit de couleur en dur.
- **Rayons** : `tokens.json` (3 / 6 / 10 / 20 dp) fait foi. Les captures `screens/*.png` ont été rendues avec un `tokens.css` périmé (cartes à 4 px, barre de navigation sans arrondi, couleur `streak` absente) : l'application suit `tokens.json`.
- **Polices embarquées** (OFL) : Space Grotesk (titres), Inter (texte), JetBrains Mono (chiffres, coups, chronos) ; polices variables dans `res/font/`.
- **Icônes au trait** 1,6 sur grille 24 (`res/drawable/ic_ln_*.xml`), converties des tracés `kIcons` des maquettes ; check, close et rejouer dessinées dans le même style.
- **Navigation** : barre flottante à trois onglets, Accueil, Stats, Réglages. L'historique n'est plus un onglet : il s'ouvre depuis les statistiques (ligne « Historique »).
- **Ton** : tutoiement, « puzzle » au lieu de « problème », « classement » au lieu de « cote », retours factuels sans point d'exclamation.
- **Accueil** (maquette) : date, série de jours (flamme), puzzle du jour, liste des modes Arcade, Rush (3 minutes, comme la maquette), Survie, Entraînement (ex-ciblé ; valeur à droite : nombre de thèmes, 73), mention hors ligne. La carte « Reprendre » et le tableau de bord disparaissent : l'Arcade reprend le puzzle en cours.
- **Widget** (demandé par Mathieu le 2026-11-24) : widget 4 × 2 de l'écran d'accueil du téléphone (RemoteViews, sans dépendance) aux couleurs du design system, clair ou sombre : « Objectif du jour 3/5 » et sa barre, puis « Puzzle du jour », son thème et son état (« Résolu » en `success`, sinon « Résoudre » en `accent`). Toucher le puzzle l'ouvre directement, toucher le reste ouvre l'application. Mis à jour à chaque puzzle terminé, à chaque changement d'objectif et toutes les 30 minutes.
- **Sauvegarde de la progression** (demandée par Mathieu le 2026-11-24) : Réglages > Données. « Exporter ma progression » écrit une copie complète de la base utilisateur (`VACUUM INTO`, fichier `chessplus-progression-AAAAMMJJ.db`) à l'endroit choisi ; « Importer une progression » demande confirmation, vérifie le fichier (base ChessPlus d'une version connue, les plus anciennes sont migrées), puis redémarre l'application pour le mettre en place avant l'ouverture de la base. Les réglages ne font pas partie de la sauvegarde.
- **Retours haptiques et visuels** (demandés par Mathieu le 2026-11-24) : vibreur d'Android (plus net que le retour d'interface, permission VIBRATE) : clic franc quand le dernier coup d'un puzzle est trouvé (même après une erreur), deux impulsions sèches sur un mauvais coup ; plus de vibration sur les coups intermédiaires. En même temps, la case d'arrivée s'illumine en `success` ou en `danger` (0,7 s) et, sur une erreur, l'échiquier tremble brièvement. Réglage « Vibration ».
- **Sons** (demandés par Mathieu le 2026-11-24) : créations ChessPlus synthétisées par programme (`res/raw/sound_*.wav`) ; le jeu de sons « standard » de Lichess n'est pas libre et les autres sont sous AGPLv3+. Pièce posée (coup du joueur ou de l'adversaire, solution), prise, mauvais coup, puzzle réussi. Réglage « Sons » dans le groupe Échiquier, activé par défaut ; lecture par SoundPool.
- **Évolution des défis** (demandée par Mathieu le 2026-11-24) : section « Défis » des statistiques, sous les records : une courbe des scores des 30 dernières parties de Survie et de Rush, avec le record et le nombre de parties.
- **Revue de la solution** (demandée par Mathieu le 2026-11-24) : une fois un puzzle terminé (hors défis), une barre « Solution · Coup 3/4 » avec quatre boutons (début, précédent, suivant, fin) permet de rejouer la solution coup par coup, de la position avant le coup de l'adversaire jusqu'au dernier coup ; les pièces glissent d'une position à l'autre, le coup affiché est souligné dans la notation (toute la ligne, les coups à venir atténués). « Fin » revient à la position réelle.
- **Analyse des parties** (fusion d'AnalyzePlus, étape 4, 2026-12-10 ; design d'AnalyzePlus, lui-même repris de ChessPlus) :
	- **Navigation** : quatrième onglet « Analyse » dans la barre flottante (Accueil, Analyse, Stats, Réglages), icône loupe au trait (création ChessPlus, absente des maquettes). L'écran d'analyse d'une partie est sans barre, comme le jeu.
	- **Onglet Analyse** : titre « Analyse » et chip du pseudo ; sans pseudo, carte « Tes parties Chess.com » avec champ et bouton principal ; sinon « Tes dernières parties » (API publique, 30 au plus sur trois mois), vues du côté du joueur : tuile GAIN / PERTE / NULLE (`success` / `danger` / neutre sur `surfaceSunken`), carré du camp de l'adversaire, pseudo et classement, cadence et ancienneté, coche `accent` et précision si déjà analysée ; lignes fantômes pendant le chargement, erreur avec « Réessayer ». « Autre partie » : champ « Lien ou numéro de partie » et bouton secondaire « Analyser », erreur en `danger`, rappel du partage. « Parties analysées » : les autres parties gardées, avec les deux précisions en mono.
	- **Écran d'analyse** : barre du haut « Analyse · C41 » et Retourner ; bandeaux des joueurs (carré du camp, titre en étiquette, pseudo, classement, pendule en chip, mise en avant `accentSoft` / `accent` pour le camp au trait) ; **barre d'évaluation verticale à gauche** (16 dp, `pieceWhite` / `pieceBlack`, évaluation en mono du côté du camp qui mène) et l'échiquier de ChessPlus (thème, pièces, coordonnées, glissement des pièces) avec la **flèche du meilleur coup** (`accent`, 78 %) quand le coup joué ne l'était pas et la **pastille de classification** au coin de la case d'arrivée ; commentaire dans la carte de retour (filet de la couleur de la classification, verdict, coup, « Meilleur : », meilleure suite ou suite prévue) ; Bilan (ouverture, deux tuiles de précision, graphique d'évaluation touchable avec repères carrés, décompte des classifications) ; Coups en grille (pastille, coup, évaluation) ; en bas, progression de l'analyse ou erreur du moteur, puis la navigation de la revue de solution (début, précédent, suivant, fin).
	- **Analyse en deux passes** (demandée par Mathieu le 2026-12-10) : une passe rapide (profondeur 12, au plus 0,2 s par position) donne un « Bilan provisoire » en quelques secondes ; la passe normale (vitesse des réglages) affine ensuite chaque position, le bilan est recalculé toutes les 8 positions affinées, et la partie n'est enregistrée qu'une fois l'affinage terminé. Barre du bas : « Analyse rapide 12/34 », puis « Affinage de l'analyse 9/30 ». Les positions de la théorie (avant la dernière atteinte par un coup théorique) gardent l'analyse rapide : sur les 50 parties de calibrage, 6 à 9 % des positions, pour un écart moyen inchangé (3,66 chez les joueurs forts, 6,07 → 6,09 vers 1200).
	- **Classement estimé et réponse de l'adversaire** (demandés par Mathieu le 2026-12-17) : dans le bilan, sous la précision de chaque joueur, « Classement estimé » et le nombre en mono (`RatingEstimate` : classement Chess.com de la partie décalé de 25 points par point de précision au-dessus ou au-dessous de la moyenne de ce niveau, 66,8 + 0,0058 × classement d'après les parties de calibrage ; décalage plafonné à ± 600, arrondi à la dizaine ; rien sans classement). Sur une imprécision, une erreur, une occasion manquée ou une gaffe, l'échiquier montre, en plus de la flèche `accent` du coup qu'il fallait jouer, une flèche bleue (`moveClasses.reply`, #1E6FD9 en clair, #5FA2F0 en sombre) : la meilleure réponse de l'adversaire après le coup joué, qui explique la faute ; commentaire inchangé (choix de Mathieu). Deux flèches opposées sur les mêmes cases (prise et reprise) sont décalées chacune sur sa droite.
	- **Exploration de variantes** (demandée par Mathieu le 2026-12-18) : une fois la partie entièrement analysée, l'échiquier de l'analyse devient jouable (toucher ou glisser, points des coups possibles, choix de la pièce de promotion de l'écran de jeu) ; un rappel discret « Joue un coup sur l'échiquier pour explorer une variante. » sous le commentaire. Un coup qui suit la partie avance simplement ; un autre coup ouvre une variante, traitée comme une partie à part entière : barre d'évaluation, classification et pastille, flèches verte et bleue, commentaire, comme pour la partie. Carte « Variante » (bordure `accent`) sous le commentaire : coups depuis l'embranchement avec classification et évaluation, « Analyse… » tant que le moteur calcule ; navigation du bas limitée à la variante (« Variante 2/2 ») et bouton « Revenir à la partie ». Rejouer depuis une position de la variante remplace la suite ; toucher un coup de la partie ou le graphique quitte la variante. Pendules figées à l'embranchement. Analyse par un moteur propre à l'écran (vitesse des réglages, deux lignes), arrêté quand l'écran est quitté ; la variante n'est pas enregistrée.
	- **Volets latéraux** (demandés par Mathieu le 2026-12-18, pour mieux gérer l'espace) : l'écran principal garde la barre du haut, les bandeaux des joueurs, la barre d'évaluation et l'échiquier, puis le commentaire du coup, la carte « Variante » (ou le rappel pour en ouvrir une), « Réessayer tes erreurs » et la barre du bas ; rien d'autre (choix de Mathieu). Un balayage vers la droite fait glisser depuis la gauche le volet **Bilan** (ouverture, précisions et classements estimés, graphique d'évaluation, classifications) ; vers la gauche, depuis la droite, le volet **Coups** (graphique d'évaluation, puis tous les coups ; le coup affiché reste visible). Les volets couvrent 80 % de la largeur, fond `surface` et filet `line` sur le bord intérieur, sans ombre ; ils suivent le doigt et, lâchés au-delà de 30 %, s'ouvrent en entier (240 ms), sinon se referment. Le reste de l'écran est voilé (`ink` à 40 %) ; le toucher, le retour d'Android ou un balayage inverse referme. Le balayage part de la zone sous l'échiquier seulement : sur l'échiquier il déplace les pièces, et les bords restent au geste « retour » d'Android. Pas de bouton d'ouverture (choix de Mathieu). Le graphique d'évaluation figure dans les deux volets ; pendant une variante, il marque l'embranchement. Toucher un coup ou un point du graphique dans un volet affiche la position et referme le volet (demandé par Mathieu le 2026-12-18).
	- **Jouer la suite du commentaire** (demandé par Mathieu le 2026-12-18, option « en variante » retenue) : toucher le commentaire revient à la position d'où part sa suite (avant le coup s'il est imparfait, « Meilleure suite » ; après sinon, « Suite prévue »), puis joue ses 4 premiers demi-coups en variante, un par seconde, avec l'animation des pièces ; la carte « Variante » et « Revenir à la partie » servent ensuite comme pour une variante jouée à la main. Toucher de nouveau le commentaire, l'échiquier, la navigation ou un coup de la partie arrête la lecture. Le rappel sous le commentaire le mentionne.
	- **Analyse en arrière-plan** (demandée par Mathieu le 2026-12-10, service Android et moitié des cœurs retenus) : une file unique pour l'application (`AnalysisQueue`), un seul Stockfish qui analyse les parties l'une après l'autre, y compris hors de l'écran d'analyse ou de l'application (service au premier plan `AnalysisService`, type `specialUse`). Dans l'onglet Analyse, chaque dernière partie non analysée porte un « + » (ajout à la file), une horloge si elle attend (toucher la retire), son avancement en `accent` si elle est en cours ; « Tout analyser » dans l'en-tête de la liste ; une carte « Analyse en arrière-plan » en haut de l'onglet montre la partie en cours, le rang dans la série, la progression et « Arrêter ». La partie affichée dans l'écran d'analyse passe en tête de file (celle en cours reprend juste après) et a tous les cœurs sauf un ; les autres tournent sur la moitié des cœurs, pour garder les puzzles fluides. Notifications : avancement discret pendant le travail (avec « Arrêter »), puis « Analyses terminées » quand la file se vide, sauf si la seule partie analysée était affichée ; elle ouvre l'onglet Analyse. L'autorisation des notifications est demandée au premier ajout à la file. Une analyse arrêtée garde son bilan provisoire à l'écran, avec « Analyser » pour la relancer.
	- **Analyse automatique de la nuit** (demandée par Mathieu le 2026-12-11 ; autorisation « Alarmes et rappels » et lancement quel que soit l'état de la batterie retenus) : réglage « Analyse automatique » (désactivé par défaut, grisé sans pseudo Chess.com) et « Heure de l'analyse » (3 h par défaut). À l'heure choisie, une alarme exacte démarre le service d'analyse (seule façon permise par Android de lancer un service au premier plan depuis l'arrière-plan) ; il télécharge les dernières parties et confie à la file, sans bruit, celles terminées dans les 24 heures qui ne sont ni analysées ni déjà dans la file. Le service garde le processeur éveillé (verrou de réveil, 3 h au plus). Au réveil, une notification discrète (canal « Analyse de la nuit », importance basse : ni son ni vibration) annonce les parties analysées ; si une partie demandée par le joueur rejoint la série, la notification normale est utilisée. Sans l'autorisation, une ligne « Autoriser l'analyse à heure fixe » ouvre l'écran d'Android ; l'alarme est reprogrammée au retour, au redémarrage, à la mise à jour et au changement d'heure. Chess.com injoignable : la nuit est sautée, sans message. Réglage « Batterie minimale » (ajouté le 2026-12-11 à la demande de Mathieu ; Aucune, 20, 30, 50 ou 70 %, 30 % par défaut) : sous le seuil, la nuit est sautée, sauf si le téléphone est en charge.
	- **Classifications** : palette `MoveClassColors` (`ChessPlusTheme.moveClasses`), clair et sombre (valeurs dans `ui/theme/MoveClassColors.kt`) : meilleur = vert `success`, erreur = orange, gaffe = rouge `danger` ; pastilles **carrées** (`radiusXs`) à annotation en mono (!!, !, ?!, ?, ??) ou icône pleine (étoile, coche, livre, croix).
	- **Champ de saisie** `InputField` (composants) : `surfaceRaised`, filet `lineStrong`, filet `accent` de 1,5 dp au focus.
	- **Notation** : lettres anglaises (« Nf3 ») partout, comme les puzzles (décision de Mathieu le 2026-12-10).
	- **Réglages** : section « Analyse » (avant Apparence) : « Pseudo Chess.com » (ligne avec la valeur ou « Aucun », fenêtre de saisie) et la vitesse en contrôle segmenté (Rapide, Normal, Approfondi) avec sa durée indicative.
	- **Partage** : un lien partagé depuis l'application Chess.com ouvre directement l'analyse de la partie, par-dessus l'onglet Analyse ; un texte qui n'est pas un lien s'affiche dans l'onglet avec son erreur.
- **Mes erreurs** (fusion d'AnalyzePlus, étape 5, 2026-12-10, décision 3 du plan) : nouveau mode de la partie puzzles, ligne de l'accueil après Révision (icône loupe, « Mes erreurs », « Les positions où tu t'es trompé dans tes parties », à droite le nombre d'erreurs pas encore retrouvées). Contenu : les gaffes, erreurs et occasions manquées du joueur (camp de son pseudo Chess.com) dans ses parties analysées, des plus récentes aux plus anciennes ; chacune devient un puzzle de deux coups : le coup de l'adversaire dans la partie est rejoué, puis le joueur cherche le bon coup. L'écran de jeu de ChessPlus tel quel (chrono, carte de retour, Indice puis Solution, Passer, sons, vibrations, éclat de la case, bilan et récapitulatif de la session), avec « Coup 14 » à la place du numéro et « Tu as joué » + pastille + coup (« ? f6 ») à la place du classement. Validation : le meilleur coup, la deuxième ligne du moteur si elle perd moins qu'un coup « excellent », ou tout autre coup que Stockfish juge à moins d'un coup « excellent » (profondeur 18, 0,8 s ; « Le moteur examine ton coup… » pendant l'examen ; sans moteur, le coup est refusé). Une erreur retrouvée du premier coup, sans indice, sort de la liste ; une erreur ratée reste ; chaque erreur revient une fois au plus par session (« Tu as rejoué toutes tes erreurs. »). Sans effet sur le classement, et rien n'est enregistré dans les statistiques, l'historique ni l'objectif quotidien (ce ne sont pas des puzzles de la base). Depuis l'écran d'analyse, « Réessayer tes erreurs » (sous le commentaire : nombre de positions et de positions retrouvées) lance le mode limité à la partie affichée, du côté du pseudo ou, à défaut, du camp vu en bas.
- **Essai du moteur** (fusion d'AnalyzePlus, étape 1, 2026-12-10) : ligne « Moteur d'analyse » dans Réglages › À propos, avant les crédits. Au repos : « Stockfish 19 · touche pour l'essayer » ; touchée, elle analyse la position de départ (« Analyse de la position de départ… ») puis affiche « Profondeur 20 en 1,3 s · meilleur coup e4 · 7 cœurs », ou « Indisponible sur cet appareil (processeur ARM 64 bits requis) » / « Le moteur n'a pas répondu ». Crédits : Stockfish 19 (GPLv3).
- **Révision** (demandée par Mathieu le 2026-11-24) : répétition espacée des puzzles ratés. Tout échec hors défis (Arcade, Entraînement, puzzle du jour, Révision, rejeu) place le puzzle au premier palier, à réviser le lendemain ; chaque réussite d'un puzzle arrivé à échéance le fait passer au palier suivant (7 puis 30 jours), et à la troisième réussite il est maîtrisé et quitte la file ; un nouvel échec le fait redescendre d'un palier seulement et le remet au lendemain ; une réussite avant l'échéance ne change rien. File plafonnée à 200 puzzles : ceux des paliers les plus bas, ratés depuis le plus longtemps, en sortent (protéger les paliers avancés est indispensable : en évinçant seulement les plus anciens, la simulation n'aboutissait à aucune maîtrise, la file se renouvelant en un mois alors que le dernier palier en dure un). Révisé le 2026-11-24 après l'étude volumétrique (`docs/VOLUMETRIE.md`) : avec 5 paliers, un retour au premier palier à chaque échec et les défis, la file grossissait sans fin. Les échéances tombent en début de journée locale. À la migration (base utilisateur v5), les puzzles ratés jamais réussis entrent dans la file. Sur l'accueil, ligne « Révision » sous l'Arcade avec le nombre de puzzles à réviser ; l'écran enchaîne les puzzles arrivés à échéance, les plus avancés d'abord (les plus proches d'être maîtrisés), puis du plus ancien au plus récent, avec la confirmation de fin de session et son récapitulatif ; « Rien à réviser. Reviens plus tard. » quand la file du jour est vide (texte court pour tenir sur deux lignes avec une grande police). Sans effet sur le classement (puzzles déjà joués).
- **Puzzle du jour** (modifié par Mathieu le 2026-11-24) : un puzzle par date, tiré à la première demande autour du classement (graine = date) puis conservé (table `daily_puzzle`, base utilisateur v4) ; noté s'il n'a jamais été joué. Les puzzles du jour **ne s'enchaînent pas** : ni « Passer », ni « Puzzle suivant », ni enchaînement automatique. Une fois le puzzle terminé, un **calendrier** remplace le bilan : un mois à la fois (12 mois en arrière au plus), jours résolus pleins en `accent`, aujourd'hui cerclé, jour affiché en `accentSoft`, jours à venir inactifs ; toucher un jour charge son puzzle. Un jour compte comme résolu quand son puzzle a été réussi au moins une fois. Sur l'accueil, la carte s'intitule « Aujourd’hui » (plus court que « Puzzle du jour », qui était coupé à côté de « ✓ Résolu » sur le S24), affiche « ✓ Résolu » et propose « Rejouer » (bouton secondaire) une fois le puzzle d'aujourd'hui réussi. Le puzzle du jour ne touche plus au puzzle en cours de l'Arcade.
- **Jeu** (maquette) : chrono du puzzle (Arcade, Entraînement, rejeu), compte à rebours (Rush) ou vies (Survie) en chip ; numéro du puzzle (remplacé par l'étiquette du thème en Entraînement) et camp au trait à gauche ; classement du puzzle bien en vue à droite, dans tous les modes (« CLASSEMENT » puis la valeur en mono, taille `heading` ; demandé par Mathieu le 2026-11-24) ; étiquette du thème principal affichée **seulement en Entraînement** (décision de Mathieu le 2026-11-24 : ailleurs, ce serait un indice ; la maquette la montrait en Arcade) ; notation SAN ; carte de retour à bordure `success` / `danger` ; bilan de la session (réussis, ratés, variation du classement) ; actions Indice (pièce à jouer cerclée d'`accent`), Solution (joue le coup), Retourner, Passer (un puzzle non terminé compte comme raté). « Recommencer » et le volet de bilan disparaissent ; une fois le puzzle terminé, bouton principal « Puzzle suivant ». Pas d'indice ni de solution en défi ; Passer y compte comme une erreur.
- **Objectif quotidien** (demandé par Mathieu le 2026-11-24) : nombre de puzzles à réussir par jour (3, 5, 10, 15, 20 ou 30 ; 5 par défaut), tous modes confondus, défis compris. Sur l'accueil, une carte « Objectif du jour » sous le puzzle du jour : « 3/5 » en mono, barre de progression (`success` une fois atteint) ; pas de sous-titre (retiré à la demande de Mathieu le 2026-11-24). Dans les réglages, section « Objectif quotidien » : puzzles par jour, rappel (désactivé par défaut ; l'activer demande l'autorisation des notifications), heure du rappel (20:00 par défaut, sélecteur 24 h). Le rappel est une alarme approximative (AlarmManager, à quelques minutes près, sans permission d'alarme exacte) : à son déclenchement, une notification n'est envoyée que si l'objectif n'est pas atteint ; elle est reprogrammée chaque jour, après un redémarrage, une mise à jour ou un changement d'heure.
- **Styles de pièces** (demandés par Mathieu le 2026-11-24) : Classique (cburnett), Géométrique (silhouettes construites sur des formes simples, grille 45 × 45 comme cburnett, création ChessPlus) et Lettres (disque clair cerné ou foncé portant l'initiale française R, D, T, F, C, P en Space Grotesk, création ChessPlus). Choix dans Réglages > Style des pièces, avec un aperçu de chaque style ; le style s'applique à l'échiquier, aux vignettes et à la promotion.
- **Réglages** (maquette) : thèmes d'échiquier Sauge, Bois, Ardoise, Gris (variantes sombres assombries dans les proportions de la sauge), style des pièces (cburnett seul), coordonnées, confirmer les coups (Confirmer / Annuler avant de jouer), difficulté de l'Arcade (± 200 points), enchaîner automatiquement (1,2 s après une réussite), base hors ligne et « Gérer » (informations), apparence. Ajoutés dans la même charte : vibration, classement de départ, À propos. Le réglage Sons est retiré.
- **Statistiques** (maquette) : classement et variation sur 30 jours, courbe sans bande d'incertitude, périodes 7 j / 30 j / 1 an / Tout, tuiles Résolus, Réussite, Série, Chrono record (record du Rush), activité sur 12 semaines, réussite par thème ; les autres sections suivent dans la même charte.

## Contexte d'usage (validé le 2026-11-20)

- Usage à **une main**, au pouce, dans les transports : commandes en bas de l'écran, échiquier juste au-dessus.
- Appareil de référence : **Samsung Galaxy S24** (écran 6,2 pouces, 1080 × 2340 px, densité 2,8125, soit 384 × 832 dp).
- **Portrait uniquement**, téléphone uniquement en v1 (ni paysage, ni tablette).
- Application **personnelle** (pas de publication) : les licences des ressources reprises doivent permettre l'usage personnel ; on cite les auteurs dans l'application.
- Interface en **français uniquement** ; textes dans les ressources Android.

## Ambiance (validé le 2026-11-20)

- **Minimaliste, monochrome noir et blanc**, d'après la référence fournie par Mathieu (maquettes « Calm » de Nickelfox) :
	- fond gris très clair, cartes blanches à grands rayons d'angle, ombres très douces ;
	- boutons principaux pleins noirs, ronds ou en pastille ;
	- tuiles d'icônes carrées arrondies, noires (sélectionnées) ou gris clair ;
	- titres en police à empattements, élégante, mêlant graisse normale et grasse ; textes courants et libellés en sans-serif ; sous-titres gris, légèrement espacés ;
	- une variante de carte sombre (fond noir, contenu blanc) pour mettre en avant un élément.
- Applications appréciées : **Chess.com**.
- Thème clair ou sombre : **suit le système** par défaut.

## Direction visuelle retenue : « Accent pleine largeur » (validé le 2026-11-20)

Référence : `docs/design/suggestions/suggestion-10-pleine-largeur.png`.

- Monochrome à l'origine, avec un vert pour la réussite et un rouge pour l'erreur. **Version B verte** (choisie par Mathieu le 2026-11-23 pour s'accorder à l'icône, `docs/design/vert/propositions-vert.png`) : boutons principaux, carte « Reprendre », capsule de navigation, bouton « Indice », puces sélectionnées et interrupteurs en vert ; échiquier aux tons verts, dernier coup surligné en jaune ; fonds et cartes inchangés.
- **Échiquier bord à bord** : toute la largeur de l'écran (384 dp sur le S24, cases de 48 dp), sans carte ni coins arrondis.
- Police unique : **Inter** (SIL OFL), graisses 400 à 800.
- Pièces : **cburnett** (Colin M.L. Burnett, GPLv2+), auteur cité dans les crédits.
- Icônes : **Material Symbols Rounded** (Apache 2.0).

### Palette

| Rôle | Clair | Sombre |
| --- | --- | --- |
| Fond | `#F4F5F6` | `#0F1011` |
| Surface (cartes, tuiles) | `#FFFFFF` | `#1C1D1F` |
| Texte | `#111111` | `#F2F3F4` |
| Texte secondaire | `#8A8E95` | `#8A8E95` |
| Bouton principal (vert) | `#2F7D4F`, texte et icône `#FFFFFF` | `#5DB37C`, texte et icône `#0F1011` |
| Réussite (accent) | `#3E8E5A` | `#5DB37C` |
| Erreur | `#C2483D` | `#E0675C` |
| Case claire | `#E7EFE4` | `#A9C2AE` |
| Case foncée | `#7FA98A` | `#5F8768` |
| Dernier coup | jaune `#F2E66B` à 50 % | jaune `#E8D85C` à 50 % |
| Pièce sélectionnée | `#111111` à 24 % | `#FFFFFF` à 31 % |
| Coups légaux (points) | `#111111` à 27 % | `#111111` à 31 % |
| Coordonnées | sur case claire `#557A61` à 50 %, sur case foncée `#FFFFFF` à 70 % | `#405C49` à 50 % / `#FFFFFF` à 60 % |
| Sous-titre de la carte « Reprendre » | texte de la carte à 80 % | texte de la carte à 80 % |

### Typographie (Inter)

| Usage | Taille | Graisse |
| --- | --- | --- |
| Message de retour (« Bon coup ! ») | 26 sp | 800 |
| Titre de barre | 16 sp | 600 |
| Corps, consigne | 14 sp | 400 |
| Cote du joueur | 14 sp | 700 |
| Libellés de commandes | 11 sp | 500 à 600 |
| Coordonnées | 9 sp | 600 |

### Écran de jeu

- Haut : retour, titre « Entraînement », cote du joueur.
- Message d'état : consigne (« Les blancs jouent »), puis retour visuel en grand (« Bon coup ! » en vert avec icône, erreur en rouge).
- Échiquier pleine largeur ; bon coup signalé par une **pastille ✓ verte** sur la case d'arrivée et le dernier coup surligné en vert.
- Bas : tuile « Recommencer », gros bouton rond « Indice », tuile « Suivant » (grisée tant que le problème n'est pas terminé).
- Indice en deux temps (modifié par Mathieu le 2026-11-23) : le premier appui met en surbrillance la pièce à jouer (case légèrement teintée de bleu, sans cadre, la couleur des indices dans les statistiques ; adoucie à la demande de Mathieu) avec « Indice / Jouez le fou en surbrillance » et la mention « Touchez encore Indice pour voir le coup » ; le second appui joue le coup comme avant. Les deux appuis sur un même coup comptent pour un seul indice ; le premier suffit à compter le problème comme échoué.

## Maquettes (validées le 2026-11-20)

- Sources : `app/src/main/kotlin/com/chessplus/app/design/preview/` (jetables, ne pas réutiliser tels quels).
- Captures : `./gradlew :app:updateDebugScreenshotTest` (plugin `com.android.compose.screenshot`, alpha, développement uniquement), planches dans `docs/design/maquettes/` (`maquettes-jeu.png`, `maquettes-ecrans.png`).

### Écran de jeu

| État | Message (titre / sous-titre) | Échiquier | Commandes |
| --- | --- | --- | --- |
| Au trait | « Les blancs jouent » (ou noirs) / « Trouvez le meilleur coup », en couleur de texte | dernier coup surligné, pièce sélectionnée, points sur les cases possibles ; aide discrète sous l'échiquier : « Touchez une pièce puis sa case, ou faites-la glisser » | Suivant grisé |
| Bon coup | ✓ « Bon coup ! » en vert / « Les noirs réfléchissent… » | pastille ✓ verte sur la case d'arrivée, coup surligné en vert | Suivant grisé |
| Mauvais coup | ✕ « Pas ce coup-là » en rouge / « Réessayez, ou demandez un indice » | la pièce va sur la case visée avec une pastille ✕ rouge, puis revient en glissant après 0,9 s (modifié par Mathieu le 2026-11-20) ; mention : « Le problème compte comme échoué, mais vous pouvez le terminer » | Suivant grisé |
| Promotion | inchangé | voile sombre et carte centrée « Promotion — Choisissez la nouvelle pièce » : dame, tour, fou, cavalier | — |
| Terminé | ✓ « Mat ! » ou « Problème terminé » | position finale | Suivant actif (tuile noire) |

- Bilan (modifié par Mathieu le 2026-11-20 : il ne doit pas cacher l'échiquier) : le résultat remplace le message au-dessus de l'échiquier (« Problème réussi » en vert ou « Problème échoué » en rouge, avec la phrase de détail) ; sous l'échiquier, deux encadrés « Ma cote » (valeur et variation colorée, ou « inchangée ») et « Cote du problème », les thèmes en puces sur une ligne défilante ; pas de lien Lichess (retiré par Mathieu le 2026-11-20, alors que la spécification le prévoyait) ; en bas, tuile « Recommencer » et gros bouton noir « Suivant ».
- Animations des pièces (demandées par Mathieu le 2026-11-20) : 300 ms, accélération puis ralentissement ; toutes les pièces qui changent de case glissent (coups du joueur et de l'adversaire, indice, roque, promotion, recommencer, annulation d'un mauvais coup) ; une pièce prise s'efface en fondu ; pas d'animation après un glisser-déposer (la pièce est déjà sous le doigt).

### Autres écrans

- **Choix du niveau** : « BIENVENUE », titre « Quel est votre niveau ? », phrase « Votre cote de départ s'ajustera ensuite après chaque problème. » ; cartes Débutant (« Je connais les règles », 800), Intermédiaire (« Je joue de temps en temps », 1 200), Confirmé (« Je joue régulièrement », 1 600), Avancé (« Je joue en club ou en ligne », 2 000), carte sélectionnée bordée de noir avec ✓ ; ligne « Je connais ma cote » avec saisie ; bouton « Commencer ».
- **Accueil** : titre « ChessPlus » et bouton réglages ; carte « Problèmes résolus » (grand nombre, « Votre cote : … ») ; carte noire « Reprendre le problème » avec vignette de la position et « Coup x sur y · il y a … » si un problème est en cours ; en bas, « Entraînement ciblé » (bouton clair) et « S'entraîner » (bouton noir) ; barre de navigation.
- **Entraînement ciblé** : « Difficulté » en contrôle segmenté (Plus facile, Mon niveau, Plus difficile) et interrupteur « Tranche précise » ; « Thèmes » en puces par famille (sélection en noir), avec à droite du nom de chaque famille un bouton « Tout sélectionner » / « Tout désélectionner » (ajouté à la demande de Mathieu le 2026-11-20) ; en bas, nombre de problèmes correspondants et bouton « Commencer ».
- **Historique** : onglets Tous, Réussis, Échoués ; groupes par jour (« AUJOURD'HUI », « HIER ») ; lignes avec vignette, thèmes, cote et date, icône ✓/✕ et variation de cote ; mention « Touchez un problème pour le rejouer (sans effet sur la cote) ».
- **Statistiques** : carte « Ma cote » (grand nombre, variation sur la période, courbe, période 7 jours / 30 jours / Tout) ; carte « Réussite par thème » avec barres et pourcentages.
- **Réglages** : Thème (Système, Clair, Sombre) ; Vibration, Sons, Coordonnées ; Niveau de départ ; Crédits (base Lichess CC0, pièces cburnett GPLv2+, Inter OFL, Material Symbols Apache 2.0) ; numéro de version.

### Noms français des thèmes (73)

La famille « Évaluation et origine » s'ajoute aux cinq familles validées pour les thèmes qui n'entrent dans aucune.

| Famille | Thèmes |
| --- | --- |
| **Motifs tactiques** (29) | Fourchette (`fork`), Clouage (`pin`), Enfilade (`skewer`), Attaque à la découverte (`discoveredAttack`), Échec à la découverte (`discoveredCheck`), Échec double (`doubleCheck`), Déviation (`deflection`), Attraction (`attraction`), Sacrifice (`sacrifice`), Pièce en prise (`hangingPiece`), Coup intermédiaire (`intermezzo`), Élimination du défenseur (`capturingDefender`), Dégagement (`clearance`), Interception (`interference`), Attaque en rayons X (`xRayAttack`), Pièce piégée (`trappedPiece`), Coup tranquille (`quietMove`), Coup défensif (`defensiveMove`), Zugzwang (`zugzwang`), Roi exposé (`exposedKing`), Attaque à l'aile roi (`kingsideAttack`), Attaque à l'aile dame (`queensideAttack`), Attaque sur f2/f7 (`attackingF2F7`), Pion avancé (`advancedPawn`), Promotion (`promotion`), Sous-promotion (`underPromotion`), Roque (`castling`), Prise en passant (`enPassant`), Coup colinéaire (`collinearMove`) |
| **Mats** (25) | Mat (`mate`), Mat en 1 (`mateIn1`), Mat en 2 (`mateIn2`), Mat en 3 (`mateIn3`), Mat en 4 (`mateIn4`), Mat en 5 ou plus (`mateIn5`), Mat du couloir (`backRankMate`), Mat étouffé (`smotheredMate`), Mat d'Anastasia (`anastasiaMate`), Mat arabe (`arabianMate`), Mat de Balestra (`balestraMate`), Mat des cochons aveugles (`blindSwineMate`), Mat de Boden (`bodenMate`), Mat du coin (`cornerMate`), Mat des deux fous (`doubleBishopMate`), Mat en queue d'aronde (`dovetailMate`), Mat de l'épaulette (`epauletteMate`), Mat du crochet (`hookMate`), Mat de la boîte (`killBoxMate`), Mat de Morphy (`morphysMate`), Mat de l'Opéra (`operaMate`), Mat de Pillsbury (`pillsburysMate`), Mat en queue d'hirondelle (`swallowstailMate`), Mat du triangle (`triangleMate`), Mat de Vuković (`vukovicMate`) |
| **Finales** (6) | Finale de pions (`pawnEndgame`), Finale de tours (`rookEndgame`), Finale de fous (`bishopEndgame`), Finale de cavaliers (`knightEndgame`), Finale de dames (`queenEndgame`), Finale dame et tour (`queenRookEndgame`) |
| **Phase de jeu** (3) | Ouverture (`opening`), Milieu de partie (`middlegame`), Finale (`endgame`) |
| **Longueur** (4) | Un coup (`oneMove`), Court (`short`), Long (`long`), Très long (`veryLong`) |
| **Évaluation et origine** (6) | Avantage (`advantage`), Gain décisif (`crushing`), Égalisation (`equality`), Partie de maître (`master`), Maître contre maître (`masterVsMaster`), Super grand maître (`superGM`) |

## Mises à jour (demandées par Mathieu le 2026-12-15, même système que PatrimoinePlus)

- Au lancement (version release seulement, l'APK publié n'ayant pas la signature de debug), ChessPlus interroge l'API publique de GitHub (`releases/latest`, sans jeton : seule l'adresse IP est connue de GitHub). Si la release est plus récente que la version installée et n'a pas été ignorée, une fenêtre propose « ChessPlus 3.1.0 est disponible », « Tu as la version 3.0.0. Téléchargement : 107 Mo. », puis « Mettre à jour » (bouton principal), « Plus tard » et « Ignorer cette version » (boutons discrets empilés).
- « Mettre à jour » : téléchargement dans le cache (barre d'avancement, « Téléchargement… 42 % », « Annuler »), empreinte SHA-256 vérifiée avec celle donnée par GitHub, puis installation par l'installeur du système (`PackageInstaller`). Sans l'autorisation « Installer des applis inconnues », la fenêtre l'explique et ouvre l'écran d'Android ; l'installation reprend au retour (bouton « Installer »). Un échec s'affiche en `danger`, avec « Réessayer ».
- Réglages, section « Mises à jour » (avant « À propos ») : « Vérifier au démarrage » (activé par défaut) et « Vérifier maintenant » (fenêtre même pour une version ignorée, sinon message « ChessPlus est à jour (version 3.0.0). » ou « Vérification impossible : GitHub est injoignable. »).
- Les APK téléchargés sont effacés du cache au lancement suivant.

## Icône de l'application (validée le 2026-12-11)

- « Ombre longue » (`docs/design/icones/icone-ombre-longue.png`, source `icone-ombre-longue.svg`), qui remplace « Halo » (2026-11-23), jugée trop « cheap » par Mathieu : cavalier géométrique en buste dessiné pour l'icône (regard à gauche, sans socle), crème `#F4F2EE`, œil et crinière en creux ; ombre plate à 45° en vert sombre `#16574A` jusqu'au bord ; fond uni vert d'accent `#1F6F5C`. Aplats seulement, sans dégradé ni contour, conformément au design system.
- Cheminement : six pistes (`nouvelles-pistes.png`), piste A « Émeraude » retenue, puis vingt styles de A (`styles-A.png`), style 14 retenu ; `declinaisons-A.png` garde les déclinaisons de couleur écartées.
- Icône adaptative (`res/mipmap-anydpi/ic_launcher.xml`) : fond, premier plan (ombre et cavalier) et calque monochrome (silhouette évidée, pour les icônes à thème d'Android) en PNG pour chaque densité, générés par `python ci/icone.py` (rendu par Edge sans fenêtre) ; cavalier dans la zone visible de 72 dp. Le logo du README (`docs/images/logo.png`) en est tiré par `python ci/vitrines.py`.

## Échiquier et pièces (validé le 2026-11-20)

- Pièces de style **classique Staunton**.
- **Coordonnées** affichées dans les cases (lettres sur la rangée du bas, chiffres sur la colonne de gauche), en fondu, discrètes.
- Plateau orienté du côté du joueur.

## Pendant un problème (validé le 2026-11-20)

- Cote et thèmes du problème **masqués** jusqu'à la fin du problème.
- **Vibration courte activée** par défaut, **sons désactivés** par défaut ; les deux réglables.
- Après un problème terminé : **bouton « Suivant »**, pas d'enchaînement automatique.

## Écrans et navigation (validé le 2026-11-20)

| # | Écran | Contenu |
| --- | --- | --- |
| 1 | Choix du niveau | Premier lancement : Débutant 800, Intermédiaire 1200, Confirmé 1600, Avancé 2000, ou « Je connais ma cote » (saisie libre) ; modifiable dans les réglages |
| 2 | Accueil | Tableau de bord (résolus, série, réussite, cote ; ouvre les statistiques) ; carte « Reprendre » si un problème est en cours ; modes de jeu en deux groupes (voir « Modes de jeu ») ; icône des réglages |
| 3 | Problème | Plein écran : échiquier, consigne, retour visuel, commandes en bas (Recommencer, Indice = pièce à jouer puis coup, Suivant) ; 3a promotion (choix de la pièce) ; 3b bilan en volet bas (résultat, cote et thèmes révélés, évolution de la cote, lien Lichess, Suivant) |
| 4 | Entraînement ciblé | Thèmes par familles ; difficulté relative (plus facile, à mon niveau, plus difficile) **ou** tranche précise ; bouton « Commencer » |
| 5 | Historique | Onglets Tous, Réussis, Échoués ; une ligne relance le problème, sans effet sur la cote |
| 6 | Statistiques | Sections détaillées ci-dessous ; une fiche par thème (en attente de validation sur `road-to-v2`) |
| 7 | Réglages | Thème, vibration, sons, coordonnées, niveau, crédits |

- **Barre de navigation en bas** à trois onglets : Accueil, Historique, Statistiques. Elle est masquée sur l'écran Problème (plein écran), le choix du niveau et les réglages.
- Forme de la navigation (modifiée par Mathieu le 2026-11-20, d'après PatrimoinePlus) : pilule flottante centrée, 12 dp au-dessus de la barre système, hauteur 64 dp, 6 dp de marge interne, 8 dp entre onglets ; au repos, icône seule en gris ; l'onglet actif devient une capsule à l'encre qui s'élargit pour afficher son nom ; ombre douce en clair, liseré de 1 dp en sombre.
- Accueil : boutons « Ciblé » et « S'entraîner » côte à côte, hauteur 48 dp, texte en 14 sp sur une ligne, le bouton principal plus large ; carte « Reprendre » (titre court) avec la progression dessous (modifiés par Mathieu le 2026-11-20 : libellés trop longs avec la police agrandie du téléphone).
- Textes : tous les libellés de boutons et de commandes tiennent sur une ligne, vérifiés avec une police agrandie de 30 %.
- Transitions (demandées par Mathieu le 2026-11-20) : entre onglets, fondu ; sinon glissement d'un quart de largeur et fondu (280 ms), vers la gauche en avançant, vers la droite en revenant.
- Clics : onde et léger enfoncement animé (échelle 0,95, ressort) sur les boutons, tuiles, cartes, puces et onglets.
- Réglages et entraînement ciblé s'ouvrent depuis l'accueil.
- L'écran Problème est commun à l'entraînement continu, à l'entraînement ciblé (filtres rappelés en haut) et au rejeu depuis l'historique ; « Suivant » reste dans le même mode.
- Retour depuis un problème : retour à l'accueil, le problème est conservé (carte « Reprendre »).
- Reprise : après une fermeture par le système, retour direct sur le problème au coup près ; après un relancement volontaire, accueil avec « Reprendre ».

### Détails

- Écran d'accueil : **tableau de bord** destiné à accueillir des statistiques plus tard ; en v1, il affiche seulement le **nombre de problèmes résolus**.
- Premier lancement : l'utilisateur **choisit son niveau** de départ.
- Thèmes : noms en français, regroupés en familles (motifs tactiques, mats, finales, phase de jeu, longueur).

## Modes de jeu (demandés par Mathieu le 2026-11-23, maquettes à valider)

- Accueil en deux groupes de cartes : **Entraînement** = Arcade (l'entraînement continu, adapté à la cote, carte verte) et Ciblé ; **Défis** = Survie et Rush, avec leur record en haut à droite de la carte. Le tableau de bord tient en une carte (résolus, série, réussite, cote) pour que tous les modes soient visibles sans défiler ; l'écran défile si la police est agrandie.
- **Survie** : 3 vies ; difficulté progressive indépendante du joueur (modifiée par Mathieu le 2026-11-24) : premier puzzle à 400, puis 50 points de plus à chaque puzzle ; chaque puzzle est cherché à ± 25 de la cible (élargi par pas de 100 s'il n'y en a pas), pour que la difficulté monte régulièrement ; les puzzles déjà joués hors de la partie peuvent revenir (seuls ceux de la partie sont exclus), pour que chaque Survie reparte vraiment des puzzles faciles. Un mauvais coup retire une vie, montre le coup attendu 1,2 s (« Il fallait jouer a2 → e6 »), puis passe au suivant ; à zéro vie, la partie s'arrête. Vies en cœurs dans la barre du haut.
- **Rush** : 5 minutes ; problèmes autour de la cote du joueur (± 100, élargi si besoin). Le chronomètre part au premier problème et passe en rouge dans les 30 dernières secondes. Un mauvais coup passe directement au problème suivant.
- Dans les deux défis : un problème réussi enchaîne sur le suivant après 0,5 s ; pas d'indice ni de « Recommencer » ; score sous l'échiquier et bouton « Abandonner ». Aucun problème n'est reproposé dans une même partie.
- Fin d'une session d'Arcade ou d'Entraînement (demandé par Mathieu le 2026-11-24) : dès qu'au moins un puzzle est terminé, le retour (flèche ou geste) ouvre « Mettre fin à la session ? » (« Continuer » / « Terminer » ; en Arcade le puzzle en cours reste gardé pour la reprise, en Entraînement il ne l'est pas), puis le récapitulatif « Session terminée » : classement et variation de la session, six tuiles : durée de la session (de l'ouverture de l'écran à « Terminer » : « 45 s », « 12 min », « 1 h 05 »), puzzles joués, réussis, ratés, réussite, temps moyen ; « Accueil » quitte l'écran. Sans puzzle terminé, le retour quitte directement.
- Fin de Survie et de Rush (demandés par Mathieu le 2026-11-24) : fenêtre récapitulative « Survie terminée » ou « Rush terminé » (« Les 3 minutes sont écoulées. ») avec quatre tuiles, puzzles réussis, ratés, temps moyen d'un puzzle terminé (réussi ou raté, à partir du moment où le joueur peut jouer) et record absolu ; « Nouveau record. » le cas échéant ; boutons « Fermer » et « Rejouer ». Une fois fermée, l'écran garde « Accueil » et « Rejouer ».
- Fin de partie : titre (« Plus de vies », « Temps écoulé », « Partie terminée »), score, « Nouveau record ! » ou le record, problème le plus difficile réussi ; boutons « Accueil » et « Rejouer ».
- Les défis ne modifient pas le classement (choix de Mathieu) ; depuis le 2026-11-24, **chaque puzzle de défi compte** dans les statistiques, l'historique et l'objectif quotidien (tentative non notée : réussi, ou raté sur une erreur ou « Passer » ; un puzzle interrompu par la fin du temps ou un abandon ne compte pas). Chaque partie est aussi enregistrée à part pour les records (table `challenge_run`, base utilisateur v3). Quitter une partie en cours compte comme un abandon ; une partie abandonnée sans aucun problème réussi n'est pas enregistrée.

## Statistiques (demandées par Mathieu le 2026-11-23, maquettes à valider)

Maquettes : captures `app/src/screenshotTestDebug/reference/com/chessplus/app/StatsScreenShotsKt/` (historique factice de quatre mois, calculé par le vrai `StatsCalculator`).

- **Écran Statistiques**, de haut en bas :
  - quatre tuiles : cote et variation sur 30 jours, résolus sur le total, série de jours et record, réussite ;
  - courbe de la cote avec la bande d'incertitude Glicko-2 (cote ± écart), sur 7 jours, 30 jours ou tout ;
  - calendrier d'activité façon GitHub (17 semaines, lundi en haut, cinq niveaux), série en cours, plus longue série, réussites d'affilée ;
  - problèmes par semaine (8 semaines) ;
  - forces et faiblesses : motifs, mats et finales joués au moins 3 fois, triés par réussite ou par cote du thème ; un thème ouvre sa fiche ;
  - à travailler : les trois thèmes les plus faibles (au moins 5 problèmes) et « S'entraîner sur ces thèmes » (entraînement ciblé à mon niveau) ;
  - réussite par famille (motifs, mats, finales, phase de jeu), par tranche de difficulté de 200 points (au moins 3 problèmes), selon la longueur de la solution et selon le moment de la journée ;
  - fin des problèmes en barre empilée : réussi du premier coup, indice ou solution, erreur ;
  - temps de résolution : moyenne des réussites, thèmes le plus rapide et le plus lent, médiane par semaine ;
  - coup de la première erreur ou du premier indice (1er, 2e, 3e et plus) ;
  - records (meilleure cote, plus longue série, réussites d'affilée, problème le plus difficile réussi) et couverture des 73 thèmes.
- **Fiche d'un thème** : cote du thème (Glicko-2 rejoué sur les seules tentatives du thème), réussite, nombre de problèmes, meilleur réussi ; courbe de la cote du thème avec sa bande ; réussite glissante sur 10 problèmes ; temps moyen ; dix derniers problèmes (un toucher les rejoue) ; bouton « S'entraîner sur ce thème ».
- **Accueil** : tuiles « Série » et « Réussite » sous le compteur de problèmes résolus ; elles ouvrent l'onglet Statistiques.
- **Graphiques** (recommandations de visualisation) : une seule teinte (la couleur principale) pour une mesure ; traits de 2 dp ; extrémités arrondies posées sur la ligne de base ; 2 dp entre barres et segments ; valeurs dans la couleur du texte ; pas de radar. Seule la barre empilée utilise trois couleurs (vert `#3E8E5A`, bleu `#3D6FB6`, rouge `#C2483D` en clair ; `#4FA06B`, `#6D8FD8`, `#E0675C` en sombre), vérifiées pour les daltoniens et toujours accompagnées d'une légende chiffrée.
- **Nouvelles données** (base utilisateur v2, migration automatique) : durée d'une tentative (du premier coup de l'adversaire à la fin, ignorée au-delà de 15 min), coup de la première erreur ou du premier indice, écart de cote après la tentative. Les tentatives antérieures n'ont pas ces données : les cartes concernées l'indiquent.

## Cote (validé le 2026-11-20)

- Algorithme **Glicko-2** (`Glicko2RatingSystem`).
- Un problème **déjà joué** ne modifie plus la cote quand il est rejoué (tentative non notée).
