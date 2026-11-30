package nl.kingdomserver.hungergames.command;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Begeleidt een beheerder stap voor stap door het inrichten van een toernooiveld.
 * Elke stap toont uitleg en klikbare knoppen; na elke beheeractie verschijnt de volgende stap.
 */
final class SetupWizard {

    enum Step {
        LOBBY(false), CENTER(false), PLAYERS(true), SPAWNS(true), DEATHMATCH(true), CHESTS(true), BORDER(true), WAITING(false), ENABLE(false);

        /** Stappen met een standaardwaarde of waar je meer kunt toevoegen, sluit de beheerder zelf af met "volgende". */
        private final boolean confirm;

        Step(boolean confirm) {
            this.confirm = confirm;
        }

        String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    private record Session(String arena, Set<Step> confirmed) {
    }

    private final Herald herald;
    private final ArenaManager arenas;
    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();

    SetupWizard(Herald herald, ArenaManager arenas) {
        this.herald = herald;
        this.arenas = arenas;
    }

    void begin(Player player, Arena arena) {
        sessions.put(player.getUniqueId(), new Session(arena.name(), EnumSet.noneOf(Step.class)));
        herald.send(player, "setup.started", Placeholder.unparsed("arena", arena.name()));
        if (arena.enabled()) {
            herald.send(player, "setup.is-enabled", Placeholder.unparsed("arena", arena.name()));
            player.sendMessage(run("disable", "/toernooi disable " + arena.name()));
            return;
        }
        show(player);
    }

    void stop(Player player) {
        if (sessions.remove(player.getUniqueId()) != null) {
            herald.send(player, "setup.stopped");
        } else {
            herald.send(player, "setup.no-session");
        }
    }

    boolean active(Player player) {
        return sessions.containsKey(player.getUniqueId());
    }

    /** Na een beheeractie: toon de (volgende) stap als deze beheerder de wizard gebruikt. */
    void refresh(CommandSender sender) {
        if (sender instanceof Player player && active(player)) {
            show(player);
        }
    }

    /** Sluit de huidige stap af als die aan de eisen voldoet. */
    void next(Player player) {
        Optional<Arena> arena = arena(player);
        if (arena.isEmpty()) {
            return;
        }
        Step step = current(player, arena.get());
        if (!requirementMet(step, arena.get())) {
            herald.send(player, "setup.not-ready");
        } else if (step.confirm) {
            sessions.get(player.getUniqueId()).confirmed().add(step);
        }
        show(player);
    }

    void show(Player player) {
        Optional<Arena> found = arena(player);
        if (found.isEmpty()) {
            return;
        }
        Arena arena = found.get();
        Step step = current(player, arena);
        if (step == null) {
            sessions.remove(player.getUniqueId());
            herald.sendList(player, "setup.finished", Placeholder.unparsed("arena", arena.name()));
            return;
        }
        TagResolver[] tags = tags(arena);
        player.sendMessage(Component.empty());
        herald.sendPlain(player, "setup.header", merge(tags,
                Placeholder.unparsed("step", String.valueOf(step.ordinal() + 1)),
                Placeholder.unparsed("total", String.valueOf(Step.values().length)),
                Placeholder.component("title", herald.render("setup.step." + step.key() + ".title"))));
        herald.sendList(player, "setup.step." + step.key() + ".info", tags);
        boolean inTemplate = player.getWorld().getName().equals(arena.templateWorld());
        List<Component> buttons = new ArrayList<>();
        String name = arena.name();
        switch (step) {
            case LOBBY -> buttons.add(run("lobby", "/toernooi setlobby"));
            case CENTER -> {
                if (!inTemplate) {
                    buttons.add(run("to-template", "/toernooi edit " + name));
                }
                buttons.add(run("center", "/toernooi setcenter " + name));
            }
            case PLAYERS -> buttons.add(suggest("players", "/toernooi setplayers " + name + " " + arena.minPlayers() + " " + arena.maxPlayers()));
            case SPAWNS -> {
                if (!inTemplate) {
                    buttons.add(run("to-template", "/toernooi edit " + name));
                }
                buttons.add(run("spawn", "/toernooi addspawn " + name));
                if (!arena.spawns().isEmpty()) {
                    buttons.add(run("spawn-undo", "/toernooi removespawn " + name + " " + arena.spawns().size()));
                }
            }
            case DEATHMATCH -> {
                if (!inTemplate) {
                    buttons.add(run("to-template", "/toernooi edit " + name));
                }
                buttons.add(run("deathmatch", "/toernooi adddeathmatch " + name));
                if (!arena.deathmatchSpawns().isEmpty()) {
                    buttons.add(run("deathmatch-clear", "/toernooi cleardeathmatch " + name));
                }
            }
            case CHESTS -> {
                if (!inTemplate) {
                    buttons.add(run("to-template", "/toernooi edit " + name));
                }
                buttons.add(run("scan", "/toernooi scanchests " + name));
                buttons.add(suggest("tier", "/toernooi settier " + name + " "));
            }
            case BORDER -> buttons.add(suggest("border", "/toernooi setborder " + name + " " + arena.borderSize()));
            case WAITING -> {
                if (arenas.locations().hasLobby()) {
                    buttons.add(run("to-lobby", "/toernooi setup naarlobby"));
                }
                buttons.add(run("waiting", "/toernooi setwaiting " + name));
            }
            case ENABLE -> buttons.add(run("enable", "/toernooi enable " + name));
        }
        if (step.confirm) {
            buttons.add(run("next", "/toernooi setup volgende"));
        }
        buttons.add(run("stop", "/toernooi setup stop"));
        player.sendMessage(Component.join(JoinConfiguration.separator(Component.space()), buttons));
    }

