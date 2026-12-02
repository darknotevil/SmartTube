package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import java.nio.ByteBuffer;

/**
 * Reads the AV1 sequence-header fields used by the M7642 input guard. Pure Java 8; no Android dependencies.
 *
 * <p>Syntax: AV1 specification sections 5.5 (OBU header and LEB128) and
 * 5.5.3 (uncompressed sequence header).
 */
public final class Av1SequenceHeader {
    public final int superblockSize;
    public final int maxWidth;
    public final int maxHeight;
    public final boolean enableRefFrameMvs;

    private Av1SequenceHeader(
            int superblockSize, int width, int height, boolean enableRefFrameMvs) {
        this.superblockSize = superblockSize;
        maxWidth = width;
        maxHeight = height;
        this.enableRefFrameMvs = enableRefFrameMvs;
    }

    /**
     * Conservative risk test for the known M7642 AV1 corruption case.
     * The height boundary and ref-MV exception come from controlled decoder tests.
     */
    public boolean isRisky() {
        return superblockSize == 64 && maxHeight > 1088 && enableRefFrameMvs;
    }

    /**
     * Parses either an AV1CodecConfigurationRecord body (starting at its
     * marker/version byte) or a raw OBU stream.
     *
     * @return the first sequence header, or {@code null} when no valid one is
     *         present. Multiple sequence headers must agree exactly.
     */
    public static Av1SequenceHeader parse(byte[] data, int offset, int length) {
        if (data == null
                || offset < 0
                || length < 0
                || offset > data.length
                || length > data.length - offset) {
            return null;
        }

        return parse(ByteBuffer.wrap(data, offset, length));
    }

    /** Reads absolute buffer offsets without copying frame data or changing the buffer window. */
    public static Av1SequenceHeader parse(ByteBuffer data) {
        if (data == null) return null;
        int pos = data.position();
        int end = data.limit();
        if (pos < end && data.get(pos) == (byte) 0x81) {
            if (end - pos < 4) return null;
            pos += 4;
        }
        Av1SequenceHeader found = null;
        try {
            while (pos < end) {
                int header = data.get(pos++) & 0xff;
                if ((header & 0x81) != 0) return null;
                int type = (header >> 3) & 0x0f;
                if ((header & 0x04) != 0) {
                    if (pos >= end || (data.get(pos++) & 0x07) != 0) return null;
                }
                long size = end - pos;
                if ((header & 0x02) != 0) {
                    size = 0;
                    boolean complete = false;
                    for (int shift = 0; shift < 56; shift += 7) {
                        if (pos >= end) return null;
                        int next = data.get(pos++) & 0xff;
                        size |= (long) (next & 0x7f) << shift;
                        if ((next & 0x80) == 0) { complete = true; break; }
                    }
                    if (!complete || size > end - pos) return null;
                }
                if (type == 1) {
                    Av1SequenceHeader sequence = parseSequence(data, pos, (int) size);
                    if (sequence == null || (found != null && !found.equals(sequence))) return null;
                    found = sequence;
                }
                pos += (int) size;
            }
            return found;
        } catch (IllegalArgumentException truncated) {
            return null;
        }
    }

    private static Av1SequenceHeader parseSequence(ByteBuffer data, int offset, int length) {
        // Keep bit positions comfortably within positive int range.
        if (length > 0x1fffffff) return null;

        Bits bits = new Bits(data, offset, length);
        int profile = bits.read(3);
        boolean stillPicture = bits.read(1) != 0;
        boolean reducedHeader = bits.read(1) != 0;
        if (profile > 2 || (reducedHeader && !stillPicture)) return null;

        boolean decoderModelInfo = false;
        int bufferDelayBits = 0;
        if (reducedHeader) {
            bits.skip(5); // seq_level_idx[0]
        } else {
            if (bits.read(1) != 0) { // timing_info_present_flag
                bits.skip(32); // num_units_in_display_tick
                bits.skip(32); // time_scale
                if (bits.read(1) != 0) bits.readUvlc(); // equal_picture_interval
                decoderModelInfo = bits.read(1) != 0;
                if (decoderModelInfo) {
                    bufferDelayBits = bits.read(5) + 1;
                    bits.skip(32); // num_units_in_decoding_tick
                    bits.skip(5);  // buffer_removal_time_length_minus_1
                    bits.skip(5);  // frame_presentation_time_length_minus_1
                }
            }

            boolean initialDisplayDelayPresent = bits.read(1) != 0;
            int operatingPoints = bits.read(5) + 1;
            for (int i = 0; i < operatingPoints; i++) {
                bits.skip(12); // operating_point_idc[i]
                if (bits.read(5) > 7) bits.skip(1); // seq_tier[i]
                if (decoderModelInfo && bits.read(1) != 0) {
                    bits.skip(bufferDelayBits * 2 + 1);
                }
                if (initialDisplayDelayPresent && bits.read(1) != 0) {
                    bits.skip(4); // initial_display_delay_minus_1[i]
                }
            }
        }

        int widthBits = bits.read(4) + 1;
        int heightBits = bits.read(4) + 1;
        int width = bits.read(widthBits) + 1;
        int height = bits.read(heightBits) + 1;

        if (!reducedHeader && bits.read(1) != 0) { // frame_id_numbers_present_flag
            bits.skip(4); // delta_frame_id_length_minus_2
            bits.skip(3); // additional_frame_id_length_minus_1
        }

        int superblockSize = bits.read(1) == 0 ? 64 : 128;
        bits.read(1); // enable_filter_intra
        bits.read(1); // enable_intra_edge_filter

        boolean enableRefFrameMvs = false;
        if (reducedHeader) {
            return new Av1SequenceHeader(superblockSize, width, height, false);
        }

        bits.read(1); // enable_interintra_comp
        bits.read(1); // enable_masked_comp
        bits.read(1); // enable_warped_motion
        bits.read(1); // enable_dual_filter

        if (bits.read(1) != 0) { // enable_order_hint
            bits.read(1); // enable_jnt_comp
            enableRefFrameMvs = bits.read(1) != 0;
        }

        return new Av1SequenceHeader(superblockSize, width, height, enableRefFrameMvs);
    }

    private boolean equals(Av1SequenceHeader other) {
        return superblockSize == other.superblockSize
                && maxWidth == other.maxWidth
                && maxHeight == other.maxHeight
                && enableRefFrameMvs == other.enableRefFrameMvs;
    }

    private static final class Bits {
        private final ByteBuffer data;
        private final int start;
        private final int length;
        private int position;

        Bits(ByteBuffer data, int offset, int size) {
            this.data = data;
            start = offset;
            length = size * 8;
        }

        int read(int count) {
            if (count < 0 || count > 31 || position > length - count) {
                throw new IllegalArgumentException("Truncated AV1 sequence header");
            }

            int value = 0;
            for (int i = 0; i < count; i++, position++) {
                int bit = (data.get(start + (position >> 3)) >> (7 - (position & 7))) & 1;
                value = (value << 1) | bit;
            }
            return value;
        }

        void skip(int count) {
            if (count < 0 || position > length - count) {
                throw new IllegalArgumentException("Truncated AV1 sequence header");
            }
            position += count;
        }

        void readUvlc() {
            int leadingZeros = 0;
            while (read(1) == 0) {
                if (++leadingZeros == 32) return; // uvlc maximum sentinel
            }
            skip(leadingZeros);
        }
    }
}
