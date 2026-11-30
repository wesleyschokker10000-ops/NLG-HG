package nl.kingdomserver.hungergames.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.config.ConfigService;
import nl.kingdomserver.hungergames.config.PluginConfig;
import nl.kingdomserver.hungergames.party.Parties;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * /toernooi party: samen met vrienden een toernooi in.
 */
final class PartyCommands {

    private final CommandSupport support;
    private final Herald herald;
    private final Parties parties;
    private final ConfigService config;

    PartyCommands(CommandSupport support, Parties parties, ConfigService config) {
        this.support = support;
        this.herald = support.herald();
        this.parties = parties;
        this.config = config;
    }

    private PluginConfig.Parties settings() {
        return config.config().parties();
    }

    void attach(LiteralArgumentBuilder<CommandSourceStack> root) {
        root.then(Commands.literal("party")
                .executes(context -> withPlayer(context, this::info))
                .then(Commands.literal("uitnodigen").then(onlinePlayer().executes(context -> withPlayer(context, player -> invite(player, name(context))))))
                .then(Commands.literal("accepteren")
                        .executes(context -> withPlayer(context, player -> accept(player, null)))
                        .then(onlinePlayer().executes(context -> withPlayer(context, player -> accept(player, name(context))))))
                .then(Commands.literal("weigeren")
                        .executes(context -> withPlayer(context, player -> decline(player, null)))
                        .then(onlinePlayer().executes(context -> withPlayer(context, player -> decline(player, name(context))))))
                .then(Commands.literal("verlaten").executes(context -> withPlayer(context, this::leave)))
                .then(Commands.literal("kick").then(onlinePlayer().executes(context -> withPlayer(context, player -> kick(player, name(context)))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, String> onlinePlayer() {
        return Commands.argument("speler", StringArgumentType.word())
                .suggests(CommandSupport.suggestions(() -> Bukkit.getOnlinePlayers().stream().map(Player::getName).toList()));
    }

    private static String name(CommandContext<CommandSourceStack> context) {
        return context.getArgument("speler", String.class);
    }

    private int withPlayer(CommandContext<CommandSourceStack> context, java.util.function.Consumer<Player> action) {
        support.player(context).ifPresent(player -> {
            if (!settings().enabled()) {
                herald.send(player, "party.disabled");
                return;
            }
            action.accept(player);
        });
        return Command.SINGLE_SUCCESS;
    }

    private void info(Player player) {
        Optional<Parties.Party> party = parties.of(player.getUniqueId()).filter(p -> p.size() > 1);
        if (party.isEmpty()) {
            herald.sendList(player, "party.help", Placeholder.unparsed("max", String.valueOf(settings().maxSize())));
            return;
        }
        herald.send(player, "party.members-header", Placeholder.unparsed("count", String.valueOf(party.get().size())),
                Placeholder.unparsed("max", String.valueOf(settings().maxSize())));
        for (UUID member : party.get().members()) {
            OfflinePlayer offline = Bukkit.getOfflinePlayer(member);
            boolean leader = member.equals(party.get().leader());
            herald.sendPlain(player, leader ? "party.member-leader" : "party.member",
                    Placeholder.unparsed("player", offline.getName() == null ? "?" : offline.getName()));
        }
    }

    private void invite(Player player, String targetName) {
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            herald.send(player, "general.unknown-player", Placeholder.unparsed("player", targetName));
            return;
        }
        Parties.InviteResult result = parties.invite(player.getUniqueId(), target.getUniqueId(), settings().maxSize(),
                settings().inviteSeconds() * 1000L);
        switch (result) {
            case SENT -> {
                herald.send(player, "party.invite-sent", Placeholder.unparsed("player", target.getName()));
                herald.send(target, "party.invite-received", Placeholder.unparsed("player", player.getName()),
                        Placeholder.unparsed("seconds", String.valueOf(settings().inviteSeconds())));
                Component accept = herald.render("party.button-accept")
                        .clickEvent(ClickEvent.runCommand("/toernooi party accepteren " + player.getName()));
                Component decline = herald.render("party.button-decline")
                        .clickEvent(ClickEvent.runCommand("/toernooi party weigeren " + player.getName()));
                target.sendMessage(accept.append(Component.text("  ")).append(decline));
            }
            case SELF -> herald.send(player, "party.invite-self");
            case ALREADY_MEMBER -> herald.send(player, "party.already-member", Placeholder.unparsed("player", target.getName()));
            case IN_OTHER_PARTY -> herald.send(player, "party.in-other-party", Placeholder.unparsed("player", target.getName()));
            case FULL -> herald.send(player, "party.full", Placeholder.unparsed("max", String.valueOf(settings().maxSize())));
            case NOT_LEADER -> herald.send(player, "party.not-leader");
        }
    }

    /** Zonder naam: de enige (of laatste) openstaande uitnodiging. */
    private Optional<UUID> pickInvite(Player player, String leaderName) {
        List<UUID> leaders = parties.invitesFor(player.getUniqueId());
        if (leaderName == null) {
            return leaders.isEmpty() ? Optional.empty() : Optional.of(leaders.getLast());
        }
        return leaders.stream().filter(uuid -> {
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            return name != null && name.equalsIgnoreCase(leaderName);
        }).findFirst();
    }

    private void accept(Player player, String leaderName) {
        Optional<UUID> leader = pickInvite(player, leaderName);
        if (leader.isEmpty()) {
            herald.send(player, "party.no-invite");
            return;
        }
        Parties.AcceptResult result = parties.accept(player.getUniqueId(), leader.get(), settings().maxSize());
        switch (result) {
            case JOINED -> {
                for (UUID member : parties.of(player.getUniqueId()).map(Parties.Party::members).orElse(List.of())) {
                    Player online = Bukkit.getPlayer(member);
                    if (online != null) {
                        herald.send(online, "party.joined", Placeholder.unparsed("player", player.getName()));
                    }
                }
            }
            case NO_INVITE, EXPIRED -> herald.send(player, "party.no-invite");
            case FULL -> herald.send(player, "party.full", Placeholder.unparsed("max", String.valueOf(settings().maxSize())));
            case ALREADY_IN_PARTY -> herald.send(player, "party.already-in-party");
        }
    }

    private void decline(Player player, String leaderName) {
        Optional<UUID> leader = pickInvite(player, leaderName);
        if (leader.isEmpty()) {
            herald.send(player, "party.no-invite");
            return;
        }
        parties.decline(player.getUniqueId(), leader.get());
        herald.send(player, "party.declined");
        Player inviter = Bukkit.getPlayer(leader.get());
        if (inviter != null) {
            herald.send(inviter, "party.declined-by", Placeholder.unparsed("player", player.getName()));
        }
    }

    private void leave(Player player) {
        if (parties.of(player.getUniqueId()).filter(p -> p.size() > 1).isEmpty()) {
            parties.leave(player.getUniqueId());
            herald.send(player, "party.not-in-party");
            return;
        }
        List<UUID> before = parties.mates(player.getUniqueId());
        parties.leave(player.getUniqueId());
        herald.send(player, "party.left");
        notifyLeft(before, player.getName());
    }

    /** Ook gebruikt bij uitloggen. */
    void notifyLeft(List<UUID> mates, String name) {
        for (UUID mate : mates) {
            Player online = Bukkit.getPlayer(mate);
            if (online != null) {
                herald.send(online, "party.member-left", Placeholder.unparsed("player", name));
            }
        }
    }

    private void kick(Player player, String targetName) {
        Optional<UUID> target = parties.mates(player.getUniqueId()).stream().filter(uuid -> {
            String name = Bukkit.getOfflinePlayer(uuid).getName();
            return name != null && name.equalsIgnoreCase(targetName);
        }).findFirst();
        if (target.isEmpty()) {
            herald.send(player, "party.not-a-member", Placeholder.unparsed("player", targetName));
            return;
        }
        List<UUID> others = parties.mates(player.getUniqueId());
        if (!parties.kick(player.getUniqueId(), target.get())) {
            herald.send(player, "party.not-leader");
            return;
        }
        Player kicked = Bukkit.getPlayer(target.get());
        if (kicked != null) {
            herald.send(kicked, "party.kicked");
        }
        others.remove(target.get());
        others.add(player.getUniqueId());
        notifyLeft(others, targetName);
    }
}
