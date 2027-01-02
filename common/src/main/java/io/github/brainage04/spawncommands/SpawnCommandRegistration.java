package io.github.brainage04.spawncommands;

import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import io.github.brainage04.brainagelib.access.OwnerAccessList;
import io.github.brainage04.brainagelib.command.CachedPlayerArgument;
import io.github.brainage04.brainagelib.help.HelpPage;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserNameToIdResolver;

public final class SpawnCommandRegistration {
    private SpawnCommandRegistration() {}

    public static void register(final CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                literal("spawn").executes(SpawnCommandRegistration::teleportToWorldSpawn));
        dispatcher.register(
                literal("myspawn").executes(SpawnCommandRegistration::teleportToOwnSpawn));
        dispatcher.register(
                literal("spawnof")
                        .then(
                                argument("player", EntityArgument.player())
                                        .executes(
                                                SpawnCommandRegistration::teleportToSharedSpawn)));
        dispatcher.register(
                literal("spawnshare")
                        .then(
                                literal("revoke")
                                        .then(
                                                argument(
                                                                "players",
                                                                GameProfileArgument.gameProfile())
                                                        .suggests(
                                                                SuggestionProviders.serverOnly(
                                                                        SpawnCommandRegistration
                                                                                ::suggestGuests))
                                                        .executes(
                                                                context ->
                                                                        changeAccess(
                                                                                context, false))))
                        .then(
                                argument("players", EntityArgument.players())
                                        .executes(context -> changeAccess(context, true))));
        HelpPage.create(SpawnCommands.FEEDBACK, "spawncommands")
                .command("/spawn", "teleport to the world spawn")
                .command("/myspawn", "teleport to your own respawn point")
                .command(
                        "/spawnshare <players>",
                        "let players use your spawn",
                        "You can name offline players the server remembers. They use /spawnof.")
                .command("/spawnshare revoke <players>", "take that access away")
                .command(
                        "/spawnof <player>",
                        "teleport to a spawn shared with you",
                        "The owner can be offline.")
                .operatorCommand(
                        "/spawncommands config [reload]",
                        "show or reload settings",
                        "Reload reads spawncommands.json again.")
                .operatorCommand(
                        "/spawncommands config reset_fall",
                        "clear falls on arrival",
                        "Use disable to keep a fall, enable to clear it, or toggle to switch.")
                .register(dispatcher);
        dispatcher.register(literal(SpawnCommands.MOD_ID).then(SpawnCommandsConfig.command()));
    }

    private static int teleportToWorldSpawn(final CommandContext<CommandSourceStack> context) {
        final ServerPlayer player = SpawnCommands.FEEDBACK.requirePlayer(context.getSource());
        if (player == null) {
            return 0;
        }
        return SpawnTeleportService.teleportToWorldSpawn(player);
    }

    private static int teleportToOwnSpawn(final CommandContext<CommandSourceStack> context) {
        final ServerPlayer player = SpawnCommands.FEEDBACK.requirePlayer(context.getSource());
        if (player == null) {
            return 0;
        }
        return SpawnTeleportService.teleportToPersonalSpawn(player, player);
    }

    private static int teleportToSharedSpawn(final CommandContext<CommandSourceStack> context)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer guest = SpawnCommands.FEEDBACK.requirePlayer(source);
        if (guest == null) {
            return 0;
        }
        final Collection<NameAndId> owners = knownPlayers(context, "player");
        final NameAndId owner = owners.isEmpty() ? null : owners.iterator().next();
        if (owner == null
                || !SpawnAccessData.get(source.getServer()).allows(owner.id(), guest.getUUID())) {
            return SpawnCommands.FEEDBACK.failure(
                    source,
                    "%s has not shared their spawn with you.",
                    owner == null ? CachedPlayerArgument.typed(context, "player") : owner.name());
        }
        return SpawnTeleportService.teleportToPersonalSpawn(guest, owner);
    }

    private static Collection<NameAndId> knownPlayers(
            final CommandContext<CommandSourceStack> context, final String argument)
            throws CommandSyntaxException {
        final EntitySelector selector = context.getArgument(argument, EntitySelector.class);
        final List<ServerPlayer> online = selector.findPlayers(context.getSource());
        if (!online.isEmpty()) {
            return online.stream().map(ServerPlayer::nameAndId).toList();
        }
        if (selector.usesSelector()) {
            throw EntityArgument.NO_PLAYERS_FOUND.create();
        }
        return cachedPlayers(
                context.getSource().getServer().services().nameToIdCache(),
                CachedPlayerArgument.typed(context, argument));
    }

    static List<NameAndId> cachedPlayers(final UserNameToIdResolver names, final String name) {
        // get(String) asks Mojang on a cache miss (CachedUserNameToIdResolver.java:118).
        final NameAndId profile;
        if (names instanceof CachedUserNameToIdResolver cache) {
            final CachedUserNameToIdResolver.GameProfileInfo entry =
                    cache.profilesByName.get(name.toLowerCase(Locale.ROOT));
            final boolean expired =
                    entry != null && System.currentTimeMillis() >= entry.expirationDate().getTime();
            profile = entry == null || expired ? null : entry.nameAndId();
        } else {
            profile = names.get(name).orElse(null);
        }
        return profile == null
                ? List.of()
                : names
                        .get(profile.id())
                        .filter(player -> player.name().equalsIgnoreCase(name))
                        .stream()
                        .toList();
    }

    private static int changeAccess(
            final CommandContext<CommandSourceStack> context, final boolean grant)
            throws CommandSyntaxException {
        final CommandSourceStack source = context.getSource();
        final ServerPlayer owner = SpawnCommands.FEEDBACK.requirePlayer(source);
        if (owner == null) {
            return 0;
        }
        final OwnerAccessList<UUID> access = SpawnAccessData.get(source.getServer());
        final Collection<NameAndId> guests =
                grant
                        ? knownPlayers(context, "players")
                        : CachedPlayerArgument.resolve(
                                context, "players", access.guests(owner.getUUID()));
        if (grant && guests.isEmpty()) {
            return SpawnCommands.FEEDBACK.failure(
                    source,
                    "The server does not remember %s. They need to join before you can share.",
                    CachedPlayerArgument.typed(context, "players"));
        }
        final List<UUID> playerIds = guests.stream().map(NameAndId::id).toList();
        final int changed =
                grant
                        ? access.grant(owner.getUUID(), playerIds)
                        : access.revoke(owner.getUUID(), playerIds);
        final String message =
                grant ? "Shared your spawn with %d %s." : "Revoked spawn access for %d %s.";
        final String players = changed == 1 ? "player" : "players";
        if (changed == 0) {
            SpawnCommands.FEEDBACK.neutral(source, message, changed, players);
        } else {
            SpawnCommands.FEEDBACK.success(source, message, false, changed, players);
        }
        return changed;
    }

    // A completion request from a source that is not a player gets no suggestions and no message:
    // requirePlayer would answer a Tab press with chat.
    private static CompletableFuture<Suggestions> suggestGuests(
            final MinecraftServer server,
            final CommandContext<? extends SuggestionContext> context,
            final SuggestionsBuilder builder) {
        if (!(context.getSource().entity() instanceof ServerPlayer owner)) {
            return Suggestions.empty();
        }
        return CachedPlayerArgument.suggest(
                server, builder, SpawnAccessData.get(server).guests(owner.getUUID()));
    }
}
