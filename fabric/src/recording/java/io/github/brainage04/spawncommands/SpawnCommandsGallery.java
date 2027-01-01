package io.github.brainage04.spawncommands;

import io.github.brainage04.minecraftmodconventions.ClientGameTestCommands;
import io.github.brainage04.minecraftmodconventions.ClientGameTestScenes;
import io.github.brainage04.minecraftmodconventions.GalleryCamp;
import io.github.brainage04.minecraftmodconventions.GalleryKit;
import io.github.brainage04.minecraftmodconventions.GalleryView;
import io.github.brainage04.minecraftmodconventions.NaturalGallery;
import java.util.List;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.CameraType;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.phys.Vec3;

/** Takes the four store pictures of SpawnCommands. */
@SuppressWarnings("UnstableApiUsage") // Fabric marks its client GameTest API experimental
public final class SpawnCommandsGallery implements FabricClientGameTest {
    // The places are picked for the clearing-frozen-peak-ring world in gallery-worlds.json.
    private static final GalleryView SAVANNA =
            new GalleryView(-15.5D, 120.0D, -294.5D, 131.6F, 6.0F);
    private static final GalleryView CAMP = new GalleryView(-1903.5D, 94.0D, 1704.5D, 90.0F, 10.0F);
    private static final GalleryView FRIENDS_CAMP =
            new GalleryView(104.5D, 93.0D, 0.5D, 0.0F, 10.0F);
    private static final GalleryView LAVA_LAKE =
            new GalleryView(-11806.5D, 63.0D, 7705.5D, 134.25513F, 12.65327F);
    private static final Vec3 LAVA = new Vec3(-11810.5D, 62.0D, 7698.5D);

    private static final int ITEM_NAME_TICKS = 45;
    private static final int ARRIVAL_TICKS = 4;

    private NaturalGallery gallery;

    @Override
    public void runTest(final ClientGameTestContext context) {
        NaturalGallery.run(context, Difficulty.PEACEFUL, _ -> SAVANNA, this::takePictures);
    }

    private void takePictures(final NaturalGallery session) {
        this.gallery = session;
        if (this.gallery.wants("01-world-spawn")) {
            this.worldSpawn();
        }
        if (this.gallery.wants("02-personal-spawn")) {
            this.personalSpawn();
        }
        if (this.gallery.wants("03-shared-spawn")) {
            this.sharedSpawn();
        }
        if (this.gallery.wants("04-unsafe-spawn-refused")) {
            this.unsafeSpawn();
        }
    }

    private void worldSpawn() {
        final ServerPlayer first = this.join("Deluxe_Dave");
        final ServerPlayer second = this.join("156ee");
        final ServerPlayer third = this.join("GodsBoomm");
        this.gallery.onServer(
                viewer -> {
                    setWorldSpawn(viewer, SAVANNA);
                    greet(first, SAVANNA.at(4.0D, -1.6D, 0.0D), Items.IRON_SWORD);
                    greet(second, SAVANNA.at(5.0D, 1.8D, 0.0D), Items.DIAMOND_PICKAXE);
                    greet(third, SAVANNA.at(7.5D, 4.2D, 0.0D), Items.BREAD);
                });
        final GalleryView start = SAVANNA.movedTo(SAVANNA.at(0.0D, 2.0D, 1.0D));
        this.command(
                "01-world-spawn",
                start,
                SAVANNA,
                kit(Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD, 12),
                "spawn",
                "Teleported to world spawn.");
        this.gallery.dismissBots();
    }

    private void personalSpawn() {
        this.gallery.onServer(viewer -> sleepAt(viewer, CAMP, DyeColor.RED));
        this.teleport(
                "02-personal-spawn",
                CAMP,
                kit(Items.IRON_BOOTS, Items.IRON_SWORD, 21),
                "myspawn",
                "Teleported to your personal spawn.");
    }

    private void sharedSpawn() {
        final ServerPlayer friend = this.join("NineTailDemonFox");
        this.gallery.onServer(
                viewer -> {
                    sleepAt(friend, FRIENDS_CAMP, DyeColor.BLUE);
                    friendKit(Items.DIAMOND_AXE).equip(friend);
                    final Vec3 spot = FRIENDS_CAMP.at(3.0D, 1.5D, 0.0D);
                    new GalleryView(
                                    spot,
                                    GalleryView.yawTowards(spot, FRIENDS_CAMP.position()),
                                    0.0F)
                            .place(friend);
                    run(friend, "spawnshare " + viewer.getScoreboardName());
                });
        this.teleport(
                "03-shared-spawn",
                FRIENDS_CAMP,
                kit(Items.DIAMOND_BOOTS, Items.DIAMOND_SWORD, 28),
                "spawnof " + friend.getScoreboardName(),
                "Teleported to " + friend.getScoreboardName() + "'s spawn.");
        this.gallery.dismissBots();
    }

