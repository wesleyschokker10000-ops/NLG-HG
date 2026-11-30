package nl.kingdomserver.hungergames.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.arena.ArenaPoint;
import nl.kingdomserver.hungergames.arena.ArenaSetupChecklist;
import nl.kingdomserver.hungergames.arena.BlockPos;
import nl.kingdomserver.hungergames.arena.ChestScanner;
import nl.kingdomserver.hungergames.arena.TemplateWorldService;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.game.GameStyle;
import nl.kingdomserver.hungergames.hologram.HologramService;
import nl.kingdomserver.hungergames.progression.BoosterService;
import nl.kingdomserver.hungergames.progression.CrateService;
import nl.kingdomserver.hungergames.special.SpecialItems;
import nl.kingdomserver.hungergames.stats.CoinService;
import nl.kingdomserver.hungergames.stats.PointsService;
import nl.kingdomserver.hungergames.theme.Herald;
import nl.kingdomserver.hungergames.tournament.WeeklyTournamentService;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Beheercommando's voor het inrichten van toernooivelden.
 */
final class AdminCommands {

    private final CommandSupport support;
    private final Herald herald;
    private final ArenaManager arenas;
    private final TemplateWorldService templates;
    private final ConfigService configService;
    private final ChestScanner scanner;
    private final SetupWizard wizard;
    private final PointsService points;
    private final CoinService coins;
    private final SpecialItems specials;
    private final HologramService holograms;
    private final WeeklyTournamentService weekly;
    private final CrateService crates;
    private final BoosterService boosters;

    AdminCommands(CommandSupport support, ConfigService configService, ChestScanner scanner, PointsService points,
                  CoinService coins, SpecialItems specials, HologramService holograms, WeeklyTournamentService weekly,
                  CrateService crates, BoosterService boosters) {
        this.support = support;
        this.herald = support.herald();
        this.arenas = support.arenas();
        this.templates = arenas.templates();
        this.configService = configService;
        this.scanner = scanner;
        this.wizard = new SetupWizard(herald, arenas);
        this.points = points;
        this.coins = coins;
        this.specials = specials;
        this.holograms = holograms;
        this.weekly = weekly;
        this.crates = crates;
        this.boosters = boosters;
    }

