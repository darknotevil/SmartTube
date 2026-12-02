package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tests for {@link VideoRecoveryState}: same-video format policy, buffering-reload
 * scheduling/consumption, and the conservative reset on unknown video ids.
 *
 * Pure JUnit — the class under test must not depend on Android or Mockito.
 */
public class VideoRecoveryStateTest {
    @Test
    public void firstVideoReturnsTrue() {
        VideoRecoveryState state = new VideoRecoveryState();

        assertTrue(state.onVideo("abc"));
    }

    @Test
    public void sameVideoReturnsFalse_preservesExternalTempPreference() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.onVideo("abc");

        // Same video id again: this is a format/quality change, not a new video,
        // so onVideo must report false (no reset of externally managed temp prefs).
        assertFalse(state.onVideo("abc"));
    }

    @Test
    public void changedVideoReturnsTrue() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.onVideo("abc");

        assertTrue(state.onVideo("def"));
    }

    @Test
    public void nullIdIsTreatedAsNewVideo_conservativeReset() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.onVideo("abc");

        // Unknown id: conservatively treat as a changed video.
        assertTrue(state.onVideo(null));
    }

    @Test
    public void emptyIdIsTreatedAsNewVideo_conservativeReset() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.onVideo("abc");

        assertTrue(state.onVideo(""));
    }

    @Test
    public void emptyThenEmptyAlsoReturnsTrue() {
        VideoRecoveryState state = new VideoRecoveryState();

        assertTrue(state.onVideo(""));
        assertTrue(state.onVideo(""));
    }

    @Test
    public void matchingRequest_executesOnce() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        assertTrue(state.takeBufferingReload("abc"));

        // Pending reload has been consumed — second take must not execute again.
        assertFalse(state.takeBufferingReload("abc"));
    }

    @Test
    public void crossVideoRequestDoesNotExecute() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        assertFalse(state.takeBufferingReload("def"));
    }

    @Test
    public void pendingRequestSurvivesSameVideoOnVideo() {
        VideoRecoveryState state = new VideoRecoveryState();
        state.onVideo("abc");
        state.scheduleBufferingReload("abc");
        state.onVideo("abc"); // same id: must NOT clear the pending reload

        assertTrue(state.takeBufferingReload("abc"));
    }

    @Test
    public void onVideoWithChangedId_clearsPendingReload() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        state.onVideo("def"); // changed id: pending reload becomes stale

        assertFalse(state.takeBufferingReload("abc"));
    }

    @Test
    public void cancelReturnsTrueWhenPending_andTakeReturnsFalseAfterwards() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        // Playback recovered — cancel the pending reload.
        assertTrue(state.cancelBufferingReload());

        // Nothing is pending any more.
        assertFalse(state.cancelBufferingReload());
        assertFalse(state.takeBufferingReload("abc"));
    }

    @Test
    public void takeWithNullIdNeverExecutes() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        assertFalse(state.takeBufferingReload(null));
    }

    @Test
    public void takeWithEmptyIdNeverExecutes() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");

        assertFalse(state.takeBufferingReload(""));
    }

    @Test
    public void cancelWithNothingPendingReturnsFalse() {
        VideoRecoveryState state = new VideoRecoveryState();

        assertFalse(state.cancelBufferingReload());
    }

    @Test
    public void scheduleReplacesEarlierPendingRequest() {
        VideoRecoveryState state = new VideoRecoveryState();

        state.scheduleBufferingReload("abc");
        state.scheduleBufferingReload("def");

        // Only the most recent request is pending.
        assertTrue(state.takeBufferingReload("def"));
        assertFalse(state.takeBufferingReload("abc"));
    }
}
