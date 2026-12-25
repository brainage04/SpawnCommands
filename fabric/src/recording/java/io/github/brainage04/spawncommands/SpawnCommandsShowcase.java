package io.github.brainage04.spawncommands;

import io.github.brainage04.brainagelib.gametest.ChatFit;
import io.github.brainage04.brainagelib.gametest.GameTestPlayer;
import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestPlayerActions;
import io.github.brainage04.minecraftmodconventions.ClientGameTestRecorder;
import io.github.brainage04.minecraftmodconventions.ClientGameTestServers;
import io.github.brainage04.minecraftmodconventions.ClientGameTestStages;
import io.github.brainage04.minecraftmodconventions.ClientGameTestWaits;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.function.BiConsumer;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestDedicatedServerContext;
import net.minecraft.ChatFormatting;
import net.minecraft.SharedConstants;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundChatCommandPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * The showcase film: one real client and a second, joined player on a dedicated server, in third
 * person.
 *
 * <p>Every place a player stands or lands on is in one chunk, so no scene loads another. Whatever a
 * scene is about, the player does on camera.
 */
@SuppressWarnings("UnstableApiUsage") // Fabric's client GameTest API is experimental
public final class SpawnCommandsShowcase {
    private static final String FRIEND = "spawnFriend";
    private static final float EAST = -90.0F;
    private static final float WEST = 90.0F;

    /** The camera stands behind the player, who looks past the target so as not to hide it. */
    private static final float ASIDE_YAW = 22.0F;

    private static final float SCENE_PITCH = 8.0F;

    // The vignette starts fully dark on joining and fades by 1% a tick (Hud.java:1057).
    private static final int VIGNETTE_FADE_TICKS = 300;
    private static final int LOAD_TIMEOUT_TICKS = 2400;
    private static final int RENDER_IDLE_TICKS = 5;

    /** The TPS on screen covers the last second, and setting up a scene can take one long tick. */
    private static final int SCENE_SETTLE_TICKS = SharedConstants.TICKS_PER_SECOND;

    private static final int COMMAND_VISIBLE_TICKS = 8;

    /** Short, because nothing else moves until the scene's last second starts (R18). */
    private static final int FRIEND_COMMAND_VISIBLE_TICKS = 4;

    private static final int STEP_GAP_TICKS = 8;

    /** The server's answer or a teleport reaches the client within these ticks. */
    private static final int RESULT_TICKS = 3;

    private static final int CABIN_SIZE = 5;
    private static final int CABIN_HEIGHT = 3;
    private static final int RESULT_TIMEOUT_TICKS = 40;

    /** A personal spawn puts the player a tenth of a block above it (ServerPlayer.java:1124). */
    private static final double ARRIVAL_DISTANCE = 0.2D;

    /** The player starts to sink at once. */
    private static final double IN_LAVA_DISTANCE = 1.0D;

    private final ClientGameTestContext context;
    private final TestDedicatedServerContext server;
    private final String playerName;
    private final int floor;
    private final Vec3 cabinSpot;
    private final Vec3 friendSpot;

    /** The bottom of a pit one block deep. */
    private final Vec3 unsafeSpot;

    /**
     * The one place of all scenes at the pit. It is in reach of the pit's wall, and over four
     * blocks from where a player arrives, because R12 judges the turn of a shorter teleport.
     */
    private final Vec3 besidePit;

    /**
     * The north wall of the pit. A player looking there uses an item on the wall while the pit is
     * open, and on the block in the pit once it is filled, so no scene has to turn.
     */
    private final Vec3 pitWall;

    private final Vec3 field;
    private final BlockPos bed;
    private final Vec3 besideBed;

    private SpawnCommandsShowcase(
            final ClientGameTestContext context,
            final TestDedicatedServerContext server,
            final String playerName,
            final int floor) {
        this.context = context;
        this.server = server;
        this.playerName = playerName;
        this.floor = floor;
        this.cabinSpot = this.at(11.5D, 2.5D);
        this.friendSpot = this.at(13.5D, 10.5D);
        this.unsafeSpot = this.at(3.5D, 6.5D).subtract(0.0D, 1.0D, 0.0D);
        this.besidePit = this.at(7.4D, 7.7D);
        this.pitWall = this.at(3.7D, 6.0D).subtract(0.0D, 0.09D, 0.0D);
        this.field = this.at(4.5D, 11.5D);
        this.bed = BlockPos.containing(this.cabinSpot);
        this.besideBed = this.at(8.8D, 3.5D);
    }

