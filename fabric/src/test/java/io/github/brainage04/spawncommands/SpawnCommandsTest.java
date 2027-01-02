package io.github.brainage04.spawncommands;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import io.github.brainage04.brainagelib.access.OwnerAccessList;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserNameToIdResolver;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SpawnCommandsTest {
    @BeforeAll
    static void bootstrapMinecraft() {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void onlyAnExplicitFalseKeepsFalls(@TempDir final Path directory) throws IOException {
        final Path config = directory.resolve("spawncommands.json");
        try {
            SpawnCommandsConfig.load(directory);
            assertTrue(SpawnCommandsConfig.resetFall());
            Files.writeString(config, "{\"reset_fall\":false}");
            SpawnCommandsConfig.load(directory);
            assertFalse(SpawnCommandsConfig.resetFall());
            final String invalid = "{\"reset_fall\":\"false\"}";
            Files.writeString(config, invalid);
            SpawnCommandsConfig.load(directory);
            assertTrue(SpawnCommandsConfig.resetFall());
            assertEquals(invalid, Files.readString(config));
        } finally {
            SpawnCommandsConfig.load(directory.resolve("reset"));
        }
    }

    @Test
    void cachedPlayerLookupIgnoresExpiredCacheEntries(@TempDir final Path directory)
            throws IOException {
        final Path cache = directory.resolve("usercache.json");
        Files.writeString(
                cache,
                "[{\"uuid\":\"00000000-0000-0000-0000-000000000011\","
                        + "\"name\":\"SpawnExpired\","
                        + "\"expiresOn\":\"2000-01-01 00:00:00 +0000\"},"
                        + "{\"uuid\":\"00000000-0000-0000-0000-000000000012\","
                        + "\"name\":\"SpawnCached\","
                        + "\"expiresOn\":\"2999-01-01 00:00:00 +0000\"}]");
        final UserNameToIdResolver names = new CachedUserNameToIdResolver(null, cache.toFile());
        assertTrue(
                SpawnCommandRegistration.cachedPlayers(names, "SpawnExpired").isEmpty(),
                "An expired cache entry must not be named");
        final List<NameAndId> cached = SpawnCommandRegistration.cachedPlayers(names, "spawncached");
        assertEquals(1, cached.size());
        assertEquals("SpawnCached", cached.getFirst().name());
    }

    @Test
    void persistsOwnerIsolationAndRevocationThroughTheSavedDataCodec() {
        final SpawnAccessData data = new SpawnAccessData();
        final OwnerAccessList<UUID> access = data.access();
        final UUID owner = new UUID(0, 1);
        final UUID otherOwner = new UUID(0, 2);
        final UUID guest = new UUID(0, 3);
        final UUID revokedGuest = new UUID(0, 4);
        access.grant(owner, List.of(guest, revokedGuest));
        assertTrue(data.isDirty());
        data.setDirty(false);
        access.grant(otherOwner, List.of(revokedGuest));
        access.revoke(owner, List.of(revokedGuest));

        final var encoded =
                SpawnAccessData.TYPE.codec().encodeStart(JsonOps.INSTANCE, data).getOrThrow();
        final OwnerAccessList<UUID> restored =
                SpawnAccessData.TYPE.codec().parse(JsonOps.INSTANCE, encoded).getOrThrow().access();
        assertTrue(restored.allows(owner, guest));
        assertFalse(restored.allows(owner, revokedGuest));
        assertFalse(restored.allows(otherOwner, guest));
        assertTrue(restored.allows(otherOwner, revokedGuest));
        assertEquals(1, restored.revoke(owner, List.of(guest)));
        assertFalse(restored.allows(owner, guest));
    }

    @Test
    void aMalformedUuidDropsOnlyItsOwnEntry() {
        final String owner = "00000000-0000-0000-0000-000000000001";
        final String guest = "00000000-0000-0000-0000-000000000002";
        final var json =
                JsonParser.parseString(
                        "{\"shares\": {\""
                                + owner
                                + "\": [\""
                                + guest
                                + "\", \"not-a-uuid\"], \"not-a-uuid\": [\""
                                + guest
                                + "\"]}}");
        final var result = SpawnAccessData.TYPE.codec().parse(JsonOps.INSTANCE, json);
        assertTrue(result.error().isPresent());
        // The server loads the partial result (SavedDataStorage.java:93-95).
        final SpawnAccessData data = result.resultOrPartial(error -> {}).orElseThrow();
        assertTrue(data.access().allows(UUID.fromString(owner), UUID.fromString(guest)));
    }
}
