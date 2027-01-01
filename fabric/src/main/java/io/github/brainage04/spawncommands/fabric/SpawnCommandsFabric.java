package io.github.brainage04.spawncommands.fabric;

import io.github.brainage04.spawncommands.SpawnCommands;
import net.fabricmc.api.ModInitializer;

public final class SpawnCommandsFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        SpawnCommands.initialize();
    }
}
