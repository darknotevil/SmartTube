package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.nio.ByteBuffer;
import java.util.Arrays;
import org.junit.Test;

public final class Av1SequenceHeaderTest {
    @Test
    public void parsesSafeSb128FourKSequence() {
        byte[] sequence = sequence(false, false, 3840, 2160, true, true, true);
        byte[] av1C = av1C(sequence);
        Av1SequenceHeader header = Av1SequenceHeader.parse(av1C, 0, av1C.length);

        assertNotNull(header);
        assertEquals(128, header.superblockSize);
        assertEquals(3840, header.maxWidth);
        assertEquals(2160, header.maxHeight);
        assertTrue(header.enableRefFrameMvs);
        assertFalse(header.isRisky());
    }

    @Test
    public void parsesSafeSb64SequenceWithoutReferenceMotionVectors() {
        byte[] sequence = sequence(false, false, 3840, 2160, false, true, false);
        Av1SequenceHeader header = Av1SequenceHeader.parse(ByteBuffer.wrap(rawObu(sequence)));

        assertNotNull(header);
        assertEquals(64, header.superblockSize);
        assertEquals(2160, header.maxHeight);
        assertFalse(header.enableRefFrameMvs);
        assertFalse(header.isRisky());
    }

    @Test
    public void detectsRiskySb64SequenceWithReferenceMotionVectors() {
        byte[] sequence = sequence(false, false, 3840, 2160, false, true, true);
        Av1SequenceHeader header = Av1SequenceHeader.parse(ByteBuffer.wrap(rawObu(sequence)));

        assertNotNull(header);
        assertTrue(header.isRisky());
    }

    @Test
    public void usesConservativeHeightBoundary() {
        byte[] atLimit = sequence(false, false, 1920, 1088, false, true, true);
        Av1SequenceHeader safe = Av1SequenceHeader.parse(ByteBuffer.wrap(rawObu(atLimit)));
        assertNotNull(safe);
        assertEquals(1088, safe.maxHeight);
        assertFalse(safe.isRisky());

        byte[] aboveLimit = sequence(false, false, 1920, 1152, false, true, true);
        Av1SequenceHeader risky = Av1SequenceHeader.parse(ByteBuffer.wrap(rawObu(aboveLimit)));
        assertNotNull(risky);
        assertEquals(1152, risky.maxHeight);
        assertTrue(risky.isRisky());
    }

    @Test
    public void infersReferenceMotionVectorsDisabledForReducedHeader() {
        byte[] sequence = sequence(true, true, 3840, 2160, false, false, false);
        byte[] av1C = av1C(sequence);
        Av1SequenceHeader header = Av1SequenceHeader.parse(av1C, 0, av1C.length);

        assertNotNull(header);
        assertFalse(header.enableRefFrameMvs);
        assertFalse(header.isRisky());
    }

    @Test
    public void infersReferenceMotionVectorsDisabledWhenOrderHintDisabled() {
        byte[] sequence = sequence(false, false, 3840, 2160, true, false, false);
        Av1SequenceHeader header = Av1SequenceHeader.parse(ByteBuffer.wrap(rawObu(sequence)));

        assertNotNull(header);
        assertEquals(2160, header.maxHeight);
        assertFalse(header.enableRefFrameMvs);
        assertFalse(header.isRisky());
    }

    @Test
    public void rejectsContradictoryReferenceMotionVectorFlags() {
        byte[] first = sequence(false, false, 3840, 2160, false, true, false);
        byte[] second = sequence(false, false, 3840, 2160, true, true, true);
        byte[] stream = concat(rawSizedObu(first), rawSizedObu(second));

        assertNull(Av1SequenceHeader.parse(stream, 0, stream.length));
    }

