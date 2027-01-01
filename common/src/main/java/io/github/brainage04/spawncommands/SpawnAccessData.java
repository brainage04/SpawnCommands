package io.github.brainage04.spawncommands;

import com.mojang.serialization.Codec;
import io.github.brainage04.brainagelib.access.OwnerAccessList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

public final class SpawnAccessData extends SavedData {
    private static final Codec<Set<UUID>> GUESTS_CODEC =
            UUIDUtil.STRING_CODEC.listOf().xmap(Set::copyOf, List::copyOf);
    private static final Codec<SpawnAccessData> CODEC =
            Codec.unboundedMap(UUIDUtil.STRING_CODEC, GUESTS_CODEC)
                    .optionalFieldOf("shares", Map.of())
                    .codec()
                    .xmap(SpawnAccessData::new, data -> data.access.snapshot());

    public static final SavedDataType<SpawnAccessData> TYPE =
            new SavedDataType<>(
                    SpawnCommands.of("spawn_access"),
                    SpawnAccessData::new,
                    CODEC,
                    DataFixTypes.SAVED_DATA_MAP_DATA);

    private final OwnerAccessList<UUID> access = OwnerAccessList.byOwner(this::setDirty);

    public SpawnAccessData() {}

    private SpawnAccessData(final Map<UUID, Set<UUID>> shares) {
        this.access.load(shares);
    }

    public static OwnerAccessList<UUID> get(final MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE).access();
    }

    public OwnerAccessList<UUID> access() {
        return this.access;
    }
}
