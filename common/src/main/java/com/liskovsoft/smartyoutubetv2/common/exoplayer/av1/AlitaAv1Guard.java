package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import android.os.Build;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.PlaybackDiagnostics;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.decoder.DecoderInputBuffer;
import com.liskovsoft.sharedutils.mylogger.Log;

/** Input gate for the measured M7642 SB64/reference-MV corruption condition.
 * Does not rewrite an already encoded stream. Sequence capability is a conservative
 * test: all-intra streams advertising ref-MV can also be rejected.
 */
public final class AlitaAv1Guard {
    private boolean enabled;
    private Format format;
    private Av1SequenceHeader sequence;
    private boolean checkedSample;

    public void configure(String codecName, Format newFormat) {
        enabled = "alita".equalsIgnoreCase(Build.BOARD)
                && ("OMX.MS.AV1.Decoder".equalsIgnoreCase(codecName)
                || "OMX.MS.AV1.Decoder.secure".equalsIgnoreCase(codecName));
        PlaybackDiagnostics.event("codec_configure", "board=" + Build.BOARD + " decoder=" + codecName
                + " guardEnabled=" + enabled + " " + PlaybackDiagnostics.format(newFormat));
        onFormat(newFormat);
    }

    public void onFormat(Format newFormat) {
        format = newFormat;
        sequence = null;
        checkedSample = false;
        PlaybackDiagnostics.event("guard_format", "enabled=" + enabled + " csdCount="
                + newFormat.initializationData.size() + " " + PlaybackDiagnostics.format(newFormat));
        if (!enabled || !"video/av01".equals(newFormat.sampleMimeType)) return;
        for (byte[] config : newFormat.initializationData) {
            Av1SequenceHeader parsed = Av1SequenceHeader.parse(config, 0, config.length);
            PlaybackDiagnostics.event("av1_header", "source=csd bytes=" + config.length
                    + " result=" + describe(parsed));
            if (parsed != null) sequence = parsed;
        }
        rejectRiskySequence();
    }

    public void check(DecoderInputBuffer buffer) {
        if (!enabled || format == null || !"video/av01".equals(format.sampleMimeType)) return;
        // Sequence headers may be supplied in-band (not in av1C), especially with SABR.
        // Recheck keyframes as well so an in-band sequence change cannot reuse old state.
        if (!checkedSample || buffer.isKeyFrame()) {
            Av1SequenceHeader parsed = buffer.isEncrypted() || buffer.data == null
                    ? null : Av1SequenceHeader.parse(buffer.data);
            PlaybackDiagnostics.event("av1_header", "source=sample keyframe=" + buffer.isKeyFrame()
                    + " encrypted=" + buffer.isEncrypted() + " ptsUs=" + buffer.timeUs
                    + " result=" + describe(parsed) + " cached=" + describe(sequence));
            if (parsed != null) sequence = parsed;
            rejectRiskySequence();
            if (sequence == null && (format.height <= 0 || format.height > 1088)) {
                PlaybackDiagnostics.event("av1_decision", "decision=reject reason=missing_header "
                        + PlaybackDiagnostics.format(format));
                throw new IncompatibleStreamException("AV1: sequence header unavailable for "
                        + format.width + "x" + format.height);
            }
            checkedSample = true;
        }
    }

    private void rejectRiskySequence() {
        PlaybackDiagnostics.event("av1_decision", "decision="
                + (sequence == null ? "await_sample_header" : sequence.isRisky() ? "reject" : "allow")
                + " sequence=" + describe(sequence) + " " + PlaybackDiagnostics.format(format));
        if (sequence == null) return;
        Log.i("AlitaAv1Guard", "AV1 sequence: " + sequence.maxWidth + "x"
                + sequence.maxHeight + " SB=" + sequence.superblockSize
                + " ref-MV=" + sequence.enableRefFrameMvs);
        if (sequence.isRisky()) {
            throw new IncompatibleStreamException("AV1: SB64, ref-MV enabled, sequence height="
                    + sequence.maxHeight);
        }
    }

    private static String describe(Av1SequenceHeader header) {
        return header == null ? "unknown" : header.maxWidth + "x" + header.maxHeight
                + ",sb=" + header.superblockSize + ",refMv=" + header.enableRefFrameMvs;
    }

    public static final class IncompatibleStreamException extends RuntimeException {
        public IncompatibleStreamException(String message) { super(message); }
    }
}
