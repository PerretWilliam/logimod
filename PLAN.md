# Plan de développement du mod (nom à définir)

Statut : v2, décisions prises. Règle de tranchage : **le choix le plus simple et le plus performant**.
Identifiant de travail : `logimod` (package `fr.perret.logimod`). Renommage libre tant que rien n'est publié ; nom définitif avant la première release.

## 1. Vision

Stockage, logistique (tuyaux d'items et de fluides) et automatisation modulaires, sans la complexité d'AE2.
« Sans la complexité d'AE2 » se traduit par : **pas d'énergie, pas de canaux, pas d'autocraft récursif planifié** ; la Centrale est limitée en nombre d'inventaires selon son tier.
Risque / récompense : chaque raccourci a une contrepartie (consommation, débit, risque physique).
Extensibilité : un matériau = un fichier JSON de data pack, sans code.

## 2. Décision structurante : un bloc par type, le matériau est une donnée

- Blocs enregistrés : `chest`, `linked_chest`, `furnace`, `item_pipe`, `item_pipe_bridge`, `fluid_pipe`, `crafting_table`, `central`, plus les modules et outils.
- Le matériau est stocké dans le BlockEntity (bloc posé) et dans un composant d'item `logimod:material` (item).
- Les matériaux forment un **registre dynamique synchronisé** (chargé depuis les data packs, envoyé au client) :
  `data/<namespace>/logimod/material/<id>.json`

```json
{
  "color": "#D8D8D8",
  "texture": "minecraft:block/iron_block",
  "hardness": 5.0,
  "blast_resistance": 5.0,
  "chest":   { "slots": 54, "module_slots": 2, "upgrades_from": ["logimod:copper"] },
  "furnace": { "speed": 1.5, "fuel_multiplier": 1.4, "module_slots": 2 },
  "furnace_modules": {
    "speed":       { "speed": 1.2, "fuel_multiplier": 0.9 },
    "efficiency":  { "speed": 0.9, "fuel_multiplier": 1.2 },
    "duplication": { "duplication": 0.2, "fuel_multiplier": 0.85 }
  },
  "pipe":    { "interval_ticks": 10, "ticks_per_block": 0.2, "items_per_op": 8 },
  "fluid_pipe": { "interval_ticks": 20, "ticks_per_block": 0.2, "mb_per_op": 1000 },
  "central": { "inventories": 8, "module_slots": 1 },
  "crafting_table": { "recipes": 3, "cooldown_ticks": 20, "module_slots": 1 }
}
```

- Une section absente = le matériau n'existe pas pour ce type (ex. cuir : `chest` seulement).
- Chaque section est ajoutée au codec dans la phase qui l'utilise : en phase 0, seul `color` existe.
- Toutes les valeurs d'équilibrage vivent là. Aucun fichier de config d'équilibrage. Un serveur peut tout rééquilibrer par data pack.
- Recettes : JSON dont le résultat porte le composant `material` (générées par datagen pour nos matériaux ; un mod tiers ou un data pack ajoute la sienne).
- **Progression obligatoire** : chaque tier (coffres, fours, modules de four, tuyaux, ponts, centrales, tables de craft) se fabrique à partir du précédent. Cuir (coffre seulement) → cuivre → fer → or → diamant → netherite ; obsidienne en branche depuis le diamant, netherite depuis le diamant ou l'obsidienne. Le premier tier part de l'objet vanilla (coffre en bois, four, verre, bloc ou item du module).
- Type de recette `logimod:crafting_tier` : une recette vanilla en forme, plus `from`, la liste des matériaux acceptés pour l'ingrédient qui est le même item que le résultat (les ingrédients vanilla ne regardent pas les composants, et ceux des loaders n'ont pas le même JSON).
- Matériaux fournis : cuir, cuivre, fer, or, diamant, obsidienne, netherite. Résistance aux explosions : champ optionnel `blast_resistance` (par défaut la dureté) ; obsidienne et netherite à 1200 comme les blocs vanilla. Lue via `IBlockExtension` sur NeoForge et un mixin sur `ExplosionDamageCalculator` sur Fabric. Ingrédients via tags conventionnels `c:` uniquement.