    @Test
    public void rejectsMalformedAndTruncatedInput() {
        assertNull(Av1SequenceHeader.parse(null, 0, 1));

        byte[] shortAv1C = {0x01, 0x02, 0x03};
        assertNull(Av1SequenceHeader.parse(shortAv1C, 0, shortAv1C.length));

        byte[] reducedStillConflict = sequence(true, false, 3840, 2160, true, true, true);
        byte[] conflictObu = rawObu(reducedStillConflict);
        assertNull(Av1SequenceHeader.parse(conflictObu, 0, conflictObu.length));

        byte[] profile3 = sequence(false, true, 3840, 2160, true, true, true);
        profile3[0] |= 0x60; // seq_profile=3
        byte[] profile3Obu = rawObu(profile3);
        assertNull(Av1SequenceHeader.parse(profile3Obu, 0, profile3Obu.length));

        byte[] valid = sequence(false, false, 3840, 2160, true, true, true);
        byte[] truncatedSequence = Arrays.copyOf(valid, valid.length - 1);
        byte[] truncatedObu = rawObu(truncatedSequence);
        assertNull(Av1SequenceHeader.parse(truncatedObu, 0, truncatedObu.length));

        byte[] sizedObu = rawSizedObu(valid);
        byte[] truncatedLength = Arrays.copyOf(sizedObu, sizedObu.length - 1);
        assertNull(Av1SequenceHeader.parse(truncatedLength, 0, truncatedLength.length));

        // OBU_SEQUENCE_HEADER with extension_present_flag and reserved bits set.
        byte[] badExtension = {0x0e, 0x01, 0x00};
        assertNull(Av1SequenceHeader.parse(badExtension, 0, badExtension.length));

        // OBU forbidden bit set.
        byte[] badHeader = {(byte) 0x8a, 0x00};
        assertNull(Av1SequenceHeader.parse(badHeader, 0, badHeader.length));
    }

    @Test
    public void parsesByteBufferWithoutChangingItsWindow() {
        byte[] raw = rawObu(sequence(false, false, 3840, 2160, false, true, true));
        ByteBuffer buffer = ByteBuffer.allocate(raw.length + 4);
        buffer.put((byte) 0xff).put(raw).put((byte) 0xff).flip();
        buffer.position(1);
        buffer.limit(1 + raw.length);
        int expectedPosition = buffer.position();
        int expectedLimit = buffer.limit();

        Av1SequenceHeader header = Av1SequenceHeader.parse(buffer);
        assertNotNull(header);
        assertTrue(header.isRisky());
        assertEquals(expectedPosition, buffer.position());
        assertEquals(expectedLimit, buffer.limit());
    }

    @Test
    public void readsSequenceBeforeLargeFrameWithoutTruncatingOrChangingBuffer() {
        byte[] header = rawObu(sequence(false, false, 3840, 2160, true, true, true));
        int frameLength = 2 * 1024 * 1024;
        byte[] size = leb128(frameLength);
        ByteBuffer buffer = ByteBuffer.allocateDirect(header.length + 1 + size.length + frameLength);
        buffer.put(header).put((byte) 0x32).put(size);
        buffer.position(buffer.capacity());
        buffer.flip();
        Av1SequenceHeader parsed = Av1SequenceHeader.parse(buffer.asReadOnlyBuffer());
        assertNotNull(parsed);
        assertEquals(128, parsed.superblockSize);
        assertFalse(parsed.isRisky());
        assertEquals(0, buffer.position());
    }

    @Test
    public void matchesNineCapturedDecoderControlHeaders() {
        // 1088 control, 1152 controls, and 2160 controls. All-intra headers
        // advertise ref-MV too and are intentionally conservative rejections.
        String[] configs = {
            "81080c000a0b00000042abbfc3f32be401",
            "81080c000a0b00000042abbfc7f32be401",
            "81080c000a0b00000042abbfc7f329e401",
            "81080c000a0b00000042abbfc7f32be401",
            "81080c000a0b00000042abbfc7f72be401",
            "810c0c000a0c00000062efbfe1bccaf90040",
            "810c0c000a0c00000062efbfe1bcca790040",
            "810c0c000a0c00000062efbfe1bccaf90040",
            "810c0c000a0c00000062efbfe1bdcaf90040"};
        boolean[] risky = {false, true, false, true, false, true, false, true, false};
        for (int i = 0; i < configs.length; i++) {
            byte[] config = new byte[configs[i].length() / 2];
            for (int j = 0; j < config.length; j++)
                config[j] = (byte) Integer.parseInt(configs[i].substring(j * 2, j * 2 + 2), 16);
            Av1SequenceHeader parsed = Av1SequenceHeader.parse(config, 0, config.length);
            assertNotNull("Fixture " + i, parsed);
            assertEquals("Fixture " + i, risky[i], parsed.isRisky());
        }
    }

    private static byte[] av1C(byte[] sequenceObu) {
        byte[] sized = rawSizedObu(sequenceObu);
        byte[] result = new byte[4 + sized.length];
        result[0] = (byte) 0x81; // marker=1, version=1
        // AV1C sequence header/config OBUs fields are intentionally left zero.
        System.arraycopy(sized, 0, result, 4, sized.length);
        return result;
    }

