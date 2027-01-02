package io.github.brainage04.spawncommands.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import io.github.brainage04.brainagelib.access.OwnerAccessList;
import io.github.brainage04.brainagelib.gametest.CapturedCommandOutput;
import io.github.brainage04.brainagelib.gametest.CommandAnswers;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.spawncommands.SpawnAccessData;
import io.github.brainage04.spawncommands.SpawnCommands;
import io.github.brainage04.spawncommands.SpawnTeleportService;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.ServerPlayerSuggestionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

public final class SpawnCommandsGameTests {
    /// Large enough that vanilla's world-spawn spread would move the destination on almost every
    /// teleport.
    private static final int RESPAWN_RADIUS = 10;

    private static final int TELEPORTS = 5;

    private SpawnCommandsGameTests() {}

    public static void worldAndPersonalSpawnsTeleportToTheirConfiguredPositions(
            final GameTestHelper helper) {
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            final var level = helper.getLevel();
            final BlockPos worldSpawn = helper.absolutePos(new BlockPos(4, 2, 4));
            withWorldSpawn(
                    helper,
                    worldSpawn,
                    () -> {
                        player.teleportTo(20.0D, worldSpawn.getY(), 20.0D);
                        helper.assertTrue(
                                SpawnTeleportService.teleportToWorldSpawn(player) == 1,
                                "/spawn must teleport successfully");
                        helper.assertTrue(
                                player.position().equals(Vec3.atBottomCenterOf(worldSpawn)),
                                "/spawn must use the configured world spawn position");
                    });

            final BlockPos personalSpawn = helper.absolutePos(new BlockPos(2, 2, 2));
            player.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(level.dimension(), personalSpawn, 45.0F, 0.0F),
                            true),
                    false);
            final Vec3 expected =
                    new Vec3(
                            personalSpawn.getX() + 0.5D,
                            personalSpawn.getY() + 0.1D,
                            personalSpawn.getZ() + 0.5D);
            withRespawnRadius(
                    helper,
                    () -> assertAlwaysLandsOn(helper, player, player, expected, "/myspawn"));
        }
        helper.succeed();
    }

    public static void bedSpawnsResolveToTheVanillaStandUpPosition(final GameTestHelper helper) {
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            final var level = helper.getLevel();
            for (int x = 0; x < 5; x++) {
                for (int z = 0; z < 5; z++) {
                    helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                }
            }
            final BlockPos foot = new BlockPos(2, 1, 1);
            final BlockPos head = new BlockPos(2, 1, 2);
            helper.setBlock(foot, bed(BedPart.FOOT));
            helper.setBlock(head, bed(BedPart.HEAD));
            final BlockPos bed = helper.absolutePos(head);
            final float yaw = 30.0F;
            player.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(level.dimension(), bed, yaw, 0.0F), false),
                    false);
            final Vec3 expected =
                    BedBlock.findStandUpPosition(
                                    EntityTypes.PLAYER, level, bed, Direction.SOUTH, yaw)
                            .orElseThrow(
                                    () ->
                                            new AssertionError(
                                                    "The test bed must have a stand-up position"));
            withRespawnRadius(
                    helper,
                    () ->
                            assertAlwaysLandsOn(
                                    helper, player, player, expected, "/myspawn to a bed"));
        }
        helper.succeed();
    }

    public static void worldSpawnUsesItsConfiguredDimensionAndRotation(
            final GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var overworld = server.overworld();
        final var nether = server.getLevel(net.minecraft.world.level.Level.NETHER);
        helper.assertTrue(nether != null, "The Nether must be available");
        final LevelData.RespawnData previous = overworld.getLevelData().getRespawnData();
        final BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        final BlockPos destination = new BlockPos(origin.getX(), 80, origin.getZ());
        // The spawn's chunk is loaded here, so the teleport is immediate; a spawn whose chunk
        // nobody has loaded is covered by the unloaded-chunk tests.
        nether.getChunk(
                SectionPos.blockToSectionCoord(destination.getX()),
                SectionPos.blockToSectionCoord(destination.getZ()));
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            nether.setRespawnData(
                    LevelData.RespawnData.of(nether.dimension(), destination, 123.0F, 14.0F));
            helper.assertTrue(
                    execute(player, "spawn") == 1,
                    "/spawn must reach a world spawn outside the Overworld");
            helper.assertTrue(player.level() == nether, "/spawn must use the configured dimension");
            helper.assertTrue(
                    player.position().equals(Vec3.atBottomCenterOf(destination)),
                    "/spawn must use the configured position");
            helper.assertTrue(
                    player.getYRot() == 123.0F && player.getXRot() == 14.0F,
                    "/spawn must preserve configured rotation");
        } finally {
            overworld.setRespawnData(previous);
        }
        helper.succeed();
    }

    public static void worldSpawnUsesTheServersEffectiveSpawn(final GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final var overworld = server.overworld();
        final LevelData.RespawnData previous = overworld.getLevelData().getRespawnData();
        final var border = overworld.getWorldBorder();
        final double previousCenterX = border.getCenterX();
        final double previousCenterZ = border.getCenterZ();
        final double previousSize = border.getSize();
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            final BlockPos center = helper.absolutePos(new BlockPos(4, 2, 4));
            final double centerX = center.getX() + 0.5D;
            final double centerZ = center.getZ() + 0.5D;
            final BlockPos raw = helper.absolutePos(new BlockPos(1, 2, 4));
            final BlockPos expected =
                    new BlockPos(
                            center.getX(),
                            overworld.getHeight(
                                    Heightmap.Types.MOTION_BLOCKING, center.getX(), center.getZ()),
                            center.getZ());
            border.setCenter(centerX, centerZ);
            border.setSize(4.0D);
            overworld.setRespawnData(
                    LevelData.RespawnData.of(overworld.dimension(), raw, 0.0F, 0.0F));
            mock.moveTo(helper, new BlockPos(4, 2, 5));
            helper.assertTrue(
                    execute(player, "spawn") == 1,
                    "A world spawn outside the world border must use the border-adjusted spawn");
            helper.assertTrue(
                    player.position().equals(Vec3.atBottomCenterOf(expected)),
                    "/spawn must land at the border-adjusted world spawn "
                            + expected
                            + ", landed on "
                            + player.position());
            border.setCenter(previousCenterX, previousCenterZ);
            border.setSize(previousSize);
            final BlockPos fallback = center;
            overworld.setRespawnData(
                    LevelData.RespawnData.of(
                            ResourceKey.create(
                                    Registries.DIMENSION, SpawnCommands.of("missing_dimension")),
                            fallback,
                            0.0F,
                            0.0F));
            mock.moveTo(helper, new BlockPos(5, 2, 4));
            helper.assertTrue(
                    execute(player, "spawn") == 1,
                    "A world spawn in an unavailable dimension must fall back to the Overworld");
            helper.assertTrue(
                    player.position().equals(Vec3.atBottomCenterOf(fallback)),
                    "/spawn must land at the Overworld spawn "
                            + fallback
                            + ", landed on "
                            + player.position());
        } finally {
            border.setCenter(previousCenterX, previousCenterZ);
            border.setSize(previousSize);
            overworld.setRespawnData(previous);
        }
        helper.succeed();
    }

    public static void missingPersonalSpawnsFailWithoutMovingThePlayer(
            final GameTestHelper helper) {
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            final Vec3 before = player.position();
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(player, player) == 0,
                    "A player without a personal spawn must not be teleported");
            helper.assertTrue(
                    player.position().equals(before), "A missing spawn must not move the player");

            final BlockPos missingBed = helper.absolutePos(new BlockPos(2, 2, 2));
            player.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(
                                    helper.getLevel().dimension(), missingBed, 0.0F, 0.0F),
                            false),
                    false);
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(player, player) == 0,
                    "A removed bed must not fall back to the world spawn");
            helper.assertTrue(
                    player.position().equals(before), "An invalid bed must not move the player");

            for (int x = 1; x <= 3; x++) {
                for (int y = 1; y <= 4; y++) {
                    for (int z = 0; z <= 3; z++) {
                        helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                    }
                }
            }
            helper.setBlock(new BlockPos(2, 2, 1), bed(BedPart.FOOT));
            helper.setBlock(new BlockPos(2, 2, 2), bed(BedPart.HEAD));
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(player, player) == 0,
                    "An obstructed bed must not fall back to the world spawn");
            helper.assertTrue(
                    player.position().equals(before), "An obstructed bed must not move the player");
        }
        helper.succeed();
    }

    public static void sharedSpawnCommandsEnforceGrantAndRevoke(final GameTestHelper helper) {
        final var server = helper.getLevel().getServer();
        final OwnerAccessList<UUID> access = SpawnAccessData.get(server);
        try (GameTestPlayer ownerPlayer = GameTestPlayer.mock(helper);
                GameTestPlayer guestPlayer = GameTestPlayer.mock(helper)) {
            final ServerPlayer owner = ownerPlayer.player();
            final ServerPlayer guest = guestPlayer.player();
            final String ownerTag = "spawncommands-owner-" + owner.getUUID();
            final String guestTag = "spawncommands-guest-" + guest.getUUID();
            owner.addTag(ownerTag);
            guest.addTag(guestTag);
            final var ownerSource = withServerPermissions(owner);
            final var guestSource = withServerPermissions(guest);
            final BlockPos destination = helper.absolutePos(new BlockPos(3, 2, 3));
            owner.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(
                                    helper.getLevel().dimension(), destination, 75.0F, 12.0F),
                            true),
                    false);
            final String target = "@a[tag=" + ownerTag + ",limit=1]";
            final String guests = "@a[tag=" + guestTag + "]";
            try {
                helper.assertTrue(
                        execute(ownerSource, "spawnof " + target) == 1
                                && owner.blockPosition().equals(destination),
                        "/spawnof must allow access to your own spawn");
                final Vec3 initial = guest.position();
                helper.assertTrue(
                        execute(guestSource, "spawnof " + target) == 0,
                        "Unshared /spawnof must fail");
                helper.assertTrue(
                        guest.position().equals(initial), "Denied access must not move the guest");
                helper.assertTrue(
                        execute(ownerSource, "spawnshare " + guests) == 1,
                        "/spawnshare must grant access");
                helper.assertTrue(
                        execute(ownerSource, "spawnshare " + guests) == 0,
                        "Repeated grants must not add access twice");
                helper.assertTrue(
                        execute(guestSource, "spawnof " + target) == 1,
                        "Shared /spawnof must succeed");
                helper.assertTrue(
                        guest.blockPosition().equals(destination),
                        "The guest must land at the owner's spawn");
                helper.assertTrue(
                        guest.getYRot() == 75.0F && guest.getXRot() == 12.0F,
                        "Spawn rotation must be preserved");
                helper.assertTrue(
                        execute(ownerSource, "spawnshare revoke " + guests) == 1,
                        "Revocation must remove access");
                final Vec3 afterTeleport = guest.position();
                helper.assertTrue(
                        execute(guestSource, "spawnof " + target) == 0,
                        "Revoked /spawnof must fail");
                helper.assertTrue(
                        guest.position().equals(afterTeleport),
                        "Revoked access must not move the guest");
                helper.assertTrue(
                        execute(owner, "myspawn") == 1, "/myspawn must execute for a player");
                withWorldSpawn(
                        helper,
                        helper.absolutePos(new BlockPos(1, 2, 1)),
                        () ->
                                helper.assertTrue(
                                        execute(guest, "spawn") == 1,
                                        "/spawn must execute for a player"));
                final var consoleOutput = new CapturedCommandOutput();
                server.getCommands()
                        .performPrefixedCommand(consoleOutput.source(server), "myspawn");
                helper.assertTrue(
                        consoleOutput
                                .text()
                                .equals(
                                        "[SpawnCommands] This command can only be used by"
                                                + " players!"),
                        "Console /myspawn must get BrainageLib's shared players-only message, got"
                                + " "
                                + consoleOutput.text());
            } finally {
                access.revoke(owner.getUUID(), List.of(guest.getUUID()));
                owner.removeTag(ownerTag);
                guest.removeTag(guestTag);
            }
        }
        helper.succeed();
    }

    public static void anchorSpawnsCrossDimensionsWithoutUsingACharge(final GameTestHelper helper) {
        final var nether =
                helper.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER);
        helper.assertTrue(nether != null, "The Nether must be available");
        final BlockPos origin = helper.absolutePos(new BlockPos(2, 2, 2));
        final BlockPos anchor = new BlockPos(origin.getX(), 80, origin.getZ());
        final Map<BlockPos, BlockState> previous = new HashMap<>();
        for (BlockPos pos :
                BlockPos.betweenClosed(anchor.offset(-2, -1, -2), anchor.offset(2, 2, 2))) {
            final BlockPos saved = pos.immutable();
            previous.put(saved, nether.getBlockState(saved));
        }
        try (GameTestPlayer ownerPlayer = GameTestPlayer.mock(helper);
                GameTestPlayer guestPlayer = GameTestPlayer.mock(helper)) {
            final ServerPlayer owner = ownerPlayer.player();
            final ServerPlayer guest = guestPlayer.player();
            previous.keySet()
                    .forEach(
                            pos ->
                                    nether.setBlockAndUpdate(
                                            pos,
                                            pos.getY() == anchor.getY() - 1
                                                    ? Blocks.STONE.defaultBlockState()
                                                    : Blocks.AIR.defaultBlockState()));
            nether.setBlockAndUpdate(
                    anchor,
                    Blocks.RESPAWN_ANCHOR
                            .defaultBlockState()
                            .setValue(RespawnAnchorBlock.CHARGE, 3));
            owner.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(nether.dimension(), anchor, 35.0F, 0.0F),
                            false),
                    false);
            final Vec3 expected =
                    RespawnAnchorBlock.findStandUpPosition(EntityTypes.PLAYER, nether, anchor)
                            .orElseThrow(
                                    () ->
                                            new AssertionError(
                                                    "The anchor must have a safe stand-up position"));
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(guest, owner) == 1,
                    "Shared anchor teleport must succeed");
            helper.assertTrue(
                    guest.level() == nether && guest.position().equals(expected),
                    "The guest must reach the Nether anchor");
            helper.assertTrue(
                    nether.getBlockState(anchor).getValue(RespawnAnchorBlock.CHARGE) == 3,
                    "Teleport must not consume an anchor charge");
            nether.setBlockAndUpdate(anchor, Blocks.RESPAWN_ANCHOR.defaultBlockState());
            final Vec3 beforeFailure = guest.position();
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(guest, owner) == 0,
                    "An uncharged anchor must fail");
            helper.assertTrue(
                    guest.position().equals(beforeFailure),
                    "An uncharged anchor must not move the guest");
        } finally {
            previous.forEach(nether::setBlockAndUpdate);
        }
        helper.succeed();
    }

    public static void messagesUseModFeedbackAndHelpIsRegistered(final GameTestHelper helper) {
        try (var owner = GameTestPlayer.join(helper, "SpawnOwner").gameMode(GameType.SPECTATOR);
                var guest = GameTestPlayer.join(helper, "SpawnGuest").gameMode(GameType.SPECTATOR);
                var second =
                        GameTestPlayer.join(helper, "SpawnSecond").gameMode(GameType.SPECTATOR)) {
            final var ownerSource = withServerPermissions(owner.player());
            final String guestSelector = "@a[name=" + guest.player().getScoreboardName() + "]";
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare " + guestSelector) == 1,
                    "Sharing must return the number of players granted");
            assertMessage(
                    helper, owner, "[SpawnCommands] Shared your spawn with 1 player.", 0x55FF55);
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare " + guestSelector) == 0,
                    "Repeated sharing must return 0");
            assertMessage(
                    helper, owner, "[SpawnCommands] Shared your spawn with 0 players.", 0xFFFFFF);
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare revoke " + guestSelector) == 1,
                    "Revoking must return the number of players revoked");
            assertMessage(
                    helper, owner, "[SpawnCommands] Revoked spawn access for 1 player.", 0x55FF55);
            final String tag = "spawncommands-guests-" + owner.player().getUUID();
            guest.player().addTag(tag);
            second.player().addTag(tag);
            final String guestSelectors = "@a[tag=" + tag + "]";
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare " + guestSelectors) == 2,
                    "Sharing must reach both players");
            assertMessage(
                    helper, owner, "[SpawnCommands] Shared your spawn with 2 players.", 0x55FF55);
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare revoke " + guestSelectors) == 2,
                    "Revoking must reach both players");
            assertMessage(
                    helper, owner, "[SpawnCommands] Revoked spawn access for 2 players.", 0x55FF55);
            owner.clearMessages();
            helper.assertTrue(
                    execute(owner.player(), "myspawn") == 0, "A missing spawn must return 0");
            assertMessage(
                    helper,
                    owner,
                    "[SpawnCommands] You do not have a personal spawn point.",
                    0xFF5555);
            guest.clearMessages();
            helper.assertTrue(
                    execute(guest.player(), "spawnof SpawnOwner") == 0,
                    "An unshared spawn must return 0");
            assertMessage(
                    helper,
                    guest,
                    "[SpawnCommands] SpawnOwner has not shared their spawn with you.",
                    0xFF5555);
            guest.clearMessages();
            withWorldSpawn(
                    helper,
                    helper.absolutePos(new BlockPos(1, 2, 1)),
                    () ->
                            helper.assertTrue(
                                    execute(guest.player(), "spawn") == 1, "/spawn must return 1"));
            assertMessage(helper, guest, "[SpawnCommands] Teleported to world spawn.", 0x55FF55);
            owner.clearMessages();
            owner.command("spawncommands help");
            helper.assertTrue(
                    owner.messageTexts().contains("/spawn - teleport to the world spawn"),
                    "/spawncommands help must list the commands, got " + owner.messageTexts());
        }
        helper.assertTrue(
                ServerModHelpRegistry.entries().stream()
                        .anyMatch(
                                entry ->
                                        entry.modId().equals(SpawnCommands.MOD_ID)
                                                && entry.helpCommand().equals("/spawncommands help")
                                                && "/spawncommands config"
                                                        .equals(entry.adminConfigCommand())),
                "SpawnCommands must be registered in /brainagelib");
        final var output = new CapturedCommandOutput();
        helper.getLevel()
                .getServer()
                .getCommands()
                .performPrefixedCommand(
                        output.source(helper.getLevel().getServer()), "brainagelib");
        helper.assertTrue(
                output.text()
                        .contains(
                                "SpawnCommands: Adds world, personal, and shared player spawn"
                                        + " commands. /spawncommands help"),
                "/brainagelib must list SpawnCommands, got " + output.text());
        helper.succeed();
    }

    public static void worldSpawnLandsOnTopOfItsBlock(final GameTestHelper helper) {
        final List<Block> blocks =
                List.of(Blocks.FARMLAND, Blocks.DIRT_PATH, Blocks.SOUL_SAND, Blocks.STONE);
        final List<Double> heights = List.of(15.0D / 16.0D, 15.0D / 16.0D, 14.0D / 16.0D, 1.0D);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            for (int i = 0; i < blocks.size(); i++) {
                final BlockPos block = new BlockPos(1 + 2 * (i % 2), 1, 1 + 2 * (i / 2));
                helper.setBlock(block, blocks.get(i));
                final BlockPos spawn = helper.absolutePos(block);
                final Vec3 expected = Vec3.upFromBottomCenterOf(spawn, heights.get(i));
                final String landed = blocks.get(i).toString();
                withWorldSpawn(
                        helper,
                        spawn,
                        () -> {
                            player.teleportTo(expected.x() + 20.0D, expected.y(), expected.z());
                            helper.assertTrue(
                                    execute(player, "spawn") == 1, "/spawn must work on " + landed);
                            helper.assertTrue(
                                    player.position().equals(expected),
                                    "/spawn must land on top of "
                                            + landed
                                            + ": expected "
                                            + expected
                                            + ", landed on "
                                            + player.position());
                        });
            }
        }
        helper.succeed();
    }

    public static void obstructedWorldSpawnFailsWithoutMovingThePlayer(
            final GameTestHelper helper) {
        try (GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnBuiltOver")) {
            final ServerPlayer player = joined.player();
            final BlockPos buried = new BlockPos(2, 1, 2);
            helper.setBlock(buried, Blocks.STONE);
            helper.setBlock(buried.above(), Blocks.STONE);
            joined.moveTo(helper, new BlockPos(5, 1, 5));
            final Vec3 before = player.position();
            joined.clearMessages();
            withWorldSpawn(
                    helper,
                    helper.absolutePos(buried),
                    () ->
                            helper.assertTrue(
                                    execute(player, "spawn") == 0,
                                    "An obstructed world spawn must fail"));
            helper.assertTrue(
                    player.position().equals(before),
                    "An obstructed world spawn must not move the player");
            assertMessage(
                    helper,
                    joined,
                    "[SpawnCommands] Could not teleport to world spawn because it is obstructed."
                            + " Run the command again within 30 seconds to teleport anyway.",
                    0xFF5555);

            final BlockPos gap = new BlockPos(4, 1, 2);
            helper.setBlock(gap.above(), Blocks.STONE);
            withWorldSpawn(
                    helper,
                    helper.absolutePos(gap),
                    () ->
                            helper.assertTrue(
                                    execute(player, "spawn") == 1,
                                    "A one-block gap must still work, since the player can crawl"
                                            + " there"));
        }
        helper.succeed();
    }

    public static void spawnCommandsCheckDropsAndResetFalls(final GameTestHelper helper) {
        final BlockPos floor = new BlockPos(3, 0, 3);
        helper.setBlock(floor, Blocks.STONE);
        final BlockPos high = helper.absolutePos(floor.above(6));
        try (var owner = GameTestPlayer.join(helper, "SpawnHigh").gameMode(GameType.SURVIVAL);
                var guest = GameTestPlayer.join(helper, "SpawnBelow").gameMode(GameType.SURVIVAL)) {
            final ServerPlayer player = owner.player();
            player.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(
                                    helper.getLevel().dimension(), high, 0.0F, 0.0F),
                            true),
                    false);
            execute(player, "spawnshare SpawnBelow");
            final var operator = withServerPermissions(player);
            final String setting = "spawncommands config reset_fall ";
            withWorldSpawn(
                    helper,
                    high,
                    () -> {
                        checkDrop(helper, owner, "spawn", high, true);
                        checkDrop(helper, owner, "myspawn", high, true);
                        try {
                            execute(operator, setting + "disable");
                            execute(operator, "spawncommands config reload");
                            checkDrop(helper, owner, "spawn", high, false);
                            checkDrop(helper, guest, "spawnof SpawnHigh", high, false);
                        } finally {
                            execute(operator, setting + "enable");
                        }
                    });
        }
        helper.succeed();
    }

    private static void checkDrop(
            final GameTestHelper helper,
            final GameTestPlayer joined,
            final String command,
            final BlockPos destination,
            final boolean reset) {
        joined.moveTo(helper, new BlockPos(3, 1, 3));
        final ServerPlayer player = joined.player();
        final Vec3 start = player.position();
        player.fallDistance = 12;
        helper.assertTrue(
                execute(player, command) == 0
                        && player.position().equals(start)
                        && player.fallDistance == 12,
                "/" + command + " must refuse a harmful drop without clearing the fall");
        helper.assertTrue(
                execute(player, command) == 1
                        && player.blockPosition().equals(destination)
                        && player.fallDistance == (reset ? 0 : 12),
                "/" + command + " must honor reset_fall on confirmed arrival");
    }

    public static void ownersRevokeGuestsWhoAreOffline(final GameTestHelper helper) {
        final GameProfile leaver = new GameProfile(UUID.randomUUID(), "SpawnLeaver");
        final BlockPos destination = helper.absolutePos(new BlockPos(3, 2, 3));
        try (GameTestPlayer owner = GameTestPlayer.join(helper, "SpawnKeeper")) {
            try (GameTestPlayer guest = GameTestPlayer.join(helper, leaver)) {
                final String share = "spawnshare " + guest.player().getScoreboardName();
                helper.assertTrue(
                        execute(owner.player(), share) == 1,
                        "Sharing with an online player by name must work");
            }
            final List<String> suggested = suggestions(owner.player(), "spawnshare revoke ");
            helper.assertTrue(
                    suggested.contains("SpawnLeaver"),
                    "Revoke must suggest the offline guest, got " + suggested);
            helper.assertTrue(
                    execute(owner.player(), "spawnshare revoke SpawnLeaver") == 1,
                    "An owner must be able to revoke a guest who is offline");
            try (GameTestPlayer rejoined = GameTestPlayer.join(helper, leaver)) {
                helper.assertTrue(
                        execute(rejoined.player(), "spawnof SpawnKeeper") == 0,
                        "A revoked guest must be denied after rejoining");
            }
        }
        final GameProfile away = new GameProfile(UUID.randomUUID(), "SpawnAway");
        try (GameTestPlayer owner = GameTestPlayer.join(helper, away)) {
            owner.player()
                    .setRespawnPosition(
                            new ServerPlayer.RespawnConfig(
                                    LevelData.RespawnData.of(
                                            helper.getLevel().dimension(),
                                            destination,
                                            75.0F,
                                            12.0F),
                                    true),
                            false);
            helper.assertTrue(
                    execute(owner.player(), "spawnshare SpawnLeaver") == 1,
                    "Sharing must find an offline guest in the name cache");
            owner.clearMessages();
            helper.assertTrue(
                    execute(owner.player(), "spawnshare SpawnNotCached") == 0
                            && owner.messageTexts().stream()
                                    .anyMatch(
                                            text ->
                                                    text.contains(
                                                            "does not remember SpawnNotCached")),
                    "An unknown name must be distinguished from an existing grant");
        }
        try (GameTestPlayer guest = GameTestPlayer.join(helper, leaver);
                GameTestPlayer stranger = GameTestPlayer.join(helper, "SpawnStranger")) {
            guest.moveTo(helper, new BlockPos(1, 1, 1));
            final Vec3 before = stranger.player().position();
            helper.assertTrue(
                    execute(stranger.player(), "spawnof SpawnAway") == 0
                            && stranger.player().position().equals(before),
                    "An offline owner's spawn must stay private");
            guest.player().fallDistance = 12;
            helper.assertTrue(
                    execute(guest.player(), "spawnof SpawnAway") == 1
                            && guest.player().blockPosition().equals(destination)
                            && guest.player().fallDistance == 0
                            && guest.player().getYRot() == 75.0F
                            && guest.player().getXRot() == 12.0F,
                    "The returning guest must reach the offline owner's saved spawn");
            helper.setBlock(new BlockPos(3, 2, 3), Blocks.STONE);
            guest.moveTo(helper, new BlockPos(1, 1, 1));
            final Vec3 start = guest.player().position();
            helper.assertTrue(
                    execute(guest.player(), "spawnof SpawnAway") == 0
                            && guest.player().position().equals(start),
                    "A blocked offline spawn must not send the guest to world spawn");
        }
        helper.succeed();
    }

    public static void playerOnlyCommandsAnswerNonPlayersThroughModFeedback(
            final GameTestHelper helper) {
        final MinecraftServer server = helper.getLevel().getServer();
        for (String command : List.of("spawn", "myspawn", "spawnshare @a")) {
            final var output = new CapturedCommandOutput();
            server.getCommands().performPrefixedCommand(output.source(server), command);
            helper.assertTrue(
                    output.text()
                            .equals("[SpawnCommands] This command can only be used by players!"),
                    "/"
                            + command
                            + " from the console must get BrainageLib's shared players-only"
                            + " message, got "
                            + output.text());
        }
        helper.succeed();
    }

    public static void commandsClickForThePlayerThroughModFeedback(final GameTestHelper helper) {
        withWorldSpawn(
                helper,
                helper.absolutePos(new BlockPos(2, 1, 2)),
                () -> {
                    try (GameTestPlayer clicked = GameTestPlayer.join(helper, "SpawnClicked")) {
                        clicked.clearMessages();
                        clicked.command("spawn");
                        final Sent sent = drain(clicked);
                        helper.assertTrue(
                                sent.messages()
                                        .equals(
                                                List.of(
                                                        "[SpawnCommands] Teleported to world spawn.")),
                                "The command must answer the player, got " + sent.messages());
                        helper.assertTrue(
                                sent.sounds().size() == 1,
                                "A player command must send one click sound, got "
                                        + sent.sounds().size());
                        final ClientboundSoundPacket click = sent.sounds().getFirst();
                        helper.assertTrue(
                                click.getSound()
                                                .value()
                                                .location()
                                                .equals(
                                                        SoundEvents.UI_BUTTON_CLICK
                                                                .value()
                                                                .location())
                                        && click.getSource() == SoundSource.UI,
                                "The click must be vanilla's UI button click, got "
                                        + click.getSound().value().location()
                                        + " on "
                                        + click.getSource());
                    }
                });
        helper.succeed();
    }

    private record Sent(List<String> messages, List<ClientboundSoundPacket> sounds) {}

    /** Everything the player's client was sent since the last drain, waiting for nothing. */
    private static Sent drain(final GameTestPlayer player) {
        final List<String> messages = new ArrayList<>();
        final List<ClientboundSoundPacket> sounds = new ArrayList<>();
        player.channel().runPendingTasks();
        player.channel().flushOutbound();
        Object outbound;
        while ((outbound = player.channel().readOutbound()) != null) {
            if (outbound
                    instanceof ClientboundSystemChatPacket(Component content, boolean overlay)) {
                if (!overlay) {
                    messages.add(content.getString());
                }
            } else if (outbound instanceof ClientboundSoundPacket sound) {
                sounds.add(sound);
            }
            ReferenceCountUtil.release(outbound);
        }
        return new Sent(messages, sounds);
    }

    // The GameTest server runs its ticks as fast as it can, measured between 20 and 7000 ticks a
    // second on the machines that ran these tests on 14 Nov 2026, so a tick budget cannot bound a
    // wait for a chunk load: the load needs wall time, and the test itself checks that instead.
    // Two minutes, because one far chunk took longer than 30 s to load while the two other tests
    // waiting on far chunks in the same batch finished.
    private static final long LOAD_TIMEOUT_NANOS = 120_000_000_000L;

    private static void assertStillLoading(final GameTestHelper helper, final long started) {
        if (System.nanoTime() - started > LOAD_TIMEOUT_NANOS) {
            helper.fail("The chunk did not load or unload within 2 min of wall time");
        }
    }

    public static void worldSpawnInAnUnloadedChunkTeleportsAfterLoadingIt(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final assertion, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnFaraway");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final BlockPos here = helper.absolutePos(new BlockPos(5, 1, 5));
        // The GameTest world is flat (WorldPresets.FLAT_ALL_DIMENSIONS, GameTestServer.java:122),
        // so the surface of a chunk far away is at the surface height here.
        final BlockPos far =
                new BlockPos(
                        here.getX() + 100_000,
                        level.getHeight(Heightmap.Types.MOTION_BLOCKING, here.getX(), here.getZ()),
                        here.getZ());
        final int farChunkX = SectionPos.blockToSectionCoord(far.getX());
        final int farChunkZ = SectionPos.blockToSectionCoord(far.getZ());
        helper.assertTrue(
                !level.hasChunk(farChunkX, farChunkZ),
                "The spawn's chunk must not be loaded before /spawn");
        final Vec3 expected = Vec3.atBottomCenterOf(far);
        withWorldSpawn(
                helper,
                far,
                () ->
                        helper.assertTrue(
                                execute(player, "spawn") == 1,
                                "A world spawn in a chunk nobody loaded must be accepted: its"
                                        + " chunk is loaded first, as vanilla's spawn search"
                                        + " does"));
        // The chunk ticket is given back once the teleport attempt is done, and a joined test
        // player never adds the ticket of its own position (its connection does not tick), so the
        // chunk being loaded again is not what this waits for: the arrival is.
        final long started = System.nanoTime();
        helper.succeedWhen(
                () -> {
                    assertStillLoading(helper, started);
                    helper.assertTrue(
                            player.position().equals(expected),
                            "The player must arrive at the world spawn: expected "
                                    + expected
                                    + ", landed on "
                                    + player.position());
                    joined.close();
                });
    }

    public static void spawnsInLavaOrOverTheVoidFailWithoutMovingThePlayer(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        try (GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnDangerous")) {
            final ServerPlayer player = joined.player();
            joined.moveTo(helper, new BlockPos(5, 1, 5));
            final Vec3 before = player.position();

            final BlockPos lava = new BlockPos(2, 1, 2);
            helper.setBlock(lava, Blocks.LAVA);
            joined.clearMessages();
            withWorldSpawn(
                    helper,
                    helper.absolutePos(lava),
                    () ->
                            helper.assertTrue(
                                    execute(player, "spawn") == 0,
                                    "A world spawn in lava must fail"));
            helper.assertTrue(
                    player.position().equals(before), "A spawn in lava must not move the player");
            assertMessage(
                    helper,
                    joined,
                    "[SpawnCommands] Could not teleport to world spawn because it is in lava."
                            + " Run the command again within 30 seconds to teleport anyway.",
                    0xFF5555);

            withWorldSpawn(
                    helper,
                    helper.absolutePos(lava),
                    () ->
                            helper.assertTrue(
                                    execute(player, "spawn") == 1 && execute(player, "spawn") == 0,
                                    "The same command again must go there anyway, once"));
            player.teleportTo(before.x(), before.y(), before.z());

            final BlockPos overVoid =
                    helper.absolutePos(new BlockPos(5, 1, 5)).offset(2_000, 0, 2_000);
            level.getChunk(
                    SectionPos.blockToSectionCoord(overVoid.getX()),
                    SectionPos.blockToSectionCoord(overVoid.getZ()));
            for (int y = level.getMinY(); y <= overVoid.getY(); y++) {
                level.setBlockAndUpdate(
                        new BlockPos(overVoid.getX(), y, overVoid.getZ()),
                        Blocks.AIR.defaultBlockState());
            }
            // A forced respawn point is where an operator's /spawnpoint puts it
            // (SetSpawnCommand.java:21, ServerPlayer.java:1121-1130).
            player.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(level.dimension(), overVoid, 0.0F, 0.0F),
                            true),
                    false);
            joined.clearMessages();
            helper.assertTrue(
                    execute(player, "myspawn") == 0, "A personal spawn over the void must fail");
            helper.assertTrue(
                    player.position().equals(before),
                    "A personal spawn over the void must not move the player");
            assertMessage(
                    helper,
                    joined,
                    "[SpawnCommands] Could not teleport to your personal spawn because it is over"
                            + " the void. Run the command again within 30 seconds to teleport anyway.",
                    0xFF5555);
            helper.assertTrue(
                    execute(player, "myspawn") == 1 && execute(player, "myspawn") == 0,
                    "The same command again must go to a personal spawn anyway, once");
        }
        helper.succeed();
    }

    private static List<String> suggestions(final ServerPlayer player, final String input) {
        return player
                .level()
                .getServer()
                .getCommands()
                .suggestionBox()
                .parse(input, new ServerPlayerSuggestionContext(player))
                .computeSuggestions()
                .join()
                .getList()
                .stream()
                .map(Suggestion::getText)
                .toList();
    }

    private static void withWorldSpawn(
            final GameTestHelper helper, final BlockPos spawn, final Runnable body) {
        final var overworld = helper.getLevel().getServer().overworld();
        final LevelData.RespawnData previous = overworld.getLevelData().getRespawnData();
        overworld.setRespawnData(
                LevelData.RespawnData.of(helper.getLevel().dimension(), spawn, 0.0F, 0.0F));
        try {
            body.run();
        } finally {
            overworld.setRespawnData(previous);
        }
    }

    private static BlockState bed(final BedPart part) {
        return Blocks.BED
                .red()
                .defaultBlockState()
                .setValue(BedBlock.FACING, Direction.SOUTH)
                .setValue(BedBlock.PART, part);
    }

    private static CommandSourceStack withServerPermissions(final ServerPlayer player) {
        return player.createCommandSourceStack()
                .withPermission(
                        player.level().getServer().createCommandSourceStack().permissions());
    }

    private static int execute(final ServerPlayer player, final String command) {
        return execute(player.createCommandSourceStack(), command);
    }

    private static int execute(final CommandSourceStack source, final String command) {
        try {
            return CommandAnswers.execute(source, command);
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Could not execute /" + command, exception);
        }
    }

    public static void everyCommandAnswersInTheSharedStyle(final GameTestHelper helper) {
        try (var owner = GameTestPlayer.join(helper, "SpawnStyle").gameMode(GameType.SPECTATOR);
                var guest =
                        GameTestPlayer.join(helper, "SpawnStyled").gameMode(GameType.SPECTATOR)) {
            guest.clearMessages();
            CommandAnswers.check(
                    owner,
                    Set.of("spawn", "myspawn", "spawnof", "spawnshare", "spawncommands"),
                    List.of(
                            "spawn",
                            "myspawn",
                            "spawnof SpawnStyled",
                            "spawnof SpawnStyle",
                            "spawnshare SpawnStyled",
                            "spawnshare revoke SpawnStyled",
                            "spawncommands",
                            "spawncommands help",
                            "spawncommands config",
                            "spawncommands config status",
                            "spawncommands config reset_fall",
                            "spawncommands config reset_fall status",
                            "spawncommands config reset_fall enable",
                            "spawncommands config reset_fall disable",
                            "spawncommands config reset_fall toggle",
                            "spawncommands config reload"));
            helper.assertTrue(guest.clicks() == 0, "Nobody else may hear the clicks");
        }
        helper.succeed();
    }

    private static void assertMessage(
            final GameTestHelper helper,
            final GameTestPlayer player,
            final String text,
            final int bodyColor) {
        final List<Component> messages = player.messages();
        helper.assertTrue(
                messages.size() == 1 && messages.getFirst().getString().equals(text),
                "Expected only \"" + text + "\", got " + player.messageTexts());
        final List<Integer> colors = new ArrayList<>();
        messages.getFirst()
                .visitWithoutResult(
                        (style, segment) -> {
                            if (!segment.isEmpty()) {
                                colors.add(style.getColor().getValue());
                            }
                            return Optional.empty();
                        },
                        Style.EMPTY);
        helper.assertTrue(
                colors.equals(List.of(0xAAAAAA, bodyColor)),
                "Expected a grey prefix and a coloured body for \"" + text + "\", got " + colors);
    }

    private static void assertAlwaysLandsOn(
            final GameTestHelper helper,
            final ServerPlayer player,
            final ServerPlayer spawnOwner,
            final Vec3 expected,
            final String command) {
        for (int attempt = 0; attempt < TELEPORTS; attempt++) {
            player.teleportTo(expected.x() + 20.0D, expected.y(), expected.z() + 20.0D);
            helper.assertTrue(
                    SpawnTeleportService.teleportToPersonalSpawn(player, spawnOwner) == 1,
                    command + " must teleport successfully");
            helper.assertTrue(
                    player.position().equals(expected),
                    command + " must land on " + expected + " but landed on " + player.position());
        }
    }

    private static void withRespawnRadius(final GameTestHelper helper, final Runnable body) {
        final MinecraftServer server = helper.getLevel().getServer();
        final int previous = server.getGameRules().get(GameRules.RESPAWN_RADIUS);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, RESPAWN_RADIUS, server);
        try {
            body.run();
        } finally {
            server.getGameRules().set(GameRules.RESPAWN_RADIUS, previous, server);
        }
    }
}
