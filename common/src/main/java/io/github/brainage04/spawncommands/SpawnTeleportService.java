package io.github.brainage04.spawncommands;

import io.github.brainage04.brainagelib.teleport.SafeTeleport;
import io.github.brainage04.brainagelib.teleport.TeleportTarget;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.LevelData;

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
                "world spawn");
    }

    public static int teleportToPersonalSpawn(
            final ServerPlayer player, final ServerPlayer spawnOwner) {
        final ServerPlayer.RespawnConfig config = spawnOwner.getRespawnConfig();
        if (config == null) {
            if (spawnOwner == player) {
                SpawnCommands.FEEDBACK.error(player, "You do not have a personal spawn point.");
            } else {
                SpawnCommands.FEEDBACK.error(
                        player,
                        "%s does not have a personal spawn point.",
                        spawnOwner.getScoreboardName());
            }
            return 0;
        }
        if (player.level().getServer().getLevel(config.respawnData().dimension()) == null) {
            SpawnCommands.FEEDBACK.error(player, "That personal spawn dimension is unavailable.");
            return 0;
        }

        // Resolve like a vanilla respawn (bed/anchor stand-up position, exact forced position)
        // without using an anchor charge. The world-spawn spread driven by the respawn radius
        // gamerule never applies here.
        final TeleportTransition respawn =
                spawnOwner.findRespawnPositionAndUseSpawnBlock(
                        false, TeleportTransition.DO_NOTHING);
        if (respawn.missingRespawnBlock()) {
            if (spawnOwner == player) {
                SpawnCommands.FEEDBACK.error(
                        player, "Your personal spawn point is missing or obstructed.");
            } else {
                SpawnCommands.FEEDBACK.error(
                        player,
                        "%s's spawn point is missing or obstructed.",
                        spawnOwner.getScoreboardName());
            }
            return 0;
        }
        final String label =
                spawnOwner == player
                        ? "your personal spawn"
                        : spawnOwner.getScoreboardName() + "'s spawn";
        return SafeTeleport.teleportToRespawn(
                SpawnCommands.FEEDBACK,
                player,
                TeleportTarget.at(
                        respawn.newLevel(), respawn.position(), respawn.yRot(), respawn.xRot()),
                label);
    }
}
