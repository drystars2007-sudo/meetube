package com.newtube.mobile.ui.ymntv;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.MobileActivity;

import org.json.JSONException;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.Callback;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Playlist home and live-TV player for YmnTV mode. */
public class YmnTvActivity extends MobileActivity {
    private static final String STATE_CHANNEL_INDEX = "ymntv.channel";
    private static final String STATE_SERVER_INDEX = "ymntv.server";
    private static final String STATE_GROUP = "ymntv.group";
    private static final String STATE_PLAYER_PAGE = "ymntv.player_page";
    private static final String PLAYLIST_URL =
            "https://raw.githubusercontent.com/Mauahmad1/ymntv/refs/heads/main/playlist.json";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build();

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final List<YmnTvChannel> mChannels = new ArrayList<>();
    private final List<YmnTvChannel> mHomeChannels = new ArrayList<>();
    private final Set<String> mGroups = new LinkedHashSet<>();

    private YmnTvSelection mSelection;
    private Call mPlaylistCall;
    private ExoPlayer mPlayer;
    private PlayerView mPlayerView;
    private ChannelAdapter mHomeAdapter;
    private ChannelAdapter mSidebarAdapter;
    private RecyclerView mHomeList;
    private RecyclerView mSidebarList;
    private LinearLayout mGroupsView;
    private View mHomePage;
    private View mPlayerPage;
    @Nullable private View mDrawerLayer;
    private TextView mHomeStatus;
    private TextView mPlayerTitle;
    private TextView mServerName;
    private TextView mPlayerStatus;
    private TextView mHomeRetry;
    private TextView mPlayerRetry;
    private TextView mPreviousChannel;
    private TextView mNextChannel;
    private TextView mPreviousServer;
    private TextView mNextServer;