    public static void run(final ClientGameTestContext context) {
        final String playerName = context.computeOnClient(client -> client.getUser().getName());
        final Properties properties = ClientGameTestServers.flatServerProperties();
        // The friend joins first and takes a slot, so the client needs a second one.
        properties.setProperty("max-players", "2");
        final GameTestPlayer[] friend = new GameTestPlayer[1];
        final int[] floor = new int[1];
        ClientGameTestServers.withDedicatedServer(
                context,
                properties,
                "SpawnCommands recording GameTest",
                server ->
                        server.runOnServer(
                                minecraftServer -> {
                                    final ServerLevel level = minecraftServer.overworld();
                                    floor[0] =
                                            level.getHeight(Heightmap.Types.MOTION_BLOCKING, 0, 0);
                                    buildWorld(minecraftServer, floor[0]);
                                    friend[0] =
                                            GameTestPlayer.join(
                                                            level,
                                                            UUIDUtil.createOfflineProfile(FRIEND))
                                                    .gameMode(GameType.SURVIVAL);
                                }),
                server -> {
                    try {
                        ClientGameTestCommands.assertCommandTree(
                                context, "spawn", "myspawn", "spawnof", "spawnshare");
                        final List<String> help =
                                server.computeOnServer(
                                        minecraftServer ->
                                                ChatFit.answer(
                                                        minecraftServer, "spawncommands help"));
                        context.runOnClient(_ -> ChatFit.check(help));
                        new SpawnCommandsShowcase(context, server, playerName, floor[0]).film();
                    } finally {
                        server.runOnServer(minecraftServer -> friend[0].close());
                    }
                });
    }

    private static void buildWorld(final MinecraftServer server, final int floor) {
        // film-setting: the whole film is at one time of day
        server.getCommands()
                .performPrefixedCommand(
                        server.createCommandSourceStack().withSuppressedOutput(), "time set noon");
        // film-setting: the whole film is at one time of day
        server.getGameRules().set(GameRules.ADVANCE_TIME, false, server);
        server.getGameRules().set(GameRules.SPAWN_MOBS, false, server);
        server.getGameRules().set(GameRules.RESPAWN_RADIUS, 0, server);
        server.getGameRules().set(GameRules.LOCATOR_BAR, false, server);
        final ServerLevel level = server.overworld();
        buildCabin(level, new BlockPos(9, floor, -6), Blocks.OAK_LOG, Blocks.OAK_PLANKS);
        buildCabin(level, new BlockPos(17, floor, 8), Blocks.SPRUCE_LOG, Blocks.SPRUCE_PLANKS);
        level.setBlockAndUpdate(new BlockPos(3, floor - 1, 6), Blocks.AIR.defaultBlockState());
        // Marks the pit, so an arrival there is easy to recognise.
        for (BlockPos rock :
                BlockPos.betweenClosed(new BlockPos(0, floor, 5), new BlockPos(0, floor + 1, 7))) {
            level.setBlockAndUpdate(
                    rock,
                    (rock.getZ() == 6 ? Blocks.CHISELED_STONE_BRICKS : Blocks.STONE_BRICKS)
                            .defaultBlockState());
        }
    }

