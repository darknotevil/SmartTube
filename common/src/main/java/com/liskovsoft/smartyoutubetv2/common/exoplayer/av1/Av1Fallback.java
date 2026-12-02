package com.liskovsoft.smartyoutubetv2.common.exoplayer.av1;

import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import java.util.List;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.PlaybackDiagnostics;

/** Chooses VP9 for this video; the original saved preset is kept. */
public final class Av1Fallback {
    private Av1Fallback() {}

    public static boolean isGuardError(Throwable error) {
        // Codec initialization can wrap the guard in several exceptions.
        for (int depth = 0; error != null && depth < 16; depth++, error = error.getCause()) {
            if (error instanceof AlitaAv1Guard.IncompatibleStreamException) return true;
        }
        return false;
    }

    public static FormatItem choose(List<FormatItem> formats, FormatItem current) {
        FormatItem best = null;
        if (formats == null) return null;
        for (FormatItem candidate : formats) {
            PlaybackDiagnostics.event("guard_fallback_candidate", PlaybackDiagnostics.format(candidate));
            if (candidate == null || candidate.getTrack() == null
                    || !candidate.getTrack().isVP9Codec()
                    || candidate.getHeight() <= 0
                    || candidate.getWidth() <= 0 || sameFormat(candidate, current)) continue;
            if (current != null && ((current.getWidth() > 0 && candidate.getWidth() > current.getWidth())
                    || (current.getHeight() > 0 && candidate.getHeight() > current.getHeight())
                    || (current.getFrameRate() > 0 && candidate.getFrameRate() > current.getFrameRate()))) continue;
            long pixels = (long) candidate.getWidth() * candidate.getHeight();
            long bestPixels = best == null ? -1 : (long) best.getWidth() * best.getHeight();
            if (pixels > bestPixels || (pixels == bestPixels
                    && candidate.getFrameRate() > best.getFrameRate())) best = candidate;
        }
        PlaybackDiagnostics.event("guard_fallback_choice", PlaybackDiagnostics.format(best));
        return best;
    }

    private static boolean sameFormat(FormatItem a, FormatItem b) {
        if (a == b) return true;
        if (b == null) return false;
        if (a.getFormatId() != null && b.getFormatId() != null)
            return a.getFormatId().equals(b.getFormatId());
        return a.getWidth() == b.getWidth() && a.getHeight() == b.getHeight()
                && a.getFrameRate() == b.getFrameRate()
                && b.getTrack() != null && b.getTrack().isVP9Codec();
    }
}
