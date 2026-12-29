package io.github.brainage04.spawncommands;

import io.github.brainage04.brainagelib.feedback.ModFeedback;
import io.github.brainage04.brainagelib.help.ServerModHelpEntry;
import io.github.brainage04.brainagelib.help.ServerModHelpRegistry;
import io.github.brainage04.brainagelib.platform.IServerPlatform;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SpawnCommands {
    public static final String MOD_ID = "spawncommands";
    public static final String MOD_NAME = "SpawnCommands";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_NAME);
    public static final ModFeedback FEEDBACK = ModFeedback.create(MOD_NAME);

    private SpawnCommands() {}

    public static void initialize() {
        final IServerPlatform platform = IServerPlatform.get();
        SpawnCommandsConfig.load(platform.configDirectory());
        platform.onRegisterCommands(
                (dispatcher, context, selection) -> SpawnCommandRegistration.register(dispatcher));
        ServerModHelpRegistry.register(
                new ServerModHelpEntry(
                        MOD_ID,
                        MOD_NAME,
                        "Adds world, personal, and shared player spawn commands.",
                        "/spawncommands help",
                        "/spawncommands config"));
        LOGGER.info("{} initialized.", MOD_NAME);
    }

    public static Identifier of(final String path) {
        return Identifier.fromNamespaceAndPath(MOD_ID, path);
    }
}