    void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(admin("setup")
                .executes(this::setupStatus)
                .then(Commands.literal("volgende").executes(context -> withPlayer(context, wizard::next)))
                .then(Commands.literal("stop").executes(context -> withPlayer(context, wizard::stop)))
                .then(Commands.literal("naarlobby").executes(context -> withPlayer(context, this::toLobby)))
                .then(arenaArgument().executes(this::setupExisting)
                        .then(Commands.argument("template", StringArgumentType.word())
                                .suggests(CommandSupport.suggestions(templates::templateSuggestions))
                                .executes(this::setupNew))));
        root.then(admin("create")
                .then(Commands.argument("arena", StringArgumentType.word())
                        .then(Commands.argument("template", StringArgumentType.word())
                                .suggests(CommandSupport.suggestions(templates::templateSuggestions))
                                .executes(this::create))));
        root.then(admin("edit").then(arenaArgument().executes(this::edit)));
        root.then(admin("info").then(arenaArgument().executes(this::info)));
        root.then(admin("delete").then(arenaArgument().executes(this::delete)));
        root.then(admin("setlobby").executes(this::setLobby));
        root.then(admin("setwaiting").then(arenaArgument().executes(this::setWaiting)));
        root.then(admin("addspawn").then(arenaArgument().executes(this::addSpawn)));
        root.then(admin("removespawn").then(arenaArgument()
                .then(Commands.argument("nr", IntegerArgumentType.integer(1, 1000)).executes(this::removeSpawn))));
        root.then(admin("setcenter").then(arenaArgument().executes(this::setCenter)));
        root.then(admin("adddeathmatch").then(arenaArgument().executes(this::addDeathmatch)));
        root.then(admin("cleardeathmatch").then(arenaArgument().executes(this::clearDeathmatch)));
        root.then(admin("scanchests").then(arenaArgument()
                .executes(context -> scanChests(context, configService.config().chests().scanRadius()))
                .then(Commands.argument("radius", IntegerArgumentType.integer(8, 2000))
                        .executes(context -> scanChests(context, IntegerArgumentType.getInteger(context, "radius"))))));
        root.then(admin("settier").then(arenaArgument()
                .then(Commands.argument("tier", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> configService.loot().tierNames()))
                        .executes(this::setTier))));
        root.then(admin("setborder").then(arenaArgument()
                .then(Commands.argument("size", IntegerArgumentType.integer(10, 60_000)).executes(this::setBorder))));
        root.then(admin("setplayers").then(arenaArgument()
                .then(Commands.argument("min", IntegerArgumentType.integer(2, 200))
                        .then(Commands.argument("max", IntegerArgumentType.integer(2, 200)).executes(this::setPlayers)))));
        root.then(admin("enable").then(arenaArgument().executes(this::enable)));
        root.then(admin("disable").then(arenaArgument().executes(this::disable)));
        root.then(admin("geefpunten")
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("aantal", IntegerArgumentType.integer(-1_000_000, 1_000_000)).executes(this::givePoints))));
        root.then(admin("geefcoins")
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("aantal", IntegerArgumentType.integer(-1_000_000, 1_000_000)).executes(this::giveCoins))));
        root.then(admin("setcoins")
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("aantal", IntegerArgumentType.integer(0, 1_000_000)).executes(this::setCoins))));
        root.then(admin("geefsleutel")
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("aantal", IntegerArgumentType.integer(1, 100)).executes(this::giveKeys))));
        root.then(admin("geefbooster")
                .then(Commands.argument("speler", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> org.bukkit.Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()))
                        .then(Commands.argument("minuten", IntegerArgumentType.integer(1, 1440)).executes(this::giveBooster))));
        root.then(admin("crate")
                .then(Commands.literal("zet").executes(context -> withPlayer(context, this::setCrate)))
                .then(Commands.literal("weg").executes(context -> {
                    crates.clearCrateBlock();
                    herald.send(CommandSupport.sender(context), "crate.removed");
                    return Command.SINGLE_SUCCESS;
                })));
        root.then(admin("gamestyle").then(arenaArgument()
                .then(Commands.argument("stijl", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> {
                            List<String> list = new ArrayList<>(GameStyle.ids());
                            list.add("stemmen");
                            return list;
                        }))
                        .executes(this::setGameStyle))));
        root.then(Commands.literal("weektoernooi")
                .executes(context -> {
                    weekly.showInfo(CommandSupport.sender(context));
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("join").executes(context -> withPlayer(context, weekly::join)))
                .then(admin("start")
                        .executes(context -> {
                            weekly.startNow(CommandSupport.sender(context), null);
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("stijl", StringArgumentType.word())
                                .suggests(CommandSupport.suggestions(GameStyle::ids))
                                .executes(this::startWeeklyWithStyle)))
                .then(admin("annuleer").executes(context -> {
                    weekly.cancel(CommandSupport.sender(context));
                    return Command.SINGLE_SUCCESS;
                })));
        root.then(admin("special")
                .then(Commands.argument("item", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(() -> java.util.Arrays.stream(SpecialItems.Type.values()).map(SpecialItems.Type::id).toList()))
                        .executes(this::giveSpecial)));
        root.then(admin("hologram")
                .then(Commands.literal("zet").then(Commands.argument("type", StringArgumentType.word())
                        .suggests(CommandSupport.suggestions(HologramService::typeIds))
                        .executes(this::placeHologram)))
                .then(Commands.literal("weg").executes(this::removeHologram))
                .then(Commands.literal("lijst").executes(this::listHolograms)));
        root.then(admin("forcestart").then(arenaArgument().executes(this::forceStart)));
        root.then(admin("stop").then(arenaArgument().executes(this::stop)));
    }

    private int placeHologram(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> {
            String id = context.getArgument("type", String.class);
            Optional<HologramService.Type> type = HologramService.Type.byId(id);
            if (type.isEmpty()) {
                herald.send(player, "hologram.unknown-type", Placeholder.unparsed("types", String.join(", ", HologramService.typeIds())));
                return;
            }
            HologramService.Hologram hologram = holograms.add(type.get(), player.getLocation().add(0, 2.5, 0));
            herald.send(player, "hologram.placed", Placeholder.unparsed("type", type.get().id()),
                    Placeholder.unparsed("id", String.valueOf(hologram.id())));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int removeHologram(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> holograms.removeNear(player.getLocation(), 6).ifPresentOrElse(
                removed -> herald.send(player, "hologram.removed", Placeholder.unparsed("type", removed.type().id())),
                () -> herald.send(player, "hologram.none-near")));
        return Command.SINGLE_SUCCESS;
    }

    private int listHolograms(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        List<HologramService.Hologram> all = holograms.all();
        if (all.isEmpty()) {
            herald.send(sender, "hologram.list-empty");
            return Command.SINGLE_SUCCESS;
        }
        for (HologramService.Hologram hologram : all) {
            herald.sendPlain(sender, "hologram.list-entry",
                    Placeholder.unparsed("id", String.valueOf(hologram.id())),
                    Placeholder.unparsed("type", hologram.type().id()),
                    Placeholder.unparsed("world", hologram.world()),
                    Placeholder.unparsed("x", String.valueOf((int) hologram.x())),
                    Placeholder.unparsed("y", String.valueOf((int) hologram.y())),
                    Placeholder.unparsed("z", String.valueOf((int) hologram.z())));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int givePoints(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String name = context.getArgument("speler", String.class);
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target == null) {
            herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
            return Command.SINGLE_SUCCESS;
        }
        int amount = IntegerArgumentType.getInteger(context, "aantal");
        points.add(target, amount);
        herald.send(sender, "points.given", Placeholder.unparsed("player", target.getName()),
                Placeholder.unparsed("amount", String.valueOf(amount)));
        return Command.SINGLE_SUCCESS;
    }

    private int giveCoins(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String name = context.getArgument("speler", String.class);
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target == null) {
            herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
            return Command.SINGLE_SUCCESS;
        }
        int amount = IntegerArgumentType.getInteger(context, "aantal");
        coins.add(target, amount);
        herald.send(sender, "coins.given", Placeholder.unparsed("player", target.getName()),
                Placeholder.unparsed("amount", String.valueOf(amount)));
        return Command.SINGLE_SUCCESS;
    }

    private int setCoins(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String name = context.getArgument("speler", String.class);
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target == null) {
            herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
            return Command.SINGLE_SUCCESS;
        }
        int amount = IntegerArgumentType.getInteger(context, "aantal");
        coins.set(target, amount);
        herald.send(sender, "coins.set", Placeholder.unparsed("player", target.getName()),
                Placeholder.unparsed("total", String.valueOf(amount)));
        return Command.SINGLE_SUCCESS;
    }

    private int giveKeys(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String name = context.getArgument("speler", String.class);
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target == null) {
            herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
            return Command.SINGLE_SUCCESS;
        }
        int amount = IntegerArgumentType.getInteger(context, "aantal");
        crates.giveKeys(target, amount);
        herald.send(sender, "crate.keys-given", Placeholder.unparsed("player", target.getName()),
                Placeholder.unparsed("amount", String.valueOf(amount)));
        return Command.SINGLE_SUCCESS;
    }

    private int giveBooster(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String name = context.getArgument("speler", String.class);
        Player target = org.bukkit.Bukkit.getPlayerExact(name);
        if (target == null) {
            herald.send(sender, "general.unknown-player", Placeholder.unparsed("player", name));
            return Command.SINGLE_SUCCESS;
        }
        int minutes = IntegerArgumentType.getInteger(context, "minuten");
        boosters.activate(target, minutes, 2.0);
        herald.send(sender, "level.booster-given", Placeholder.unparsed("player", target.getName()),
                Placeholder.unparsed("minutes", String.valueOf(minutes)));
        return Command.SINGLE_SUCCESS;
    }

    private void setCrate(Player player) {
        Block block = player.getTargetBlockExact(6);
        if (block == null || (block.getType() != org.bukkit.Material.CHEST && block.getType() != org.bukkit.Material.ENDER_CHEST
                && block.getType() != org.bukkit.Material.TRAPPED_CHEST)) {
            herald.send(player, "crate.look-at-chest");
            return;
        }
        crates.setCrateBlock(block);
        herald.send(player, "crate.set");
    }

    private int setGameStyle(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        Optional<nl.kingdomserver.hungergames.game.Game> game = arenas.game(arena.get());
        if (game.isEmpty()) {
            herald.send(sender, "admin.not-enabled", arenaTag(arena.get()));
            return Command.SINGLE_SUCCESS;
        }
        String raw = context.getArgument("stijl", String.class).trim().toLowerCase(Locale.ROOT);
        if ("stemmen".equals(raw) || "vote".equals(raw) || "reset".equals(raw)) {
            game.get().forceStyle(null);
            herald.send(sender, "gamestyle.reset-vote", arenaTag(arena.get()));
            return Command.SINGLE_SUCCESS;
        }
        Optional<GameStyle> style = GameStyle.byId(raw);
        if (style.isEmpty()) {
            herald.send(sender, "gamestyle.unknown", Placeholder.unparsed("styles", String.join(", ", GameStyle.ids())));
            return Command.SINGLE_SUCCESS;
        }
        game.get().forceStyle(style.get());
        herald.send(sender, "gamestyle.set", arenaTag(arena.get()),
                Placeholder.component("style", herald.render(style.get().messageKey())));
        return Command.SINGLE_SUCCESS;
    }

    private int startWeeklyWithStyle(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        String raw = context.getArgument("stijl", String.class);
        Optional<GameStyle> style = GameStyle.byId(raw);
        if (style.isEmpty()) {
            herald.send(sender, "gamestyle.unknown", Placeholder.unparsed("styles", String.join(", ", GameStyle.ids())));
            return Command.SINGLE_SUCCESS;
        }
        weekly.startNow(sender, style.get());
        return Command.SINGLE_SUCCESS;
    }

    private int giveSpecial(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> {
            String id = context.getArgument("item", String.class);
            Optional<SpecialItems.Type> type = SpecialItems.Type.byId(id);
            if (type.isEmpty()) {
                herald.send(player, "special.unknown", Placeholder.unparsed("item", id));
                return;
            }
            player.getInventory().addItem(specials.create(type.get()));
        });
        return Command.SINGLE_SUCCESS;
    }

    private int forceStart(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        support.arena(context, "arena").ifPresent(arena -> herald.send(sender,
                arenas.forceStart(arena) ? "admin.forcestarted" : "admin.forcestart-failed", arenaTag(arena)));
        return Command.SINGLE_SUCCESS;
    }

    private int stop(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        support.arena(context, "arena").ifPresent(arena -> herald.send(sender,
                arenas.stop(arena) ? "admin.stopped" : "admin.not-running", arenaTag(arena)));
        return Command.SINGLE_SUCCESS;
    }

    private static LiteralArgumentBuilder<CommandSourceStack> admin(String name) {
        return Commands.literal(name).requires(CommandSupport.permission(Permissions.ADMIN));
    }

    private com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> arenaArgument() {
        return Commands.argument("arena", StringArgumentType.word()).suggests(support.arenaSuggestions(arena -> true));
    }

    private static TagResolver arenaTag(Arena arena) {
        return Placeholder.unparsed("arena", arena.name());
    }

    /** Setup mag alleen als het veld gesloten is (de template wordt dan niet gekopieerd). */
    private boolean editable(CommandSender sender, Arena arena) {
        if (arena.enabled()) {
            herald.send(sender, "admin.must-disable", arenaTag(arena));
            return false;
        }
        return true;
    }

    private boolean inTemplate(Player player, Arena arena) {
        if (!player.getWorld().getName().equals(arena.templateWorld())) {
            herald.send(player, "admin.not-in-template", arenaTag(arena), Placeholder.unparsed("template", arena.templateWorld()));
            return false;
        }
        return true;
    }

    private int create(CommandContext<CommandSourceStack> context) {
        createArena(CommandSupport.sender(context), context.getArgument("arena", String.class), context.getArgument("template", String.class));
        return Command.SINGLE_SUCCESS;
    }

    /** Maakt een veld aan en zet een speler meteen in de template-wereld. Geeft null bij een fout. */
    private Arena createArena(CommandSender sender, String rawName, String template) {
        String name = rawName.toLowerCase(Locale.ROOT);
        if (!Arena.NAME.matcher(name).matches()) {
            herald.send(sender, "admin.invalid-name");
            return null;
        }
        if (arenas.exists(name)) {
            herald.send(sender, "admin.exists", Placeholder.unparsed("arena", name));
            return null;
        }
        if (!templates.isValidTemplateName(template)) {
            herald.send(sender, "admin.template-invalid");
            return null;
        }
        if (!templates.templateExists(template)) {
            herald.send(sender, "admin.template-missing", Placeholder.unparsed("template", template));
            return null;
        }
        Arena arena = arenas.create(name, template);
        herald.send(sender, "admin.created", arenaTag(arena), Placeholder.unparsed("template", template));
        if (sender instanceof Player player) {
            World world = templates.loadForEditing(template);
            if (world != null) {
                player.teleport(world.getSpawnLocation());
            }
        }
        return arena;
    }

    private int withPlayer(CommandContext<CommandSourceStack> context, Consumer<Player> action) {
        support.player(context).ifPresent(action);
        return Command.SINGLE_SUCCESS;
    }

    private int setupStatus(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> {
            if (wizard.active(player)) {
                wizard.show(player);
            } else {
                herald.sendList(player, "setup.usage");
            }
        });
        return Command.SINGLE_SUCCESS;
    }

    private int setupExisting(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        if (player.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        String name = context.getArgument("arena", String.class).toLowerCase(Locale.ROOT);
        Optional<Arena> arena = arenas.arena(name);
        if (arena.isEmpty()) {
            herald.send(player.get(), "setup.needs-template", Placeholder.unparsed("arena", name),
                    Placeholder.unparsed("templates", String.join(", ", templates.templateSuggestions())));
            return Command.SINGLE_SUCCESS;
        }
        wizard.begin(player.get(), arena.get());
        return Command.SINGLE_SUCCESS;
    }

    private int setupNew(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        if (player.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        String name = context.getArgument("arena", String.class).toLowerCase(Locale.ROOT);
        Optional<Arena> existing = arenas.arena(name);
        Arena arena = existing.isPresent() ? existing.get()
                : createArena(player.get(), name, context.getArgument("template", String.class));
        if (arena != null) {
            wizard.begin(player.get(), arena);
        }
        return Command.SINGLE_SUCCESS;
    }

    private void toLobby(Player player) {
        if (!arenas.locations().hasLobby()) {
            herald.send(player, "setup.no-lobby");
            return;
        }
        player.teleport(arenas.locations().lobby());
        wizard.refresh(player);
    }

    private int edit(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        if (!templates.templateExists(arena.get().templateWorld())) {
            herald.send(player.get(), "admin.template-missing", Placeholder.unparsed("template", arena.get().templateWorld()));
            return Command.SINGLE_SUCCESS;
        }
        World world = templates.loadForEditing(arena.get().templateWorld());
        if (world == null) {
            herald.send(player.get(), "admin.template-busy");
            return Command.SINGLE_SUCCESS;
        }
        ArenaPoint center = arena.get().center();
        player.get().teleport(center != null ? center.toLocation(world) : world.getSpawnLocation());
        herald.send(player.get(), "admin.editing", arenaTag(arena.get()));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int info(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> found = support.arena(context, "arena");
        if (found.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        Arena arena = found.get();
        herald.sendList(sender, "admin.info",
                arenaTag(arena),
                Placeholder.unparsed("template", arena.templateWorld()),
                Placeholder.component("state", herald.render(arenas.stateKey(arena))),
                Placeholder.unparsed("enabled", arena.enabled() ? "ja" : "nee"),
                Placeholder.unparsed("min", String.valueOf(arena.minPlayers())),
                Placeholder.unparsed("max", String.valueOf(arena.maxPlayers())),
                Placeholder.unparsed("spawns", String.valueOf(arena.spawns().size())),
                Placeholder.unparsed("deathmatch", String.valueOf(arena.deathmatchSpawns().size())),
                Placeholder.unparsed("chests", String.valueOf(arena.chests().size())),
                Placeholder.unparsed("border", String.valueOf(arena.borderSize())));
        sendChecklist(sender, arena, false);
        return Command.SINGLE_SUCCESS;
    }

    /** @return true als de arena compleet is */
    private boolean sendChecklist(CommandSender sender, Arena arena, boolean withHeader) {
        List<ArenaSetupChecklist.Missing> missing = arenas.checklist(arena);
        if (missing.isEmpty()) {
            herald.sendPlain(sender, "admin.info-ready");
            return true;
        }
        if (withHeader) {
            herald.send(sender, "admin.checklist-header", arenaTag(arena));
        }
        for (ArenaSetupChecklist.Missing item : missing) {
            List<TagResolver> tags = new ArrayList<>();
            for (Map.Entry<String, String> entry : item.placeholders().entrySet()) {
                tags.add(Placeholder.unparsed(entry.getKey(), entry.getValue()));
            }
            herald.sendPlain(sender, "admin.checklist-entry",
                    Placeholder.component("item", herald.render(item.messageKey(), tags.toArray(TagResolver[]::new))));
        }
        return false;
    }

    private int delete(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        if (arenas.delete(arena.get()) == ArenaManager.ToggleResult.OK) {
            herald.send(sender, "admin.deleted", arenaTag(arena.get()));
        } else {
            herald.send(sender, "admin.must-disable", arenaTag(arena.get()));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int setLobby(CommandContext<CommandSourceStack> context) {
        support.player(context).ifPresent(player -> {
            arenas.locations().setLobby(player.getLocation());
            herald.send(player, "admin.lobby-set");
            wizard.refresh(player);
        });
        return Command.SINGLE_SUCCESS;
    }

    private int setWaiting(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        if (TemplateWorldService.isGameWorld(player.get().getWorld())
                || player.get().getWorld().getName().equals(arena.get().templateWorld())) {
            herald.send(player.get(), "admin.template-invalid");
            return Command.SINGLE_SUCCESS;
        }
        arena.get().waitingRoom(player.get().getLocation());
        arenas.save(arena.get());
        herald.send(player.get(), "admin.waiting-set", arenaTag(arena.get()));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int addSpawn(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get()) || !inTemplate(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        ArenaPoint point = ArenaPoint.centered(player.get().getLocation());
        if (arena.get().center() != null) {
            point = point.facing(arena.get().center());
        }
        int number = arena.get().addSpawn(point);
        arenas.save(arena.get());
        herald.send(player.get(), "admin.spawn-added", arenaTag(arena.get()), Placeholder.unparsed("nr", String.valueOf(number)));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int removeSpawn(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty() || !editable(sender, arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        int number = IntegerArgumentType.getInteger(context, "nr");
        TagResolver nr = Placeholder.unparsed("nr", String.valueOf(number));
        if (arena.get().removeSpawn(number)) {
            arenas.save(arena.get());
            herald.send(sender, "admin.spawn-removed", arenaTag(arena.get()), nr);
            wizard.refresh(sender);
        } else {
            herald.send(sender, "admin.spawn-invalid", nr);
        }
        return Command.SINGLE_SUCCESS;
    }

    private int setCenter(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get()) || !inTemplate(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        arena.get().center(ArenaPoint.centered(player.get().getLocation()));
        arenas.save(arena.get());
        herald.send(player.get(), "admin.center-set", arenaTag(arena.get()));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int addDeathmatch(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get()) || !inTemplate(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        ArenaPoint point = ArenaPoint.centered(player.get().getLocation());
        if (arena.get().center() != null) {
            point = point.facing(arena.get().center());
        }
        int number = arena.get().addDeathmatchSpawn(point);
        arenas.save(arena.get());
        herald.send(player.get(), "admin.deathmatch-added", arenaTag(arena.get()), Placeholder.unparsed("nr", String.valueOf(number)));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int clearDeathmatch(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty() || !editable(sender, arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        arena.get().clearDeathmatchSpawns();
        arenas.save(arena.get());
        herald.send(sender, "admin.deathmatch-cleared", arenaTag(arena.get()));
        wizard.refresh(sender);
        return Command.SINGLE_SUCCESS;
    }

    private int scanChests(CommandContext<CommandSourceStack> context, int radius) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get()) || !inTemplate(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        Player admin = player.get();
        Arena target = arena.get();
        Location origin = target.center() != null ? target.center().toLocation(admin.getWorld()) : admin.getLocation();
        herald.send(admin, "admin.chests-scanning", Placeholder.unparsed("radius", String.valueOf(radius)));
        scanner.scan(target, admin.getWorld(), origin.getX(), origin.getZ(), radius, configService.config().chests().schatkamerRadius())
                .whenComplete((result, error) -> {
                    if (error != null) {
                        herald.send(admin, "general.internal-error");
                        return;
                    }
                    arenas.save(target);
                    herald.send(admin, "admin.chests-scanned",
                            Placeholder.unparsed("count", String.valueOf(result.found())),
                            Placeholder.unparsed("new", String.valueOf(result.added())));
                    wizard.refresh(admin);
                });
        return Command.SINGLE_SUCCESS;
    }

    private int setTier(CommandContext<CommandSourceStack> context) {
        Optional<Player> player = support.player(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (player.isEmpty() || arena.isEmpty() || !editable(player.get(), arena.get()) || !inTemplate(player.get(), arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        String tier = context.getArgument("tier", String.class).toLowerCase(Locale.ROOT);
        if (!configService.loot().tiers().containsKey(tier)) {
            herald.send(player.get(), "admin.tier-unknown", Placeholder.unparsed("tier", tier),
                    Placeholder.unparsed("tiers", String.join(", ", configService.loot().tierNames())));
            return Command.SINGLE_SUCCESS;
        }
        Block block = player.get().getTargetBlockExact(6);
        if (block == null || !(block.getState(false) instanceof Chest)) {
            herald.send(player.get(), "admin.no-container");
            return Command.SINGLE_SUCCESS;
        }
        arena.get().chest(BlockPos.of(block), tier);
        arenas.save(arena.get());
        herald.send(player.get(), "admin.tier-set", Placeholder.unparsed("tier", tier));
        wizard.refresh(player.get());
        return Command.SINGLE_SUCCESS;
    }

    private int setBorder(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty() || !editable(sender, arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        int size = IntegerArgumentType.getInteger(context, "size");
        arena.get().borderSize(size);
        arenas.save(arena.get());
        herald.send(sender, "admin.border-set", arenaTag(arena.get()), Placeholder.unparsed("size", String.valueOf(size)));
        wizard.refresh(sender);
        return Command.SINGLE_SUCCESS;
    }

    private int setPlayers(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty() || !editable(sender, arena.get())) {
            return Command.SINGLE_SUCCESS;
        }
        int min = IntegerArgumentType.getInteger(context, "min");
        int max = IntegerArgumentType.getInteger(context, "max");
        if (min < 2 || max < min) {
            herald.send(sender, "admin.players-invalid");
            return Command.SINGLE_SUCCESS;
        }
        arena.get().players(min, max);
        arenas.save(arena.get());
        herald.send(sender, "admin.players-set", arenaTag(arena.get()),
                Placeholder.unparsed("min", String.valueOf(min)), Placeholder.unparsed("max", String.valueOf(max)));
        wizard.refresh(sender);
        return Command.SINGLE_SUCCESS;
    }

    private int enable(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        switch (arenas.enable(arena.get())) {
            case OK -> {
                herald.send(sender, "admin.enabled", arenaTag(arena.get()));
                wizard.refresh(sender);
            }
            case ALREADY -> herald.send(sender, "admin.already-enabled", arenaTag(arena.get()));
            case INCOMPLETE -> {
                sendChecklist(sender, arena.get(), true);
                wizard.refresh(sender);
            }
            case TEMPLATE_BUSY -> herald.send(sender, "admin.template-busy");
            case GAME_RUNNING -> herald.send(sender, "admin.game-running", arenaTag(arena.get()));
        }
        return Command.SINGLE_SUCCESS;
    }

    private int disable(CommandContext<CommandSourceStack> context) {
        CommandSender sender = CommandSupport.sender(context);
        Optional<Arena> arena = support.arena(context, "arena");
        if (arena.isEmpty()) {
            return Command.SINGLE_SUCCESS;
        }
        switch (arenas.disable(arena.get())) {
            case OK -> {
                herald.send(sender, "admin.disabled", arenaTag(arena.get()));
                wizard.refresh(sender);
            }
            case ALREADY -> herald.send(sender, "admin.not-enabled", arenaTag(arena.get()));
            case GAME_RUNNING -> herald.send(sender, "admin.game-running", arenaTag(arena.get()));
            case INCOMPLETE, TEMPLATE_BUSY -> herald.send(sender, "general.internal-error");
        }
        return Command.SINGLE_SUCCESS;
    }
}
