package io.github.brainage04.spawncommands;

import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import io.github.brainage04.brainagelib.command.ConfigCommand;
import io.github.brainage04.brainagelib.storage.ConfigFile;
import java.nio.file.Path;
import net.minecraft.commands.CommandSourceStack;

final class SpawnCommandsConfig {
    private static final String RESET_FALL_KEY = "reset_fall";
    private static ConfigFile<Settings> file;

    private SpawnCommandsConfig() {}

    static boolean resetFall() {
        return file.value().resetFall;
    }

    static void load(final Path configDirectory) {
        file =
                ConfigFile.builder(
                                configDirectory.resolve("spawncommands.json"),
                                new GsonBuilder().setPrettyPrinting().create(),
                                Settings.class,
                                new Settings(true))
                        .decoder(
                                root ->
                                        new Settings(
                                                ConfigFile.readBoolean(root, RESET_FALL_KEY, true)))
                        .description("SpawnCommands configuration")
                        .logger(SpawnCommands.LOGGER)
                        .build();
        file.loadOrCreate();
    }

    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return ConfigCommand.create(
                        SpawnCommands.FEEDBACK, SpawnCommands.MOD_ID, SpawnCommands.class, file)
                .toggle(
                        RESET_FALL_KEY,
                        SpawnCommandsConfig::resetFall,
                        enabled -> file.value().resetFall = enabled)
                .node();
    }

    private static final class Settings {
        @SerializedName(RESET_FALL_KEY)
        private volatile boolean resetFall;

        private Settings(final boolean resetFall) {
            this.resetFall = resetFall;
        }
    }
}
