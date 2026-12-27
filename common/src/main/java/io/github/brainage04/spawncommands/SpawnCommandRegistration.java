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
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.NameAndId;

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
                                argument("player", GameProfileArgument.gameProfile())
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
                                                                SpawnCommandRegistration
                                                                        ::suggestGuests)
                                                        .executes(
                                                                context ->
                                                                        changeAccess(
                                                                                context, false))))
                        .then(
                                argument("players", GameProfileArgument.gameProfile())
                                        .executes(context -> changeAccess(context, true))));
        HelpPage.create(SpawnCommands.FEEDBACK, "spawncommands")
                .command("/spawn", "teleport to the world spawn")
                .command("/myspawn", "teleport to your own respawn point")
                .command(
                        "/spawnshare <players>",
                        "let players use your spawn",
                        "They teleport there with /spawnof.")
                .command("/spawnshare revoke <players>", "take that access away")
                .command("/spawnof <player>", "teleport to a spawn shared with you")
                .register(dispatcher);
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
        if (owners.size() > 1) {
            throw EntityArgument.ERROR_NOT_SINGLE_PLAYER.create();
        }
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
        final GameProfileArgument.Result result =
                context.getArgument(argument, GameProfileArgument.Result.class);
        if (result instanceof GameProfileArgument.SelectorResult) {
            return result.getNames(context.getSource());
        }
        final String name = CachedPlayerArgument.typed(context, argument);
        final ServerPlayer online = context.getSource().getServer().getPlayerList().getPlayer(name);
        if (online != null) {
            return List.of(online.nameAndId());
        }
        // get(String) asks Mojang on a cache miss (CachedUserNameToIdResolver.java:118).
        if (context.getSource().getServer().services().nameToIdCache()
                instanceof CachedUserNameToIdResolver cache) {
            final CachedUserNameToIdResolver.GameProfileInfo profile =
                    cache.profilesByName.get(name.toLowerCase(Locale.ROOT));
            if (profile != null) {
                return CachedPlayerArgument.resolve(
                        context, argument, List.of(profile.nameAndId().id()));
            }
        }
        return List.of();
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
            final CommandContext<CommandSourceStack> context, final SuggestionsBuilder builder) {
        final ServerPlayer owner = context.getSource().getPlayer();
        if (owner == null) {
            return Suggestions.empty();
        }
        return CachedPlayerArgument.suggest(
                context,
                builder,
                SpawnAccessData.get(context.getSource().getServer()).guests(owner.getUUID()));
    }
}
