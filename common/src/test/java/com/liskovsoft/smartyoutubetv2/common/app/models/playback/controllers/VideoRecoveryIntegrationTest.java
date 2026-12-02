package com.liskovsoft.smartyoutubetv2.common.app.models.playback.controllers;

import android.os.Looper;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.Video;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.listener.PlayerEventListener;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.service.VideoStateService;
import com.liskovsoft.smartyoutubetv2.common.app.views.PlaybackView;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.lang.reflect.Proxy;
import java.time.Duration;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class VideoRecoveryIntegrationTest {
    @Test public void temporaryVp9SurvivesActualStateControllerReloadButNotAnotherVideo() {
        VideoStateController controller = new VideoStateController() {
            { setAltContext(RuntimeEnvironment.getApplication()); }
            @Override protected VideoStateService getStateService() { return null; }
        };
        PlayerData prefs = PlayerData.instance(RuntimeEnvironment.getApplication());
        controller.onNewVideo(video("first"));
        prefs.setTempVideoFormat(FormatItem.VIDEO_FHD_VP9_60);
        controller.onNewVideo(video("first")); // New object, same video ID: automatic reload.
        assertSame(FormatItem.VIDEO_FHD_VP9_60, prefs.getTempVideoFormat());
        controller.onNewVideo(video("second"));
        assertNull(prefs.getTempVideoFormat());
    }

    @Test public void delayedReloadRechecksRecoveredPlaybackAtExecution() {
        TestLoader loader = new TestLoader();
        loader.reloadVideoAfterBuffering();
        loader.playing = true; // READY arrives before delayed recovery, even without onPlay callback.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(0, loader.reloads);
    }

    @Test public void recoveredCallbackCancelsPendingBufferingReload() {
        TestLoader loader = new TestLoader();
        loader.reloadVideoAfterBuffering();
        loader.cancelBufferingReload("playback_recovered");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(0, loader.reloads);
    }

    @Test public void pendingBufferingReloadCannotAffectAnotherVideo() {
        TestLoader loader = new TestLoader();
        loader.reloadVideoAfterBuffering();
        loader.current = video("different");
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
        assertEquals(0, loader.reloads);
    }

    private static Video video(String id) {
        Video video = new Video();
        video.videoId = id;
        return video;
    }

    private static final class TestLoader extends VideoLoaderController {
        private Video current = video("first");
        private boolean playing;
        private int reloads;
        private final PlaybackView player = (PlaybackView) Proxy.newProxyInstance(
                PlaybackView.class.getClassLoader(), new Class<?>[]{PlaybackView.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "isEngineInitialized": case "getPlayWhenReady": return true;
                        case "isPlaying": return playing;
                        case "getPositionMs": return 72000L;
                    }
                    if (method.getReturnType() == boolean.class) return false;
                    if (method.getReturnType() == long.class) return 0L;
                    if (method.getReturnType() == int.class) return 0;
                    return null;
                });
        private final PlayerEventListener main = (PlayerEventListener) Proxy.newProxyInstance(
                PlayerEventListener.class.getClassLoader(), new Class<?>[]{PlayerEventListener.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("onNewVideo")) reloads++;
                    if (method.getReturnType() == boolean.class) return false;
                    return null;
                });
        @Override public PlaybackView getPlayer() { return player; }
        @Override public Video getVideo() { return current; }
        @Override protected PlayerEventListener getMainController() { return main; }
    }
}
