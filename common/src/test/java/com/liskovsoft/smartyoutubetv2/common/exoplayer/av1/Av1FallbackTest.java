package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.ExoFormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.VideoTrack;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import java.util.Arrays;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class Av1FallbackTest {
    static FormatItem track(String id, String codec, int width, int height, float fps) {
        VideoTrack track = new VideoTrack(0);
        track.format = Format.createVideoSampleFormat(id, codec.startsWith("av01")
                ? "video/av01" : "video/x-vnd.on2.vp9", codec, 10_000_000, -1,
                width, height, fps, Collections.emptyList(), null);
        return ExoFormatItem.from(track);
    }

    @Test public void keeps4kWithVp9AndDoesNotSelectAnotherAv1() {
        FormatItem current = track("401", "av01.0.12M.08", 3840, 2160, 60);
        FormatItem vp9 = track("315", "vp09.00.51.08", 3840, 2160, 60);
        FormatItem hd = track("303", "vp09.00.41.08", 1920, 1080, 60);
        assertSame(vp9, Av1Fallback.choose(Arrays.asList(current, hd, vp9), current));
    }

    @Test public void doesNotIncreaseResolutionOrFrameRate() {
        FormatItem current = track("400", "av01", 2560, 1440, 30);
        FormatItem tooLarge = track("313", "vp09", 3840, 2160, 30);
        FormatItem tooFast = track("308", "vp09", 2560, 1440, 60);
        FormatItem sameSize = track("271", "vp09", 2560, 1440, 30);
        assertSame(sameSize, Av1Fallback.choose(Arrays.asList(tooLarge, tooFast, sameSize), current));
    }

    @Test public void missingVp9DoesNotStartRetryLoop() {
        FormatItem current = track("401", "av01", 3840, 2160, 60);
        assertNull(Av1Fallback.choose(Arrays.asList(current,
                track("399", "av01", 1920, 1080, 30)), current));
        assertNull(Av1Fallback.choose(null, current));
    }

    @Test public void recognizesWrappedGuardButNotOtherErrors() {
        assertTrue(Av1Fallback.isGuardError(new Exception(new IllegalStateException(
                new AlitaAv1Guard.IncompatibleStreamException("fixture")))));
        assertFalse(Av1Fallback.isGuardError(new IllegalStateException("network")));
    }
}