    @Nullable private String mActiveGroup;
    private boolean mShowingPlayer;
    private boolean mResumePlayerAfterRefresh;
    private boolean mNeedsPlaylistRefresh = true;
    private int mRestoreChannelIndex = -1;
    private int mRestoreServerIndex = -1;

    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            mRestoreChannelIndex = state.getInt(STATE_CHANNEL_INDEX, -1);
            mRestoreServerIndex = state.getInt(STATE_SERVER_INDEX, -1);
            mActiveGroup = state.getString(STATE_GROUP);
            mResumePlayerAfterRefresh = state.getBoolean(STATE_PLAYER_PAGE, false);
        }
        setContentView(R.layout.activity_ymntv);
        registerBackHandler(this::handleBack);
        bindViews();
        setupPlayer();
    }

    private void bindViews() {
        mHomePage = findViewById(R.id.ymntv_home_page);
        mPlayerPage = findViewById(R.id.ymntv_player_page);
        mDrawerLayer = findViewById(R.id.ymntv_drawer_layer);
        mHomeStatus = findViewById(R.id.ymntv_home_status);
        mHomeRetry = findViewById(R.id.ymntv_home_retry);
        mPlayerTitle = findViewById(R.id.ymntv_player_title);
        mServerName = findViewById(R.id.ymntv_server_name);
        mPlayerStatus = findViewById(R.id.ymntv_player_status);
        mPlayerRetry = findViewById(R.id.ymntv_player_retry);
        mPreviousChannel = findViewById(R.id.ymntv_previous_channel);
        mNextChannel = findViewById(R.id.ymntv_next_channel);
        mPreviousServer = findViewById(R.id.ymntv_previous_server);
        mNextServer = findViewById(R.id.ymntv_next_server);
        mGroupsView = findViewById(R.id.ymntv_groups);
        mPlayerView = findViewById(R.id.ymntv_player);
        mHomeList = findViewById(R.id.ymntv_home_grid);
        mSidebarList = findViewById(R.id.ymntv_drawer_list);

        int spanCount = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 3 : 2;
        mHomeList.setLayoutManager(new GridLayoutManager(this, spanCount));
        mHomeAdapter = new ChannelAdapter(true);
        mHomeList.setAdapter(mHomeAdapter);
        mSidebarList.setLayoutManager(new LinearLayoutManager(this));
        mSidebarAdapter = new ChannelAdapter(false);
        mSidebarList.setAdapter(mSidebarAdapter);

        findViewById(R.id.ymntv_mode_ymntube).setOnClickListener(v -> openYmnTube());
        findViewById(R.id.ymntv_mode_meetune).setOnClickListener(v -> openMeeTune());
        findViewById(R.id.ymntv_back_to_home).setOnClickListener(v -> showHomePage());
        findViewById(R.id.ymntv_drawer_button).setOnClickListener(v -> showDrawer());
        findViewById(R.id.ymntv_previous_channel).setOnClickListener(v -> stepChannel(-1));
        findViewById(R.id.ymntv_next_channel).setOnClickListener(v -> stepChannel(1));
        findViewById(R.id.ymntv_previous_server).setOnClickListener(v -> stepServer(-1));
        findViewById(R.id.ymntv_next_server).setOnClickListener(v -> stepServer(1));
        mServerName.setOnClickListener(v -> showServerMenu());
        mHomeRetry.setOnClickListener(v -> refreshPlaylist(mShowingPlayer || mResumePlayerAfterRefresh));
        mPlayerRetry.setOnClickListener(v -> {
            if (mSelection != null && !mSelection.getServerUrl().isEmpty()) {
                mSelection.retryCurrentServer();
                playSelectedServer();
            } else {
                refreshPlaylist(false);
            }
        });
        if (mDrawerLayer != null) {
            findViewById(R.id.ymntv_drawer_scrim).setOnClickListener(v -> closeDrawer());
        }
    }

    private void setupPlayer() {
        mPlayer = new ExoPlayer.Builder(this).build();
        mPlayerView.setPlayer(mPlayer);
        mPlayer.addListener(new Player.Listener() {
            @Override
            public void onPlayerError(@NonNull PlaybackException error) {
                if (!mShowingPlayer) return;
                if (mSelection != null && mSelection.advanceAfterFailure()) {
                    updateServerControls();
                    mPlayerStatus.setText(R.string.ymntv_stream_fallback);
                    playSelectedServer();
                } else {
                    showStreamError();
                }
            }

            @Override
            public void onPlaybackStateChanged(int playbackState) {
                if (mShowingPlayer && playbackState == Player.STATE_READY && mPlayer != null) {
                    YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
                    if (channel != null) {
                        mPlayerStatus.setText(getString(R.string.ymntv_live, channel.getName()));
                    }
                }
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (mNeedsPlaylistRefresh) {
            mNeedsPlaylistRefresh = false;
            refreshPlaylist(mShowingPlayer || mResumePlayerAfterRefresh);
        }
    }

    @Override
    protected void onPause() {
        mNeedsPlaylistRefresh = true;
        if (mPlayer != null) mPlayer.pause();
        super.onPause();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        mRestoreChannelIndex = -1;
        mRestoreServerIndex = -1;
        mActiveGroup = null;
        mResumePlayerAfterRefresh = false;
        mNeedsPlaylistRefresh = false;
        refreshPlaylist(false);
    }

    private void refreshPlaylist(boolean preservePlayerPage) {
        if (preservePlayerPage && mSelection != null && mSelection.getChannelIndex() >= 0) {
            mRestoreChannelIndex = mSelection.getChannelIndex();
            mRestoreServerIndex = mSelection.getServerIndex();
        } else if (!preservePlayerPage) {
            mRestoreChannelIndex = -1;
            mRestoreServerIndex = -1;
        }
        mResumePlayerAfterRefresh = preservePlayerPage;
        mShowingPlayer = false;
        closeDrawer();
        mHomePage.setVisibility(View.VISIBLE);
        mPlayerPage.setVisibility(View.GONE);
        mHomeStatus.setText(R.string.ymntv_loading);
        mHomeRetry.setVisibility(View.GONE);
        mChannels.clear();
        mHomeChannels.clear();
        mGroups.clear();
        mSelection = null;
        mHomeAdapter.notifyDataSetChanged();
        mSidebarAdapter.notifyDataSetChanged();
        if (mPlayer != null) {
            mPlayer.stop();
            mPlayer.clearMediaItems();
        }

        if (mPlaylistCall != null) mPlaylistCall.cancel();
        Request request = new Request.Builder().url(PLAYLIST_URL).build();
        mPlaylistCall = HTTP.newCall(request);
        mPlaylistCall.enqueue(new Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException error) {
                mMain.post(() -> {
                    if (!isFinishing() && !isDestroyed()) showPlaylistError();
                });
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) {
                List<YmnTvChannel> parsed = null;
                try (Response ignored = response) {
                    if (!response.isSuccessful()) throw new IOException("HTTP " + response.code());
                    ResponseBody body = response.body();
                    if (body == null) throw new IOException("Empty playlist response");
                    parsed = YmnTvChannel.parsePlaylist(body.string());
                } catch (IOException | JSONException error) {
                    android.util.Log.w("YmnTV", "Playlist refresh failed", error);
                }
                List<YmnTvChannel> result = parsed;
                mMain.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (result == null || result.isEmpty()) showPlaylistError();
                    else showPlaylist(result);
                });
            }
        });
    }

    private void showPlaylist(List<YmnTvChannel> channels) {
        mChannels.clear();
        mChannels.addAll(channels);
        mSelection = new YmnTvSelection(mChannels);
        mGroups.clear();
        for (YmnTvChannel channel : mChannels) mGroups.add(channel.getGroup());
        if (mActiveGroup != null && !mGroups.contains(mActiveGroup)) mActiveGroup = null;
        renderGroups();
        filterHomeChannels();
        mSidebarAdapter.notifyDataSetChanged();
        mHomeStatus.setText(getString(R.string.ymntv_channel_count, mChannels.size()));

        if (mResumePlayerAfterRefresh) {
            int index = mRestoreChannelIndex >= 0 && mRestoreChannelIndex < mChannels.size()
                    ? mRestoreChannelIndex : 0;
            if (mSelection.selectChannel(index) && mRestoreServerIndex >= 0) {
                mSelection.selectServer(mRestoreServerIndex);
            }
            mRestoreChannelIndex = -1;
            mRestoreServerIndex = -1;
            mResumePlayerAfterRefresh = false;
            showPlayerPage(true);
        } else {
            if (mRestoreChannelIndex >= 0 && mRestoreChannelIndex < mChannels.size()) {
                mSelection.selectChannel(mRestoreChannelIndex);
                if (mRestoreServerIndex >= 0) mSelection.selectServer(mRestoreServerIndex);
            }
            mRestoreChannelIndex = -1;
            mRestoreServerIndex = -1;
            mHomeAdapter.notifyDataSetChanged();
            mSidebarAdapter.notifyDataSetChanged();
            showHomePage();
        }
    }

    private void renderGroups() {
        mGroupsView.removeAllViews();
        addGroupChip(getString(R.string.ymntv_group_all), null);
        for (String group : mGroups) addGroupChip(group, group);
    }

    private void addGroupChip(String label, @Nullable String group) {
        TextView chip = new TextView(this);
        boolean selected = group == null ? mActiveGroup == null : group.equals(mActiveGroup);
        chip.setText(label);
        chip.setTextSize(14);
        chip.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        chip.setSelected(selected);
        chip.setTextColor(getColor(R.color.mobile_color_on_surface));
        chip.setGravity(android.view.Gravity.CENTER);
        int horizontal = dp(14);
        chip.setPadding(horizontal, dp(8), horizontal, dp(8));
        chip.setFocusable(true);
        chip.setClickable(true);
        chip.setContentDescription(label);
        chip.setBackground(makeChipBackground(selected));
        chip.setOnClickListener(v -> {
            mActiveGroup = group;
            renderGroups();
            filterHomeChannels();
        });
        mGroupsView.addView(chip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private GradientDrawable makeChipBackground(boolean selected) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? getColor(R.color.mobile_color_surface) : Color.TRANSPARENT);
        background.setCornerRadius(dp(18));
        return background;
    }

    private void filterHomeChannels() {
        mHomeChannels.clear();
        for (YmnTvChannel channel : mChannels) {
            if (mActiveGroup == null || mActiveGroup.equals(channel.getGroup())) {
                mHomeChannels.add(channel);
            }
        }
        if (mHomeAdapter != null) mHomeAdapter.notifyDataSetChanged();
    }

    private void showHomePage() {
        mShowingPlayer = false;
        closeDrawer();
        mPlayer.pause();
        mHomePage.setVisibility(View.VISIBLE);
        mPlayerPage.setVisibility(View.GONE);
    }

    private void showPlayerPage(boolean startPlayback) {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        if (channel == null) return;
        mShowingPlayer = true;
        mHomePage.setVisibility(View.GONE);
        mPlayerPage.setVisibility(View.VISIBLE);
        updateSelectedChannel();
        mHomeAdapter.notifyDataSetChanged();
        mSidebarAdapter.notifyDataSetChanged();
        if (startPlayback) playSelectedServer();
    }

    private void selectChannel(YmnTvChannel channel, boolean openPlayer) {
        int index = mChannels.indexOf(channel);
        if (mSelection == null || !mSelection.selectChannel(index)) return;
        if (openPlayer) {
            showPlayerPage(true);
        } else {
            updateSelectedChannel();
            mSidebarAdapter.notifyDataSetChanged();
            mHomeAdapter.notifyDataSetChanged();
            playSelectedServer();
            closeDrawer();
        }
    }

    private void stepChannel(int offset) {
        if (mSelection != null && mSelection.stepChannel(offset)) {
            updateSelectedChannel();
            mHomeAdapter.notifyDataSetChanged();
            mSidebarAdapter.notifyDataSetChanged();
            playSelectedServer();
        }
    }

    private void updateSelectedChannel() {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        mPlayerTitle.setText(channel == null ? getString(R.string.ymntv_no_channel) : channel.getName());
        updateServerControls();
    }

    private void updateServerControls() {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        int count = channel == null ? 0 : channel.getServerCount();
        int index = mSelection == null ? -1 : mSelection.getServerIndex();
        mServerName.setText(count == 0 ? getString(R.string.ymntv_no_servers)
                : getString(R.string.ymntv_server_count, index + 1, count, mSelection.getServerLabel()));
        boolean enabled = count > 1;
        mPreviousServer.setEnabled(enabled);
        mNextServer.setEnabled(enabled);
        mServerName.setEnabled(count > 0);
    }

    private void stepServer(int offset) {
        if (mSelection != null && mSelection.stepServer(offset)) {
            updateServerControls();
            playSelectedServer();
        }
    }

    private void showServerMenu() {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        if (channel == null || channel.getServerCount() < 2) return;
        PopupMenu menu = new PopupMenu(this, mServerName);
        List<String> labels = channel.getServerLabels();
        for (int i = 0; i < labels.size(); i++) menu.getMenu().add(0, i, i, labels.get(i));
        menu.setOnMenuItemClickListener((MenuItem item) -> {
            if (mSelection.selectServer(item.getItemId())) {
                updateServerControls();
                playSelectedServer();
            }
            return true;
        });
        menu.show();
    }

    private void playSelectedServer() {
        String url = mSelection == null ? "" : mSelection.getServerUrl();
        if (url.isEmpty() || mPlayer == null) {
            mPlayerView.setVisibility(View.GONE);
            mPlayerStatus.setText(R.string.ymntv_no_servers);
            mPlayerRetry.setVisibility(View.GONE);
            return;
        }
        mPlayerView.setVisibility(View.VISIBLE);
        mPlayerRetry.setVisibility(View.GONE);
        YmnTvChannel channel = mSelection.getChannel();
        mPlayerStatus.setText(getString(R.string.ymntv_connecting, channel.getName()));
        MediaItem.Builder item = new MediaItem.Builder().setUri(url);
        String path = android.net.Uri.parse(url).getLastPathSegment();
        if (path != null && path.toLowerCase(java.util.Locale.ROOT).contains(".m3u8")) {
            item.setMimeType(MimeTypes.APPLICATION_M3U8);
        }
        mPlayer.setMediaItem(item.build());
        mPlayer.prepare();
        mPlayer.play();
    }

    private void showDrawer() {
        if (mDrawerLayer != null) {
            mDrawerLayer.setVisibility(View.VISIBLE);
            mSidebarList.requestFocus();
        }
    }

    private void closeDrawer() {
        if (mDrawerLayer != null) mDrawerLayer.setVisibility(View.GONE);
    }

    private void handleBack() {
        if (mDrawerLayer != null && mDrawerLayer.getVisibility() == View.VISIBLE) {
            closeDrawer();
        } else if (mShowingPlayer) {
            showHomePage();
        } else {
            finish();
        }
    }

    private void showPlaylistError() {
        mHomeStatus.setText(R.string.ymntv_playlist_failed);
        mHomeRetry.setText(R.string.ymntv_retry);
        mHomeRetry.setVisibility(View.VISIBLE);
    }

    private void showStreamError() {
        mPlayerStatus.setText(R.string.ymntv_stream_failed);
        mPlayerRetry.setText(R.string.ymntv_retry_stream);
        mPlayerRetry.setVisibility(View.VISIBLE);
    }

    private void openYmnTube() {
        startActivity(new Intent(this, com.newtube.mobile.ui.browse.MobileBrowseActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
        overridePendingTransition(0, R.anim.mobile_fade_out);
    }

    private void openMeeTune() {
        startActivity(new Intent(this, com.newtube.mobile.ui.meetune.MeeTuneActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT | Intent.FLAG_ACTIVITY_SINGLE_TOP));
        finish();
        overridePendingTransition(R.anim.meetune_switch_enter, R.anim.mobile_fade_out);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle state) {
        state.putInt(STATE_CHANNEL_INDEX, mSelection == null
                ? mRestoreChannelIndex : mSelection.getChannelIndex());
        state.putInt(STATE_SERVER_INDEX, mSelection == null
                ? mRestoreServerIndex : mSelection.getServerIndex());
        state.putString(STATE_GROUP, mActiveGroup);
        state.putBoolean(STATE_PLAYER_PAGE, mShowingPlayer || mResumePlayerAfterRefresh);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (mPlaylistCall != null) mPlaylistCall.cancel();
        if (mPlayerView != null) mPlayerView.setPlayer(null);
        if (mPlayer != null) {
            mPlayer.release();
            mPlayer = null;
        }
        super.onDestroy();
    }

    private final class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.Holder> {
        private final boolean mCards;

        ChannelAdapter(boolean cards) {
            mCards = cards;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int layout = mCards ? R.layout.item_ymntv_channel_card : R.layout.item_ymntv_channel;
            View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            YmnTvChannel channel = mCards ? mHomeChannels.get(position) : mChannels.get(position);
            boolean selected = mSelection != null && mSelection.getChannel() == channel;
            holder.name.setText(channel.getName());
            holder.group.setText(channel.getGroup());
            holder.name.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            holder.itemView.setActivated(selected);
            holder.itemView.setContentDescription(channel.getName() + ", " + channel.getGroup());
            Glide.with(holder.logo).load(channel.getLogo()).placeholder(android.R.drawable.ic_menu_gallery)
                    .error(android.R.drawable.ic_menu_gallery).into(holder.logo);
            holder.itemView.setOnClickListener(v -> selectChannel(channel, mCards));
        }

        @Override
        public int getItemCount() {
            return mCards ? mHomeChannels.size() : mChannels.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final android.widget.ImageView logo;
            final TextView name;
            final TextView group;

            Holder(@NonNull View itemView) {
                super(itemView);
                logo = itemView.findViewById(R.id.ymntv_channel_logo);
                name = itemView.findViewById(R.id.ymntv_channel_title);
                group = itemView.findViewById(R.id.ymntv_channel_group);
            }
        }
    }
}
