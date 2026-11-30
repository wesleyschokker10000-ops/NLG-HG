package nl.kingdomserver.hungergames.cosmetic;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import nl.kingdomserver.hungergames.config.ConfigIssues;
import nl.kingdomserver.hungergames.config.MessagesConfig;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.hook.LuckPermsHook;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Particle;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockbukkit.mockbukkit.MockBukkit;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LuckPermsAndCosmeticsTest {

    @BeforeEach
    void setUp() {
        MockBukkit.mock();
    }

    @AfterEach
    void tearDown() {
        MockBukkit.unmock();
    }

    @Test
    void parsesLegacyHexAndMiniMessageLuckPermsPrefixes() {
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        assertEquals("[Admin] ", plain.serialize(LuckPermsHook.parsePrefix("&c[Admin] ")));
        assertEquals("[VIP] ", plain.serialize(LuckPermsHook.parsePrefix("&#D4A017[VIP] ")));
        assertEquals("[Mod] ", plain.serialize(LuckPermsHook.parsePrefix("§9[Mod] ")));
        assertEquals("[Koning] ", plain.serialize(LuckPermsHook.parsePrefix("<gold>[Koning] ")));
        assertEquals(Component.empty(), LuckPermsHook.parsePrefix(""));
        assertEquals(Component.empty(), LuckPermsHook.parsePrefix(null));
    }

    private YamlConfiguration bundled(String name) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(name)) {
            assertNotNull(in, name + " ontbreekt");
            return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
    }

    @Test
    void bundledCosmeticsBuildWithoutIssues() throws IOException {
        ConfigIssues issues = ConfigIssues.silent();
        PluginConfig config = PluginConfig.load(
                bundled("config.yml"),
                bundled("kingdoms.yml"),
                bundled("ranks.yml"),
                bundled("prefixes.yml"),
                bundled("quests.yml"),
                bundled("progression.yml"),
                issues);
        Herald herald = new Herald(Logger.getAnonymousLogger());
        herald.update(MessagesConfig.load(bundled("messages.yml")), config.ui().serverIp());

        CosmeticRegistry registry = CosmeticRegistry.build(config.cosmetics(), herald, issues);
        assertTrue(issues.isEmpty(), "onverwachte waarschuwingen: " + issues.all());
        assertTrue(registry.enabled());
        assertTrue(registry.get(CosmeticCategory.CHAT_COLOR, "goud").isPresent());
        assertTrue(registry.get(CosmeticCategory.PREFIX, "koning").isPresent());
        CosmeticRegistry.Item rainbow = registry.get(CosmeticCategory.ARROW_TRAIL, "regenboog").orElseThrow();
        assertTrue(rainbow.rainbow());
        assertEquals(Particle.DUST, rainbow.particle());
        assertTrue(registry.get(CosmeticCategory.KILL_EFFECT, "bliksem").isPresent());
        assertTrue(registry.get(CosmeticCategory.WIN_EFFECT, "goudregen").isPresent());

        // Alle 14 predefined kingdoms met exacte prefixes, kleuren, iconen en armor trims
        nl.kingdomserver.hungergames.kingdom.KingdomRegistry kingdoms =
                nl.kingdomserver.hungergames.kingdom.KingdomRegistry.build(config.kingdoms(), herald, Logger.getAnonymousLogger());
        assertEquals(14, kingdoms.all().size());
        PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
        nl.kingdomserver.hungergames.kingdom.Kingdom empire = kingdoms.get("empire").orElseThrow();
        assertEquals("[EMPIRE]", plain.serialize(empire.prefix()));
        assertEquals(org.bukkit.Material.RED_BANNER, empire.icon());
        assertEquals(org.bukkit.inventory.meta.trim.TrimMaterial.REDSTONE, empire.trim());
        nl.kingdomserver.hungergames.kingdom.Kingdom jenava = kingdoms.get("jenava").orElseThrow();
        assertEquals("[Jenava]", plain.serialize(jenava.prefix()));
        assertEquals(org.bukkit.Material.ORANGE_BANNER, jenava.icon());
        assertEquals(org.bukkit.inventory.meta.trim.TrimMaterial.GOLD, jenava.trim());
        nl.kingdomserver.hungergames.kingdom.Kingdom freljon = kingdoms.get("freljon").orElseThrow();
        assertEquals("[Freljon]", plain.serialize(freljon.prefix()));
        assertEquals(org.bukkit.Material.LIGHT_BLUE_BANNER, freljon.icon());
        assertEquals(org.bukkit.inventory.meta.trim.TrimMaterial.DIAMOND, freljon.trim());
        nl.kingdomserver.hungergames.kingdom.Kingdom loan = kingdoms.get("loan").orElseThrow();
        assertEquals("[The Loan]", plain.serialize(loan.prefix()));
        assertEquals(org.bukkit.Material.GRAY_BANNER, loan.icon());
        assertEquals(org.bukkit.inventory.meta.trim.TrimMaterial.NETHERITE, loan.trim());
        assertTrue(kingdoms.all().stream().allMatch(k -> k.icon().name().endsWith("_BANNER")), "alle kingdoms hebben een banner");
    }
}
