package io.github.brainage04.spawncommands.forge;

import io.github.brainage04.spawncommands.SpawnCommands;
import io.github.brainage04.spawncommands.gametest.SpawnCommandsGameTests;
import java.util.function.Consumer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraftforge.eventbus.api.listener.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.RegisterEvent;

@Mod.EventBusSubscriber(modid = SpawnCommands.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SpawnCommandsForgeGameTestRegistration {
    private SpawnCommandsForgeGameTestRegistration() {}

    @SubscribeEvent
    public static void registerTestFunctions(final RegisterEvent event) {
        register(
                event,
                "world_and_personal_spawns_teleport_to_their_configured_positions",
                SpawnCommandsGameTests::worldAndPersonalSpawnsTeleportToTheirConfiguredPositions);
        register(
                event,
                "bed_spawns_resolve_to_the_vanilla_stand_up_position",
                SpawnCommandsGameTests::bedSpawnsResolveToTheVanillaStandUpPosition);
        register(
                event,
                "missing_personal_spawns_fail_without_moving_the_player",
                SpawnCommandsGameTests::missingPersonalSpawnsFailWithoutMovingThePlayer);
        register(
                event,
                "shared_spawn_commands_enforce_grant_and_revoke",
                SpawnCommandsGameTests::sharedSpawnCommandsEnforceGrantAndRevoke);
        register(
                event,
                "anchor_spawns_cross_dimensions_without_using_a_charge",
                SpawnCommandsGameTests::anchorSpawnsCrossDimensionsWithoutUsingACharge);
        register(
                event,
                "world_spawn_uses_its_configured_dimension_and_rotation",
                SpawnCommandsGameTests::worldSpawnUsesItsConfiguredDimensionAndRotation);
        register(
                event,
                "world_spawn_uses_the_servers_effective_spawn",
                SpawnCommandsGameTests::worldSpawnUsesTheServersEffectiveSpawn);
        register(
                event,
                "every_command_answers_in_the_shared_style",
                SpawnCommandsGameTests::everyCommandAnswersInTheSharedStyle);
        register(
                event,
                "messages_use_mod_feedback_and_help_is_registered",
                SpawnCommandsGameTests::messagesUseModFeedbackAndHelpIsRegistered);
        register(
                event,
                "world_spawn_lands_on_top_of_its_block",
                SpawnCommandsGameTests::worldSpawnLandsOnTopOfItsBlock);
        register(
                event,
                "obstructed_world_spawn_fails_without_moving_the_player",
                SpawnCommandsGameTests::obstructedWorldSpawnFailsWithoutMovingThePlayer);
        register(
                event,
                "player_only_commands_answer_non_players_through_mod_feedback",
                SpawnCommandsGameTests::playerOnlyCommandsAnswerNonPlayersThroughModFeedback);
        register(
                event,
                "commands_click_for_the_player_through_mod_feedback",
                SpawnCommandsGameTests::commandsClickForThePlayerThroughModFeedback);
        register(
                event,
                "spawns_in_lava_or_over_the_void_fail_without_moving_the_player",
                SpawnCommandsGameTests::spawnsInLavaOrOverTheVoidFailWithoutMovingThePlayer);
        register(
                event,
                "world_spawn_in_an_unloaded_chunk_teleports_after_loading_it",
                SpawnCommandsGameTests::worldSpawnInAnUnloadedChunkTeleportsAfterLoadingIt);
        register(
                event,
                "spawn_commands_check_drops_and_reset_falls",
                SpawnCommandsGameTests::spawnCommandsCheckDropsAndResetFalls);
        register(
                event,
                "owners_revoke_guests_who_are_offline",
                SpawnCommandsGameTests::ownersRevokeGuestsWhoAreOffline);
    }

    private static void register(
            final RegisterEvent event, final String id, final Consumer<GameTestHelper> test) {
        event.register(BuiltInRegistries.TEST_FUNCTION.key(), SpawnCommands.of(id), () -> test);
    }
}
