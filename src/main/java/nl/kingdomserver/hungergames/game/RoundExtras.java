package nl.kingdomserver.hungergames.game;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemArmorTrim;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import io.papermc.paper.datacomponent.item.PotionContents;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.kingdom.Kingdom;
import nl.kingdomserver.hungergames.kit.KitRegistry;
import nl.kingdomserver.hungergames.special.SpecialItems;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.theme.SoundPalette;
import nl.kingdomserver.hungergames.ui.HotbarItems;
import nl.kingdomserver.hungergames.ui.KitMenu;
import nl.kingdomserver.hungergames.ui.OptionMenu;
import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EquipmentSlotGroup;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.potion.PotionType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Wat een ronde extra heeft: klassen, de optiestemming, het Koningskanon en de gelukskisten.
 * Hoort bij één {@link Game} en wordt elke ronde gereset. Alles draait op de main thread.
 */
public final class RoundExtras {

    private static final NamespacedKey HEALTH_KEY = new NamespacedKey("kingdomtoernooi", "double_health");
    private static final List<PotionType> GOOD_POTIONS = List.of(PotionType.HEALING, PotionType.REGENERATION,
            PotionType.SWIFTNESS, PotionType.FIRE_RESISTANCE);

    private final Game game;
    private final Map<UUID, String> kitChoice = new HashMap<>();
    private final Map<OptionCategory, Map<UUID, String>> votes = new EnumMap<>(OptionCategory.class);
    private final Map<OptionCategory, String> chosen = new EnumMap<>(OptionCategory.class);
    private final Set<BlockPos> luckyBlocks = new HashSet<>();
    private final Map<UUID, Integer> abilityUses = new HashMap<>();
    private final Map<UUID, KitRegistry.Kit> activeKits = new HashMap<>();
    private final Map<UUID, KitRegistry.Upgrade> activeBonus = new HashMap<>();
    private KitRegistry kits = KitRegistry.EMPTY;
    private boolean cannonClaimed;
    private GameStyle forcedStyle;
    private GameStyle activeStyle = GameStyle.NORMAAL;

    RoundExtras(Game game) {
        this.game = game;
    }

    private Herald herald() {
        return game.services().herald();
    }

    private PluginConfig.Specials specialSettings() {
        return game.settings().specials();
    }

    private SpecialItems specials() {
        return game.services().specials();
    }

    private PointsService points() {
        return game.services().points();
    }

    void reset() {
        kitChoice.clear();
        votes.clear();
        chosen.clear();
        luckyBlocks.clear();
        abilityUses.clear();
        activeKits.clear();
        activeBonus.clear();
        cannonClaimed = false;
        kits = game.services().kits().get();
        activeStyle = defaultStyle();
    }

    private GameStyle defaultStyle() {
        return GameStyle.byIdOrDefault(game.settings().gameStyles().defaultStyle(), GameStyle.NORMAAL);
    }

    public GameStyle forcedStyle() {
        return forcedStyle;
    }

    public void forcedStyle(GameStyle style) {
        this.forcedStyle = style;
        this.activeStyle = style != null ? style : defaultStyle();
    }

    public GameStyle style() {
        return activeStyle;
    }

    /** Huidige verwachte stijl in de Wachtzaal (geforceerd, of meest gestemd, of standaard). */
    public GameStyle previewStyle() {
        if (forcedStyle != null) {
            return forcedStyle;
        }
        Map<UUID, String> styleVotes = votes.get(OptionCategory.GAMESTYLE);
        if (styleVotes != null && !styleVotes.isEmpty()) {
            return GameStyle.byIdOrDefault(OptionCategory.GAMESTYLE.resolve(styleVotes.values()), defaultStyle());
        }
        return defaultStyle();
    }

    /** Is de gekozen (of voorop liggende) modus Duo (2 per kingdom) in plaats van Solo (1 per kingdom)? */
    public boolean isDuoMode() {
        if (!game.state().isLobby()) {
            return "duo".equals(chosen(OptionCategory.TEAM_MODE));
        }
        Map<UUID, String> modeVotes = votes.get(OptionCategory.TEAM_MODE);
        if (modeVotes != null && !modeVotes.isEmpty()) {
            return "duo".equals(OptionCategory.TEAM_MODE.resolve(modeVotes.values()));
        }
        return false;
    }

