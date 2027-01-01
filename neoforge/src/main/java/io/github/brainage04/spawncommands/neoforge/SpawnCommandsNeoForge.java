package io.github.brainage04.spawncommands.neoforge;

import io.github.brainage04.spawncommands.SpawnCommands;
import net.neoforged.fml.common.Mod;

@Mod(SpawnCommands.MOD_ID)
public final class SpawnCommandsNeoForge {
    public SpawnCommandsNeoForge() {
        SpawnCommands.initialize();
    }
}
