package com.newtube.mobile.ui.ymntv;

import androidx.annotation.NonNull;

import androidx.media3.ui.AspectRatioFrameLayout;

import java.util.ArrayList;
import java.util.List;

/** Pure selection helpers for YmnTV's player aspect modes and related-channel strip. */
final class YmnTvPlayerOptions {
    static final int STRETCH = 0;
    static final int CROP = 1;
    static final int FIT_SCREEN = 2;

    private YmnTvPlayerOptions() {
    }

    static int resizeMode(int option) {
        switch (option) {
            case STRETCH:
                return AspectRatioFrameLayout.RESIZE_MODE_FILL;
            case CROP:
                return AspectRatioFrameLayout.RESIZE_MODE_ZOOM;
            case FIT_SCREEN:
            default:
                return AspectRatioFrameLayout.RESIZE_MODE_FIT;
        }
    }

    static int optionForResizeMode(int resizeMode) {
        switch (resizeMode) {
            case AspectRatioFrameLayout.RESIZE_MODE_FILL:
                return STRETCH;
            case AspectRatioFrameLayout.RESIZE_MODE_ZOOM:
                return CROP;
            case AspectRatioFrameLayout.RESIZE_MODE_FIT:
            default:
                return FIT_SCREEN;
        }
    }

    @NonNull
    static List<YmnTvChannel> relatedChannels(@NonNull List<YmnTvChannel> channels,
                                               @NonNull YmnTvChannel selected) {
        List<YmnTvChannel> related = new ArrayList<>();
        for (YmnTvChannel channel : channels) {
            if (channel != selected && selected.getGroup().equals(channel.getGroup())) {
                related.add(channel);
            }
        }
        return related;
    }
}