    /** A hut with a doorway in the middle of each side. */
    private static void buildCabin(
            final ServerLevel level, final BlockPos corner, final Block log, final Block planks) {
        final int last = CABIN_SIZE - 1;
        for (int x = 0; x < CABIN_SIZE; x++) {
            for (int z = 0; z < CABIN_SIZE; z++) {
                final boolean edgeX = x == 0 || x == last;
                final boolean edgeZ = z == 0 || z == last;
                level.setBlockAndUpdate(corner.offset(x, CABIN_HEIGHT, z), log.defaultBlockState());
                level.setBlockAndUpdate(corner.offset(x, -1, z), planks.defaultBlockState());
                for (int y = 0; y < CABIN_HEIGHT; y++) {
                    final boolean doorway = y < 2 && (x == last / 2 || z == last / 2);
                    if (edgeX && edgeZ) {
                        level.setBlockAndUpdate(corner.offset(x, y, z), log.defaultBlockState());
                    } else if ((edgeX || edgeZ) && !doorway) {
                        level.setBlockAndUpdate(corner.offset(x, y, z), planks.defaultBlockState());
                    }
                }
            }
        }
        level.setBlockAndUpdate(
                corner.offset(last / 2, CABIN_HEIGHT - 1, last / 2),
                Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
    }

    private void film() {
        ClientGameTestStages.allowSettingForTake(
                this.context,
                "cameraType",
                "The player in third person, and what they do by hand in first person");
        this.context.runOnClient(
                client -> client.options.setCameraType(CameraType.THIRD_PERSON_BACK));
        this.context.waitTicks(VIGNETTE_FADE_TICKS);
        // The client draws a section when it first comes into view, which no scene may wait for. It
        // drops the far row when the camera crosses into the next chunk, so this turn and
        // every scene keep the camera, four blocks behind the player, inside one chunk.
        for (Direction direction : Direction.Plane.HORIZONTAL) {
            this.onPlayers(
                    (player, friend) ->
                            place(player, this.at(8.0D, 8.0D), direction.toYRot(), 0.0F));
            this.context.waitTicks(SCENE_SETTLE_TICKS);
            ClientGameTestWaits.waitForWholeView(
                    this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        }
        this.onPlayers(
                (player, friend) -> {
                    placeBed(player.level(), this.bed);
                    setSpawn(friend, BlockPos.containing(this.friendSpot), true);
                    player.level()
                            .getServer()
                            .setRespawnData(
                                    LevelData.RespawnData.of(
                                            Level.OVERWORLD,
                                            BlockPos.containing(this.unsafeSpot),
                                            WEST,
                                            SCENE_PITCH));
                });
        this.filmWorldSpawn();
        this.filmPersonalSpawn();
        this.checkOwnSpawnOf();
        this.filmSharing();
        this.filmBrokenBed();
        this.context.runOnClient(client -> client.options.setCameraType(CameraType.FIRST_PERSON));
    }

    private void filmWorldSpawn() {
        this.closeUp(
                "lava",
                "World spawn in lava",
                "With lava in the world spawn, you stay put",
                null,
                new ItemStack(Items.LAVA_BUCKET),
                this.besidePit,
                this.pitWall,
                () -> {
                    this.fillPit(Blocks.LAVA);
                    this.type(
                            "spawn",
                            "Could not teleport to world spawn because it is in lava. Run the command again within");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.besidePit, ARRIVAL_DISTANCE));
                });
        this.closeUp(
                "anyway",
                "Go anyway",
                "The same command again takes you there anyway",
                null,
                new ItemStack(Items.BUCKET),
                this.besidePit,
                this.pitWall,
                () -> {
                    this.type("spawn", "Teleported to world spawn.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.unsafeSpot, IN_LAVA_DISTANCE));
                });
        final BlockPos above = BlockPos.containing(this.unsafeSpot).above();
        this.closeUp(
                "blocked",
                "World spawn filled in",
                "Blocks fill the spot, so you stay where you are",
                null,
                new ItemStack(Items.COBBLESTONE, 2),
                this.besidePit,
                this.pitWall,
                () -> {
                    this.fillPit(Blocks.COBBLESTONE);
                    ClientGameTestPlayerActions.requireLookingAtBlock(this.context, above.below());
                    ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
                    this.context.waitFor(
                            client -> client.level.getBlockState(above).is(Blocks.COBBLESTONE),
                            RESULT_TIMEOUT_TICKS);
                    this.type(
                            "spawn", "Could not teleport to world spawn because it is obstructed.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.besidePit, ARRIVAL_DISTANCE));
                });
        this.closeUp(
                "spawn",
                "World spawn",
                "With the spot cleared, /spawn takes you there",
                null,
                new ItemStack(Items.IRON_PICKAXE),
                this.besidePit,
                this.pitWall,
                () -> {
                    ClientGameTestPlayerActions.mine(this.context, above);
                    this.type("spawn", "Teleported to world spawn.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(
                                            player,
                                            Vec3.atBottomCenterOf(above),
                                            ARRIVAL_DISTANCE));
                });
    }

    private void filmPersonalSpawn() {
        this.scene(
                "nospawn",
                "No spawn of your own",
                "You have not slept in a bed yet",
                "In the open, away from the bed that the next scene goes to",
                (player, friend) -> {
                    look(player, this.field, this.unsafeSpot);
                    place(friend, this.at(14.5D, 14.5D), WEST, 0.0F);
                },
                () -> {
                    this.type("myspawn", "You do not have a personal spawn point.");
                    this.onPlayers(
                            (player, friend) -> assertNear(player, this.field, ARRIVAL_DISTANCE));
                });
        this.scene(
                "myspawn",
                "Back to your bed",
                "/myspawn puts you beside the bed you slept in",
                null,
                (player, friend) -> {
                    // Off camera: what the game answers to a bed by day is too long for the film.
                    setSpawn(player, this.bed, false);
                    look(player, this.field, this.unsafeSpot);
                    place(friend, this.at(14.5D, 14.5D), WEST, 0.0F);
                },
                () -> {
                    this.type("myspawn", "Teleported to your personal spawn.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.standUpSpot(player), ARRIVAL_DISTANCE));
                });
    }

    /** Where the game puts a player beside the bed. */
    private Vec3 standUpSpot(final ServerPlayer player) {
        return BedBlock.findStandUpPosition(
                        EntityTypes.PLAYER, player.level(), this.bed, Direction.NORTH, EAST)
                .orElseThrow(() -> new AssertionError("The bed has no free side"));
    }

    /** Off camera: a player reaches their own spawn with /spawnof without sharing it. */
    private void checkOwnSpawnOf() {
        this.onPlayers((player, friend) -> look(player, this.field, this.unsafeSpot));
        this.context.waitTicks(SCENE_SETTLE_TICKS);
        ClientGameTestCommands.runCommand(this.context, "spawnof " + this.playerName);
        this.context.waitTicks(RESULT_TICKS);
        this.onPlayers(
                (player, friend) -> assertNear(player, this.standUpSpot(player), ARRIVAL_DISTANCE));
    }

    private void filmSharing() {
        this.scene(
                "notshared",
                "Spawn not shared",
                FRIEND + " has not shared their spawn with you",
                "The view shows the friend's spawn",
                (player, friend) -> {
                    look(player, this.at(5.5D, 12.5D), this.friendSpot);
                    place(friend, this.at(13.5D, 7.5D), WEST, 0.0F);
                },
                () -> {
                    this.type(
                            "spawnof " + FRIEND, FRIEND + " has not shared their spawn with you.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.at(5.5D, 12.5D), ARRIVAL_DISTANCE));
                });
        this.scene(
                "spawnof",
                "Visit a shared spawn",
                FRIEND + " shares it, and /spawnof takes you there",
                null,
                (player, friend) -> {
                    look(player, this.at(5.5D, 12.5D), this.friendSpot);
                    place(friend, this.at(13.5D, 7.5D), WEST, 0.0F);
                },
                () -> {
                    this.friendRuns("spawnshare " + this.playerName);
                    this.type("spawnof " + FRIEND, "Teleported to ");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.friendSpot, ARRIVAL_DISTANCE));
                });
        this.scene(
                "share",
                "Share your spawn",
                FRIEND + " can now visit your bed with /spawnof",
                "The view shows the player's own bed, which the friend visits",
                (player, friend) -> {
                    look(player, this.at(5.5D, 8.5D), this.cabinSpot);
                    place(friend, this.at(12.5D, 8.5D), WEST, 0.0F);
                },
                () -> {
                    this.type("spawnshare " + FRIEND, "Shared your spawn with 1 player.");
                    this.friendRuns("spawnof " + this.playerName);
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(friend, this.standUpSpot(player), ARRIVAL_DISTANCE));
                });
        this.scene(
                "revoke",
                "Take access away",
                "/spawnshare revoke closes your spawn to them",
                null,
                (player, friend) -> {
                    look(player, this.at(5.5D, 8.5D), this.cabinSpot);
                    place(friend, this.at(12.5D, 8.5D), WEST, 0.0F);
                },
                () -> {
                    this.type("spawnshare revoke " + FRIEND, "Revoked spawn access for 1 player.");
                    this.friendRuns("spawnof " + this.playerName);
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(friend, this.at(12.5D, 8.5D), ARRIVAL_DISTANCE));
                });
    }

    /** The last scene, because no bed is left after it. */
    private void filmBrokenBed() {
        this.closeUp(
                "bedgone",
                "Bed gone",
                "Without your bed, /myspawn leaves you there",
                "The bed is broken from beside it",
                ItemStack.EMPTY,
                this.besideBed,
                this.bedAim(),
                () -> {
                    ClientGameTestPlayerActions.mine(this.context, this.bed.south());
                    this.type("myspawn", "Your personal spawn point is missing or obstructed.");
                    this.onPlayers(
                            (player, friend) ->
                                    assertNear(player, this.besideBed, ARRIVAL_DISTANCE));
                });
    }

    private Vec3 bedAim() {
        return Vec3.atBottomCenterOf(this.bed.south()).add(0.0D, 0.4D, 0.0D);
    }

    private static void setSpawn(
            final ServerPlayer player, final BlockPos position, final boolean forced) {
        player.setRespawnPosition(
                new ServerPlayer.RespawnConfig(
                        LevelData.RespawnData.of(
                                player.level().dimension(), position, EAST, SCENE_PITCH),
                        forced),
                false);
    }

    private static void placeBed(final ServerLevel level, final BlockPos head) {
        final BlockState bed =
                Blocks.BED
                        .pick(DyeColor.RED)
                        .defaultBlockState()
                        .setValue(BedBlock.FACING, Direction.NORTH);
        level.setBlockAndUpdate(head, bed.setValue(BedBlock.PART, BedPart.HEAD));
        level.setBlockAndUpdate(head.south(), bed.setValue(BedBlock.PART, BedPart.FOOT));
    }

    private void scene(
            final String name,
            final String title,
            final String subtitle,
            final @Nullable String whyElsewhere,
            final BiConsumer<ServerPlayer, ServerPlayer> setup,
            final Runnable play) {
        this.scene(
                CameraType.THIRD_PERSON_BACK,
                name,
                title,
                subtitle,
                whyElsewhere,
                setup,
                () -> {},
                play);
    }

    /**
     * One scene: puts everything in place off camera, then films {@code play} as one stage.
     *
     * @param whyElsewhere why the scene starts at another place or view than the one before it, or
     *     null when it starts at the same
     */
    private void scene(
            final CameraType camera,
            final String name,
            final String title,
            final String subtitle,
            final @Nullable String whyElsewhere,
            final BiConsumer<ServerPlayer, ServerPlayer> setup,
            final Runnable aim,
            final Runnable play) {
        this.onPlayers(
                (player, friend) -> {
                    player.clearFire();
                    player.setHealth(player.getMaxHealth());
                    player.getInventory().clearContent();
                    setup.accept(player, friend);
                });
        this.context.runOnClient(client -> client.options.setCameraType(camera));
        this.context.waitTicks(SCENE_SETTLE_TICKS);
        aim.run();
        ClientGameTestWaits.waitForWholeView(this.context, RENDER_IDLE_TICKS, LOAD_TIMEOUT_TICKS);
        ClientGameTestCommands.clearChat(this.context);

        final String id = "spawncommands." + name;
        ClientGameTestStages.markStage(id);
        if (whyElsewhere != null) {
            ClientGameTestStages.allowNewStart(this.context, whyElsewhere);
        }
        ClientGameTestRecorder.showStep(this.context, id, title, subtitle);
        play.run();
        ClientGameTestStages.endStage(this.context, id);
    }

    /**
     * A scene in first person beside the pit or the bed, for what the player does by hand there.
     */
    private void closeUp(
            final String name,
            final String title,
            final String subtitle,
            final @Nullable String whyElsewhere,
            final ItemStack held,
            final Vec3 stand,
            final Vec3 aim,
            final Runnable play) {
        this.scene(
                CameraType.FIRST_PERSON,
                name,
                title,
                subtitle,
                whyElsewhere,
                (player, friend) -> {
                    player.getInventory().setItem(player.getInventory().getSelectedSlot(), held);
                    place(player, stand, WEST, SCENE_PITCH);
                    place(friend, this.at(14.5D, 14.5D), WEST, 0.0F);
                },
                () -> ClientGameTestPlayerActions.lookAt(this.context, aim),
                play);
    }

    /** Uses the held item on the pit's wall, which puts lava or a block in the pit. */
    private void fillPit(final Block expected) {
        final BlockPos pit = BlockPos.containing(this.unsafeSpot);
        ClientGameTestPlayerActions.requireLookingAtBlock(this.context, pit.north());
        ClientGameTestPlayerActions.click(this.context, options -> options.keyUse);
        this.context.waitFor(
                client -> client.level.getBlockState(pit).is(expected), RESULT_TIMEOUT_TICKS);
    }

    private void rest(final int ticks) {
        ClientGameTestStages.hold(this.context, ticks);
    }

    /** Types a command and fails unless the chat then holds {@code answer}. */
    private void type(final String command, final String answer) {
        ClientGameTestStages.hold(
                () ->
                        ClientGameTestCommands.typeCommand(
                                this.context, command, COMMAND_VISIBLE_TICKS));
        this.context.waitTicks(RESULT_TICKS);
        final List<String> chat = ClientGameTestCommands.chatLines(this.context);
        check(
                chat.stream().anyMatch(line -> line.contains(answer)),
                "/" + command + " must answer \"" + answer + "\", but the chat is " + chat);
    }

    /** The friend runs a command, which the player sees in the chat. */
    private void friendRuns(final String command) {
        this.rest(STEP_GAP_TICKS);
        this.onPlayers(
                (player, friend) ->
                        player.sendSystemMessage(
                                Component.literal("<")
                                        .append(
                                                Component.literal(FRIEND)
                                                        .withStyle(ChatFormatting.GOLD))
                                        .append("> /" + command)));
        this.rest(FRIEND_COMMAND_VISIBLE_TICKS);
        this.onPlayers(
                (player, friend) ->
                        friend.connection.handleChatCommand(
                                new ServerboundChatCommandPacket(command)));
        this.context.waitTicks(RESULT_TICKS);
    }

    private void onPlayers(final BiConsumer<ServerPlayer, ServerPlayer> action) {
        this.server.runOnServer(
                minecraftServer ->
                        action.accept(
                                player(minecraftServer, this.playerName),
                                player(minecraftServer, FRIEND)));
    }

    private Vec3 at(final double x, final double z) {
        return new Vec3(x, this.floor, z);
    }

    private static void place(
            final ServerPlayer player, final Vec3 position, final float yaw, final float pitch) {
        player.teleportTo(
                player.level(), position.x, position.y, position.z, Set.of(), yaw, pitch, true);
        player.setYHeadRot(yaw);
        player.setDeltaMovement(Vec3.ZERO);
    }

    /**
     * Places a player looking just past {@code target}, which the camera then shows beside them.
     */
    private static void look(final ServerPlayer player, final Vec3 position, final Vec3 target) {
        final Vec3 towards = target.subtract(position);
        final float yaw = (float) Math.toDegrees(Math.atan2(towards.z, towards.x)) - 90.0F;
        place(player, position, yaw + ASIDE_YAW, SCENE_PITCH);
    }

    private static void assertNear(
            final ServerPlayer player, final Vec3 spot, final double distance) {
        check(
                player.position().distanceTo(spot) <= distance,
                player.getScoreboardName()
                        + " must be at "
                        + spot
                        + ", is at "
                        + player.position());
    }

    private static ServerPlayer player(final MinecraftServer server, final String name) {
        final ServerPlayer player = server.getPlayerList().getPlayerByName(name);
        check(player != null, "Expected " + name + " to remain connected.");
        return player;
    }

    private static void check(final boolean condition, final String failure) {
        if (!condition) {
            throw new AssertionError(failure);
        }
    }
}
