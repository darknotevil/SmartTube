package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import android.os.Build;
import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.PlaybackDiagnostics;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLog;
import org.robolectric.util.ReflectionHelpers;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class PlaybackDiagnosticsTest {
    @Test public void errorLogPreservesCauseAndStatusWithoutSignedUrl() {
        ShadowLog.clear();
        PlaybackDiagnostics.event("player_error", PlaybackDiagnostics.error(new IllegalStateException(
                "source failed", new Exception("Response code: 403 https://example.test/video?token=SECRET"))));
        String log = ShadowLog.getLogsForTag("AlitaDiag").get(0).msg;
        assertTrue(log.contains("event=player_error"));
        assertTrue(log.contains("uptimeMs="));
        assertTrue(log.contains("IllegalStateException"));
        assertTrue(log.contains("Response code: 403"));
        assertFalse(log.contains("SECRET"));
        assertFalse(log.contains("example.test"));
    }

    @Test public void realRiskyHeaderLogsDecisionBeforeThrowing() {
        ShadowLog.clear();
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        String hex = "810c0c000a0f00000062efbfe1bcc2fd1010101040";
        byte[] config = new byte[hex.length() / 2];
        for (int i = 0; i < config.length; i++)
            config[i] = (byte) Integer.parseInt(hex.substring(i * 2, i * 2 + 2), 16);
        Format format = Format.createVideoSampleFormat("401", "video/av01", "av01",
                10000000, -1, 3840, 2160, 30, Collections.singletonList(config), null);
        try {
            new AlitaAv1Guard().configure("OMX.MS.AV1.Decoder", format);
            fail("Risky stream must still be rejected");
        } catch (AlitaAv1Guard.IncompatibleStreamException expected) { }
        StringBuilder log = new StringBuilder();
        for (ShadowLog.LogItem item : ShadowLog.getLogsForTag("AlitaDiag")) log.append(item.msg);
        assertTrue(log.toString().contains("event=codec_configure"));
        assertTrue(log.toString().contains("source=csd"));
        assertTrue(log.toString().contains("sb=64,refMv=true"));
        assertTrue(log.toString().contains("event=av1_decision decision=reject"));
    }
}