    public String teamModeChoice() {
        return isDuoMode() ? "duo" : "solo";
    }

    void forget(UUID uuid) {
        kitChoice.remove(uuid);
        abilityUses.remove(uuid);
        activeKits.remove(uuid);
        activeBonus.remove(uuid);
        for (Map<UUID, String> map : votes.values()) {
            map.remove(uuid);
        }
    }

    // ------------------------------------------------------------------ klassen

    public KitRegistry kits() {
        return kits;
    }

    public Optional<KitRegistry.Kit> kitOf(UUID uuid) {
        return kits.get(kitChoice.get(uuid));
    }

    public boolean unlocked(Player player, KitRegistry.Kit kit) {
        return kit.free() || points().owns(player.getUniqueId(), kit.id());
    }

    public void chooseKit(Player player, KitRegistry.Kit kit) {
        if (!game.state().isLobby() || game.tribute(player.getUniqueId()).isEmpty()) {
            herald().send(player, "kit.not-waiting");
            return;
        }
        if (!unlocked(player, kit)) {
            herald().send(player, "kit.locked", Placeholder.unparsed("price", String.valueOf(kit.price())));
            return;
        }
        kitChoice.put(player.getUniqueId(), kit.id());
        herald().send(player, "kit.chosen", Placeholder.component("kit", kit.name()));
        game.services().sounds().play(player, SoundPalette.Cue.KINGDOM_SELECT);
        refreshMenus();
    }

    public void buyKit(Player player, KitRegistry.Kit kit) {
        points().purchase(player, kit.id(), kit.price()).thenAccept(result -> {
            if (!player.isOnline()) {
                return;
            }
            switch (result) {
                case BOUGHT -> {
                    herald().send(player, "kit.bought", Placeholder.component("kit", kit.name()),
                            Placeholder.unparsed("price", String.valueOf(kit.price())),
                            Placeholder.unparsed("total", String.valueOf(points().balance(player.getUniqueId()))));
                    game.services().sounds().play(player, SoundPalette.Cue.CROWN);
                    chooseKit(player, kit);
                }
                case ALREADY_OWNED -> chooseKit(player, kit);
                case TOO_FEW_POINTS -> {
                    herald().send(player, "kit.too-few-points", Placeholder.unparsed("price", String.valueOf(kit.price())),
                            Placeholder.unparsed("total", String.valueOf(points().balance(player.getUniqueId()))));
                    game.services().sounds().play(player, SoundPalette.Cue.DENIED);
                }
                case FAILED -> herald().send(player, "general.internal-error");
            }
            refreshMenus();
        });
    }

    public void openKitMenu(Player player) {
        if (!kits.enabled()) {
            herald().send(player, "kit.disabled");
            return;
        }
        if (!game.state().isLobby()) {
            herald().send(player, "kit.not-waiting");
            return;
        }
        new KitMenu(this, herald(), points(), player.getUniqueId()).open(player);
    }

    /** Begin van de strijd: iedereen krijgt de spullen en effecten van zijn klasse. */
    void giveKits() {
        if (!kits.enabled()) {
            return;
        }
        for (Tribute tribute : game.alive()) {
            Player player = tribute.player();
            if (player == null) {
                continue;
            }
            KitRegistry.Kit kit = kitOf(tribute.uuid()).filter(k -> unlocked(player, k)).orElseGet(() -> randomKit(player));
            if (kit == null) {
                continue;
            }
            activeKits.put(tribute.uuid(), kit);
            KitRegistry.Upgrade bonus = kit.bonus(level(player, kit));
            activeBonus.put(tribute.uuid(), bonus);
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack item : kit.items()) {
                items.add(item.clone());
            }
            for (ItemStack item : bonus.items()) {
                items.add(item.clone());
            }
            if (kit.randomPotion()) {
                ItemStack potion = ItemStack.of(Material.POTION);
                PotionType type = GOOD_POTIONS.get(game.random().nextInt(GOOD_POTIONS.size()));
                potion.setData(DataComponentTypes.POTION_CONTENTS, PotionContents.potionContents().potion(type).build());
                items.add(potion);
            }
            if (kit.ability() != null) {
                int uses = kit.abilityUses() + bonus.abilityUses();
                abilityUses.put(tribute.uuid(), uses);
                items.add(game.services().items().ability(kit.name(), uses));
            }
            if (kit.tracker()) {
                items.add(game.services().items().tracker());
            }
            for (ItemStack leftover : player.getInventory().addItem(items.toArray(ItemStack[]::new)).values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            for (PotionEffect effect : kit.startEffects()) {
                player.addPotionEffect(longer(effect, bonus));
            }
            herald().send(player, "kit.given", Placeholder.component("kit", kit.name()));
        }
    }

