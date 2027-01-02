package io.github.brainage04.spawncommands.forge;

import io.github.brainage04.spawncommands.SpawnCommands;
import net.minecraftforge.fml.common.Mod;

@Mod(SpawnCommands.MOD_ID)
public final class SpawnCommandsForge {
    public SpawnCommandsForge() {
        SpawnCommands.initialize();
    }
}