    private static byte[] rawObu(byte[] sequenceObu) {
        return rawSizedObu(sequenceObu);
    }

    private static byte[] rawSizedObu(byte[] payload) {
        byte[] size = leb128(payload.length);
        byte[] result = new byte[1 + size.length + payload.length];
        result[0] = 0x0a; // type=1, extension=0, has_size=1, reserved=0
        System.arraycopy(size, 0, result, 1, size.length);
        System.arraycopy(payload, 0, result, 1 + size.length, payload.length);
        return result;
    }

    private static byte[] leb128(int value) {
        if (value < 0) throw new IllegalArgumentException("Negative OBU size");
        int bytes = (32 - Integer.numberOfLeadingZeros(Math.max(value, 1)) + 6) / 7;
        byte[] result = new byte[bytes];
        for (int i = 0; i < bytes; i++) {
            result[i] = (byte) ((value >>> (i * 7)) & 0x7f);
            if (i != bytes - 1) result[i] |= (byte) 0x80;
        }
        return result;
    }

    private static byte[] sequence(
            boolean reduced,
            boolean still,
            int width,
            int height,
            boolean useSb128,
            boolean enableOrderHint,
            boolean enableRefFrameMvs) {
        BitWriter bits = new BitWriter();
        bits.write(0, 3); // seq_profile
        bits.write(still ? 1 : 0, 1); // still_picture
        bits.write(reduced ? 1 : 0, 1); // reduced_still_picture_header

        if (reduced) {
            bits.write(0, 5); // seq_level_idx[0]
        } else {
            bits.write(0, 1); // timing_info_present_flag
            bits.write(0, 1); // initial_display_delay_present_flag
            bits.write(0, 5); // operating_points_cnt_minus_1
            bits.write(0, 12); // operating_point_idc[0]
            bits.write(0, 5); // seq_level_idx[0] (low tier)
        }

        bits.write(bitsFor(width - 1) - 1, 4); // frame_width_bits_minus_1
        bits.write(bitsFor(height - 1) - 1, 4); // frame_height_bits_minus_1
        bits.write(width - 1, bitsFor(width - 1));
        bits.write(height - 1, bitsFor(height - 1));

        if (!reduced) {
            bits.write(0, 1); // frame_id_numbers_present_flag
        }

        bits.write(useSb128 ? 1 : 0, 1); // use_128x128_superblock
        bits.write(0, 1); // enable_filter_intra
        bits.write(0, 1); // enable_intra_edge_filter

        if (!reduced) {
            bits.write(0, 1); // enable_interintra_comp
            bits.write(0, 1); // enable_masked_comp
            bits.write(0, 1); // enable_warped_motion
            bits.write(0, 1); // enable_dual_filter
            bits.write(enableOrderHint ? 1 : 0, 1); // enable_order_hint
            if (enableOrderHint) {
                bits.write(0, 1); // enable_jnt_comp
                bits.write(enableRefFrameMvs ? 1 : 0, 1); // enable_ref_frame_mvs
            }
        }

        return bits.toByteArray();
    }

    private static int bitsFor(int value) {
        if (value <= 0) return 1;
        return 32 - Integer.numberOfLeadingZeros(value);
    }

    private static byte[] concat(byte[] first, byte[] second) {
        byte[] result = Arrays.copyOf(first, first.length + second.length);
        System.arraycopy(second, 0, result, first.length, second.length);
        return result;
    }

    private static final class BitWriter {
        private byte[] bytes = new byte[16];
        private int length;
        private int freeBits = 8;

        void write(int value, int count) {
            if (count < 0
                    || count > 32
                    || (value != 0 && count < 32 - Integer.numberOfLeadingZeros(value))) {
                throw new IllegalArgumentException("Value does not fit its field");
            }
            for (int i = count - 1; i >= 0; i--) {
                writeBit((value >>> i) & 1);
            }
        }

        private void writeBit(int bit) {
            if (freeBits == 8) {
                if (length == bytes.length) bytes = Arrays.copyOf(bytes, bytes.length * 2);
                bytes[length++] = 0;
                freeBits = 0;
            }
            int index = length - 1;
            bytes[index] |= (byte) (bit << (7 - freeBits));
            freeBits++;
        }

        byte[] toByteArray() {
            return Arrays.copyOf(bytes, length);
        }
    }
}
