package io.github.brainage04.spawncommands;

import io.github.brainage04.spawncommands.gametest.SpawnCommandsGameTests;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public final class SpawnCommandsGameTest {
    @GameTest
    public void allSpawnCommandsAreRegistered(final GameTestHelper helper) {
        SpawnCommandsGameTests.allSpawnCommandsAreRegistered(helper);
    }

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
    public void spawnSharingIsPerOwnerAndEnablesGuestTeleport(final GameTestHelper helper) {
        SpawnCommandsGameTests.spawnSharingIsPerOwnerAndEnablesGuestTeleport(helper);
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
    public void ownersRevokeGuestsWhoAreOffline(final GameTestHelper helper) {
        SpawnCommandsGameTests.ownersRevokeGuestsWhoAreOffline(helper);
    }

    @GameTest
    public void worldSpawnOverAFenceOrWallLandsOnItsTop(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnOverAFenceOrWallLandsOnItsTop(helper);
    }

    @GameTest
    public void worldSpawnInPowderSnowIsJudgedWhereItIs(final GameTestHelper helper) {
        SpawnCommandsGameTests.worldSpawnInPowderSnowIsJudgedWhereItIs(helper);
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

    @GameTest(maxTicks = 1000000)
    public void aWorldSpawnInLavaInAnUnloadedChunkFailsOnceTheChunkLoads(
            final GameTestHelper helper) {
        SpawnCommandsGameTests.aWorldSpawnInLavaInAnUnloadedChunkFailsOnceTheChunkLoads(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aWorldSpawnInsideTheGroundOfAnUnloadedChunkStillFails(final GameTestHelper helper) {
        SpawnCommandsGameTests.aWorldSpawnInsideTheGroundOfAnUnloadedChunkStillFails(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aSecondSpawnRequestWhileTheChunkLoadsWaitsForTheLoadToo(
            final GameTestHelper helper) {
        SpawnCommandsGameTests.aSecondSpawnRequestWhileTheChunkLoadsWaitsForTheLoadToo(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds(final GameTestHelper helper) {
        SpawnTicketGameTests.aFinishedLoadLeavesTheTicketAnotherLoadStillNeeds(helper);
    }

    @GameTest
    public void aReleaseWithoutALoadLeavesLaterTicketsAlone(final GameTestHelper helper) {
        SpawnTicketGameTests.aReleaseWithoutALoadLeavesLaterTicketsAlone(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aTicketAnotherModTookAwayIsTakenAgainBeforeArriving(final GameTestHelper helper) {
        SpawnTicketGameTests.aTicketAnotherModTookAwayIsTakenAgainBeforeArriving(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aFailedArrivalIsReportedAndGivesTheTicketBack(final GameTestHelper helper) {
        SpawnTicketGameTests.aFailedArrivalIsReportedAndGivesTheTicketBack(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack(final GameTestHelper helper) {
        SpawnTicketGameTests.aPlayerWhoLeavesDuringTheLoadGivesTheTicketBack(helper);
    }

    @GameTest(maxTicks = 1000000)
    public void aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne(
            final GameTestHelper helper) {
        SpawnTicketGameTests.aSpotOverTwoChunksLoadsBothAgainWhenAnotherModTakesOne(helper);
    }

    @GameTest
    public void vanillaTpLeavesTheDestinationChunkUnloaded(final GameTestHelper helper) {
        SpawnCommandsGameTests.vanillaTpLeavesTheDestinationChunkUnloaded(helper);
    }
}
