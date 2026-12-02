package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

/** Identity and one-shot request bookkeeping for per-video playback recovery. */
public final class VideoRecoveryState {
    private String videoId;
    private String pendingBufferingVideoId;

    /** Unknown identities conservatively start a new video rather than share state. */
    public boolean onVideo(String nextVideoId) {
        boolean changed = !known(nextVideoId) || !nextVideoId.equals(videoId);
        videoId = nextVideoId;
        if (changed) cancelBufferingReload();
        return changed;
    }

    public void scheduleBufferingReload(String requestedVideoId) {
        pendingBufferingVideoId = known(requestedVideoId) ? requestedVideoId : null;
    }

    /** Always consume the request, including when the current video no longer matches. */
    public boolean takeBufferingReload(String currentVideoId) {
        String pending = pendingBufferingVideoId;
        pendingBufferingVideoId = null;
        return pending != null && pending.equals(currentVideoId);
    }

    public boolean cancelBufferingReload() {
        boolean pending = pendingBufferingVideoId != null;
        pendingBufferingVideoId = null;
        return pending;
    }

    private static boolean known(String id) {
        return id != null && !id.isEmpty();
    }
}
