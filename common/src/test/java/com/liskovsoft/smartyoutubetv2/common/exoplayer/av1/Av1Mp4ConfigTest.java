package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import android.os.Build;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.drm.DrmInitData;
import com.google.android.exoplayer2.util.ParsableByteArray;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.ByteBuffer;
import java.util.Arrays;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, manifest = Config.NONE)
public class Av1Mp4ConfigTest {
    @Test public void mp4ParserExposesConfigObusToBothRendererPathsOnAlita() throws Exception {
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "alita");
        byte[] av1C = {(byte) 0x81, 12, 12, 0, 10, 12, 0, 0, 0, 98,
                (byte) 239, (byte) 191, (byte) 225, (byte) 189,
                (byte) 202, (byte) 249, 0, 64};
        Format format = parseSampleEntry(av1C);
        assertEquals("video/av01", format.sampleMimeType);
        assertEquals(1, format.initializationData.size());
        assertArrayEquals(Arrays.copyOfRange(av1C, 4, av1C.length), format.initializationData.get(0));
        Av1SequenceHeader sequence = Av1SequenceHeader.parse(format.initializationData.get(0),
                0, format.initializationData.get(0).length);
        assertNotNull(sequence);
        assertEquals(128, sequence.superblockSize);
        assertFalse(sequence.isRisky());
        ReflectionHelpers.setStaticField(Build.class, "BOARD", "martian");
        assertTrue(parseSampleEntry(av1C).initializationData.isEmpty());
    }

    private static Format parseSampleEntry(byte[] av1C) throws Exception {
        ByteBuffer sample = ByteBuffer.allocate(86 + 8 + av1C.length);
        sample.putInt(sample.capacity()).putInt(0x61763031); // av01 visual sample entry
        sample.position(32);
        sample.putShort((short) 3840).putShort((short) 2160);
        sample.position(86);
        sample.putInt(av1C.length + 8).putInt(0x61763143).put(av1C);
        Class<?> parser = Class.forName("com.google.android.exoplayer2.extractor.mp4.AtomParsers");
        Class<?> stsd = Class.forName(parser.getName() + "$StsdData");
        Constructor<?> constructor = stsd.getDeclaredConstructor(int.class);
        constructor.setAccessible(true);
        Object output = constructor.newInstance(1);
        Method parse = parser.getDeclaredMethod("parseVideoSampleEntry", ParsableByteArray.class,
                int.class, int.class, int.class, int.class, int.class, DrmInitData.class, stsd, int.class);
        parse.setAccessible(true);
        parse.invoke(null, new ParsableByteArray(sample.array()), 0x61763031,
                0, sample.capacity(), 1, 0, null, output, 0);
        Field format = stsd.getDeclaredField("format");
        format.setAccessible(true);
        return (Format) format.get(output);
    }
}
