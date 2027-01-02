package io.github.brainage04.spawncommands;

import io.github.brainage04.spawncommands.gametest.SpawnCommandsGameTests;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class SpawnCommandsGameTest {
    @GameTest
    public void worldAndPersonalSpawnsTeleportToTheirConfiguredPositions(
            final GameTestHelper helper) {
        SpawnCommandsGameTests.worldAndPersonalSpawnsTeleportToTheirConfiguredPositions(helper);
    }

    @GameTest
    public void bedSpawnsResolveToTheVanillaStandUpPosition(final GameTestHelper helper) {
        SpawnCommandsGameTests.bedSpawnsResolveToTheVanillaStandUpPosition(helper);
    }

    @GameTest
    public void missingPersonalSpawnsFailWithoutMovingThePlayer(final GameTestHelper helper) {
        SpawnCommandsGameTests.missingPersonalSpawnsFailWithoutMovingThePlayer(helper);
    }

    @GameTest
    public void sharedSpawnCommandsEnforceGrantAndRevoke(final GameTestHelper helper) {
        SpawnCommandsGameTests.sharedSpawnCommandsEnforceGrantAndRevoke(helper);
    }

    @GameTest
    public void anchorSpawnsCrossDimensionsWithoutUsingACharge(final GameTestHelper helper) {
        SpawnCommandsGameTests.anchorSpawnsCrossDimensionsWithoutUsingACharge(helper);
    }

    @GameTest
    public void worldSpawnUsesItsConfiguredDimensionAndRotation(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnUsesItsConfiguredDimensionAndRotation(helper);
    }

    @GameTest
    public void worldSpawnUsesTheServersEffectiveSpawn(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnUsesTheServersEffectiveSpawn(helper);
    }

    @GameTest
    public void everyCommandAnswersInTheSharedStyle(final GameTestHelper helper) {
        SpawnCommandsGameTests.everyCommandAnswersInTheSharedStyle(helper);
    }

    @GameTest
    public void messagesUseModFeedbackAndHelpIsRegistered(final GameTestHelper helper) {
        SpawnCommandsGameTests.messagesUseModFeedbackAndHelpIsRegistered(helper);
    }

    @GameTest
    public void worldSpawnLandsOnTopOfItsBlock(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnLandsOnTopOfItsBlock(helper);
    }

    @GameTest
    public void obstructedWorldSpawnFailsWithoutMovingThePlayer(final GameTestHelper helper) {
        SpawnCommandsGameTests.obstructedWorldSpawnFailsWithoutMovingThePlayer(helper);
    }

    @GameTest
    public void spawnCommandsCheckDropsAndResetFalls(final GameTestHelper helper) {
        SpawnCommandsGameTests.spawnCommandsCheckDropsAndResetFalls(helper);
    }

    @GameTest
    public void ownersRevokeGuestsWhoAreOffline(final GameTestHelper helper) {
        SpawnCommandsGameTests.ownersRevokeGuestsWhoAreOffline(helper);
    }

    @GameTest
    public void playerOnlyCommandsAnswerNonPlayersThroughModFeedback(final GameTestHelper helper) {
        SpawnCommandsGameTests.playerOnlyCommandsAnswerNonPlayersThroughModFeedback(helper);
    }

    @GameTest
    public void commandsClickForThePlayerThroughModFeedback(final GameTestHelper helper) {
        SpawnCommandsGameTests.commandsClickForThePlayerThroughModFeedback(helper);
    }

    // The GameTest server ticks as fast as it can, so a tick budget cannot bound a wait for a chunk
    // load (20000 ticks took 3 s on one host and 90 s on another, 14 Nov 2026). These tests check
    // 2 min of wall time themselves, and the budget is only a backstop above that.
    @GameTest(maxTicks = 1000000)
    public void worldSpawnInAnUnloadedChunkTeleportsAfterLoadingIt(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnInAnUnloadedChunkTeleportsAfterLoadingIt(helper);
    }

    @GameTest
    public void spawnsInLavaOrOverTheVoidFailWithoutMovingThePlayer(final GameTestHelper helper) {
        SpawnCommandsGameTests.spawnsInLavaOrOverTheVoidFailWithoutMovingThePlayer(helper);
    }
}