    /** Effect met de extra seconden van de upgrades erbij. */
    private static PotionEffect longer(PotionEffect effect, KitRegistry.Upgrade bonus) {
        if (bonus == null || bonus.effectSeconds() <= 0) {
            return effect;
        }
        return new PotionEffect(effect.getType(), effect.getDuration() + bonus.effectSeconds() * 20, effect.getAmplifier());
    }

    /** Upgrade-niveau van een klasse voor deze speler (nooit hoger dan de klasse heeft). */
    public int level(Player player, KitRegistry.Kit kit) {
        return Math.min(kit.maxLevel(), points().level(player.getUniqueId(), kit.id()));
    }

    public void upgradeKit(Player player, KitRegistry.Kit kit) {
        if (!unlocked(player, kit)) {
            buyKit(player, kit);
            return;
        }
        int current = level(player, kit);
        if (current >= kit.maxLevel()) {
            herald().send(player, "kit.max-level", Placeholder.component("kit", kit.name()));
            return;
        }
        int price = kit.upgrades().get(current).price();
        points().upgrade(player, kit.id(), current, price).thenAccept(result -> {
            if (!player.isOnline()) {
                return;
            }
            switch (result) {
                case BOUGHT -> {
                    herald().send(player, "kit.upgraded", Placeholder.component("kit", kit.name()),
                            Placeholder.unparsed("level", String.valueOf(current + 1)),
                            Placeholder.unparsed("price", String.valueOf(price)),
                            Placeholder.unparsed("total", String.valueOf(points().balance(player.getUniqueId()))));
                    game.services().sounds().play(player, SoundPalette.Cue.CROWN);
                }
                case ALREADY_OWNED -> herald().send(player, "kit.upgrade-busy");
                case TOO_FEW_POINTS -> {
                    herald().send(player, "kit.too-few-points", Placeholder.unparsed("price", String.valueOf(price)),
                            Placeholder.unparsed("total", String.valueOf(points().balance(player.getUniqueId()))));
                    game.services().sounds().play(player, SoundPalette.Cue.DENIED);
                }
                case FAILED -> herald().send(player, "general.internal-error");
            }
            refreshMenus();
        });
    }

    private KitRegistry.Kit randomKit(Player player) {
        List<KitRegistry.Kit> options = kits.all().stream().filter(kit -> unlocked(player, kit)).toList();
        return options.isEmpty() ? null : options.get(game.random().nextInt(options.size()));
    }

