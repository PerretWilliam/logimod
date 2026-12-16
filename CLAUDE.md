# logimod (nom provisoire)

Mod Minecraft 1.21.1 de stockage, tuyaux et automatisation. NeoForge + Fabric via le template MultiLoader.

- Conception et décisions : `PLAN.md` (la référence ; toute décision nouvelle y est reportée dans la même PR).
- Suivi des tâches : Alvéa (serveur MCP `ruche`), board « Mod Minecraft (logimod) », une phase par sous-board.

## Structure

- `common/` : toute la logique (blocs, BlockEntities, menus, écrans, rendu, réseau de tuyaux, recettes). Aucun import `net.neoforged.*` ni `net.fabricmc.*`.
- `neoforge/`, `fabric/` : points d'entrée, enregistrement du registre dynamique `material`, exposition des inventaires et fluides (capabilities / Transfer API), menus avec données supplémentaires. Rien d'autre.
- Enregistrement : chaque classe `registry/ModXxx` expose `register(BiConsumer<ResourceLocation, T>)`, appelée par NeoForge (`RegisterEvent`) et Fabric (`Registry.register`). Ses champs statiques ne doivent être lus qu'à partir de cet appel (les registres refusent les nouvelles entrées ensuite).
- Différences de loader au-delà de l'enregistrement : interface dans `common` (`fr.perret.logimod.platform`), implémentation par loader chargée via `ServiceLoader`. Pas encore utilisé : créer le package au premier besoin.

Packages de `common` (par fonctionnalité, pas par type technique) :

```
fr.perret.logimod
├── LogiMod.java        constantes (MOD_ID), init commune
├── material/           registre dynamique, codec, composant d'item
├── chest/              bloc, BlockEntity, menu, écran, renderer
├── linkedchest/
├── furnace/
├── pipe/               graphe (logique pure), blocs tuyaux
├── fluid/
├── central/
├── crafting/
├── module/             items de modules
├── network/            payloads
├── registry/           enregistrement des blocs, items, BE, menus
└── platform/           interfaces implémentées par chaque loader
```

## Règles de conception

