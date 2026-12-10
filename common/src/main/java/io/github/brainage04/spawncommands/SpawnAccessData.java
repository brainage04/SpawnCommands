package io.github.brainage04.spawncommands;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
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
    private static final Codec<SpawnAccessData> CODEC =
            RecordCodecBuilder.create(
                    instance ->
                            instance.group(
                                            Codec.unboundedMap(
                                                            UUIDUtil.STRING_CODEC,
                                                            UUIDUtil.STRING_CODEC.listOf())
                                                    .optionalFieldOf("shares", Map.of())
                                                    .forGetter(SpawnAccessData::snapshot))
                                    .apply(instance, SpawnAccessData::new));

    public static final SavedDataType<SpawnAccessData> TYPE =
            new SavedDataType<>(
                    SpawnCommands.of("spawn_access"),
                    SpawnAccessData::new,
                    CODEC,
                    DataFixTypes.SAVED_DATA_MAP_DATA);

    private final Map<UUID, Set<UUID>> shares = new HashMap<>();

    public SpawnAccessData() {}

    private SpawnAccessData(final Map<UUID, List<UUID>> shares) {
        shares.forEach((owner, guests) -> this.shares.put(owner, new HashSet<>(guests)));
    }

    public static SpawnAccessData get(final MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean allows(final UUID owner, final UUID guest) {
        return owner.equals(guest) || this.shares.getOrDefault(owner, Set.of()).contains(guest);
    }

    public List<UUID> guests(final UUID owner) {
        return List.copyOf(this.shares.getOrDefault(owner, Set.of()));
    }

    public int grant(final UUID owner, final Collection<UUID> guests) {
        final Set<UUID> allowed = this.shares.computeIfAbsent(owner, ignored -> new HashSet<>());
        final int before = allowed.size();
        guests.stream().filter(guest -> !owner.equals(guest)).forEach(allowed::add);
        final int changed = allowed.size() - before;
        if (changed > 0) {
            this.setDirty();
        }
        return changed;
    }

    public int revoke(final UUID owner, final Collection<UUID> guests) {
        final Set<UUID> allowed = this.shares.get(owner);
        if (allowed == null) {
            return 0;
        }
        final int before = allowed.size();
        allowed.removeAll(guests);
        final int changed = before - allowed.size();
        if (allowed.isEmpty()) {
            this.shares.remove(owner);
        }
        if (changed > 0) {
            this.setDirty();
        }
        return changed;
    }

    private Map<UUID, List<UUID>> snapshot() {
        final Map<UUID, List<UUID>> copy = new HashMap<>();
        this.shares.forEach((owner, guests) -> copy.put(owner, List.copyOf(guests)));
        return Map.copyOf(copy);
    }
}
