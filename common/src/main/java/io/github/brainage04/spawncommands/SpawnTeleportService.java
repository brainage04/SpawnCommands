package io.github.brainage04.spawncommands;

import io.github.brainage04.brainagelib.teleport.SafeTeleport;
import io.github.brainage04.brainagelib.teleport.TeleportTarget;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.PlayerList;
import net.minecraft.world.level.storage.LevelData;
import org.jetbrains.annotations.Nullable;

public final class SpawnTeleportService {
    private SpawnTeleportService() {}

    public static int teleportToWorldSpawn(final ServerPlayer player) {
        final MinecraftServer server = player.level().getServer();
        final LevelData.RespawnData spawn = server.overworld().getLevelData().getRespawnData();
        final ServerLevel level = server.getLevel(spawn.dimension());
        if (level == null) {
            SpawnCommands.FEEDBACK.error(player, "The world spawn dimension is unavailable.");
            return 0;
        }
        return SafeTeleport.teleport(
                SpawnCommands.FEEDBACK,
                player,
                TeleportTarget.onFloorOf(level, spawn.pos(), spawn.yaw(), spawn.pitch()),
                "world spawn",
                SpawnCommandsConfig.resetFall());
    }

    public static int teleportToPersonalSpawn(
            final ServerPlayer player, final ServerPlayer spawnOwner) {
        return teleportToPersonalSpawn(
                player, spawnOwner.nameAndId(), spawnOwner.getRespawnConfig());
    }

    static int teleportToPersonalSpawn(final ServerPlayer player, final NameAndId owner) {
        final PlayerList players = player.level().getServer().getPlayerList();
        final ServerPlayer online = players.getPlayer(owner.id());
        if (online != null) {
            return teleportToPersonalSpawn(player, online);
        }
        final ServerPlayer.RespawnConfig config =
                players.loadPlayerData(owner)
                        .flatMap(tag -> tag.read("respawn", ServerPlayer.RespawnConfig.CODEC))
                        .orElse(null);
        return teleportToPersonalSpawn(player, owner, config);
    }

    private static int teleportToPersonalSpawn(
            final ServerPlayer player,
            final NameAndId owner,
            final ServerPlayer.@Nullable RespawnConfig config) {
        final boolean own = owner.id().equals(player.getUUID());
        if (config == null) {
            if (own) {
                SpawnCommands.FEEDBACK.error(player, "You do not have a personal spawn point.");
            } else {
                SpawnCommands.FEEDBACK.error(
                        player, "%s does not have a personal spawn point.", owner.name());
            }
            return 0;
        }
        final ServerLevel level =
                player.level().getServer().getLevel(config.respawnData().dimension());
        if (level == null) {
            SpawnCommands.FEEDBACK.error(player, "That personal spawn dimension is unavailable.");
            return 0;
        }

        final ServerPlayer.RespawnPosAngle respawn =
                ServerPlayer.findRespawnAndUseSpawnBlock(level, config, false).orElse(null);
        if (respawn == null) {
            if (own) {
                SpawnCommands.FEEDBACK.error(
                        player, "Your personal spawn point is missing or obstructed.");
            } else {
                SpawnCommands.FEEDBACK.error(
                        player, "%s's spawn point is missing or obstructed.", owner.name());
            }
            return 0;
        }
        final String label = own ? "your personal spawn" : owner.name() + "'s spawn";
        return SafeTeleport.teleportToRespawn(
                SpawnCommands.FEEDBACK,
                player,
                TeleportTarget.at(level, respawn.position(), respawn.yaw(), respawn.pitch()),
                label,
                SpawnCommandsConfig.resetFall());
    }
}
