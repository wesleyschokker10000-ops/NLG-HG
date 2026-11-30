package nl.kingdomserver.hungergames.command;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import nl.kingdomserver.hungergames.arena.Arena;
import nl.kingdomserver.hungergames.arena.ArenaManager;
import nl.kingdomserver.hungergames.theme.Herald;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.util.Collection;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Gedeelde hulpmiddelen voor de subcommands.
 */
final class CommandSupport {

    private final Herald herald;
    private final ArenaManager arenas;

    CommandSupport(Herald herald, ArenaManager arenas) {
        this.herald = herald;
        this.arenas = arenas;
    }

    Herald herald() {
        return herald;
    }

    ArenaManager arenas() {
        return arenas;
    }

    static CommandSender sender(CommandContext<CommandSourceStack> context) {
        return context.getSource().getSender();
    }

    static Predicate<CommandSourceStack> permission(String permission) {
        return source -> Permissions.has(source.getSender(), permission);
    }

    /** De speler die het command uitvoert, of leeg (met bericht) als het de console is. */
    Optional<Player> player(CommandContext<CommandSourceStack> context) {
        if (context.getSource().getExecutor() instanceof Player player) {
            return Optional.of(player);
        }
        if (context.getSource().getSender() instanceof Player player) {
            return Optional.of(player);
        }
        herald.send(sender(context), "general.player-only");
        return Optional.empty();
    }

    Optional<Arena> arena(CommandContext<CommandSourceStack> context, String argument) {
        String name = context.getArgument(argument, String.class);
        Optional<Arena> arena = arenas.arena(name);
        if (arena.isEmpty()) {
            herald.send(sender(context), "general.unknown-arena", Placeholder.unparsed("arena", name));
        }
        return arena;
    }

    SuggestionProvider<CommandSourceStack> arenaSuggestions(Predicate<Arena> filter) {
        return (context, builder) -> suggest(builder, arenas.arenas().stream().filter(filter).map(Arena::name).toList());
    }

    static SuggestionProvider<CommandSourceStack> suggestions(Supplier<Collection<String>> values) {
        return (context, builder) -> suggest(builder, values.get());
    }

    static <T> SuggestionProvider<CommandSourceStack> suggestions(Supplier<Collection<T>> values, Function<T, String> mapper) {
        return (context, builder) -> suggest(builder, values.get().stream().map(mapper).toList());
    }

    static CompletableFuture<Suggestions> suggest(SuggestionsBuilder builder, Collection<String> values) {
        String remaining = builder.getRemainingLowerCase();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                builder.suggest(value);
            }
        }
        return builder.buildFuture();
    }
}