    private Optional<Arena> arena(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session == null) {
            herald.send(player, "setup.no-session");
            return Optional.empty();
        }
        Optional<Arena> arena = arenas.arena(session.arena());
        if (arena.isEmpty()) {
            sessions.remove(player.getUniqueId());
            herald.send(player, "general.unknown-arena", Placeholder.unparsed("arena", session.arena()));
        }
        return arena;
    }

    /** De eerste stap die nog niet af is, of null als alles klaar en het veld open is. */
    private Step current(Player player, Arena arena) {
        Session session = sessions.get(player.getUniqueId());
        for (Step step : Step.values()) {
            if (!requirementMet(step, arena) || (step.confirm && !session.confirmed().contains(step))) {
                return step;
            }
        }
        return null;
    }

    private boolean requirementMet(Step step, Arena arena) {
        return switch (step) {
            case LOBBY -> arenas.locations().hasLobby();
            case CENTER -> arena.center() != null;
            case PLAYERS -> arena.minPlayers() >= 2 && arena.maxPlayers() >= arena.minPlayers();
            case SPAWNS -> arena.spawns().size() >= arena.maxPlayers();
            case DEATHMATCH -> !arena.deathmatchSpawns().isEmpty();
            case CHESTS -> !arena.chests().isEmpty();
            case BORDER -> arena.borderSize() >= 10;
            case WAITING -> arena.hasWaitingRoom();
            case ENABLE -> arena.enabled();
        };
    }

    private TagResolver[] tags(Arena arena) {
        return new TagResolver[] {
                Placeholder.unparsed("arena", arena.name()),
                Placeholder.unparsed("template", arena.templateWorld()),
                Placeholder.unparsed("min", String.valueOf(arena.minPlayers())),
                Placeholder.unparsed("max", String.valueOf(arena.maxPlayers())),
                Placeholder.unparsed("spawns", String.valueOf(arena.spawns().size())),
                Placeholder.unparsed("deathmatch", String.valueOf(arena.deathmatchSpawns().size())),
                Placeholder.unparsed("chests", String.valueOf(arena.chests().size())),
                Placeholder.unparsed("border", String.valueOf(arena.borderSize()))
        };
    }

    private static TagResolver[] merge(TagResolver[] base, TagResolver... extra) {
        TagResolver[] all = new TagResolver[base.length + extra.length];
        System.arraycopy(base, 0, all, 0, base.length);
        System.arraycopy(extra, 0, all, base.length, extra.length);
        return all;
    }

    private Component run(String button, String command) {
        return button(button, command).clickEvent(ClickEvent.runCommand(command));
    }

    private Component suggest(String button, String command) {
        return button(button, command).clickEvent(ClickEvent.suggestCommand(command));
    }

    private Component button(String button, String command) {
        return herald.render("setup.button." + button)
                .hoverEvent(HoverEvent.showText(herald.render("setup.hover", Placeholder.unparsed("command", command))));
    }
}
