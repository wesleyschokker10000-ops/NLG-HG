package nl.kingdomserver.hungergames.config;

import nl.kingdomserver.hungergames.loot.LootDefinitions;
import nl.kingdomserver.hungergames.stats.RankTitles;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigParsingTest {

    private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private static YamlConfiguration bundled(String name) throws IOException {
        try (InputStream in = ConfigParsingTest.class.getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name + " ontbreekt");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    private static PluginConfig bundledAll(ConfigIssues issues) throws IOException {
        return PluginConfig.load(
                bundled("config.yml"),
                bundled("kingdoms.yml"),
                bundled("ranks.yml"),
                bundled("prefixes.yml"),
                bundled("quests.yml"),
                bundled("progression.yml"),
                issues);
    }

    @Test
    void bundledConfigParsesWithoutWarnings() throws IOException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = bundledAll(issues);
        assertTrue(issues.isEmpty(), "waarschuwingen: " + issues.all());
        assertEquals(60, config.timers().lobbyCountdown());
        assertEquals(PluginConfig.EarlyLeave.TELEPORT_BACK, config.earlyLeave());
        assertEquals(14, config.kingdoms().list().size());
        assertTrue(config.kingdoms().fairBalance());
        assertFalse(config.kingdoms().rijkenstrijd());
        assertEquals("play.thekingdomserver.nl", config.ui().serverIp());
        assertTrue(config.protection().breakable().contains(Material.OAK_LEAVES), "*_LEAVES-patroon");
        assertTrue(config.protection().placeable().contains(Material.TNT));
        assertEquals(3, config.border().phases().size());
        assertTrue(config.commandWhitelist().contains("toernooi"));
        assertEquals(5, config.ranks().size());
    }

    @Test
    void bundledExtrasAreSensible() throws IOException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = bundledAll(issues);
        assertTrue(issues.isEmpty(), "waarschuwingen: " + issues.all());
        assertTrue(config.specials().cannonDamage() <= 16, "het kanon doet maximaal 8 hartjes");
        assertEquals(3, config.specials().bootCharges());
        assertEquals(PluginConfig.LUCKY_OUTCOMES.size(), config.specials().luckyOutcomes().size());
        assertEquals(6, config.kits().list().size());
        assertEquals(2, config.kits().list().stream().filter(kit -> kit.price() == 0).count(), "twee gratis klassen");
        assertEquals(50, config.rewards().win().points());
        assertTrue(config.options().enabled());
    }

    @Test
    void bundledNewFeaturesParse() throws IOException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = bundledAll(issues);
        assertTrue(issues.isEmpty(), "waarschuwingen: " + issues.all());
        assertEquals(List.of(300, 720), config.airdrops().times());
        assertEquals("airdrop", config.airdrops().tier());
        assertEquals(3, config.parties().maxSize());
        assertTrue(config.parties().allies());
        assertEquals(List.of(3, 5, 7, 10), config.killStreaks().announceAt());
        assertEquals(3, config.antiStalling().maxPlayers());
        assertEquals(16, config.quests().daily().size());
        assertEquals(15, config.quests().weekly().size());
        assertEquals(7, config.quests().dailyStreak().days().size());
        assertTrue(config.quests().daily().stream().allMatch(quest -> quest.points() > 0 && quest.coins() > 0 && quest.xp() > 0 && quest.goal() > 0));
        assertTrue(config.progression().levels().enabled());
        assertEquals(100, config.progression().levels().maxLevel());
        assertTrue(config.progression().battlePass().enabled());
        assertEquals(30, config.progression().battlePass().tiers());
        assertTrue(config.progression().doubleWeekend().enabled());
        assertTrue(config.progression().bounties().enabled());
        assertEquals(5, config.progression().kingdomMastery().tiers().size());
        assertFalse(config.progression().crate().rewards().isEmpty());
        assertEquals(16, config.progression().achievements().list().size());
        assertFalse(config.cosmetics().trimPatterns().isEmpty());
        assertFalse(config.cosmetics().killSounds().isEmpty());
        assertFalse(config.cosmetics().killMessages().isEmpty());
        PluginConfig.KitDefinition dief = config.kits().list().stream().filter(kit -> kit.id().equals("dief")).findFirst().orElseThrow();
        assertEquals(2, dief.upgrades().size());
        assertEquals(20, dief.upgrades().getFirst().effectSeconds());
        assertTrue(config.kits().list().stream().allMatch(kit -> !kit.upgrades().isEmpty()), "elke klasse heeft upgrades");

        // Coins, lobby, chat, tab, gamestyles, cosmetics, weekly tournament
        assertEquals(100, config.rewards().win().coins());
        assertEquals(20, config.rewards().kill().coins());
        assertEquals(10, config.rewards().participation().coins());
        assertTrue(config.lobby().scoreboard());
        assertTrue(config.lobby().disableDamage());
        assertTrue(config.lobby().disableHunger());
        assertTrue(config.chat().enabled());
        assertTrue(config.chat().luckpermsPrefix());
        assertTrue(config.tab().prefixesEnabled());
        assertTrue(config.options().gamestyle());
        assertTrue(config.options().teamMode());
        assertEquals("normaal", config.gameStyles().defaultStyle());
        assertEquals(2, config.gameStyles().kingdom().minProtection());
        assertEquals(3, config.gameStyles().kingdom().maxProtection());
        assertEquals("empire", config.gameStyles().empireVsKingdom().empireId());
        assertTrue(config.cosmetics().enabled());
        assertFalse(config.cosmetics().chatColors().isEmpty());
        assertFalse(config.cosmetics().prefixes().isEmpty());
        assertFalse(config.cosmetics().arrowTrails().isEmpty());
        assertFalse(config.cosmetics().killEffects().isEmpty());
        assertFalse(config.cosmetics().winEffects().isEmpty());
        assertTrue(config.weeklyTournament().enabled());
        assertEquals(java.time.DayOfWeek.SATURDAY, config.weeklyTournament().day());
        assertEquals(java.time.LocalTime.of(19, 0), config.weeklyTournament().time());
        assertEquals(500, config.weeklyTournament().winReward().coins());
    }

    @Test
    void brokenUpgradeStopsTheLadder() throws InvalidConfigurationException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = PluginConfig.load(yaml("""
                kits:
                  list:
                    test:
                      upgrades:
                        - { price: 10, effect-seconds: 5 }
                        - { effect-seconds: 5 }
                        - { price: 30 }
                quests:
                  daily:
                    zonder-type:
                      goal: 3
                    goed:
                      type: CHESTS
                      goal: 2
                """), issues);
        assertEquals(1, config.kits().list().getFirst().upgrades().size(), "na een kapot niveau stopt de ladder");
        assertEquals(1, config.quests().daily().size());
        assertEquals(PluginConfig.QuestType.CHESTS, config.quests().daily().getFirst().type());
        assertTrue(issues.count() >= 2);
    }

    @Test
    void cannonIsNeverInLoot() throws IOException {
        LootDefinitions loot = LootDefinitions.parse(bundled("loot.yml"), ConfigIssues.silent());
        assertTrue(loot.tiers().values().stream().flatMap(tier -> tier.entries().stream())
                .noneMatch(entry -> "koningskanon".equals(entry.special())), "het kanon komt alleen via de code in een kist");
        assertTrue(loot.tiers().values().stream().flatMap(tier -> tier.entries().stream())
                .anyMatch(entry -> "springlaarzen".equals(entry.special())));
    }

    @Test
    void invalidValuesFallBackToDefaultsWithWarnings() throws InvalidConfigurationException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = PluginConfig.load(yaml("""
                timers:
                  lobby-countdown: "lang"
                  grace: -5
                pedestal:
                  early-leave: VLIEGEN
                storage:
                  table-prefix: "drop table;"
                kingdoms:
                  mode: RIJKENSTRIJD
                  list:
                    noord:
                      name: Noord
                """), issues);
        assertEquals(60, config.timers().lobbyCountdown());
        assertEquals(60, config.timers().grace());
        assertEquals(PluginConfig.EarlyLeave.TELEPORT_BACK, config.earlyLeave());
        assertEquals("toernooi_", config.storage().tablePrefix());
        assertEquals(PluginConfig.KingdomMode.SOLO, config.kingdoms().mode(), "Rijkenstrijd met één rijk valt terug op SOLO");
        assertTrue(issues.count() >= 5, "waarschuwingen: " + issues.all());
    }

    @Test
    void fullCountdownNeverExceedsLobbyCountdown() throws InvalidConfigurationException {
        PluginConfig config = PluginConfig.load(yaml("""
                timers:
                  lobby-countdown: 20
                  full-countdown: 45
                """), ConfigIssues.silent());
        assertEquals(20, config.timers().fullCountdown());
    }

    @Test
    void emptyConfigUsesSafeDefaults() throws InvalidConfigurationException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = PluginConfig.load(yaml(""), issues);
        assertEquals(PluginConfig.StorageType.SQLITE, config.storage().type());
        assertFalse(config.kingdoms().enabled(), "zonder rijken geen rijkskeuze");
        assertTrue(config.commandWhitelist().contains("hg"));
    }

    @Test
    void bundledLootParsesAllTiers() throws IOException {
        ConfigIssues issues = ConfigIssues.silent();
        LootDefinitions loot = LootDefinitions.parse(bundled("loot.yml"), issues);
        assertTrue(issues.isEmpty(), "waarschuwingen: " + issues.all());
        assertEquals(List.of("tier1", "tier2", "schatkamer", "gelukskist", "airdrop", "gastmaal"), List.copyOf(loot.tierNames()));
        LootDefinitions.Tier schatkamer = loot.tiers().get("schatkamer");
        assertEquals(5, schatkamer.minRolls());
        assertEquals(7, schatkamer.maxRolls());
        assertTrue(loot.tiers().values().stream().flatMap(tier -> tier.entries().stream())
                .filter(entry -> entry.material() != null)
                .noneMatch(entry -> entry.material().startsWith("DIAMOND_") || entry.material().startsWith("NETHERITE_")),
                "alleen ijzer en slechter");
    }

    @Test
    void lootEntryDetailsAreParsed() throws InvalidConfigurationException {
        ConfigIssues issues = ConfigIssues.silent();
        LootDefinitions loot = LootDefinitions.parse(yaml("""
                tiers:
                  test:
                    rolls: { min: 2, max: 3 }
                    items:
                      - material: POTION
                        weight: 4
                        amount: { min: 1, max: 2 }
                        name: "<primary>Elixer der Snelheid"
                        lore: ["regel een", "regel twee"]
                        potion:
                          color: "#7CAFC6"
                          effects:
                            - { type: speed, duration: 30, amplifier: 1 }
                      - material: IRON_SWORD
                        enchantments:
                          - { type: sharpness, level: 2, chance: 0.5 }
                      - material: STICK
                        weight: 0
                      - weight: 3
                """), issues);
        LootDefinitions.Tier tier = loot.tiers().get("test");
        assertEquals(2, tier.entries().size());
        LootDefinitions.Entry potion = tier.entries().getFirst();
        assertEquals(4, potion.weight());
        assertEquals(2, potion.maxAmount());
        assertEquals(List.of("regel een", "regel twee"), potion.lore());
        assertEquals("speed", potion.potion().effects().getFirst().type());
        assertEquals(1, potion.potion().effects().getFirst().amplifier());
        LootDefinitions.Entry sword = tier.entries().get(1);
        assertEquals(1, sword.weight());
        assertEquals(0.5, sword.enchantments().getFirst().chance());
        assertEquals(2, issues.count(), "gewicht 0 en ontbrekend materiaal: " + issues.all());
    }

    @Test
    void bundledMessagesContainEveryTheme() throws IOException {
        MessagesConfig messages = MessagesConfig.load(bundled("messages.yml"));
        assertNotNull(messages.string("theme.primary"));
        assertNotNull(messages.string("death.killed"));
        assertNotNull(messages.list("scoreboard.game"));
        assertNotNull(messages.list("scoreboard.lobby"));
        assertNotNull(messages.string("hologram.title-deaths"));
        assertNotNull(messages.string("hologram.title-kisten"));
        assertNotNull(messages.string("hologram.title-coins"));
        assertNotNull(messages.string("options.gamestyle.empire_vs_kingdom"));
        assertNotNull(messages.string("weekly.champion"));
        assertTrue(messages.list("scoreboard.game").stream().anyMatch(line -> line.contains("<ip>")));
        assertEquals(4, messages.list("sign.lines").size());
    }

    @Test
    void rankTitlesFollowWins() {
        RankTitles ranks = new RankTitles(List.of(
                new PluginConfig.RankDefinition(0, "Schildknaap"),
                new PluginConfig.RankDefinition(3, "Ridder"),
                new PluginConfig.RankDefinition(10, "Baron")));
        assertEquals("Schildknaap", ranks.titleFor(0));
        assertEquals("Schildknaap", ranks.titleFor(2));
        assertEquals("Ridder", ranks.titleFor(3));
        assertEquals("Baron", ranks.titleFor(99));
        assertEquals("", new RankTitles(List.of()).titleFor(5));
    }
}
