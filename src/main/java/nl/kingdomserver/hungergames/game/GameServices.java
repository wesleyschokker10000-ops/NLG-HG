package nl.kingdomserver.hungergames.game;

import nl.kingdomserver.hungergames.arena.TemplateWorldService;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.LocationsStore;
import nl.kingdomserver.hungergames.cosmetic.CosmeticService;
import nl.kingdomserver.hungergames.cosmetic.PrefixFormatter;
import nl.kingdomserver.hungergames.kingdom.KingdomRegistry;
import nl.kingdomserver.hungergames.kit.KitRegistry;
import nl.kingdomserver.hungergames.loot.LootService;
import nl.kingdomserver.hungergames.player.PlayerStateService;
import nl.kingdomserver.hungergames.special.SpecialItems;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.stats.RewardService;
import nl.kingdomserver.hungergames.stats.StatsService;
import nl.kingdomserver.hungergames.theme.EffectPalette;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.SignService;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.progression.BountyService;
import nl.kingdomserver.hungergames.progression.KingdomMasteryService;
import nl.kingdomserver.hungergames.progression.LevelService;
import nl.kingdomserver.hungergames.quest.QuestService;
import nl.kingdomserver.hungergames.stats.KingdomStatsService;
import nl.kingdomserver.hungergames.util.Tasks;
import org.bukkit.plugin.Plugin;

import java.util.function.Supplier;

/**
 * Alle services die een toernooi gebruikt, in één pakket doorgegeven.
 */
public record GameServices(
        Plugin plugin,
        Tasks tasks,
        ConfigService config,
        Herald herald,
        SoundPalette sounds,
        EffectPalette effects,
        PlayerStateService states,
        TemplateWorldService templates,
        LocationsStore locations,
        LootService loot,
        StatsService stats,
        RewardService rewards,
        HotbarItems items,
        SignService signs,
        Supplier<KingdomRegistry> kingdoms,
        PointsService points,
        CoinService coins,
        CosmeticService cosmetics,
        PrefixFormatter prefixes,
        Supplier<KitRegistry> kits,
        SpecialItems specials,
        QuestService quests,
        Parties parties,
        KingdomStatsService kingdomStats,
        LevelService levels,
        BountyService bounties,
        KingdomMasteryService mastery) {
}
