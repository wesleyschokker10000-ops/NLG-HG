# ⚔ KingdomToernooi — Het Toernooi van de Kroon

Een Hunger Games-minigame voor **KingdomServer** (`play.thekingdomserver.nl`), gebouwd als onderdeel van de koninkrijkswereld.
Strijders kiezen in de *Wachtzaal van het Kasteel* hun kingdom, nemen plaats op de pedestals rond *De Schatkamer*,
overleven de wapenstilstand, het *Koninklijk Gastmaal* en *Het Laatste Duel*, en de laatste strijder wordt
gekroond tot *Kampioen van het Toernooi*.

- Paper **1.21.4**, Java **21**, geen NMS
- Teksten via MiniMessage in `messages.yml`, volledig in heraut-toon
- Elke ronde speelt op een **verse kopie van een template-wereld**: het toernooiveld is na afloop altijd exact zoals het was
- Bezittingen, XP, gamemode, gezondheid, honger en effecten worden opgeslagen **in de database** en hersteld — ook na een crash
- Statistieken in SQLite (standaard) of MySQL, PlaceholderAPI-placeholders, beloningen via commands of Vault

---

## Inhoud

1. [Installatie](#installatie)
2. [Je eerste toernooiveld (stappenplan)](#je-eerste-toernooiveld-stappenplan)
3. [Zo verloopt een toernooi](#zo-verloopt-een-toernooi)
4. [Commands en permissies](#commands-en-permissies)
5. [Kingdoms en Kingdomstrijd](#kingdoms-en-kingdomstrijd)
6. [Configuratie](#configuratie)
7. [Placeholders](#placeholders)
8. [Samenwerking met andere plugins](#samenwerking-met-andere-plugins)
9. [Veiligheid en herstel](#veiligheid-en-herstel)
10. [Zelf bouwen en testen](#zelf-bouwen-en-testen)

---

## Installatie

1. Zet `KingdomToernooi-1.0.0.jar` in de map `plugins/` (gebruik **niet** het bestand dat eindigt op `-plain.jar`).
2. Optioneel: installeer **PlaceholderAPI** (placeholders) en **Vault** met een economy-plugin (geldbeloningen).
3. Start de server. Paper downloadt bij de eerste start automatisch de databasedrivers (SQLite en MySQL).
4. In `plugins/KingdomToernooi/` verschijnen `config.yml`, `messages.yml` en `loot.yml`.

Er zijn geen andere afhankelijkheden. Zonder PlaceholderAPI of Vault werkt alles, behalve placeholders en geldbeloningen.

---

## Je eerste toernooiveld (stappenplan)

Een toernooiveld bestaat uit een **template-wereld** (de kaart) en een **Wachtzaal** (in je gewone wereld).

> **Snelste manier:** zet de kaart in de servermap en typ `/toernooi setup <veld> <templateWereld>`.
> De heraut neemt je dan stap voor stap mee (lobby, midden, aantal strijders, pedestals, duelplekken,
> kisten, rand, Wachtzaal en openen) met klikbare knoppen in de chat. Onderbreken kan met
> `/toernooi setup stop`, verdergaan met `/toernooi setup <veld>`. Hieronder staan dezelfde stappen
> met losse commands.

### 1. Zet de kaart klaar
Kopieer je Hunger Games-kaart als wereldmap naar de servermap (naast `world`), bijvoorbeeld `hg_bos`.
Deze map wordt nooit bespeeld: elke ronde krijgt een eigen kopie (`toernooi_bos_…`) die na afloop wordt verwijderd.

### 2. Stel de lobby in
Ga staan waar spelers na het toernooi terug moeten komen en typ:
```
/toernooi setlobby
```

### 3. Maak het veld aan
```
/toernooi create bos hg_bos
```
Je wordt naar de template-wereld geteleporteerd. Tijdens de setup zie je partikels bij pedestals (goud),
duelplekken (rood), het midden (hoge gouden zuil) en kisten.

### 4. Richt de kaart in (in de template-wereld)
| Stap | Command | Uitleg |
|---|---|---|
| Midden | `/toernooi setcenter bos` | Het midden van De Schatkamer. Doe dit eerst: pedestals kijken automatisch naar het midden. |
| Pedestals | `/toernooi addspawn bos` | Op elk pedestal één keer. Minstens zoveel als het maximum aantal spelers. |
| Duelplekken | `/toernooi adddeathmatch bos` | Plekken voor Het Laatste Duel (2 of meer aanbevolen). |
| Kisten | `/toernooi scanchests bos 150` | Vindt alle kisten binnen de straal (tonnen tellen niet mee en worden uit de lijst gehaald). Kisten dicht bij het midden worden `schatkamer`, de rest `tier1`. |
| Betere kisten | `/toernooi settier bos tier2` | Kijk naar een kist om de tier te wijzigen (`tier1`, `tier2`, `schatkamer`, `gastmaal`). |
| Rand | `/toernooi setborder bos 300` | Begingrootte van de muren (in blokken, de volle breedte). |
| Spelers | `/toernooi setplayers bos 2 12` | Minimum en maximum aantal strijders. |

Verkeerd pedestal? `/toernooi removespawn bos <nr>` (het nummer zie je in de actiebalk als je erop staat).
Duelplekken opnieuw? `/toernooi cleardeathmatch bos`.

### 5. Stel de Wachtzaal in
Ga naar de plek in je gewone wereld waar strijders wachten (bijvoorbeeld een zaal in het kasteel):
```
/toernooi setwaiting bos
```

### 6. Controleer en open
```
/toernooi info bos      # gegevens en checklist van wat nog ontbreekt
/toernooi enable bos    # opent de poorten
```
Openen lukt pas als alles compleet is; anders toont de heraut precies wat er mist.
Bij het openen wordt de template opgeslagen en gesloten (zodat hij veilig gekopieerd kan worden).

**Wil je de kaart later aanpassen?** `/toernooi disable bos` → `/toernooi edit bos` → aanpassen → `/toernooi enable bos`.

### 7. Toegangsbord (optioneel)
Plaats een bord met op regel 1 `[Toernooi]` en op regel 2 de naam van het veld (`bos`).
Het bord toont daarna live de status en het aantal strijders; spelers klikken erop om mee te doen.
Verwijderen: sluip (shift) en breek het bord.

### 8. Testen
`/toernooi join bos` en daarna `/toernooi forcestart bos`. Een geforceerd toernooi met één strijder is een
**testronde**: het eindigt niet vanzelf als je alleen bent, maar pas als je valt of met `/toernooi stop bos`.

---

## Kaartstemming en automatisch meedoen

Staat `map-vote.enabled` aan in `config.yml` (standaard), dan doet iedereen op de server automatisch mee:

1. Wie inlogt, spawnt in de Wachtzaal van de kaart uit `spawn.waiting-room` (leeg = de eerste kaart met een Wachtzaal, geen Wachtzaal = de lobby) en krijgt een **Map Selector** in de hotbar. Ook wie buiten een toernooi doodgaat of een toernooi uitspeelt, komt daar terug.
2. Zodra er genoeg spelers in de lobby staan, begint een stemming van 30 seconden (`map-vote.seconds`).
   Stemmen kan met de Map Selector of `/toernooi stem <kaart>`.
3. De kaart met de meeste stemmen wint (gelijkspel of geen stemmen: willekeurig). Iedereen gaat naar
   de Wachtzaal van die kaart, kiest een kingdom en het toernooi start na het gewone aftellen.
4. Na het toernooi staat iedereen weer in de lobby en begint de volgende stemming.

Alleen geopende kaarten waar niemand speelt, doen mee. Past niet iedereen op de kaart, dan wacht de rest
op de volgende ronde. Spelers in creative of spectator, en staf in buildermode, doen niet mee.

## Speciale items, klassen en opties

**Speciale items** (`specials:` in `config.yml`, in kisten via `special: <naam>` in `loot.yml`):

| Item | Werking |
|---|---|
| Koningskanon | Precies 1 per toernooi, in een kist in het midden. Eén schot van max. 8 hartjes (`cannon-damage`), pas als PvP aan staat. Iedereen hoort wie het vindt en afvuurt. |
| Springlaarzen | Twee keer spatie = hoge sprong, 3 ladingen, geen valschade. |
| Geluksblok | Rechtsklik (of de sponsblokken die per toernooi naast kisten verschijnen kapotslaan): een willekeurige uitkomst, goed of gemeen. Gewichten onder `specials.lucky-block.outcomes`. |
| Rookbom | Gooien: iedereen in de rook is een paar seconden blind. |
| Enterhaak | Hengel die je naar de haak trekt, 5 keer. |
| Hoorn van de Heraut | Alle vijanden lichten 8 seconden op. |

Beheerders krijgen een item om te testen met `/toernooi special <naam>`.

**Klassen** (`kits:` in `config.yml`): kies in de Wachtzaal met het zwaard of `/toernooi klasse`. Ridder en
Boogschutter zijn gratis; Dief, Alchemist, Heler en Verkenner koop je één keer met **Strijdpunten**. Punten
verdien je via `rewards.*.points` (standaard meedoen 5, kill 10, winst 50). `/toernooi punten [speler]` toont
het saldo, `/toernooi geefpunten <speler> <aantal>` (beheer) past het aan, `%toernooi_points%` werkt in PAPI.

**Klassen upgraden** (`kits.list.<klasse>.upgrades`): een gekochte (of gratis) klasse heeft niveaus. Rechtsklik
op de klasse in het klassemenu koopt het volgende niveau. De bonussen zijn bewust klein en tellen op: extra
seconden op effecten en de vaardigheid (`effect-seconds`), extra keren de vaardigheid (`ability-uses`) of een
paar extra startitems (`items`).

**Opties stemmen** (`options:` in `config.yml`): in de Wachtzaal stemmen spelers met het boek of
`/toernooi opties` op tijd (dag/zonsondergang/nacht), weer, speciale items aan/uit, dubbele levens en snel
tempo. Meeste stemmen wint; bij gelijkspel geldt de eerste keuze.

## Airdrops, kill-streaks en antistalling

- **Airdrops** (`airdrops:`): op `times` (seconden na de start, korter bij snel tempo) valt een kist langzaam
  uit de lucht op een willekeurige plek binnen de border. Iedereen ziet de coördinaten in de chat en een
  lichtstraal boven de kist tot iemand hem opent. De inhoud komt uit de loot-tier `airdrop` (ijzer en slechter).
- **Kill-streaks** (`kill-streaks:`): bij 3, 5, 7 en 10 kills in één toernooi krijgt iedereen in het toernooi
  een melding, vanaf 5 de hele server. Vanaf 3 kills krijg je per kill 5 extra Strijdpunten; wie iemand met een
  reeks van 3 of meer uitschakelt, krijgt er 15.
- **Antistalling** (`anti-stalling:`): als er nog 3 of minder spelers over zijn en PvP aan staat, gaat wie
  60 seconden binnen 6 blokken blijft staan oplichten (glowing), en hoort iedereen waar hij zit. Tien seconden
  van tevoren komt er een waarschuwing. Weer bewegen haalt het weg.

## Party's

Met `/toernooi party uitnodigen <speler>` nodig je iemand uit (klikbare knoppen in de chat, `accepteren`,
`weigeren`, `verlaten`, `kick`). Standaard maximaal 3 spelers (`parties.max-size`).

- Bij de **kaartstemming** gaat een party als groepje naar de winnende kaart. Past de hele party er niet meer
  in, dan wacht hij samen op de volgende ronde.
- Kiest iemand in de Wachtzaal een **kingdom**, dan gaan partygenoten mee (als het kingdom niet vol zit). In
  Kingdomstrijd komen partygenoten bij de start altijd in hetzelfde kingdom.
- Met `parties.allies: true` (standaard) kunnen partygenoten elkaar **niet raken**, staan ze naast elkaar op de
  pedestals en **winnen ze samen** zodra alleen hun party nog over is. Gevallen partygenoten winnen mee.
- Een party bestaat alleen zolang de spelers online zijn.

## Opdrachten

Elke dag om middernacht en elke maandag komen er nieuwe opdrachten, voor iedereen dezelfde (`quests:`).
`daily-count` en `weekly-count` bepalen hoeveel er uit de lijsten `daily` en `weekly` gekozen worden. Wie een
opdracht af heeft, krijgt meteen de Strijdpunten. Bekijken kan met het boek in de Wachtzaal of
`/toernooi opdrachten`. Types: `KILLS`, `WINS`, `GAMES`, `CHESTS`, `AIRDROPS`, `LUCKY_BLOCKS`, `DEATHMATCH`,
`KILL_STREAK` (kills in één toernooi) en `KINGDOM_WIN` (optioneel met `kingdom: <id>`).

## Ranglijsten en kingdom-statistieken

Per kingdom worden overwinningen, kills en het aantal keer dat er voor gespeeld is bijgehouden. Je ziet ze in
het kingdom-menu en met `/toernooi kingdoms`.

Zwevende ranglijsten zet je neer waar je staat met `/toernooi hologram zet <wins|kills|punten|kingdoms>`.
`/toernooi hologram weg` haalt de dichtstbijzijnde weg (binnen 6 blokken), `/toernooi hologram lijst` toont ze
allemaal. De plekken staan in `holograms.yml`; de cijfers worden elke `holograms.refresh-seconds` ververst.
Ze worden niet in de wereld opgeslagen, dus na een herstart of het weghalen van de plugin blijft er niets achter.

## Bouwen en breken (buildermode)

Buiten de toernooien kan niemand blokken bouwen of breken. Staf met `kingdomtoernooi.builder`
(standaard op) zet dat voor zichzelf aan met `/buildermode aan` en uit met `/buildermode uit`
(`/buildermode` zonder argument wisselt). Bij uitloggen gaat het vanzelf uit. Gebruik het ook om een
kaart in te richten. In een lopend toernooi gelden de toernooiregels.

## Zo verloopt een toernooi

| Fase | Wat gebeurt er |
|---|---|
| **Wachtzaal** | Strijders schrijven zich in, kiezen een kingdom (banier in de hotbar) en kunnen niet gewond raken of honger krijgen. |
| **Aftellen** | Zodra het minimum er is. Trommels, titels en een bossbar; versnelt naar `full-countdown` als de zaal vol is. Ondertussen wordt de speelwereld gekopieerd. |
| **Op de pedestals** | Bevroren op het pedestal (rondkijken mag), kisten zijn gevuld. Te vroeg eraf: niets, terugzetten of ontploffing (`pedestal.early-leave`). |
| **Wapenstilstand** | Hoorngeschal en klok: het toernooi begint, maar PvP is nog uit. |
| **In strijd** | Bijvullen van de schatkamers, het Koninklijk Gastmaal in het midden (vooraf aangekondigd), krimpende muren. |
| **Het Laatste Duel** | Bij weinig strijders of na `max-game-time`: teleport naar de duelplekken, aftellen, vechten. Duurt het te lang, dan sluiten de muren zich volledig en verwondt de lucht iedereen — het eindigt altijd. |
| **Kroning** | Titel, vuurwerk in huisstijl (of kingdomkleur), optioneel de *Kroon van de Kampioen*, beloningen en (server-brede) aankondiging. |
| **Herstel** | Iedereen terug naar de lobby met al zijn bezittingen; de speelwereld wordt verwijderd. |

**Sneuvelen:** er is geen doodsscherm. De loot valt op de grond, alle strijders horen een kanonschot en zien
bliksem (zonder schade of vuur). De gevallene wordt **Toeschouwer**: onzichtbaar vliegen met een kompas om
levende strijders te volgen (`/toernooi kijk` werkt ook), of de vanilla spectator-modus.

**Uitloggen of vluchten** tijdens de strijd telt als sneuvelen; de kill gaat naar de laatste aanvaller binnen
`combat.tag-seconds`.

---

## Commands en permissies

Hoofdcommand `/toernooi`, alias `/hg`. Alle commands hebben tab-completion.

### Strijders — `kingdomtoernooi.play` (standaard iedereen)
| Command | Uitleg |
|---|---|
| `/toernooi join <veld>` | Betreed de Wachtzaal |
| `/toernooi leave` | Verlaat het toernooi (tijdens de strijd telt dit als sneuvelen) |
| `/toernooi list` | Alle open toernooivelden met status |
| `/toernooi kingdom [naam]` | Kies je kingdom (zonder naam: het menu) |
| `/toernooi kijk` | Toeschouwersmenu: volg een strijder |
| `/toernooi stats [speler]` | Statistieken en rang |
| `/toernooi top [wins\|kills]` | De eregalerij |
| `/toernooi kingdoms` | Stand van de kingdoms |
| `/toernooi opdrachten` | Dagelijkse en wekelijkse opdrachten |
| `/toernooi party [uitnodigen\|accepteren\|weigeren\|verlaten\|kick]` | Samen spelen |
| `/toernooi klasse` | Klasse kiezen, kopen of upgraden (rechtsklik) |

### Beheer — `kingdomtoernooi.admin` (standaard op)
| Command | Uitleg |
|---|---|
| `/toernooi setup <veld> [templateWereld]` | Stap-voor-stap inrichten met klikbare knoppen (`setup volgende`, `setup stop`) |
| `/toernooi create <veld> <templateWereld>` | Nieuw veld aanmaken |
| `/toernooi edit <veld>` | Naar de template-wereld (alleen als het veld gesloten is) |
| `/toernooi info <veld>` | Gegevens en checklist |
| `/toernooi delete <veld>` | Veld verwijderen (de template-wereld blijft bestaan) |
| `/toernooi setlobby` | Lobby van het Kasteel instellen |
| `/toernooi setwaiting <veld>` | Wachtzaal instellen |
| `/toernooi addspawn <veld>` / `removespawn <veld> <nr>` | Pedestals |
| `/toernooi setcenter <veld>` | Midden / De Schatkamer |
| `/toernooi adddeathmatch <veld>` / `cleardeathmatch <veld>` | Duelplekken |
| `/toernooi scanchests <veld> [straal]` | Kisten zoeken |
| `/toernooi settier <veld> <tier>` | Tier van de kist waar je naar kijkt |
| `/toernooi setborder <veld> <grootte>` | Begingrootte van de muren |
| `/toernooi setplayers <veld> <min> <max>` | Aantal strijders |
| `/toernooi enable\|disable <veld>` | Poorten openen of sluiten |
| `/toernooi forcestart <veld>` | Nu starten (vanaf één strijder) |
| `/toernooi stop <veld>` | Toernooi beëindigen; iedereen krijgt alles terug |
| `/toernooi hologram zet <type>\|weg\|lijst` | Ranglijsten in de Wachtzaal |
| `/toernooi reload` | Herlaadt configs, berichten, loot en velden (lopende toernooien blijven ongemoeid) |

### Overig
| Permissie | Uitleg |
|---|---|
| `kingdomtoernooi.bypass` | Negeert de command-whitelist tijdens een toernooi (standaard op, onderdeel van admin) |
| `kingdomtoernooi.builder` | `/buildermode aan\|uit`: buiten toernooien bouwen en breken (standaard op, onderdeel van admin) |

---

## Kingdoms en Kingdomstrijd

Strijders kiezen **in de Wachtzaal zelf hun kingdom** via de banier in de hotbar of `/toernooi kingdom <naam>`.
De keuze geldt **alleen voor die ronde**; elke ronde kiest iedereen opnieuw.

Kingdoms staan in `config.yml` onder `kingdoms.list` (naam in MiniMessage, kleur, banier-icoon en lore).

- **SOLO** (standaard): ieder voor zich. Het kingdom is eer en sfeer: naamkleur, scoreboard en doodsbericht
  ("Henk van Jenava is gevallen").
- **KINGDOMSTRIJD** (oude naam `RIJKENSTRIJD` werkt ook): leden van hetzelfde kingdom vormen een team. Geen friendly fire (ook niet met pijlen of gifdrankjes),
  bondgenoten staan naast elkaar op de pedestals en het **laatste overgebleven kingdom wint**. Wie geen kingdom koos, wordt
  bij de start ingedeeld; kozen alle strijders hetzelfde kingdom, dan verdeelt de Koning ze over twee kingdoms.
  `max-difference` voorkomt dat één kingdom veel groter wordt dan de rest.

---

## Configuratie

Na elke wijziging: `/toernooi reload`. Ongeldige waarden worden in de console gemeld en vervangen door een veilige
standaard; de plugin crasht er nooit op. Lopende toernooien houden de instellingen waarmee ze begonnen.

### `config.yml`
| Sectie | Belangrijkste opties |
|---|---|
| `storage` | `sqlite` (standaard) of `mysql`, met tabel-prefix |
| `timers` | Aftellen, pedestals, wapenstilstand, kroning, bijvul-momenten, `max-game-time` |
| `pedestal.early-leave` | `NOTHING`, `TELEPORT_BACK` of `EXPLODE` |
| `border` | Schade, en fases (`at` seconden na de start, `size` als factor van de arena-rand, `duration`) |
| `feast` | Moment, aankondiging vooraf, aantal kisten, straal, loot-tier |
| `deathmatch` | Vanaf hoeveel strijders, aftellen, randgrootte, maximale duur en de afloop daarna |
| `combat.tag-seconds` | Hoe lang een aanval telt voor de kill (ook bij uitloggen) |
| `spectator` | `FLY` of `SPECTATOR`; gevallenen in de tab `GRAY` of `HIDDEN` |
| `waiting-room.radius` | Hoe ver strijders uit de Wachtzaal mogen lopen |
| `protection` | Welke blokken gebroken/geplaatst mogen worden (jokertekens zoals `*_LEAVES`), TNT, vuur |
| `crown` | Kroon tijdens de kroning, en of hij mee mag naar huis |
| `broadcast` | Kampioen en start server-breed aankondigen |
| `return.target` | `LOBBY` of `PREVIOUS` (terug naar waar de speler stond) |
| `rewards` | Per winst, kill en deelname: geld (Vault) en console-commands met `<player>` |
| `kingdoms` | Kingdoms, modus en balans |
| `ranks` | Rang-titels op basis van gewonnen kronen |
| `command-whitelist` | Toegestane commands tijdens een toernooi |
| `ui` | Server-IP onderaan scoreboard en tab, scoreboard/bossbar/tab aan of uit |
| `sounds` | Alle geluiden (Minecraft sound-keys, met volume en pitch) |
| `effects` | Vuurwerkkleuren (huisstijl) en pedestal-partikels |

### `messages.yml`
Alle teksten, in MiniMessage. Bovenaan staat het **thema**: pas daar de huisstijl aan.
```yaml
theme:
  primary: "#D4A017"     # goud
  accent: "#8B0000"      # donkerrood
  parchment: "#F1E3C6"   # perkament
  prefix: "<primary>⚔ <accent>Toernooi</accent> »</primary> "
```
In elk bericht kun je `<primary>`, `<accent>`, `<parchment>`, `<prefix>` en `<ip>` gebruiken.
Veelgebruikte placeholders: `<player>`, `<victim>`, `<killer>`, `<count>`, `<time>`, `<kingdom>`, `<arena>`.
Een bericht leegmaken (`""`) schakelt het uit. Het scoreboard (`scoreboard.waiting` / `scoreboard.game`), de bossbar,
de tab-header/footer en de tekst op toegangsborden staan hier ook. Regels met `<kingdom>` verdwijnen vanzelf als
kingdomkeuze uit staat.

### `loot.yml`
Vier tiers: `tier1` (gewone kisten), `tier2` (betere kisten), `schatkamer` (het midden) en `gastmaal`.
Per tier bepaal je hoeveel items er in een kist komen (`rolls`), en per item:

```yaml
- material: POTION
  weight: 3                         # kans ten opzichte van de andere items
  amount: { min: 1, max: 2 }        # of een vast getal
  name: "<primary>Elixer der Snelheid"
  lore: ["<gray>Gebrouwen door de hofalchemist."]
  enchantments:
    - { type: sharpness, level: 1, chance: 0.25 }   # kans dat de enchantment erop komt
  potion:
    color: "#7CAFC6"
    effects:
      - { type: speed, duration: 30, amplifier: 0 } # amplifier 0 = niveau I
  damage: 60                        # al gebruikte duurzaamheid (bijv. een bijna lege vuurslag)
```
Items worden over willekeurige vakjes verspreid. Onbekende materialen, enchantments of effecten worden bij het laden
gemeld en overgeslagen.

### `arenas/<veld>.yml`
Wordt door de setup-commands geschreven. Handmatig aanpassen kan (daarna `/toernooi reload`), zolang het veld
geen toernooi heeft lopen.

---

## Placeholders

Met PlaceholderAPI zijn deze beschikbaar voor chat-, tab- en scoreboardplugins:

| Placeholder | Waarde |
|---|---|
| `%toernooi_wins%` | Gewonnen kronen |
| `%toernooi_kills%`, `%toernooi_deaths%`, `%toernooi_kd%` | Kills, keren gevallen, K/D |
| `%toernooi_games%` | Gespeelde toernooien |
| `%toernooi_longest%` | Langste overleving (m:ss) |
| `%toernooi_chests%` | Geopende kisten |
| `%toernooi_rank%` / `%toernooi_rank_plain%` | Rang-titel (met / zonder kleur), bijv. *Ridder* |
| `%toernooi_arena%` | Het veld waar de speler nu in zit |
| `%toernooi_kingdom%` | Het gekozen kingdom in het huidige toernooi |
| `%toernooi_kills_game%` | Kills in het huidige toernooi |
| `%toernooi_in_game%` | `true` / `false` |
| `%toernooi_arena_players_<veld>%` | Aantal strijders in een veld |
| `%toernooi_arena_max_<veld>%` | Maximum aantal strijders |
| `%toernooi_arena_state_<veld>%` | Status, bijv. *Wachtzaal* of *Het Laatste Duel* |

---

## Samenwerking met andere plugins

- De plugin raakt **geen globale chat, tab of scoreboard** aan. Strijders krijgen tijdens het toernooi een eigen
  scoreboard; bij vertrek worden het vorige scoreboard en de tab-header/footer teruggezet.
- Gebruikt de server een tab-plugin (zoals TAB) die header en footer beheert? Zet dan `ui.tablist: false`.
- Andere plugins die een strijder wegteleporteren: in de Wachtzaal telt dat als vertrekken (bezit wordt teruggegeven);
  tijdens de strijd wordt de teleport geweigerd (behalve met `kingdomtoernooi.bypass`).
- Roleplay-commands worden tijdens een toernooi geblokkeerd via `command-whitelist`.

---

## Veiligheid en herstel

- **Bezit is veilig:** bij inschrijven wordt de spelerstatus eerst in de database opgeslagen; pas daarna wordt de
  inventory leeggemaakt. Lukt opslaan niet, dan doet de speler niet mee.
- **Crash of stroomuitval:** bij het volgende inloggen krijgt de speler automatisch alles terug en staat hij in de lobby.
  Achtergebleven speelwerelden worden bij het opstarten opgeruimd.
- **Server stopt of plugin wordt uitgeschakeld tijdens een toernooi:** iedereen wordt direct hersteld en teruggestuurd;
  speelwerelden worden zonder opslaan gesloten. De template wordt nooit bespeeld.
- **Bevriezen** op pedestals gebeurt met tijdelijke attributen die nooit op schijf komen.
- Database- en bestandswerk gebeurt nooit op de main thread; wereld- en blokwijzigingen altijd wel.

---

## Zelf bouwen en testen

Vereist: Java 21 (Gradle wordt automatisch gedownload via de wrapper).

```bash
./gradlew build        # compileert, draait de tests en maakt de jar
./gradlew shadowJar    # alleen de jar: build/libs/KingdomToernooi-1.0.0.jar
./gradlew test         # alleen de tests
```

De tests (JUnit 5 + MockBukkit) dekken onder meer de gewogen loottrekking en het vullen van kisten, de fase-overgangen,
timers en het gebeurtenissenschema, de overwinningsvoorwaarden, combat-log, de kingdombalans, het inlezen van alle
configbestanden (inclusief de meegeleverde) en het opslaan/herstellen van de spelerstatus.

Pakketstructuur (`nl.kingdomserver.hungergames`):

| Pakket | Inhoud |
|---|---|
| `arena` | Arena-model, opslag, setup-checklist, template-werelden, `ArenaManager` (de enige ingang) |
| `game` | `Game` per veld, de state machine en één klasse per fase, rand, combat, overwinning, UI-koppeling |
| `kingdom` | Kingdoms en de kingdomkeuze per ronde |
| `loot` | `loot.yml`, gewogen trekking, items met data components, kisten vullen |
| `player` | Opslaan en herstellen van spelerstatus, bevriezen |
| `stats` | Statistieken, rang-titels, beloningen |
| `storage` | Database (HikariCP, SQLite/MySQL) |
| `command` | Brigadier-commands met tab-completion |
| `listener` | Gameplay, beperkingen, bescherming, command-whitelist, menu's, borden |
| `ui` | Scoreboard, bossbar, menu's, hotbar-items, toegangsborden |
| `theme` | De heraut (berichten), geluiden en effecten |
| `hook` | PlaceholderAPI en Vault (alleen geladen als ze aanwezig zijn) |
| `config` | Inlezen en valideren van de configbestanden |
