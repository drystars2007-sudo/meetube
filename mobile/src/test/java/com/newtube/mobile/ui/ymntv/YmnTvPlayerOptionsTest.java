package com.newtube.mobile.ui.ymntv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.media3.ui.AspectRatioFrameLayout;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class YmnTvPlayerOptionsTest {
    @Test
    public void aspectOptionsMapToMedia3ResizeModes() {
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FILL,
                YmnTvPlayerOptions.resizeMode(YmnTvPlayerOptions.STRETCH));
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_ZOOM,
                YmnTvPlayerOptions.resizeMode(YmnTvPlayerOptions.CROP));
        assertEquals(AspectRatioFrameLayout.RESIZE_MODE_FIT,
                YmnTvPlayerOptions.resizeMode(YmnTvPlayerOptions.FIT_SCREEN));
        assertEquals(YmnTvPlayerOptions.CROP,
                YmnTvPlayerOptions.optionForResizeMode(AspectRatioFrameLayout.RESIZE_MODE_ZOOM));
        assertEquals(YmnTvPlayerOptions.FIT_SCREEN,
                YmnTvPlayerOptions.optionForResizeMode(123));
    }

    @Test
    public void relatedChannelsIncludeOnlyOtherChannelsFromSelectedGroup() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "{\"channels\":["
                        + "{\"name\":\"News One\",\"group\":\"News\",\"servers\":{}},"
                        + "{\"name\":\"News Two\",\"group\":\"News\",\"servers\":{}},"
                        + "{\"name\":\"Sports\",\"group\":\"Sports\",\"servers\":{}}]}");

        List<YmnTvChannel> related = YmnTvPlayerOptions.relatedChannels(channels, channels.get(0));
        assertEquals(1, related.size());
        assertEquals("News Two", related.get(0).getName());
        assertTrue(YmnTvPlayerOptions.relatedChannels(channels, channels.get(2)).isEmpty());
    }

    @Test
    public void channelSearchIsCaseInsensitiveAndCombinesWithGroupFilter() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "{\"channels\":["
                        + "{\"name\":\"World News\",\"group\":\"News\",\"servers\":{}},"
                        + "{\"name\":\"Local News\",\"group\":\"News\",\"servers\":{}},"
                        + "{\"name\":\"World Sport\",\"group\":\"Sports\",\"servers\":{}}]}");

        List<YmnTvChannel> matches =
                YmnTvPlayerOptions.filterChannels(channels, "News", "  WORLD ");
        assertEquals(2, YmnTvPlayerOptions.filterChannels(channels, "News", "").size());
        assertEquals(1, matches.size());
        assertEquals("World News", matches.get(0).getName());
        assertEquals(0, YmnTvPlayerOptions.filterChannels(channels, null, "missing").size());
        assertEquals(3, YmnTvPlayerOptions.filterChannels(channels, null, " ").size());
    }

    @Test
    public void channelDrawerOwnsTouchesInsteadOfPlayerLevelGestures() {
        assertTrue(YmnTvPlayerOptions.shouldHandleLevelSwipe(true, true, false));
        assertFalse(YmnTvPlayerOptions.shouldHandleLevelSwipe(true, true, true));
        assertFalse(YmnTvPlayerOptions.shouldHandleLevelSwipe(false, true, false));
    }
}
