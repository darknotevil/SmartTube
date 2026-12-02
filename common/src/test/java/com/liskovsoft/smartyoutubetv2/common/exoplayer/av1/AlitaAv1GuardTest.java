package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import android.os.Build;
import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.decoder.DecoderInputBuffer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import java.nio.ByteBuffer;
import java.util.Collections;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class AlitaAv1GuardTest {
    // Captured YouTube dFo6XV4pWB0 / itag 401; 3840x2160, SB64, ref-MV on.
    private static final byte[] RISKY = hex("810c0c000a0f00000062efbfe1bcc2fd1010101040");

    private static Format format(int height, byte[] config) {
        return Format.createVideoSampleFormat("401", "video/av01", "av01.0.12M.08",
                10_000_000, -1, 3840, height, 30,
                config == null ? Collections.emptyList() : Collections.singletonList(config), null);
    }

    private static DecoderInputBuffer sample(byte[] data) {
        DecoderInputBuffer buffer = new DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_NORMAL);
        buffer.data = ByteBuffer.wrap(data);
        buffer.setFlags(C.BUFFER_FLAG_KEY_FRAME);
        return buffer;
    }

    @Test public void rejectsRealRiskyCsdBeforeDecoding() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        try {
            new AlitaAv1Guard().configure("OMX.MS.AV1.Decoder", format(2160, RISKY));
            fail("Risky CSD must be rejected");
        } catch (AlitaAv1Guard.IncompatibleStreamException expected) { }
    }

    @Test public void permitsMeasured4kSb128AndSb64WithoutRefMvs() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        for (String config : new String[]{"810c0c000a0c00000062efbfe1bdcaf90040",
                "810c0c000a0c00000062efbfe1bcca790040"}) {
            AlitaAv1Guard guard = new AlitaAv1Guard();
            guard.configure("OMX.MS.AV1.Decoder", format(2160, hex(config)));
            guard.check(sample(new byte[]{0x32, 0x00}));
        }
    }

    @Test public void rechecksSequenceChangeOnLaterKeyframe() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        AlitaAv1Guard guard = new AlitaAv1Guard();
        guard.configure("OMX.MS.AV1.Decoder", format(2160,
                hex("810c0c000a0c00000062efbfe1bdcaf90040")));
        guard.check(sample(new byte[]{0x32, 0x00}));
        try { guard.check(sample(java.util.Arrays.copyOfRange(RISKY, 4, RISKY.length)));
            fail("Changed sequence must be checked"); }
        catch (AlitaAv1Guard.IncompatibleStreamException expected) { }
    }

    @Test public void inBandSabrSequenceIsCheckedAndBufferIsNotModified() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        AlitaAv1Guard guard = new AlitaAv1Guard();
        guard.configure("OMX.MS.AV1.Decoder", format(2160, null));
        byte[] obu = java.util.Arrays.copyOfRange(RISKY, 4, RISKY.length);
        DecoderInputBuffer buffer = sample(obu);
        try { guard.check(buffer); fail("In-band sequence must be rejected"); }
        catch (AlitaAv1Guard.IncompatibleStreamException expected) { }
        assertEquals(0, buffer.data.position());
        assertEquals(obu.length, buffer.data.limit());
    }

    @Test public void leavesOtherBoardsAndDecodersAlone() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "martian");
        new AlitaAv1Guard().configure("OMX.MS.AV1.Decoder", format(2160, RISKY));
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        new AlitaAv1Guard().configure("c2.android.av1.decoder", format(2160, RISKY));
    }

    @Test public void unknownHighResolutionIsRejectedBut1080CanStart() {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        AlitaAv1Guard guard = new AlitaAv1Guard();
        guard.configure("OMX.MS.AV1.Decoder", format(2160, null));
        try { guard.check(sample(new byte[0])); fail("Unknown 4K must not bypass the gate"); }
        catch (AlitaAv1Guard.IncompatibleStreamException expected) { }
        guard.configure("OMX.MS.AV1.Decoder", format(1080, null));
        guard.check(sample(new byte[0]));
    }

    private static byte[] hex(String value) {
        byte[] bytes = new byte[value.length() / 2];
        for (int i = 0; i < bytes.length; i++)
            bytes[i] = (byte) Integer.parseInt(value.substring(i * 2, i * 2 + 2), 16);
        return bytes;
    }
}
