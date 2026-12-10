package com.newtube.mobile.ui.ymntv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class YmnTvChannelTest {
    @Test
    public void parsesPlaylistAndKeepsServerOrder() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "{\"channels\":[{\"name\":\"News\",\"logo\":\"https://img.example/logo.png\","
                        + "\"group\":\"Local\",\"tvg_id\":\"news.one\",\"servers\":{"
                        + "\"Primary\":\"https://one.example/live.m3u8\","
                        + "\"Backup\":\"http://two.example/live.ts\"}}]}");

        assertEquals(1, channels.size());
        YmnTvChannel channel = channels.get(0);
        assertEquals("News", channel.getName());
        assertEquals("https://img.example/logo.png", channel.getLogo());
        assertEquals("Local", channel.getGroup());
        assertEquals("news.one", channel.getTvgId());
        assertEquals("Primary", channel.getServerLabel(0));
        assertEquals("http://two.example/live.ts", channel.getServerUrl(1));
    }

    @Test
    public void toleratesMissingFieldsAndSkipsInvalidServerUrls() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "{\"channels\":[{},null,{\"tvg_id\":\"fallback-id\",\"servers\":{"
                        + "\"bad\":\"javascript:alert(1)\",\"empty\":\" \","
                        + "\"valid\":\"https://stream.example/live.m3u8\"}}]}");

        assertEquals(2, channels.size());
        assertEquals("Channel 1", channels.get(0).getName());
        assertEquals("Other", channels.get(0).getGroup());
        assertEquals(0, channels.get(0).getServerCount());
        assertEquals("fallback-id", channels.get(1).getName());
        assertEquals(1, channels.get(1).getServerCount());
        assertEquals("https://stream.example/live.m3u8", channels.get(1).getServerUrl(0));
    }

    @Test
    public void acceptsTopLevelChannelArray() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "[{\"name\":\"Array channel\",\"servers\":{\"Main\":\"https://one.example/live.m3u8\"}}]");

        assertEquals(1, channels.size());
        assertEquals("Array channel", channels.get(0).getName());
        assertEquals("Main", channels.get(0).getServerLabel(0));
    }

    @Test
    public void channelAndServerSelectionWrapsAndFailsOverOncePerServer() throws Exception {
        List<YmnTvChannel> channels = YmnTvChannel.parsePlaylist(
                "{\"channels\":[{\"name\":\"One\",\"servers\":{\"A\":\"https://a.example/live.m3u8\","
                        + "\"B\":\"https://b.example/live.m3u8\"}},{\"name\":\"Two\","
                        + "\"servers\":{\"Only\":\"https://only.example/live.m3u8\"}}]}");
        YmnTvSelection selection = new YmnTvSelection(channels);

        assertTrue(selection.selectChannel(0));
        assertEquals("One", selection.getChannel().getName());
        assertEquals("https://a.example/live.m3u8", selection.getServerUrl());
        assertTrue(selection.selectServer(1));
        assertEquals("B", selection.getServerLabel());
        assertTrue(selection.selectServer(0));
        assertTrue(selection.advanceAfterFailure());
        assertEquals("B", selection.getServerLabel());
        assertFalse(selection.advanceAfterFailure());
        assertTrue(selection.stepServer(1));
        assertEquals("A", selection.getServerLabel());
        assertTrue(selection.stepChannel(1));
        assertEquals("Two", selection.getChannel().getName());
        assertEquals("Only", selection.getServerLabel());
        assertFalse(selection.stepServer(1));
        assertTrue(selection.stepChannel(-1));
        assertEquals("One", selection.getChannel().getName());
        assertTrue(selection.stepChannel(-1));
        assertEquals("Two", selection.getChannel().getName());
        assertFalse(selection.selectServer(4));
        assertFalse(selection.selectChannel(4));
    }
}