    void onKill(Player killer) {
        KitRegistry.Kit kit = activeKits.get(killer.getUniqueId());
        if (kit != null) {
            for (PotionEffect effect : kit.killEffects()) {
                killer.addPotionEffect(longer(effect, activeBonus.get(killer.getUniqueId())));
            }
        }
        if (activeStyle == GameStyle.MANIA) {
            PluginConfig.ManiaStyleConfig mania = game.settings().gameStyles().mania();
            if (mania.killSpeedSeconds() > 0) {
                killer.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, mania.killSpeedSeconds() * 20, 1));
            }
            if (mania.killAbsorptionSeconds() > 0) {
                killer.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, mania.killAbsorptionSeconds() * 20, 0));
            }
        }
    }

    /** Deelt gamestyle-uitrusting en effecten uit bij de start van de strijd. */
    void applyStyleAtStart() {
        PluginConfig.GameStyles styles = game.settings().gameStyles();
        boolean giveKingdomGear = (activeStyle == GameStyle.KINGDOM && styles.kingdom().giveArmor())
                || (activeStyle == GameStyle.EMPIRE_VS_KINGDOM && styles.empireVsKingdom().giveKingdomGear());
        if (giveKingdomGear) {
            PluginConfig.KingdomStyleConfig k = styles.kingdom();
            for (Tribute tribute : game.alive()) {
                Player player = tribute.player();
                if (player == null) {
                    continue;
                }
                TrimMaterial trim = game.kingdomOf(tribute.uuid()).map(Kingdom::trim).orElse(null);
                equipKingdomGear(player, k, trim);
                herald().send(player, "gamestyle.kingdom-gear");
            }
        }
        if (activeStyle == GameStyle.MANIA) {
            PluginConfig.ManiaStyleConfig m = styles.mania();
            for (Tribute tribute : game.alive()) {
                Player player = tribute.player();
                if (player != null) {
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 60 * 30, m.speedAmplifier()));
                }
            }
            herald().broadcast(game.onlinePlayers(), "gamestyle.mania-started");
        }
    }

    private void equipKingdomGear(Player player, PluginConfig.KingdomStyleConfig k, TrimMaterial trim) {
        TrimPattern pattern = game.services().cosmetics() == null ? TrimPattern.SENTRY
                : game.services().cosmetics().equipped(player.getUniqueId(), nl.kingdomserver.hungergames.cosmetic.CosmeticCategory.TRIM_PATTERN)
                .map(item -> nl.kingdomserver.hungergames.cosmetic.CosmeticRegistry.parseTrimPattern(item.value()))
                .orElse(TrimPattern.SENTRY);
        ItemStack helmet = trimmed(enchanted(Material.IRON_HELMET, Enchantment.PROTECTION, randomProt(k)), trim, pattern);
        ItemStack chest = trimmed(enchanted(Material.IRON_CHESTPLATE, Enchantment.PROTECTION, randomProt(k)), trim, pattern);
        ItemStack legs = trimmed(enchanted(Material.IRON_LEGGINGS, Enchantment.PROTECTION, randomProt(k)), trim, pattern);
        ItemStack boots = trimmed(enchanted(Material.IRON_BOOTS, Enchantment.PROTECTION, randomProt(k)), trim, pattern);
        player.getInventory().setHelmet(helmet);
        player.getInventory().setChestplate(chest);
        player.getInventory().setLeggings(legs);
        player.getInventory().setBoots(boots);

        List<ItemStack> items = new ArrayList<>();
        items.add(k.swordSharpness() > 0
                ? enchanted(Material.IRON_SWORD, Enchantment.SHARPNESS, k.swordSharpness())
                : ItemStack.of(Material.IRON_SWORD));
        items.add(ItemStack.of(Material.SHIELD));
        if (k.goldenApples() > 0) {
            items.add(ItemStack.of(Material.GOLDEN_APPLE, k.goldenApples()));
        }
        if (k.steak() > 0) {
            items.add(ItemStack.of(Material.COOKED_BEEF, k.steak()));
        }
        for (ItemStack leftover : player.getInventory().addItem(items.toArray(ItemStack[]::new)).values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    private int randomProt(PluginConfig.KingdomStyleConfig k) {
        int min = k.minProtection();
        int max = k.maxProtection();
        return max > min ? min + game.random().nextInt(max - min + 1) : min;
    }

    private static ItemStack enchanted(Material material, Enchantment enchantment, int level) {
        ItemStack item = ItemStack.of(material);
        if (level > 0) {
            item.setData(DataComponentTypes.ENCHANTMENTS, ItemEnchantments.itemEnchantments(Map.of(enchantment, level), true));
        }
        return item;
    }

    private static ItemStack trimmed(ItemStack item, TrimMaterial trim, TrimPattern pattern) {
        if (trim != null) {
            item.setData(DataComponentTypes.TRIM, ItemArmorTrim.itemArmorTrim(new ArmorTrim(trim, pattern)));
        }
        return item;
    }

    public void useAbility(Player player) {
        KitRegistry.Kit kit = activeKits.get(player.getUniqueId());
        Optional<Tribute> tribute = game.tribute(player.getUniqueId());
        if (kit == null || kit.ability() == null || tribute.isEmpty() || !tribute.get().isAlive() || !game.state().isInGame()) {
            return;
        }
        int left = abilityUses.getOrDefault(player.getUniqueId(), 0);
        if (left <= 0) {
            herald().actionBar(player, "kit.ability-empty");
            return;
        }
        left--;
        abilityUses.put(player.getUniqueId(), left);
        player.addPotionEffect(longer(kit.ability(), activeBonus.get(player.getUniqueId())));
        herald().actionBar(player, "kit.ability-used", Placeholder.unparsed("uses", String.valueOf(left)));
        game.services().sounds().play(player, SoundPalette.Cue.KINGDOM_SELECT);
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (game.services().items().type(hand).filter(type -> type == HotbarItems.Type.ABILITY).isPresent()) {
            player.getInventory().setItemInMainHand(left <= 0 ? null : game.services().items().ability(kit.name(), left));
        }
    }

    // ------------------------------------------------------------------ opties

    public List<OptionCategory> categories() {
        List<OptionCategory> list = new ArrayList<>();
        for (OptionCategory category : OptionCategory.values()) {
            if (category == OptionCategory.GAMESTYLE && forcedStyle != null) {
                continue;
            }
            if (category.enabledIn(game.settings().options(), specialSettings())) {
                list.add(category);
            }
        }
        return list;
    }

    public Optional<String> voteOf(UUID uuid, OptionCategory category) {
        return Optional.ofNullable(votes.getOrDefault(category, Map.of()).get(uuid));
    }

    public int count(OptionCategory category, String choice) {
        int count = 0;
        for (String vote : votes.getOrDefault(category, Map.of()).values()) {
            if (vote.equals(choice)) {
                count++;
            }
        }
        return count;
    }

    public void vote(Player player, OptionCategory category, String choice) {
        if (!game.state().isLobby() || game.tribute(player.getUniqueId()).isEmpty() || !categories().contains(category)) {
            herald().send(player, "options.not-waiting");
            return;
        }
        votes.computeIfAbsent(category, key -> new HashMap<>()).put(player.getUniqueId(), choice);
        herald().send(player, "options.voted", Placeholder.component("category", herald().render("options." + category.key() + ".name")),
                Placeholder.component("choice", herald().render("options." + category.key() + "." + choice)));
        game.services().sounds().play(player, SoundPalette.Cue.KINGDOM_SELECT);
        if (category == OptionCategory.TEAM_MODE || category == OptionCategory.GAMESTYLE) {
            game.syncTeamModeCap();
        }
        refreshMenus();
    }

    public void openOptionMenu(Player player) {
        if (categories().isEmpty()) {
            herald().send(player, "options.disabled");
            return;
        }
        if (!game.state().isLobby()) {
            herald().send(player, "options.not-waiting");
            return;
        }
        new OptionMenu(this, herald(), player.getUniqueId()).open(player);
    }

    void resolveOptions() {
        chosen.clear();
        for (OptionCategory category : categories()) {
            chosen.put(category, category.resolve(votes.getOrDefault(category, Map.of()).values()));
        }
        if (forcedStyle != null) {
            activeStyle = forcedStyle;
            chosen.put(OptionCategory.GAMESTYLE, forcedStyle.id());
        } else if (chosen.containsKey(OptionCategory.GAMESTYLE)) {
            activeStyle = GameStyle.byIdOrDefault(chosen.get(OptionCategory.GAMESTYLE), defaultStyle());
        } else {
            activeStyle = defaultStyle();
        }
    }

    String chosen(OptionCategory category) {
        return chosen.getOrDefault(category, category.fallback());
    }

    boolean specialsOn() {
        return specialSettings().enabled() && !"uit".equals(chosen(OptionCategory.SPECIALS));
    }

    /** Factor voor alle tijden in de ronde (snelle modus of Mania < 1). */
    double tempo() {
        double base = "snel".equals(chosen(OptionCategory.TEMPO)) ? game.settings().options().fastFactor() : 1.0;
        if (activeStyle == GameStyle.MANIA) {
            return Math.min(base, game.settings().gameStyles().mania().tempoFactor());
        }
        return base;
    }

    void applyWorld(World world) {
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        if (chosen.containsKey(OptionCategory.TIME)) {
            world.setTime(switch (chosen(OptionCategory.TIME)) {
                case "zonsondergang" -> 12_500L;
                case "nacht" -> 18_000L;
                default -> 1_000L;
            });
        }
        if (chosen.containsKey(OptionCategory.WEATHER)) {
            boolean rain = "regen".equals(chosen(OptionCategory.WEATHER));
            world.setStorm(rain);
            world.setThundering(false);
            world.setWeatherDuration(20 * 60 * 60);
        }
    }

    void applyHealth(Player player) {
        if (!"dubbel".equals(chosen(OptionCategory.HEALTH))) {
            return;
        }
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        clearHealth(player);
        attribute.addTransientModifier(new AttributeModifier(HEALTH_KEY, 20.0, AttributeModifier.Operation.ADD_NUMBER, EquipmentSlotGroup.ANY));
        player.setHealth(attribute.getValue());
    }

    /** Haalt de dubbele levens weg (bij verlaten, voordat de oude status terugkomt). */
    static void clearHealth(Player player) {
        AttributeInstance attribute = player.getAttribute(Attribute.MAX_HEALTH);
        if (attribute == null) {
            return;
        }
        for (AttributeModifier modifier : List.copyOf(attribute.getModifiers())) {
            if (modifier.getKey().equals(HEALTH_KEY)) {
                attribute.removeModifier(modifier);
            }
        }
        if (player.getHealth() > attribute.getValue()) {
            player.setHealth(attribute.getValue());
        }
    }

    void announceOptions(List<Player> online) {
        if (chosen.isEmpty()) {
            return;
        }
        List<Component> parts = new ArrayList<>();
        for (Map.Entry<OptionCategory, String> entry : chosen.entrySet()) {
            parts.add(herald().render("options." + entry.getKey().key() + "." + entry.getValue()));
        }
        herald().broadcast(online, "options.chosen", Placeholder.component("options",
                Component.join(JoinConfiguration.separator(Component.text(", ")), parts)));
    }

    // ------------------------------------------------------------------ kanon en gelukskisten

    /** Na het vullen van de kisten aan het begin van de ronde. */
    void afterFirstFill(World world, Map<BlockPos, String> chests) {
        if (activeStyle == GameStyle.MANIA && game.settings().gameStyles().mania().doubleLoot()) {
            boostManiaLoot(world, chests);
        }
        if (!specialsOn()) {
            stripSpecials(world, chests);
            return;
        }
        placeCannon(world, chests);
        spawnLuckyBlocks(world, chests);
    }

    /** Na een bijvulling: het kanon komt terug als niemand het nog heeft gevonden. */
    void afterRefill(World world, Map<BlockPos, String> chests) {
        if (activeStyle == GameStyle.MANIA && game.settings().gameStyles().mania().doubleLoot()) {
            boostManiaLoot(world, chests);
        }
        if (!specialsOn()) {
            stripSpecials(world, chests);
        } else if (!cannonClaimed) {
            placeCannon(world, chests);
        }
    }

    /** Mania: voegt een extra loot-rol (schatkamer/tier2) toe in elke kist voor hectische actie. */
    private void boostManiaLoot(World world, Map<BlockPos, String> chests) {
        String bonusTier = game.loot().hasTier("schatkamer") ? "schatkamer" : "tier2";
        if (!game.loot().hasTier(bonusTier)) {
            return;
        }
        for (BlockPos pos : chests.keySet()) {
            Inventory inv = inventory(world, pos);
            if (inv == null) {
                continue;
            }
            for (ItemStack item : game.loot().roll(bonusTier, game.random())) {
                int slot = inv.firstEmpty();
                if (slot < 0) {
                    break;
                }
                inv.setItem(slot, item);
            }
        }
    }

    private Inventory inventory(World world, BlockPos pos) {
        BlockState state = pos.toBlock(world).getState(false);
        return state instanceof Chest chest ? chest.getBlockInventory() : null;
    }

    private void stripSpecials(World world, Map<BlockPos, String> chests) {
        for (BlockPos pos : chests.keySet()) {
            Inventory inventory = inventory(world, pos);
            if (inventory == null) {
                continue;
            }
            for (int slot = 0; slot < inventory.getSize(); slot++) {
                if (specials().type(inventory.getItem(slot)).isPresent()) {
                    inventory.setItem(slot, null);
                }
            }
        }
    }

    private void placeCannon(World world, Map<BlockPos, String> chests) {
        List<BlockPos> options = new ArrayList<>();
        for (Map.Entry<BlockPos, String> entry : chests.entrySet()) {
            if ("schatkamer".equals(entry.getValue())) {
                options.add(entry.getKey());
            }
        }
        if (options.isEmpty()) {
            options.addAll(chests.keySet());
        }
        for (int attempt = 0; attempt < 10 && !options.isEmpty(); attempt++) {
            Inventory inventory = inventory(world, options.get(game.random().nextInt(options.size())));
            if (inventory == null) {
                continue;
            }
            int slot = inventory.firstEmpty();
            if (slot < 0) {
                slot = game.random().nextInt(inventory.getSize());
            }
            inventory.setItem(slot, specials().create(SpecialItems.Type.KONINGSKANON));
            return;
        }
    }

    private void spawnLuckyBlocks(World world, Map<BlockPos, String> chests) {
        List<BlockPos> anchors = new ArrayList<>(chests.keySet());
        int wanted = specialSettings().luckyBlocks()
                + (activeStyle == GameStyle.MANIA ? game.settings().gameStyles().mania().extraLuckyBlocks() : 0);
        for (int attempt = 0; attempt < wanted * 20 && luckyBlocks.size() < wanted && !anchors.isEmpty(); attempt++) {
            BlockPos anchor = anchors.get(game.random().nextInt(anchors.size()));
            int x = anchor.x() + game.random().nextInt(7) - 3;
            int z = anchor.z() + game.random().nextInt(7) - 3;
            for (int y = anchor.y() + 2; y >= anchor.y() - 2; y--) {
                Block block = world.getBlockAt(x, y, z);
                Block below = block.getRelative(0, -1, 0);
                if (block.getType().isAir() && below.getType().isSolid() && below.getType() != Material.CHEST
                        && block.getRelative(0, 1, 0).getType().isAir()) {
                    block.setType(Material.SPONGE, false);
                    luckyBlocks.add(BlockPos.of(block));
                    break;
                }
            }
        }
    }

    public boolean isLuckyBlock(Block block) {
        return block.getType() == Material.SPONGE && luckyBlocks.contains(BlockPos.of(block));
    }

    public void breakLuckyBlock(Player player, Block block) {
        luckyBlocks.remove(BlockPos.of(block));
        block.setType(Material.AIR, false);
        openLuckyBlock(player, block.getLocation().add(0.5, 0.5, 0.5));
    }

    public void openLuckyBlock(Player player, Location at) {
        new LuckyBlocks(game).open(player, at);
        game.services().quests().record(player, PluginConfig.QuestType.LUCKY_BLOCKS, 1, null);
    }

    // ------------------------------------------------------------------ elke seconde

    void tick() {
        if (!game.state().isInGame()) {
            return;
        }
        if (!cannonClaimed) {
            for (Tribute tribute : game.alive()) {
                Player player = tribute.player();
                if (player != null && hasCannon(player)) {
                    cannonClaimed = true;
                    herald().broadcast(game.onlinePlayers(), "special.koningskanon.found",
                            Placeholder.component("player", game.displayName(tribute)));
                    game.services().sounds().play(game.onlinePlayers(), SoundPalette.Cue.CANNON);
                    break;
                }
            }
        }
        if (game.pvpActive()) {
            updateTrackers();
        }
    }

    private boolean hasCannon(Player player) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (specials().is(item, SpecialItems.Type.KONINGSKANON)) {
                return true;
            }
        }
        return false;
    }

    private void updateTrackers() {
        for (Tribute tribute : game.alive()) {
            KitRegistry.Kit kit = activeKits.get(tribute.uuid());
            Player player = tribute.player();
            if (kit == null || !kit.tracker() || player == null) {
                continue;
            }
            Player nearest = null;
            double best = Double.MAX_VALUE;
            for (Tribute other : game.alive()) {
                Player target = other.player();
                if (other == tribute || target == null || game.sameTeam(tribute, other) || !target.getWorld().equals(player.getWorld())) {
                    continue;
                }
                double distance = target.getLocation().distanceSquared(player.getLocation());
                if (distance < best) {
                    best = distance;
                    nearest = target;
                }
            }
            if (nearest == null) {
                continue;
            }
            player.setCompassTarget(nearest.getLocation());
            if (game.services().items().type(player.getInventory().getItemInMainHand()).filter(type -> type == HotbarItems.Type.TRACKER).isPresent()) {
                herald().actionBar(player, "kit.tracker-distance", Placeholder.unparsed("distance", String.valueOf((int) Math.sqrt(best))));
            }
        }
    }

    private void refreshMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            Object holder = player.getOpenInventory().getTopInventory().getHolder(false);
            if (holder instanceof KitMenu menu && menu.extras() == this) {
                menu.render();
            } else if (holder instanceof OptionMenu menu && menu.extras() == this) {
                menu.render();
            }
        }
    }
}