### Rendu et textures

- **Coffre** : rendu par BER (comme le coffre vanilla). Texture cherchée dans l'ordre :
  1. `assets/<namespace>/textures/entity/chest/<material>.png` → **texture personnalisée** par matériau (la nôtre ou celle d'un resource pack / mod tiers) ;
  2. sinon, si le matériau a un champ `texture` (texture de bloc, ex. `minecraft:block/iron_block`), texture construite en jeu depuis ce bloc : chaque face y est découpée dans la disposition du coffre vanilla, bords assombris (éclaircis si le bloc est sombre), intérieur sombre. Lue dans les ressources du joueur : aucune texture vanilla n'est copiée dans le mod, et un resource pack qui change le bloc change le coffre ;
  3. sinon texture de base en niveaux de gris teintée par `color`.
- **Four** : même principe que le coffre, rendu par BER (le nombre de fours reste faible, coût négligeable) et même ordre de recherche : `assets/<namespace>/textures/entity/furnace/<material>.png` (+ `<material>_lit.png` allumé), sinon texture construite depuis le bloc du matériau avec les ouvertures et le feu du four vanilla, sinon base teintée (`base.png` / `base_lit.png`). Format : planche 48×16, faces [avant | côté | dessus].
- **Coffre** : format d'entité du coffre vanilla (64×64), base `entity/chest/base.png`. Moitiés d'un coffre double : mêmes noms avec `_left` / `_right`, disposition du coffre double vanilla.
- **Tuyaux** : modèle JSON multipart (cœur + un bras par face connectée), texture en niveaux de gris teintée par `color` (`BlockColor` / `ItemColor`), collier non teinté contre un inventaire (entrée : orange et large ; sortie : bleu et étroit). Pas de texture par matériau (il y en a des centaines dans un monde, on garde le rendu statique).
- Résultat : 1 texture de référence par type de bloc + les textures de coffre et de four qu'on a envie de dessiner.

## 3. Contenu

### 3.1 Coffres
- Tiers par matériau. **Coffre double** : deux coffres du même matériau posés côte à côte s'assemblent, avec les règles de pose vanilla (accroupi pour les garder séparés).
  - Chaque moitié possède et sauvegarde ses items et ses modules ; l'interface `Container` des deux montre l'ensemble (menu, tuyaux, entonnoirs, comparateur). Casser une moitié ne lâche que son contenu.
  - Emplacements de modules des deux moitiés additionnés, effet sur tout le coffre. Le nom d'une moitié vaut pour les deux.
  - Deux coffres doubles peuvent se toucher.
  - L'écran se ferme si le coffre gagne ou perd une moitié. Moitié dans un chunk déchargé : l'autre fonctionne seule.
- Écran : 9 colonnes et 6 lignes au plus, comme le vanilla, coffre double compris. Au-delà de 54 slots, défilement (molette, barre, Page préc. / suiv.) : le menu remappe les slots visibles côté serveur.
- Renommage à l'enclume. Nom affiché sur la face avant par le BER, visible à moins de 8 blocs.
- Slots de modules présents dès la phase 1, modules ajoutés en phase 3. Un item par module, **sans tier** : le matériau du coffre fixe déjà le nombre d'emplacements.
  - Tri : fusionne et range les piles par identifiant d'item, à l'ouverture du coffre et quand ses modules changent (jamais pendant qu'un joueur y déplace des items).
  - Filtre : liste de 18 items au plus, seuls acceptés depuis les tuyaux et entonnoirs ; le joueur dépose ce qu'il veut. Réglé comme un sac (clic droit sur le module avec un item), donc sans écran. Filtre vide = sans effet ; plusieurs filtres s'additionnent.
  - Compaction : recettes 3×3, sinon 2×2, dont le résultat unique redonne exactement les mêmes items. Lancée 10 ticks après un changement du contenu. Les items renommés ou modifiés sont ignorés.
  - Recettes : quatre lingots de fer autour d'un comparateur (tri), d'un entonnoir (filtre) ou d'un piston (compaction).
- **Amélioration d'un coffre posé** (`chest_upgrade`, un item dont le tier est le matériau) : accroupi + clic droit. Contenu, modules, nom et lien conservés ; la taille ne diminue jamais. Une amélioration par coffre : deux pour un double, et autant pour les coffres liés, améliorés ensemble puisqu'ils partagent le contenu. Impossible de sauter un tier : le champ `upgrades_from` de la section `chest` liste les matériaux de départ. Recette : celle du coffre, avec des planches à la place du tier précédent.
- L'infobulle des coffres et des fours donne les valeurs de leur matériau.
- Inventaire exposé en `WorldlyContainer` : compatible hoppers et mods tiers sans code spécifique.
- Section `chest` du matériau : `slots` (multiple de 9) et `module_slots` (0 à 4). La taille est fixée à la pose et sauvegardée avec le coffre : un data pack qui réduit un matériau ne supprime jamais d'items.
- Casser un coffre lâche son contenu au sol (comme le vanilla) ; l'item garde le matériau et le nom, pas l'inventaire.
- Dureté : `hardness` du matériau (champ commun à tous les blocs). Hache et pioche accélèrent le minage, aucun outil requis.
- Menu : un type de menu par nombre de lignes (comme le vanilla) et un avec défilement ; la première ligne visible est envoyée par un clic de bouton de menu (pas de paquet personnalisé) ; shift-clic depuis l'inventaire du joueur vers toutes les lignes.
- Recettes : huit ingrédients autour d'un coffre en bois (`c:chests/wooden`) ; netherite : un lingot de netherite et sept diamants.

### 3.2 Coffres liés
- Pas de bloc dédié : l'**outil de liaison** relie deux coffres du mod, qui gardent leur tier, leurs modules et leur texture. Craft endgame (lingot de netherite, yeux de l'Ender, obsidienne), consommé à chaque liaison.
- Une paire partage **un inventaire stocké dans `SavedData`** (`ChestLinks`, identifié par un ID de lien), modules compris, pas dans les chunks.
- Conséquences gratuites : fonctionne entre dimensions et avec l'autre moitié non chargée, sans forceload. Seule la liaison elle-même charge le chunk du premier coffre, le temps du clic.
- Liaison : clic droit A puis B (annuler : reclic sur A, ou accroupi + clic droit dans le vide). Même matériau, même taille, l'un des deux vide. Le lien mémorise les deux positions + dimension.
- Coffres doubles : un double se lie à un double, chaque moitié ayant son propre lien (une moitié cassée ne rompt que le sien). Un coffre lié ne s'assemble plus avec un nouveau voisin.
- Casser un coffre lié rompt le lien : l'inventaire reste dans l'autre coffre (devenu coffre simple de même capacité). Casser le dernier lâche le contenu au sol. Un coffre lié cassé redevient un item non lié : impossible de « transporter » un lien. Une copie (`/clone`, structure) n'est pas une extrémité du lien : elle est vide.
- Un tuyau ne transfère rien entre les deux extrémités d'un même lien.
- Aspect : serrure verte et particules du coffre de l'Ender.

### 3.3 Fours
- Section `furnace` du matériau : `speed`, `fuel_multiplier` (items cuits par combustible) et `module_slots` (0 à 4), relatifs au four vanilla. Aller plus vite ne change pas le nombre d'items par combustible.
- Les temps gardent leurs unités vanilla (200 par item, 1600 pour un charbon) ; un four plus rapide avance par plus grands pas. Au plus un item par tick.
- Matériaux ayant des fours : cuivre, fer, or, diamant, obsidienne, netherite.
- Modules : un item par type, son tier est son **matériau** (composant `logimod:material`, comme les blocs). Effets dans la section `furnace_modules` du matériau : `speed` et `fuel_multiplier` se multiplient, `duplication` s'additionne (plafond 100 %). Modules en cuivre, fer, or, diamant, netherite.
  - Vitesse / rendement : déplacent le ratio vitesse / consommation.
  - Duplication : chance de doubler le résultat des items des tags `c:ores` et `c:raw_materials` (garantie en netherite), contre plus de combustible. Les débris antiques sont dans `c:ores`, donc doublés aussi.
  - Réservoir à lave : le four consomme de la lave en fluide (voir 3.5).
- Écran : les slots de modules sont dans une languette à gauche, ouverte sur la fenêtre et haute comme ses slots, découpée dans la texture vanilla (aucune texture copiée, packs de ressources respectés). Même principe pour les coffres.
- Les slots de modules des coffres et des fours sont séparés : tag `logimod:chest_modules` pour les coffres, modules de four uniquement dans les fours.
- Faces comme le vanilla : dessus = items à cuire, côtés = combustible, dessous = résultat. Les modules ne sont pas accessibles aux tuyaux.
- Recettes : huit ingrédients autour du four précédent (cuivre : `c:player_workstations/furnaces`) ; modules : quatre ingrédients autour du module précédent (cuivre : autour d'un bloc de redstone (vitesse), d'un bâton de blaze (rendement) ou d'un bloc d'émeraude (duplication)) ; netherite : un lingot, le reste en diamants.
- Utilise le type de recette `smelting` vanilla et le livre de recettes du four : compatible avec les recettes des autres mods. L'infobulle de la flèche donne vitesse et rendement, modules compris.

### 3.4 Tuyaux d'items
- **Transfert direct à intervalle**, pas d'items simulés en transit.
  - Graphe du réseau mis en cache, recalculé seulement quand un tuyau est posé / cassé / reconfiguré.
  - Toutes les `interval` ticks, une entrée envoie `items_per_op` items vers la sortie **la plus proche** qui les accepte (puis la suivante quand elle est pleine). Rien à envoyer ou tout est plein : nouvel essai après 20 ticks.
  - `interval = interval_ticks + distance × ticks_per_block`, avec `ticks_per_block > 0` à tous les tiers : jamais instantané sur longue distance. La distance compte chaque tuyau du trajet, extrémités comprises.
  - Un trajet est aussi lent que son tuyau le plus lent, valeur par valeur (intervalle le plus long, `items_per_op` le plus petit) : pas de classement explicite des matériaux.
  - Le graphe ne contient que les tuyaux chargés ; un changement n'invalide que les réseaux qu'il touche. Seuls les tuyaux ayant une entrée tickent.
- Formes : un seul bloc tuyau, droit ou coudé selon ses voisins. Le **pont** (`item_pipe_bridge`) est un bloc à part, placé au croisement : un item entré par une face ressort par la face opposée, les axes ne se mélangent pas. Il compte comme 2 blocs de distance et ne se connecte qu'à des tuyaux.
- Connexions automatiques, entre tous les matériaux. Face contre un inventaire : **sortie** par défaut (dépose dans l'inventaire). La clé (`logimod:wrench`, ou tout item du tag `c:tools/wrench`) fait défiler sortie / entrée / désactivée ; entre deux tuyaux, elle coupe ou rétablit la connexion.
- Un inventaire n'est jamais sa propre destination (tuyau longeant un coffre, double coffre vanilla).
- Matériaux ayant des tuyaux : cuivre, fer, or, diamant, netherite. Recettes : six ingrédients et trois tuyaux du tier précédent pour 8 tuyaux, quatre ingrédients et un pont du tier précédent pour 4 ponts (cuivre : du verre à la place) ; netherite : un lingot, le reste en diamants.
- Inventaires d'autres mods atteints via l'API du loader (capability NeoForge, Transfer API Fabric) derrière l'interface `ItemTransfer` de `common`. Nos coffres exposent la capability sur NeoForge (Fabric le fait pour tout `Container`).
- Chunk déchargé : le réseau ne transfère pas vers une destination non chargée (pas de forceload).

### 3.5 Tuyaux de fluides
- Un bloc `fluid_pipe`, sur la même base que les tuyaux d'items (`PipeBlock`, `PipeBlockEntity`, `PipeGraph`) : mêmes connexions, même clé, même calcul de distance. Pas de pont. Tuyaux d'items et de fluides ne se connectent pas entre eux.
- Unité interne : mB (1000 = 1 seau). Conversion en droplets dans l'adaptateur Fabric (× 81) ; une quantité qui n'est pas un nombre entier de mB n'est pas transférée.
- Section `fluid_pipe` du matériau : `interval_ticks`, `ticks_per_block`, `mb_per_op` (au moins 1000 : chaudrons et blocs sources ne traitent que des seaux entiers). Matériaux : cuivre, fer, or, diamant, netherite.
- Le fluide en attente est gardé dans le tuyau d'**entrée** (au plus un envoi et un seau) ; il part vers la sortie la plus proche qui l'accepte. Sortie bloquée : il y reste. Casser ce tuyau le perd.
- **Un réseau = un seul fluide**, celui qu'apportent ses entrées. Eau et lave : de l'obsidienne bouche le tuyau d'entrée où arrive le second fluide, et tout le réseau s'arrête jusqu'à ce qu'on casse ce tuyau (il se récupère, l'obsidienne et le fluide sont perdus). Tout autre second fluide attend dehors.
- Aspect : tube de verre, armature de la couleur du matériau, fluide du réseau visible dedans (texture et teinte du fluide, y compris d'autres mods, interface client `FluidLook`). Le tuyau reste un modèle statique ; seul le fluide est dessiné par un BER, donc un tuyau vide ne coûte rien. Le réseau paraît encore plein 40 ticks après le dernier envoi.
- Clé sur une face sans réservoir : l'ouvre vers le monde. Elle pose un bloc source pour 1000 mB consommés, sauf si la place est prise par un bloc plein ou une source (et pour l'eau dans le Nether).
- Un tuyau ne prend que dans un réservoir ou un chaudron, jamais un bloc source du monde.
- Chaudrons : remplissage / vidange par seau entier (eau, lave), via l'API du loader (interface `FluidTransfer`).
- Module réservoir à lave du four : type `lava` de `furnace_modules`, `lava_capacity` en mB (s'additionne entre modules) et un léger bonus de `fuel_multiplier`. Le four brûle sa lave avant le combustible de son slot, 50 mB à la fois ; un seau vaut 20 000 ticks comme en vanilla. Réservoir rempli par toutes les faces, jamais vidé par un tuyau ; jauge dans l'écran du four.
- Recettes : six ingrédients, deux verres et un seau vide pour 8 tuyaux ; module : quatre ingrédients autour d'un seau de lave.

### 3.6 Centrale
- Bloc `central` : écran sur le contenu des inventaires du réseau de **tuyaux d'items** auquel elle est connectée (entrées et sorties). Elle ne stocke rien : les items restent dans leurs coffres.
- Section `central` du matériau : `inventories` (1 à 256) et `module_slots`. Cuivre 4 / 1, fer 8 / 1, or 16 / 2, diamant 32 / 2, netherite 64 / 2.
- **Limite** : les inventaires les plus proches d'abord. Un coffre double ou une paire liée compte pour un. Au-delà, l'écran signale que d'autres sont ignorés.
- Les fours (tous mods) et nos tables de craft ne sont pas du stockage : ni listés, ni vidés, ni remplis par la Centrale.
- Accès par le côté que touche le tuyau, via l'API du loader (`ItemTransfer`) : filtres des coffres et inventaires d'autres mods respectés. Jamais de chunk déchargé.
- Prendre : pile, moitié, ou vers l'inventaire du joueur. Ranger : d'abord dans les inventaires qui ont déjà l'item, puis dans les sorties, et en dernier dans ceux dont un tuyau retire les items.
- Recherche par nom (sans accents) ou `@mod`, tri par quantité, nom ou mod : faits par le client. Pendant un shift-clic, l'ordre ne bouge pas.
- Sélecteur : liste à droite (nom, couleur du matériau, position en infobulle). Le coffre choisi est le seul affiché, vidé et rempli.
- Synchronisation : le serveur compte les items deux fois par seconde tant que l'écran est ouvert, et après chaque clic ; il n'envoie que les différences. Le client ne prédit rien.
- Réseau : deux payloads (`central_update`, `central_action`), enregistrés par chaque loader et traités dans `common`.
- Modules (tag `logimod:central_modules`, sans tier) : suivi des fours (item, combustible, progression, résultat des fours du mod, dans la même limite que les inventaires) ; auto-craft (voir 3.7).
- Recettes : huit ingrédients autour de la Centrale précédente (cuivre : une perle de l'Ender) ; netherite : un lingot et sept diamants ; module : quatre lingots de fer autour d'un four.

### 3.7 Tables de craft automatisées
- Bloc `crafting_table`, en ligne sur les tuyaux : le tuyau d'un côté y dépose les ingrédients, celui de l'autre côté (mis en entrée à la clé) reprend les résultats. N'accepte que les ingrédients de ses recettes.
- Section `crafting_table` du matériau : `recipes` (1 à 9), `cooldown_ticks`, `module_slots`. Cuivre 2 / 40 / 1, fer 3 / 20 / 1, or 4 / 12 / 2, diamant 6 / 8 / 2, netherite 9 / 4 / 3.
- **Module de recette** (`recipe_module`, sans tier) : il porte la recette, on change le module et pas la table. Clic droit en main : grille 3×3 dont les items ne sont pas consommés. Items exacts, composants compris (pas de substitution par tag). Le résultat enregistré ne sert qu'à l'affichage : la table redemande toujours la recette au serveur.
- 27 emplacements d'ingrédients, 9 de résultats. Les tuyaux ne remplissent que la part de chaque ingrédient (2 piles au plus), pour qu'aucun ne bloque les autres. Ingrédients d'une recette retirée : les tuyaux peuvent les reprendre.
- Les recettes passent chacune leur tour, un craft par `cooldown_ticks`, divisé par la vitesse des **modules de vitesse des fours** (mêmes items, dans la languette). Un craft n'a lieu que si tout son résultat tient ; seaux et autres restes sortent avec les résultats.
- Un résultat utile à une recette placée après la sienne reste dans la table (bûches → planches → bâtons). Seulement après : deux recettes inverses ne tournent pas sans fin.
- **Module d'auto-craft** de la Centrale (`auto_craft_module`) : vue des recettes des tables du réseau (même limite que les inventaires). Clic = un craft, majuscule + clic = une pile, clic droit = annuler. La table prend les ingrédients dans les inventaires du réseau et y range le résultat, à sa vitesse, écran fermé compris. Les commandes sont enregistrées dans la table et passent avant ses propres recettes.
- Pas de planification récursive : une commande sans ingrédients attend (nouvel essai chaque seconde). Une chaîne se commande étape par étape. Commande annulée si le module de recette change ou si la Centrale est cassée ; en pause si le réseau est coupé.
- Recettes : huit ingrédients autour de la table précédente (cuivre : une table de craft) ; netherite : un lingot et sept diamants ; modules : quatre lingots de fer autour d'une table de craft (recette) ou d'un fabricateur (auto-craft).

### 3.8 Livre-guide et tutoriels
- Patchouli : une page écrite à la fin de chaque phase (JSON). Ouverture contextuelle shift + clic droit.
- Patchouli n'est pas une dépendance : le livre (`logimod:guide`) est du JSON, actif seulement si Patchouli est installé. En dev, Patchouli est chargé au runtime des deux loaders pour le vérifier. Livre disponible dans l'onglet créatif du mod ; recette et ouverture contextuelle avec le Ponder (phase 8).
- Scènes Ponder en phase 8. Disponibilité de la bibliothèque Ponder sur NeoForge **et** Fabric 1.21.1 à vérifier avant ; si absente sur un loader, scènes réservées à l'autre.

## 4. Architecture

- **Template MultiLoader** (`common` / `neoforge` / `fabric`), pas d'Architectury : aucune dépendance runtime pour les joueurs.
- Minecraft 1.21.1, Java 21, mappings Mojang + Parchment.
- `common` : toute la logique. Les loaders n'ont que : points d'entrée, enregistrement du registre dynamique, exposition des inventaires/fluides, menus avec données supplémentaires.
- Différences de loader derrière `Services` (ServiceLoader du template). Une interface n'est créée que si elle a deux implémentations (une par loader).
- Logique pure (graphe, débit, défilement) sans types Minecraft → tests JUnit.
- Comportement en monde → GameTests (NeoForge + Fabric), lancés sans écran en CI.
- Datagen (côté NeoForge, sortie dans `common/src/generated`) : modèles, loot tables, recettes, tags, langues `en_us` / `fr_fr`.
- Réseau : payloads `CustomPacketPayload` vanilla.
- Pas de bibliothèque de config. Seul réglage client éventuel (distance d'affichage des noms) ajouté si demandé.
- Outillage (phase 0) : Gradle 9.2 (Groovy DSL du template), ModDevGradle 2.0, Loom 1.14 (la dernière qui tourne sous Java 21), NeoForge 21.1.268, Fabric API 0.116.19.
- GameTests : écrits dans `common` avec l'annotation vanilla et un template `logimod:<nom>` utilisé tel quel. Fabric les charge par l'entrypoint `fabric-gametest` ; NeoForge par `CommonGameTests.register`, qui évite le préfixe de classe ajouté par NeoForge. Structure vide partagée : `data/logimod/structure/empty.nbt`.

## 5. Phases

Une phase = un livrable jouable, GameTests verts, testé en jeu, page Patchouli écrite.

| Phase | Contenu | Sortie |
|---|---|---|
| 0 | Template MultiLoader, registre dynamique `material`, un bloc de test teinté, datagen, harnais GameTest, CI | Le mod démarre sur les deux loaders, un matériau en data pack change la couleur du bloc |
| 1 | Coffres : tiers, défilement, renommage + affichage, slots de modules vides, textures personnalisées | Les coffres remplacent le vanilla |
| 2 | Tuyaux d'items : graphe, débit, formes, outil de configuration | Réseau coffre → coffre fiable (phase la plus testée) |
| 3 | Fours : tiers, modules vitesse / rendement / duplication ; modules de coffre : tri, filtre, compaction | Fours et coffres modulaires jouables |
| 4 | Fluides : tuyaux, obstruction, déversement, chaudrons, module lave | Ferme à lave → four |
| 5 | Coffres liés | Paire liée, rupture, inter-dimensions |
| 6 | Centrale : recherche, filtres, sélecteur, module fours | Terminal |
| 7 | Tables de craft + module auto-craft | Chaîne de craft automatique |
| 8 | Ponder, bouton « Voir la démonstration », intégration JEI / EMI | Contenu pédagogique |
| 9 | Documentation du format matériau + exemple de data pack tiers | Extensibilité documentée |
| 10 | Portage 26.x : **une branche git par version de Minecraft**, cherry-pick des correctifs. 1.20.1 seulement si demandé | Version 26.x |

## 6. Règles anti-abus (à tester en GameTest)

- Duplication du four : uniquement sur `c:ores` / `c:raw_materials`.
- Compaction : uniquement des recettes 3×3 / 2×2 réversibles sans gain.
- Déversement de fluide : 1000 mB par bloc source posé ; un tuyau ne pompe jamais un bloc source du monde.
- Table de craft : résultat toujours recalculé depuis la grille du module ; compacter puis décompacter ne donne rien de plus ; un résultat sans place n'est jamais perdu.
- Coffre lié : contenu jamais dupliqué ni perdu à la rupture (voir 3.2).
- Tuyaux : aucun transfert vers un chunk déchargé.

## 7. Assets

- 1 texture de référence en niveaux de gris par type de bloc (16×16, Aseprite) + overlay teinté.
- Textures de coffre et de four par matériau : optionnelles, dessinées à la main quand on veut.
- Modèles JSON simples ; Claude peut les écrire, retouche Blockbench si besoin.
- Placeholders acceptés : le code ne dépend pas des textures finales.

## 8. Risques

- Graphe de tuyaux (phase 2) : cohérence à la pose / casse / déchargement de chunk. Mitigation : graphe recalculé sur événement, tests unitaires + GameTests.
- Adaptateurs NeoForge / Fabric : maintenus minces, un seul point d'entrée par API.
- Ponder / Patchouli : disponibilité à vérifier avant la phase 8 ; le mod fonctionne sans.
- 26.x : postérieur aux connaissances de Claude, lire les sources au moment du portage.

## 9. Publication

- Licence MIT.
- Modrinth + CurseForge, publication automatisée depuis la CI au moment de la première release (pas avant).
