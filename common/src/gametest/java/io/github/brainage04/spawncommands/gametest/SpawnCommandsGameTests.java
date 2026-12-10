package io.github.brainage04.spawncommands.gametest;

import com.mojang.authlib.GameProfile;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.Suggestion;
import io.github.brainage04.brainagelib.gametest.CapturedCommandOutput;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.spawncommands.SpawnAccessData;
import io.github.brainage04.spawncommands.SpawnCommands;
import io.github.brainage04.spawncommands.SpawnTeleportService;
import io.netty.util.ReferenceCountUtil;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundSystemChatPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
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

    public static void allSpawnCommandsAreRegistered(final GameTestHelper helper) {
        final var root = helper.getLevel().getServer().getCommands().getDispatcher().getRoot();
        for (String command : List.of("spawn", "myspawn", "spawnof", "spawnshare")) {
            helper.assertTrue(
                    root.getChild(command) != null, "/" + command + " must be registered");
        }
        helper.succeed();
    }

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

    public static void spawnSharingIsPerOwnerAndEnablesGuestTeleport(final GameTestHelper helper) {
        try (GameTestPlayer ownerPlayer = GameTestPlayer.mock(helper);
                GameTestPlayer guestPlayer = GameTestPlayer.mock(helper)) {
            final ServerPlayer owner = ownerPlayer.player();
            final ServerPlayer guest = guestPlayer.player();
            helper.assertTrue(
                    !owner.getUUID().equals(guest.getUUID()),
                    "Mock players must have distinct identities");
            final var level = helper.getLevel();
            final BlockPos ownerSpawn = helper.absolutePos(new BlockPos(3, 2, 3));
            owner.setRespawnPosition(
                    new ServerPlayer.RespawnConfig(
                            LevelData.RespawnData.of(level.dimension(), ownerSpawn, 90.0F, 0.0F),
                            true),
                    false);

            final SpawnAccessData access = SpawnAccessData.get(level.getServer());
            access.revoke(owner.getUUID(), List.of(guest.getUUID()));
            helper.assertTrue(
                    !access.allows(owner.getUUID(), guest.getUUID()),
                    "Guests must not inherit global spawn access");
            access.grant(owner.getUUID(), List.of(guest.getUUID()));
            helper.assertTrue(
                    access.allows(owner.getUUID(), guest.getUUID()),
                    "/spawnshare must grant only the owner's access entry");
            final Vec3 expected =
                    new Vec3(
                            ownerSpawn.getX() + 0.5D,
                            ownerSpawn.getY() + 0.1D,
                            ownerSpawn.getZ() + 0.5D);
            withRespawnRadius(
                    helper, () -> assertAlwaysLandsOn(helper, guest, owner, expected, "/spawnof"));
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
        final SpawnAccessData access = SpawnAccessData.get(server);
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
                var guest =
                        GameTestPlayer.join(helper, "SpawnGuest").gameMode(GameType.SPECTATOR)) {
            final var ownerSource = withServerPermissions(owner.player());
            final String guestSelector = "@a[name=" + guest.player().getScoreboardName() + "]";
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare " + guestSelector) == 1,
                    "Sharing must return the number of players granted");
            assertMessage(
                    helper, owner, "[SpawnCommands] Shared your spawn with 1 player(s).", 0x55FF55);
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare " + guestSelector) == 0,
                    "Repeated sharing must return 0");
            assertMessage(
                    helper, owner, "[SpawnCommands] Shared your spawn with 0 player(s).", 0xFFFF55);
            owner.clearMessages();
            helper.assertTrue(
                    execute(ownerSource, "spawnshare revoke " + guestSelector) == 1,
                    "Revoking must return the number of players revoked");
            assertMessage(
                    helper,
                    owner,
                    "[SpawnCommands] Revoked spawn access for 1 player(s).",
                    0x55FF55);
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
                    owner.received("[SpawnCommands] /spawn - teleport to the world spawn"),
                    "/spawncommands help must list the commands, got " + owner.messageTexts());
        }
        helper.assertTrue(
                ServerModHelpRegistry.entries().stream()
                        .anyMatch(
                                entry ->
                                        entry.modId().equals(SpawnCommands.MOD_ID)
                                                && entry.helpCommand().equals("/spawncommands help")
                                                && entry.adminConfigCommand() == null),
                "SpawnCommands must be registered in /servermods");
        final var output = new CapturedCommandOutput();
        helper.getLevel()
                .getServer()
                .getCommands()
                .performPrefixedCommand(output.source(helper.getLevel().getServer()), "servermods");
        helper.assertTrue(
                output.text()
                        .contains(
                                "SpawnCommands: Adds world, personal, and shared player spawn"
                                        + " commands. /spawncommands help"),
                "/servermods must list SpawnCommands, got " + output.text());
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
                    "[SpawnCommands] Could not teleport to world spawn because it is obstructed.",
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

    public static void worldSpawnOverAFenceOrWallLandsOnItsTop(final GameTestHelper helper) {
        final List<Block> blocks = List.of(Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            for (int i = 0; i < blocks.size(); i++) {
                final BlockPos block = new BlockPos(1 + 2 * i, 1, 1);
                helper.setBlock(block, blocks.get(i));
                // /setworldspawn while standing on the fence stores the block above it
                // (SetWorldSpawnCommand.java:21).
                final BlockPos spawn = helper.absolutePos(block.above());
                final Vec3 expected = Vec3.upFromBottomCenterOf(spawn, 0.5D);
                final String landed = blocks.get(i).toString();
                withWorldSpawn(
                        helper,
                        spawn,
                        () -> {
                            player.teleportTo(expected.x() + 20.0D, expected.y(), expected.z());
                            helper.assertTrue(
                                    execute(player, "spawn") == 1,
                                    "/spawn must work over " + landed);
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

    public static void worldSpawnInPowderSnowIsJudgedWhereItIs(final GameTestHelper helper) {
        final BlockPos block = new BlockPos(2, 2, 2);
        helper.setBlock(block.below(), Blocks.STONE);
        helper.setBlock(block, Blocks.POWDER_SNOW);
        final BlockPos spawn = helper.absolutePos(block);
        final Vec3 expected = Vec3.atBottomCenterOf(spawn);
        try (GameTestPlayer mock = GameTestPlayer.mock(helper)) {
            final ServerPlayer player = mock.player();
            player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.LEATHER_BOOTS));
            // From above, powder snow is solid to a player in leather boots where they stand
            // now, but not at the spawn.
            player.teleportTo(expected.x() + 20.0D, expected.y() + 10.0D, expected.z());
            withWorldSpawn(
                    helper,
                    spawn,
                    () -> {
                        helper.assertTrue(
                                execute(player, "spawn") == 1,
                                "/spawn into powder snow must work from above it");
                        helper.assertTrue(
                                player.position().equals(expected),
                                "/spawn must land in the powder snow: expected "
                                        + expected
                                        + ", landed on "
                                        + player.position());
                    });
        }
        helper.succeed();
    }

    public static void ownersRevokeGuestsWhoAreOffline(final GameTestHelper helper) {
        final GameProfile leaver = new GameProfile(UUID.randomUUID(), "SpawnLeaver");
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

    public static void vanillaTpLeavesTheDestinationChunkUnloaded(final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        try (GameTestPlayer vanilla = GameTestPlayer.join(helper, "SpawnVanilla")) {
            final ServerPlayer moved = vanilla.player();
            vanilla.moveTo(helper, new BlockPos(3, 1, 3));
            final BlockPos other =
                    helper.absolutePos(new BlockPos(3, 1, 3)).offset(100_000, 0, 20_000);
            final int otherChunkX = SectionPos.blockToSectionCoord(other.getX());
            final int otherChunkZ = SectionPos.blockToSectionCoord(other.getZ());
            helper.assertTrue(
                    !level.hasChunk(otherChunkX, otherChunkZ),
                    "The /tp destination's chunk must not be loaded before /tp");
            final Vec3 teleported = Vec3.atBottomCenterOf(other);
            // Vec3Argument does not take the exponent notation Double.toString uses past 10^7.
            execute(
                    withServerPermissions(moved),
                    String.format(
                            Locale.ROOT,
                            "tp %s %.1f %.1f %.1f",
                            moved.getScoreboardName(),
                            teleported.x(),
                            teleported.y(),
                            teleported.z()));
            helper.assertTrue(
                    moved.position().equals(teleported),
                    "Vanilla /tp must move the player to the unloaded chunk: expected "
                            + teleported
                            + ", landed on "
                            + moved.position());
            helper.assertTrue(
                    !level.hasChunk(otherChunkX, otherChunkZ),
                    "Vanilla /tp must not load the destination chunk either: it moves the player"
                            + " and lets the player's own chunk ticket load the chunk");
        }
        helper.succeed();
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

    public static void aWorldSpawnInsideTheGroundOfAnUnloadedChunkStillFails(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final assertion, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnBuriedFaraway");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final BlockPos buried =
                helper.absolutePos(new BlockPos(5, 1, 5))
                        .offset(100_000, 0, 192_000)
                        .atY(level.getMinY());
        final int chunkX = SectionPos.blockToSectionCoord(buried.getX());
        final int chunkZ = SectionPos.blockToSectionCoord(buried.getZ());
        helper.assertTrue(
                !level.hasChunk(chunkX, chunkZ),
                "The buried spawn's chunk must not be loaded before /spawn");
        final Vec3 before = player.position();
        joined.clearMessages();
        withWorldSpawn(
                helper,
                buried,
                () ->
                        helper.assertTrue(
                                execute(player, "spawn") == 1,
                                "A world spawn in a chunk nobody loaded is accepted while its"
                                        + " chunk loads"));
        final long started = System.nanoTime();
        helper.succeedWhen(
                () -> {
                    assertStillLoading(helper, started);
                    helper.assertTrue(
                            joined.received(
                                    "[SpawnCommands] Could not teleport to world spawn because it"
                                            + " is obstructed."),
                            "A world spawn inside the ground of a chunk nobody loaded must fail"
                                    + " once the chunk is loaded, got "
                                    + joined.messageTexts());
                    helper.assertTrue(
                            player.position().equals(before),
                            "A world spawn in an unloaded chunk must not move the player");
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
                    "[SpawnCommands] Could not teleport to world spawn because it is in lava.",
                    0xFF5555);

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
                            + " the void.",
                    0xFF5555);
        }
        helper.succeed();
    }

    public static void aSecondSpawnRequestWhileTheChunkLoadsWaitsForTheLoadToo(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final assertion, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnTwice");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final BlockPos here = helper.absolutePos(new BlockPos(5, 1, 5));
        final BlockPos far =
                new BlockPos(
                        here.getX() + 100_000,
                        level.getHeight(Heightmap.Types.MOTION_BLOCKING, here.getX(), here.getZ()),
                        here.getZ() + 48_000);
        final int chunkX = SectionPos.blockToSectionCoord(far.getX());
        final int chunkZ = SectionPos.blockToSectionCoord(far.getZ());
        helper.assertTrue(
                !level.hasChunk(chunkX, chunkZ),
                "The spawn's chunk must not be loaded before /spawn");
        final Vec3 expected = Vec3.atBottomCenterOf(far);
        final Vec3 before = player.position();
        joined.clearMessages();
        withWorldSpawn(
                helper,
                far,
                () -> {
                    helper.assertTrue(
                            execute(player, "spawn") == 1,
                            "A world spawn in a chunk nobody loaded must be accepted while its"
                                    + " chunk loads");
                    helper.assertTrue(
                            execute(player, "spawn") == 1,
                            "A repeated /spawn while the chunk loads must be accepted too");
                });
        helper.assertTrue(
                level.getChunkSource().getChunkNow(chunkX, chunkZ) == null,
                "A repeated /spawn while the chunk loads must wait for the load as well, not load"
                        + " the chunk on the server thread");
        helper.assertTrue(
                player.position().equals(before),
                "Neither /spawn may move the player before the chunk has loaded");
        helper.assertTrue(
                joined.messageTexts()
                        .equals(
                                List.of(
                                        "[SpawnCommands] Loading world spawn...",
                                        "[SpawnCommands] Loading world spawn...")),
                "Each /spawn must say once that the world spawn is loading, got "
                        + joined.messageTexts());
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
                    helper.assertTrue(
                            joined.received("[SpawnCommands] Teleported to world spawn."),
                            "The arrival must be reported, got " + joined.messageTexts());
                    joined.close();
                });
    }

    public static void aWorldSpawnInLavaInAnUnloadedChunkFailsOnceTheChunkLoads(
            final GameTestHelper helper) {
        final ServerLevel level = helper.getLevel();
        // Closed inside the final step, which runs after this method has returned.
        final GameTestPlayer joined = GameTestPlayer.join(helper, "SpawnLavaFar");
        final ServerPlayer player = joined.player();
        joined.moveTo(helper, new BlockPos(5, 1, 5));
        final BlockPos here = helper.absolutePos(new BlockPos(5, 1, 5));
        final BlockPos lava =
                new BlockPos(
                        here.getX() + 100_000,
                        level.getHeight(Heightmap.Types.MOTION_BLOCKING, here.getX(), here.getZ()),
                        here.getZ() + 96_000);
        final int chunkX = SectionPos.blockToSectionCoord(lava.getX());
        final int chunkZ = SectionPos.blockToSectionCoord(lava.getZ());
        helper.assertTrue(
                !level.hasChunk(chunkX, chunkZ),
                "The spawn's chunk must not be loaded before /spawn");
        // Placing the lava loads the chunk, so the steps below wait for it to unload before
        // /spawn.
        level.setBlock(lava, Blocks.LAVA.defaultBlockState(), Block.UPDATE_CLIENTS);
        final Vec3 before = player.position();
        final long started = System.nanoTime();
        helper.startSequence()
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    level.getChunkSource().getChunkNow(chunkX, chunkZ) == null,
                                    "The spawn's chunk must unload before /spawn");
                        })
                .thenExecute(
                        () -> {
                            joined.clearMessages();
                            withWorldSpawn(
                                    helper,
                                    lava,
                                    () ->
                                            helper.assertTrue(
                                                    execute(player, "spawn") == 1,
                                                    "A world spawn in a chunk nobody loaded must"
                                                            + " be accepted while its chunk"
                                                            + " loads"));
                        })
                .thenWaitUntil(
                        () -> {
                            assertStillLoading(helper, started);
                            helper.assertTrue(
                                    joined.received(
                                            "[SpawnCommands] Could not teleport to world spawn"
                                                    + " because it is in lava."),
                                    "A world spawn in lava in a chunk nobody loaded must fail"
                                            + " once the chunk is loaded, got "
                                            + joined.messageTexts());
                            helper.assertTrue(
                                    player.position().equals(before),
                                    "A world spawn in lava must not move the player");
                        })
                .thenExecute(joined::close)
                .thenSucceed();
    }

    private static List<String> suggestions(final ServerPlayer player, final String input) {
        final var dispatcher = player.level().getServer().getCommands().getDispatcher();
        final var parse = dispatcher.parse(input, player.createCommandSourceStack());
        return dispatcher.getCompletionSuggestions(parse).join().getList().stream()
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
            return source.getServer().getCommands().getDispatcher().execute(command, source);
        } catch (CommandSyntaxException exception) {
            throw new AssertionError("Could not execute /" + command, exception);
        }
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
                .visit(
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
