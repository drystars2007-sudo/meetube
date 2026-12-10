package com.newtube.mobile.ui.ymntv;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Current channel/server and per-channel stream failover state. */
public final class YmnTvSelection {
    private final List<YmnTvChannel> mChannels;
    private final Set<String> mFailedServers = new HashSet<>();
    private int mChannelIndex = -1;
    private int mServerIndex = -1;

    public YmnTvSelection(@NonNull List<YmnTvChannel> channels) {
        mChannels = Collections.unmodifiableList(new ArrayList<>(channels));
    }

    public boolean selectChannel(int index) {
        if (index < 0 || index >= mChannels.size()) return false;
        mChannelIndex = index;
        mServerIndex = mChannels.get(index).getServerCount() > 0 ? 0 : -1;
        mFailedServers.clear();
        return true;
    }

    public boolean stepChannel(int offset) {
        int count = mChannels.size();
        if (count == 0) return false;
        int index = mChannelIndex < 0 ? 0 : (mChannelIndex + offset % count + count) % count;
        return selectChannel(index);
    }

    public boolean selectServer(int index) {
        YmnTvChannel channel = getChannel();
        if (channel == null || index < 0 || index >= channel.getServerCount()) return false;
        mServerIndex = index;
        mFailedServers.clear();
        return true;
    }

    public boolean stepServer(int offset) {
        YmnTvChannel channel = getChannel();
        int count = channel == null ? 0 : channel.getServerCount();
        if (count == 0) return false;
        mServerIndex = (mServerIndex + offset % count + count) % count;
        mFailedServers.clear();
        return true;
    }

    public void retryCurrentServer() {
        mFailedServers.clear();
    }

    /** Marks the current stream failed and selects the next untried entry, if one remains. */
    public boolean advanceAfterFailure() {
        YmnTvChannel channel = getChannel();
        if (channel == null || mServerIndex < 0) return false;
        mFailedServers.add(channel.getServerUrl(mServerIndex));
        int count = channel.getServerCount();
        for (int offset = 1; offset < count; offset++) {
            int candidate = (mServerIndex + offset) % count;
            if (!mFailedServers.contains(channel.getServerUrl(candidate))) {
                mServerIndex = candidate;
                return true;
            }
        }
        return false;
    }

    @Nullable
    public YmnTvChannel getChannel() {
        return mChannelIndex >= 0 && mChannelIndex < mChannels.size()
                ? mChannels.get(mChannelIndex) : null;
    }

    public int getChannelIndex() {
        return mChannelIndex;
    }

    public int getServerIndex() {
        return mServerIndex;
    }

    @NonNull
    public String getServerLabel() {
        YmnTvChannel channel = getChannel();
        return channel == null ? "" : channel.getServerLabel(mServerIndex);
    }

    @NonNull
    public String getServerUrl() {
        YmnTvChannel channel = getChannel();
        return channel == null ? "" : channel.getServerUrl(mServerIndex);
    }
}