- Un bloc par type ; le matériau est une donnée (BlockEntity + composant d'item `logimod:material`), défini en JSON dans `data/<ns>/logimod/material/`.
- Aucune valeur d'équilibrage en dur : tout vient du JSON de matériau. Pas de bibliothèque de config.
- Rendu : coffre et four par BER (texture `textures/entity/<type>/<materiau>.png` si présente, sinon base teintée) ; tuyaux et autres blocs en modèle statique teinté.
- Tags conventionnels `c:` uniquement.
- Fluides : unité interne mB (1000 par seau) ; conversion en droplets (× 81) seulement dans l'adaptateur Fabric.
- Inventaires exposés en `WorldlyContainer`.
- Aucun forceload de chunk. Aucun transfert vers un chunk déchargé.
- Pas de fonctionnalité d'une phase future ; seules les interfaces prévues par `PLAN.md` (ex. slots de modules) existent en avance.
- Une interface n'existe que si elle a deux implémentations.
- Pas de JSON d'assets écrit à la main sauf Patchouli : modèles, loot tables, recettes, tags et langues passent par le datagen (côté NeoForge, sortie `common/src/generated`, versionnée).

## Langue

- Code, identifiants, commentaires, Javadoc, messages de commit, titres et descriptions de PR et d'issues : **anglais**.
- `PLAN.md`, `CLAUDE.md` et les échanges avec l'utilisateur : français.
- Textes en jeu : clés de traduction uniquement, jamais de texte en dur. `en_us.json` et `fr_fr.json` mis à jour dans le même commit que la fonctionnalité.

## Formatage

Appliqué par Spotless, vérifié en CI : un code non formaté fait échouer la build.

- Java : `palantir-java-format` (4 espaces, 120 colonnes), via Spotless. Imports triés par le formateur, pas d'import `*`, imports inutilisés supprimés.
- JSON : 2 espaces. Gradle (Groovy DSL, comme le template MultiLoader) : 4 espaces.
- `.editorconfig` à la racine : UTF-8, fins de ligne LF, retour à la ligne final, pas d'espaces en fin de ligne.
- Formater avant chaque commit : `./gradlew spotlessApply`. Ne jamais mélanger reformatage massif et changement de logique dans le même commit.

## Conventions de code

- Java 21 : `record` pour les données immuables, `var` seulement si le type est évident à la lecture, `switch` en expression.
- Mappings Mojang + Parchment : noms Mojang partout, jamais de noms intermédiaires.
- Nommage :
  - Classes : `XxxBlock`, `XxxBlockEntity`, `XxxItem`, `XxxMenu`, `XxxScreen`, `XxxRenderer`, `XxxPayload`.
  - Constantes `UPPER_SNAKE_CASE`, champs et méthodes `camelCase`.
  - IDs de registre, clés de traduction, chemins de ressources : `snake_case` (`logimod:item_pipe`, `block.logimod.item_pipe`).
- Toujours passer par `LogiMod.id("path")` pour créer un `ResourceLocation` du mod, jamais `"logimod:..."` en dur.
- Côté client / serveur : code client uniquement dans des classes `client/` (sous-package de la fonctionnalité). Aucune référence à une classe client depuis le code commun ou serveur.
- Logique de jeu côté serveur ; le client ne fait qu'afficher ce que le serveur synchronise.
- Commentaires : expliquer le pourquoi, pas le quoi. Javadoc sur les API publiques de `platform/` et sur le format des données (`material/`).
- Raccourcis délibérés marqués `// ponytail: <limite>, <évolution prévue>`.

## Git et GitHub

- Branche `main` protégée : on n'y pousse jamais directement, tout passe par une PR.
- Branches : `<type>/<description-courte>` avec le type des commits (`feat/chest-pagination`, `fix/pipe-graph-split`).
- Commits : [Conventional Commits](https://www.conventionalcommits.org/) en anglais, à l'impératif, avec la fonctionnalité en scope.
  - Types : `feat`, `fix`, `refactor`, `perf`, `test`, `docs`, `build`, `ci`, `chore`.
  - Exemples : `feat(chest): add pagination above 54 slots`, `fix(pipe): rebuild graph when a pipe is broken`.
  - Un commit = un changement cohérent qui compile.
- PR :
  - Petite et ciblée : une carte Alvéa ou une partie de carte.
  - Description : ce qui change, pourquoi, comment c'est testé (tests ajoutés, ce qui reste à tester en jeu).
  - CI verte obligatoire (build des deux loaders, Spotless, JUnit, GameTests).
  - Fusion en *squash* : le titre de la PR devient le commit sur `main`, il suit donc le format Conventional Commits.
- Ne jamais committer : `run/`, `build/`, `.gradle/`, fichiers IDE, secrets (tokens Modrinth / CurseForge uniquement dans les secrets GitHub).

## Tests

- Logique pure (graphe de tuyaux, débit, pagination) sans types Minecraft → JUnit 5 dans `common/src/test`.
- Comportement en monde et règles anti-abus (`PLAN.md` §6) → GameTests, verts sur les deux loaders.
- Toute correction de bug arrive avec le test qui l'aurait détecté.
- Une phase n'est terminée qu'après test en jeu par l'utilisateur (carte « Tester en jeu » de la phase).

## Suivi dans Alvéa

- En commençant une carte : la passer en « En cours ». Cocher sa checklist au fur et à mesure.
- Quand le code est prêt : « À tester ». « Terminé » seulement après la PR fusionnée.
- Un blocage ou une décision prise en cours de route : l'écrire dans les notes de la carte (et dans `PLAN.md` si c'est une décision de conception).

## Commandes

Gradle 9 via le wrapper. N'importe quel Java 17+ suffit pour lancer `./gradlew` : `gradle/gradle-daemon-jvm.properties` fait tourner la build sous Java 21 (JDK local trouvé automatiquement, sinon téléchargé).

- Build : `./gradlew build`
- Formatage : `./gradlew spotlessApply` (vérification : `./gradlew spotlessCheck`)
- Client : `./gradlew :neoforge:runClient` / `./gradlew :fabric:runClient`
- Tests unitaires : `./gradlew :common:test`
- GameTests : `./gradlew :neoforge:runGameTestServer` / `./gradlew :fabric:runGametest`
- Datagen : `./gradlew :neoforge:runData`