    private void unsafeSpawn() {
        this.gallery.onServer(viewer -> setWorldSpawn(viewer, LAVA_LAKE.movedTo(LAVA)));
        this.command(
                "04-unsafe-spawn-refused",
                LAVA_LAKE,
                LAVA_LAKE,
                kit(Items.IRON_BOOTS, Items.IRON_SWORD, 9),
                "spawn",
                "Could not teleport to world spawn because it is in lava.");
    }

    private static void setWorldSpawn(final ServerPlayer viewer, final GalleryView view) {
        viewer.level()
                .getServer()
                .setRespawnData(
                        respawnAt(viewer.level(), BlockPos.containing(view.position()), view));
    }

    private static void sleepAt(
            final ServerPlayer player, final GalleryView view, final DyeColor bed) {
        final ServerLevel level = player.level();
        final BlockPos pillow = GalleryCamp.build(level, view, bed);
        player.setRespawnPosition(
                new ServerPlayer.RespawnConfig(respawnAt(level, pillow, view), false), false);
    }

    private static LevelData.RespawnData respawnAt(
            final ServerLevel level, final BlockPos pos, final GalleryView view) {
        return LevelData.RespawnData.of(level.dimension(), pos, view.yaw(), view.pitch());
    }

    private static void greet(final ServerPlayer friend, final Vec3 near, final Item held) {
        final BlockPos column = BlockPos.containing(near);
        final int ground =
                ClientGameTestScenes.topY(
                        friend.level(),
                        Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                        column.getX(),
                        column.getZ());
        final Vec3 spot = new Vec3(near.x, ground, near.z);
        friendKit(held).equip(friend);
        new GalleryView(spot, GalleryView.yawTowards(spot, SAVANNA.position()), 0.0F).place(friend);
    }

    /** The viewer types the command a few steps from where it takes them. */
    private void teleport(
            final String picture,
            final GalleryView destination,
            final GalleryKit kit,
            final String command,
            final String reply) {
        final GalleryView start = destination.movedTo(destination.at(-1.0D, 2.0D, 0.0D));
        this.command(picture, start, destination, kit, command, reply);
    }

    private void command(
            final String picture,
            final GalleryView start,
            final GalleryView end,
            final GalleryKit kit,
            final String command,
            final String reply) {
        this.gallery.onServer(
                viewer -> {
                    kit.equip(viewer);
                    start.place(viewer);
                });
        this.gallery.look(start, CameraType.THIRD_PERSON_BACK);
        this.gallery.waitForHands();
        this.gallery.settle();
        this.gallery.context().waitTicks(ITEM_NAME_TICKS);
        ClientGameTestCommands.clearChat(this.gallery.context());
        ClientGameTestCommands.runCommand(this.gallery.context(), command);
        ClientGameTestCommands.awaitChat(this.gallery.context(), reply);
        this.gallery.look(end, CameraType.THIRD_PERSON_BACK);
        this.gallery.requireViewer(end);
        this.gallery.context().waitTicks(ARRIVAL_TICKS);
        this.gallery.capture(picture);
    }

    private ServerPlayer join(final String name) {
        return this.gallery.join(List.of(this.gallery.roster().friend(name))).getFirst().player();
    }

    private static void run(final ServerPlayer player, final String command) {
        player.level()
                .getServer()
                .getCommands()
                .performPrefixedCommand(player.createCommandSourceStack(), command);
    }

    private static GalleryKit kit(final ItemLike boots, final Item sword, final int level) {
        return GalleryKit.wearing(
                        Items.DIAMOND_HELMET, Items.IRON_CHESTPLATE, Items.DIAMOND_LEGGINGS, boots)
                .offhand(Items.SHIELD)
                .hotbar(
                        new ItemStack(sword),
                        new ItemStack(Items.IRON_AXE),
                        new ItemStack(Items.BOW),
                        new ItemStack(Items.DIAMOND_PICKAXE),
                        new ItemStack(Items.COOKED_BEEF, 23),
                        new ItemStack(Items.GOLDEN_APPLE, 3),
                        new ItemStack(Items.TORCH, 41),
                        new ItemStack(Items.OAK_PLANKS, 58),
                        new ItemStack(Items.WATER_BUCKET))
                .vitals(18.0F, 17, level, 0.45F, 0.0F);
    }

    private static GalleryKit friendKit(final Item held) {
        return GalleryKit.wearing(
                        Items.IRON_HELMET,
                        Items.DIAMOND_CHESTPLATE,
                        Items.IRON_LEGGINGS,
                        Items.IRON_BOOTS)
                .holding(held);
    }
}
