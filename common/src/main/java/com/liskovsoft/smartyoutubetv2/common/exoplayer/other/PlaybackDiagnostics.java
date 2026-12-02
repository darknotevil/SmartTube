package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

import android.os.SystemClock;
import android.util.Log;
import com.google.android.exoplayer2.Format;
import com.liskovsoft.smartyoutubetv2.common.BuildConfig;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Small metadata-only trace, independent of HTTP body/profiler logging. */
public final class PlaybackDiagnostics {
    private static final AtomicLong NEXT = new AtomicLong();
    private PlaybackDiagnostics() {}

    public static void event(String name, String details) {
        if (!"stav1guard".equals(BuildConfig.FLAVOR)) return;
        Log.i("AlitaDiag", "seq=" + NEXT.incrementAndGet() + " uptimeMs="
                + SystemClock.elapsedRealtime() + " event=" + name + " " + safe(details));
    }

    public static String format(Format format) {
        if (format == null) return "format=none";
        return "id=" + safe(format.id) + " mime=" + safe(format.sampleMimeType)
                + " codec=" + safe(format.codecs) + " size=" + format.width + "x" + format.height
                + " fps=" + format.frameRate + " bitrate=" + format.bitrate;
    }

    public static String format(FormatItem item) {
        if (item == null) return "format=none";
        return item.getTrack() != null && item.getTrack().format != null
                ? format(item.getTrack().format)
                : "id=" + safe(item.getFormatId()) + " size=" + item.getWidth() + "x" + item.getHeight();
    }

    public static String error(Throwable error) {
        StringBuilder result = new StringBuilder();
        for (int i = 0; error != null && i < 8; i++, error = error.getCause()) {
            if (i != 0) result.append(" <- ");
            result.append(error.getClass().getSimpleName());
            // Unknown exception text may contain tokens; retain only status codes
            // and our own fixed AV1 rejection messages.
            String message = error.getMessage();
            if (error instanceof com.liskovsoft.smartyoutubetv2.common.exoplayer.av1.AlitaAv1Guard.IncompatibleStreamException) {
                result.append(':').append(safe(message));
            } else if (message != null) {
                Matcher status = Pattern.compile("Response code: [0-9]{3}").matcher(message);
                if (status.find()) result.append(':').append(status.group());
            }
        }
        return result.toString();
    }

    public static String callerOutside(Class<?> owner) {
        for (StackTraceElement frame : new Throwable().getStackTrace()) {
            if (!frame.getClassName().equals(PlaybackDiagnostics.class.getName())
                    && !frame.getClassName().equals(owner.getName())) {
                return frame.getClassName() + "." + frame.getMethodName() + ":" + frame.getLineNumber();
            }
        }
        return "unknown";
    }

    private static String safe(String value) {
        if (value == null) return "none";
        String clean = value.replaceAll("https?://\\S+", "<url>").replace('\n', ' ').replace('\r', ' ');
        return clean.length() > 1800 ? clean.substring(0, 1800) + "..." : clean;
    }
}
