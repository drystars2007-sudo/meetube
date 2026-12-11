package com.newtube.mobile.ui.ymntv;

import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewConfiguration;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.view.WindowInsetsCompat;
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
import com.google.android.material.card.MaterialCardView;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.ui.common.MobileActivity;
import com.newtube.mobile.ui.playback.PlayerGesturePrefs;
import com.newtube.mobile.ui.playback.SwipeLevels;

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
    private static final String STATE_GROUPS_PAGE = "ymntv.groups_page";
    private static final String STATE_DRAWER_GROUP = "ymntv.drawer_group";
    private static final String STATE_PLAYER_PAGE = "ymntv.player_page";
    private static final String STATE_FULLSCREEN = "ymntv.fullscreen";
    private static final String STATE_SEARCH_QUERY = "ymntv.search_query";
    private static final String PLAYER_PREFS = "ymntv_player";
    private static final String KEY_ASPECT_MODE = "aspect_mode";
    private static final long FULLSCREEN_CONTROLS_HIDE_DELAY_MS = 5_000L;
    private static final String PLAYLIST_URL =
            "https://raw.githubusercontent.com/Mauahmad1/ymntv/refs/heads/main/playlist.json";
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .build();

    private final Handler mMain = new Handler(Looper.getMainLooper());
    private final Runnable mHideFullscreenControls = this::hideFullscreenControls;
    private final List<YmnTvChannel> mChannels = new ArrayList<>();
    private final List<YmnTvChannel> mHomeChannels = new ArrayList<>();
    private final List<YmnTvChannel> mSidebarChannels = new ArrayList<>();
    private final List<YmnTvChannel> mRelatedChannels = new ArrayList<>();
    private final Set<String> mGroups = new LinkedHashSet<>();
    private final List<String> mHomeGroups = new ArrayList<>();

    private YmnTvSelection mSelection;
    private Call mPlaylistCall;
    private ExoPlayer mPlayer;
    private PlayerView mPlayerView;
    private SwipeLevels mSwipeLevels;
    private ChannelAdapter mHomeAdapter;
    private ChannelAdapter mSidebarAdapter;
    private ChannelAdapter mRelatedAdapter;
    private GroupCardAdapter mGroupCardAdapter;
    private GroupFilterAdapter mGroupFilterAdapter;
    private RecyclerView mHomeList;
    private RecyclerView mSidebarList;
    private RecyclerView mRelatedList;
    private RecyclerView mGroupsGrid;
    private RecyclerView mDrawerGroupsList;
    private LinearLayout mBrowseHeader;
    private TextView mBrowseTitle;
    private TextView mBrowseAllChannels;
    private LinearLayout mFullscreenServers;
    private LinearLayout mPlayerPage;
    private LinearLayout mPlayerContent;
    private LinearLayout mPlayerFooter;
    private FrameLayout mVideoContainer;
    private View mPlayerToolbar;
    private View mFullscreenOverlay;
    private View mLevelOverlay;
    private TextView mFullscreenTitle;
    private TextView mLevelText;
    private ImageView mLevelIcon;
    private ImageButton mFullscreenButton;
    private ImageButton mFullscreenExit;
    private ImageButton mPlayerSettingsButton;
    private ImageButton mFullscreenSettingsButton;
    private View mRelatedTitle;
    private View mHomePage;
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
    private EditText mHomeSearch;

    @Nullable private String mActiveGroup;
    private boolean mShowingPlayer;
    private boolean mResumePlayerAfterRefresh;
    private boolean mNeedsPlaylistRefresh = true;
    private boolean mFullscreen;
    private boolean mShowingGroupsPage = true;
    private boolean mHasDrawerGroupChoice;
    private boolean mLevelSwipeActive;
    private boolean mIgnoreTouchSequence;
    private String mSearchQuery = "";
    private float mTouchStartX;
    private float mTouchStartY;
    private int mRestoreChannelIndex = -1;
    private int mRestoreServerIndex = -1;
    private int mTouchLevelKind;
    @Nullable private String mDrawerGroup;

    @Override
    protected void onCreate(@Nullable Bundle state) {
        super.onCreate(state);
        if (state != null) {
            mRestoreChannelIndex = state.getInt(STATE_CHANNEL_INDEX, -1);
            mRestoreServerIndex = state.getInt(STATE_SERVER_INDEX, -1);
            mActiveGroup = state.getString(STATE_GROUP);
            mShowingGroupsPage = state.getBoolean(STATE_GROUPS_PAGE, true);
            mDrawerGroup = state.getString(STATE_DRAWER_GROUP);
            mResumePlayerAfterRefresh = state.getBoolean(STATE_PLAYER_PAGE, false);
            mFullscreen = state.getBoolean(STATE_FULLSCREEN, false);
            mSearchQuery = state.getString(STATE_SEARCH_QUERY, "");
        }
        setContentView(R.layout.activity_ymntv);
        registerBackHandler(this::handleBack);
        bindViews();
        setupPlayer();
        applyFullscreenUi();
    }

    private void bindViews() {
        mHomePage = findViewById(R.id.ymntv_home_page);
        mPlayerPage = findViewById(R.id.ymntv_player_page);
        mPlayerContent = findViewById(R.id.ymntv_player_content);
        mPlayerFooter = findViewById(R.id.ymntv_player_footer);
        mPlayerToolbar = findViewById(R.id.ymntv_player_toolbar);
        mVideoContainer = findViewById(R.id.ymntv_video_container);
        mFullscreenOverlay = findViewById(R.id.ymntv_fullscreen_overlay);
        mFullscreenServers = findViewById(R.id.ymntv_fullscreen_servers);
        mFullscreenTitle = findViewById(R.id.ymntv_fullscreen_title);
        mFullscreenButton = findViewById(R.id.ymntv_fullscreen_button);
        mFullscreenExit = findViewById(R.id.ymntv_fullscreen_exit);
        mPlayerSettingsButton = findViewById(R.id.ymntv_player_settings);
        mFullscreenSettingsButton = findViewById(R.id.ymntv_fullscreen_settings);
        mRelatedTitle = findViewById(R.id.ymntv_related_title);
        mRelatedList = findViewById(R.id.ymntv_related_channels);
        mLevelOverlay = findViewById(R.id.ymntv_level_overlay);
        mLevelIcon = findViewById(R.id.ymntv_level_icon);
        mLevelText = findViewById(R.id.ymntv_level_text);
        mDrawerLayer = findViewById(R.id.ymntv_drawer_layer);
        mHomeStatus = findViewById(R.id.ymntv_home_status);
        mHomeRetry = findViewById(R.id.ymntv_home_retry);
        mHomeSearch = findViewById(R.id.ymntv_search_channels);
        mPlayerTitle = findViewById(R.id.ymntv_player_title);
        mServerName = findViewById(R.id.ymntv_server_name);
        mPlayerStatus = findViewById(R.id.ymntv_player_status);
        mPlayerRetry = findViewById(R.id.ymntv_player_retry);
        mPreviousChannel = findViewById(R.id.ymntv_previous_channel);
        mNextChannel = findViewById(R.id.ymntv_next_channel);
        mPreviousServer = findViewById(R.id.ymntv_previous_server);
        mNextServer = findViewById(R.id.ymntv_next_server);
        mGroupsGrid = findViewById(R.id.ymntv_groups_grid);
        mDrawerGroupsList = findViewById(R.id.ymntv_drawer_groups);
        mBrowseHeader = findViewById(R.id.ymntv_browse_header);
        mBrowseTitle = findViewById(R.id.ymntv_browse_title);
        mBrowseAllChannels = findViewById(R.id.ymntv_browse_all);
        mPlayerView = findViewById(R.id.ymntv_player);
        mHomeList = findViewById(R.id.ymntv_home_grid);
        mSidebarList = findViewById(R.id.ymntv_drawer_list);

        mHomeList.setLayoutManager(new GridLayoutManager(this, 4));
        mHomeAdapter = new ChannelAdapter(true, false);
        mHomeList.setAdapter(mHomeAdapter);
        int groupSpanCount = getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 3 : 2;
        mGroupsGrid.setLayoutManager(new GridLayoutManager(this, groupSpanCount));
        mGroupCardAdapter = new GroupCardAdapter();
        mGroupsGrid.setAdapter(mGroupCardAdapter);
        mSidebarList.setLayoutManager(new LinearLayoutManager(this));
        mSidebarAdapter = new ChannelAdapter(false, false);
        mSidebarList.setAdapter(mSidebarAdapter);
        mDrawerGroupsList.setLayoutManager(
                new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        mGroupFilterAdapter = new GroupFilterAdapter();
        mDrawerGroupsList.setAdapter(mGroupFilterAdapter);
        mRelatedList.setLayoutManager(new LinearLayoutManager(this, RecyclerView.HORIZONTAL, false));
        mRelatedAdapter = new ChannelAdapter(true, true);
        mRelatedList.setAdapter(mRelatedAdapter);

        findViewById(R.id.ymntv_mode_ymntube).setOnClickListener(v -> openYmnTube());
        findViewById(R.id.ymntv_mode_meetune).setOnClickListener(v -> openMeeTune());
        findViewById(R.id.ymntv_back_to_home).setOnClickListener(v -> showHomePage());
        mFullscreenButton.setOnClickListener(v -> toggleFullscreen());
        mFullscreenExit.setOnClickListener(v -> toggleFullscreen());
        mPlayerSettingsButton.setOnClickListener(v -> showPlayerSettingsMenu(v));
        mFullscreenSettingsButton.setOnClickListener(v -> showPlayerSettingsMenu(v));
        findViewById(R.id.ymntv_fullscreen_channels).setOnClickListener(v -> showDrawer());
        findViewById(R.id.ymntv_drawer_close).setOnClickListener(v -> closeDrawer());
        findViewById(R.id.ymntv_drawer_button).setOnClickListener(v -> showDrawer());
        findViewById(R.id.ymntv_browse_back).setOnClickListener(v -> showGroupsPage());
        mBrowseAllChannels.setOnClickListener(v -> showAllChannels());
        findViewById(R.id.ymntv_previous_channel).setOnClickListener(v -> stepChannel(-1));
        findViewById(R.id.ymntv_next_channel).setOnClickListener(v -> stepChannel(1));
        findViewById(R.id.ymntv_previous_server).setOnClickListener(v -> stepServer(-1));
        findViewById(R.id.ymntv_next_server).setOnClickListener(v -> stepServer(1));
        mServerName.setOnClickListener(v -> showServerMenu());
        mHomeSearch.setText(mSearchQuery);
        mHomeSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                mSearchQuery = s.toString();
                renderHomeBrowsePage();
            }

            @Override
            public void afterTextChanged(android.text.Editable editable) {
            }
        });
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
        mSwipeLevels = new SwipeLevels(this, getWindow(), mVideoContainer, new SwipeLevels.Pill() {
            @Override
            public void showLevel(int iconRes, float level) {
                boolean volume = iconRes == R.drawable.ic_player_volume_up
                        || iconRes == R.drawable.ic_player_volume_down
                        || iconRes == R.drawable.ic_player_volume_off;
                mLevelIcon.setImageResource(iconRes);
                mLevelText.setText(getString(volume ? R.string.ymntv_volume_level : R.string.ymntv_brightness_level,
                        Math.round(level * 100)));
                mLevelOverlay.setVisibility(View.VISIBLE);
            }

            @Override
            public void hideLevel() {
                mLevelOverlay.setVisibility(View.GONE);
            }
        });
        mPlayerView.setResizeMode(YmnTvPlayerOptions.resizeMode(getAspectMode()));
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
        applyFullscreenUi();
        if (mNeedsPlaylistRefresh) {
            mNeedsPlaylistRefresh = false;
            refreshPlaylist(mShowingPlayer || mResumePlayerAfterRefresh);
        }
    }

    @Override
    protected void onPause() {
        mNeedsPlaylistRefresh = true;
        mMain.removeCallbacks(mHideFullscreenControls);
        if (mSwipeLevels != null) {
            mSwipeLevels.setBrightnessActive(false);
            mSwipeLevels.cancel();
        }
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
        renderHomeBrowsePage();
        mHomeStatus.setText(R.string.ymntv_loading);
        mHomeRetry.setVisibility(View.GONE);
        mChannels.clear();
        mHomeChannels.clear();
        mSidebarChannels.clear();
        mGroups.clear();
        renderGroups();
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
        renderHomeBrowsePage();
        filterSidebarChannels();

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
            showHomePage();
        }
    }

    private void renderGroups() {
        mHomeGroups.clear();
        mHomeGroups.add(null);
        mHomeGroups.addAll(mGroups);
        if (mGroupCardAdapter != null) mGroupCardAdapter.notifyDataSetChanged();
        if (mGroupFilterAdapter != null) mGroupFilterAdapter.notifyDataSetChanged();
    }

    private void showGroupsPage() {
        mShowingGroupsPage = true;
        mActiveGroup = null;
        renderHomeBrowsePage();
    }

    private void showAllChannels() {
        mShowingGroupsPage = false;
        mActiveGroup = null;
        renderHomeBrowsePage();
    }

    private void browseGroup(@Nullable String group) {
        mShowingGroupsPage = false;
        mActiveGroup = group;
        renderHomeBrowsePage();
    }

    private void filterSidebarChannels() {
        mSidebarChannels.clear();
        mSidebarChannels.addAll(YmnTvPlayerOptions.filterChannels(mChannels, mDrawerGroup, ""));
        if (mSidebarAdapter != null) mSidebarAdapter.notifyDataSetChanged();
    }

    private void renderDrawerGroups() {
        if (mGroupFilterAdapter != null) mGroupFilterAdapter.notifyDataSetChanged();
    }

    private void renderHomeBrowsePage() {
        String query = mSearchQuery == null ? "" : mSearchQuery.trim();
        boolean showGroups = mShowingGroupsPage && query.isEmpty();
        mGroupsGrid.setVisibility(showGroups ? View.VISIBLE : View.GONE);
        mHomeList.setVisibility(showGroups ? View.GONE : View.VISIBLE);
        mBrowseHeader.setVisibility(showGroups ? View.GONE : View.VISIBLE);
        if (!showGroups) {
            if (mShowingGroupsPage && !query.isEmpty()) {
                mBrowseTitle.setText(R.string.ymntv_search_results);
            } else if (mActiveGroup != null) {
                mBrowseTitle.setText(mActiveGroup);
            } else {
                mBrowseTitle.setText(R.string.ymntv_all_channels);
            }
            mBrowseAllChannels.setVisibility(!mShowingGroupsPage && mActiveGroup != null
                    ? View.VISIBLE : View.GONE);
        }
        mHomeChannels.clear();
        String group = mShowingGroupsPage ? null : mActiveGroup;
        mHomeChannels.addAll(YmnTvPlayerOptions.filterChannels(mChannels, group, query));
        if (mHomeAdapter != null) mHomeAdapter.notifyDataSetChanged();
        if (mHomeStatus != null && !mChannels.isEmpty()) {
            if (!showGroups && mHomeChannels.isEmpty()) {
                mHomeStatus.setText(R.string.ymntv_no_search_results);
            } else if (showGroups) {
                mHomeStatus.setText(getString(R.string.ymntv_categories_count, mGroups.size()));
            } else {
                mHomeStatus.setText(getString(R.string.ymntv_channel_count, mHomeChannels.size()));
            }
        }
    }

    private void showHomePage() {
        mShowingPlayer = false;
        mMain.removeCallbacks(mHideFullscreenControls);
        if (mFullscreen) setFullscreen(false);
        closeDrawer();
        mPlayer.pause();
        mHomePage.setVisibility(View.VISIBLE);
        mPlayerPage.setVisibility(View.GONE);
        renderHomeBrowsePage();
    }

    private void showPlayerPage(boolean startPlayback) {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        if (channel == null) return;
        mShowingPlayer = true;
        mHomePage.setVisibility(View.GONE);
        mPlayerPage.setVisibility(View.VISIBLE);
        showFullscreenControls();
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
            filterSidebarChannels();
            mHomeAdapter.notifyDataSetChanged();
            playSelectedServer();
            closeDrawer();
        }
    }

    private void stepChannel(int offset) {
        if (mSelection != null && mSelection.stepChannel(offset)) {
            updateSelectedChannel();
            mHomeAdapter.notifyDataSetChanged();
            filterSidebarChannels();
            playSelectedServer();
        }
    }

    private void updateSelectedChannel() {
        YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
        mPlayerTitle.setText(channel == null ? getString(R.string.ymntv_no_channel) : channel.getName());
        mFullscreenTitle.setText(channel == null ? getString(R.string.ymntv_no_channel) : channel.getName());
        mRelatedChannels.clear();
        if (channel != null) {
            mRelatedChannels.addAll(YmnTvPlayerOptions.relatedChannels(mChannels, channel));
        }
        mRelatedAdapter.notifyDataSetChanged();
        mRelatedTitle.setVisibility(mRelatedChannels.isEmpty() ? View.GONE : View.VISIBLE);
        mRelatedList.setVisibility(mRelatedChannels.isEmpty() ? View.GONE : View.VISIBLE);
        updateServerControls();
        if (channel != null && mDrawerGroup == null && !mHasDrawerGroupChoice) {
            mDrawerGroup = channel.getGroup();
            renderDrawerGroups();
            filterSidebarChannels();
        }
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
        renderFullscreenServers(channel);
    }

    private void renderFullscreenServers(@Nullable YmnTvChannel channel) {
        mFullscreenServers.removeAllViews();
        if (channel == null || channel.getServerCount() == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.ymntv_no_servers);
            empty.setTextColor(Color.WHITE);
            empty.setTextSize(13);
            empty.setPadding(dp(12), dp(8), dp(12), dp(8));
            mFullscreenServers.addView(empty);
            return;
        }
        for (int i = 0; i < channel.getServerCount(); i++) {
            final int index = i;
            TextView chip = new TextView(this);
            chip.setText(channel.getServerLabel(i));
            chip.setTextSize(13);
            chip.setTextColor(Color.WHITE);
            chip.setGravity(android.view.Gravity.CENTER);
            chip.setPadding(dp(12), dp(8), dp(12), dp(8));
            chip.setBackground(makePlayerChipBackground(i == mSelection.getServerIndex()));
            chip.setFocusable(true);
            chip.setClickable(true);
            chip.setOnClickListener(v -> {
                if (mSelection != null && mSelection.selectServer(index)) {
                    updateServerControls();
                    playSelectedServer();
                }
            });
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.setMarginEnd(dp(6));
            mFullscreenServers.addView(chip, params);
        }
    }

    private int getAspectMode() {
        return getSharedPreferences(PLAYER_PREFS, MODE_PRIVATE)
                .getInt(KEY_ASPECT_MODE, YmnTvPlayerOptions.FIT_SCREEN);
    }

    private void setAspectMode(int mode) {
        int selected = Math.max(YmnTvPlayerOptions.STRETCH,
                Math.min(YmnTvPlayerOptions.FIT_SCREEN, mode));
        getSharedPreferences(PLAYER_PREFS, MODE_PRIVATE).edit().putInt(KEY_ASPECT_MODE, selected).apply();
        mPlayerView.setResizeMode(YmnTvPlayerOptions.resizeMode(selected));
        showFullscreenControls();
    }

    private void showPlayerSettingsMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        menu.getMenu().add(Menu.NONE, Menu.NONE, 0, R.string.ymntv_aspect_ratio).setEnabled(false);
        menu.getMenu().setGroupCheckable(1, true, true);
        addAspectMenuItem(menu, YmnTvPlayerOptions.STRETCH, 1, R.string.ymntv_aspect_stretch);
        addAspectMenuItem(menu, YmnTvPlayerOptions.CROP, 2, R.string.ymntv_aspect_crop);
        addAspectMenuItem(menu, YmnTvPlayerOptions.FIT_SCREEN, 3, R.string.ymntv_aspect_fit);
        menu.setOnMenuItemClickListener((MenuItem item) -> {
            if (item.getItemId() >= YmnTvPlayerOptions.STRETCH
                    && item.getItemId() <= YmnTvPlayerOptions.FIT_SCREEN) {
                setAspectMode(item.getItemId());
                return true;
            }
            return false;
        });
        menu.show();
    }

    private void addAspectMenuItem(PopupMenu menu, int mode, int order, int label) {
        MenuItem item = menu.getMenu().add(1, mode, order, label);
        item.setCheckable(true);
        item.setChecked(getAspectMode() == mode);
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
            mMain.removeCallbacks(mHideFullscreenControls);
            YmnTvChannel channel = mSelection == null ? null : mSelection.getChannel();
            mDrawerGroup = channel == null ? null : channel.getGroup();
            mHasDrawerGroupChoice = false;
            renderDrawerGroups();
            filterSidebarChannels();
            mDrawerLayer.setVisibility(View.VISIBLE);
            mSidebarList.requestFocus();
        }
    }

    private void closeDrawer() {
        if (mDrawerLayer != null) mDrawerLayer.setVisibility(View.GONE);
        showFullscreenControls();
    }

    private void handleBack() {
        if (mDrawerLayer != null && mDrawerLayer.getVisibility() == View.VISIBLE) {
            closeDrawer();
        } else if (mFullscreen) {
            setFullscreen(false);
        } else if (mShowingPlayer) {
            showHomePage();
        } else if (!mShowingGroupsPage) {
            showGroupsPage();
        } else if (mSearchQuery != null && !mSearchQuery.trim().isEmpty()) {
            mHomeSearch.setText("");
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
        com.newtube.mobile.ui.meetune.MeeTune.openYmnTubeFromYmnTv(this);
    }

    private void openMeeTune() {
        com.newtube.mobile.ui.meetune.MeeTune.openFromYmnTv(this);
    }

    private void toggleFullscreen() {
        setFullscreen(!mFullscreen);
    }

    private void setFullscreen(boolean fullscreen) {
        if (mFullscreen == fullscreen) return;
        mFullscreen = fullscreen;
        applyFullscreenUi();
    }

    private void applyFullscreenUi() {
        if (mPlayerPage == null) return;
        int requestedOrientation = mFullscreen ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;
        if (getRequestedOrientation() != requestedOrientation) {
            setRequestedOrientation(requestedOrientation);
        }
        mPlayerPage.setOrientation(LinearLayout.VERTICAL);
        mPlayerContent.setOrientation(LinearLayout.VERTICAL);
        mPlayerToolbar.setVisibility(mFullscreen ? View.GONE : View.VISIBLE);
        mPlayerFooter.setVisibility(mFullscreen ? View.GONE : View.VISIBLE);
        if (mFullscreen && mShowingPlayer) {
            showFullscreenControls();
        } else {
            mMain.removeCallbacks(mHideFullscreenControls);
            mFullscreenOverlay.setVisibility(View.GONE);
        }
        mFullscreenButton.setVisibility(mFullscreen ? View.GONE : View.VISIBLE);
        if (mFullscreen) {
            LinearLayout.LayoutParams contentParams = (LinearLayout.LayoutParams) mPlayerContent.getLayoutParams();
            contentParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
            contentParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
            contentParams.weight = 1f;
            mPlayerContent.setLayoutParams(contentParams);
        } else {
            LinearLayout.LayoutParams contentParams = (LinearLayout.LayoutParams) mPlayerContent.getLayoutParams();
            contentParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
            contentParams.height = ViewGroup.LayoutParams.MATCH_PARENT;
            contentParams.weight = 0f;
            mPlayerContent.setLayoutParams(contentParams);
        }
        LinearLayout.LayoutParams videoParams = (LinearLayout.LayoutParams) mVideoContainer.getLayoutParams();
        if (mFullscreen) {
            videoParams.height = 0;
            videoParams.weight = 1f;
        } else {
            videoParams.height = dp(220);
            videoParams.weight = 0f;
        }
        mVideoContainer.setLayoutParams(videoParams);
        mFullscreenButton.setImageResource(mFullscreen ? R.drawable.ic_player_fullscreen_exit
                : R.drawable.ic_player_fullscreen);
        mFullscreenButton.setContentDescription(getString(mFullscreen
                ? R.string.ymntv_exit_fullscreen : R.string.ymntv_fullscreen));
        if (mSwipeLevels != null) {
            mSwipeLevels.setBrightnessActive(mFullscreen && hasWindowFocus());
        }
        androidx.core.view.WindowInsetsControllerCompat bars =
                androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        bars.setSystemBarsBehavior(
                androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        if (mFullscreen) {
            bars.hide(WindowInsetsCompat.Type.systemBars());
        } else {
            bars.show(WindowInsetsCompat.Type.systemBars());
        }
        refreshContentInsets();
    }

    @Override
    protected boolean shouldInsetContentForSystemBars() {
        return !mFullscreen;
    }

    @Override
    protected boolean shouldInsetContentForNavigationBar() {
        return !mFullscreen;
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) return;
        if (mFullscreen) {
            androidx.core.view.WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView())
                    .hide(WindowInsetsCompat.Type.systemBars());
        }
        if (mSwipeLevels != null) {
            mSwipeLevels.setBrightnessActive(mFullscreen);
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN && mFullscreen && mShowingPlayer
                && !isChannelDrawerOpen() && isPlayerInteractionKey(event.getKeyCode())) {
            showFullscreenControls();
        }
        return super.dispatchKeyEvent(event);
    }

    private boolean isPlayerInteractionKey(int keyCode) {
        return keyCode == KeyEvent.KEYCODE_DPAD_UP || keyCode == KeyEvent.KEYCODE_DPAD_DOWN
                || keyCode == KeyEvent.KEYCODE_DPAD_LEFT || keyCode == KeyEvent.KEYCODE_DPAD_RIGHT
                || keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER
                || keyCode == KeyEvent.KEYCODE_SPACE;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        boolean drawerOpen = isChannelDrawerOpen();
        if (drawerOpen && mLevelSwipeActive && mSwipeLevels != null) {
            mSwipeLevels.cancel();
            mLevelSwipeActive = false;
        }
        if (!YmnTvPlayerOptions.shouldHandleLevelSwipe(mFullscreen, mShowingPlayer, drawerOpen)
                || mPlayerView == null || mSwipeLevels == null) {
            return super.dispatchTouchEvent(event);
        }
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            mLevelSwipeActive = false;
            mIgnoreTouchSequence = !isTouchInsidePlayer(event)
                    || isTouchInside(mFullscreenOverlay, event.getRawX(), event.getRawY());
            if (isTouchInsidePlayer(event) && mFullscreenOverlay.getVisibility() == View.VISIBLE) {
                showFullscreenControls();
            }
            mTouchStartX = event.getRawX();
            mTouchStartY = event.getRawY();
            mTouchLevelKind = levelKindAt(mTouchStartX);
            return dispatchFullscreenPlayerTouch(event);
        }
        if (mIgnoreTouchSequence) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mIgnoreTouchSequence = false;
            }
            return dispatchFullscreenPlayerTouch(event);
        }
        if (action == MotionEvent.ACTION_MOVE && !mLevelSwipeActive) {
            if (mFullscreenOverlay.getVisibility() == View.VISIBLE && isTouchInsidePlayer(event)) {
                showFullscreenControls();
            }
            float dx = event.getRawX() - mTouchStartX;
            float dy = event.getRawY() - mTouchStartY;
            int slop = ViewConfiguration.get(this).getScaledTouchSlop();
            if (mTouchLevelKind != 0 && Math.abs(dy) > slop && Math.abs(dy) > Math.abs(dx)
                    && swipeEnabled(mTouchLevelKind) && mSwipeLevels.canSwipe(mTouchLevelKind)) {
                mLevelSwipeActive = true;
                mSwipeLevels.begin(mTouchLevelKind, mPlayerView.getHeight());
                MotionEvent cancel = MotionEvent.obtain(event);
                cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel);
                cancel.recycle();
                mSwipeLevels.move(mTouchStartY - event.getRawY());
                return true;
            }
        } else if (mLevelSwipeActive && action == MotionEvent.ACTION_MOVE) {
            mSwipeLevels.move(mTouchStartY - event.getRawY());
            return true;
        } else if (mLevelSwipeActive && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            mSwipeLevels.end();
            mLevelSwipeActive = false;
            mIgnoreTouchSequence = false;
            if (action == MotionEvent.ACTION_UP && isTouchInsidePlayer(event)) showFullscreenControls();
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mIgnoreTouchSequence = false;
        }
        return dispatchFullscreenPlayerTouch(event);
    }

    private boolean dispatchFullscreenPlayerTouch(MotionEvent event) {
        boolean playerTouch = event.getActionMasked() == MotionEvent.ACTION_UP && isTouchInsidePlayer(event);
        boolean handled = super.dispatchTouchEvent(event);
        if (playerTouch) showFullscreenControls();
        return handled;
    }

    private boolean isChannelDrawerOpen() {
        return mDrawerLayer != null && mDrawerLayer.getVisibility() == View.VISIBLE;
    }

    private void showFullscreenControls() {
        if (!mFullscreen || !mShowingPlayer || mFullscreenOverlay == null || isChannelDrawerOpen()) return;
        mFullscreenOverlay.setVisibility(View.VISIBLE);
        mMain.removeCallbacks(mHideFullscreenControls);
        mMain.postDelayed(mHideFullscreenControls, FULLSCREEN_CONTROLS_HIDE_DELAY_MS);
    }

    private void hideFullscreenControls() {
        if (mFullscreen && mShowingPlayer && !isChannelDrawerOpen() && mFullscreenOverlay != null) {
            mFullscreenOverlay.setVisibility(View.GONE);
        }
    }

    private boolean isTouchInsidePlayer(MotionEvent event) {
        int[] location = new int[2];
        mPlayerView.getLocationOnScreen(location);
        return event.getRawX() >= location[0] && event.getRawX() < location[0] + mPlayerView.getWidth()
                && event.getRawY() >= location[1] && event.getRawY() < location[1] + mPlayerView.getHeight();
    }

    private boolean isTouchInside(View view, float rawX, float rawY) {
        if (view == null || view.getVisibility() != View.VISIBLE) return false;
        int[] location = new int[2];
        view.getLocationOnScreen(location);
        return rawX >= location[0] && rawX < location[0] + view.getWidth()
                && rawY >= location[1] && rawY < location[1] + view.getHeight();
    }

    private int levelKindAt(float rawX) {
        int[] location = new int[2];
        mPlayerView.getLocationOnScreen(location);
        float x = (rawX - location[0]) / (float) Math.max(1, mPlayerView.getWidth());
        if (x < 3f / 8f) return SwipeLevels.BRIGHTNESS;
        if (x > 5f / 8f) return SwipeLevels.VOLUME;
        return 0;
    }

    private boolean swipeEnabled(int kind) {
        return kind == SwipeLevels.BRIGHTNESS ? PlayerGesturePrefs.isBrightnessSwipeOn(this)
                : PlayerGesturePrefs.isVolumeSwipeOn(this);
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
        state.putBoolean(STATE_GROUPS_PAGE, mShowingGroupsPage);
        state.putString(STATE_DRAWER_GROUP, mDrawerGroup);
        state.putBoolean(STATE_PLAYER_PAGE, mShowingPlayer || mResumePlayerAfterRefresh);
        state.putBoolean(STATE_FULLSCREEN, mFullscreen);
        state.putString(STATE_SEARCH_QUERY, mSearchQuery);
        super.onSaveInstanceState(state);
    }

    @Override
    protected void onDestroy() {
        if (mPlaylistCall != null) mPlaylistCall.cancel();
        mMain.removeCallbacks(mHideFullscreenControls);
        if (mPlayerView != null) mPlayerView.setPlayer(null);
        if (mSwipeLevels != null) {
            mSwipeLevels.setBrightnessActive(false);
            mSwipeLevels.cancel();
        }
        if (mPlayer != null) {
            mPlayer.release();
            mPlayer = null;
        }
        super.onDestroy();
    }

    private GradientDrawable makePlayerChipBackground(boolean selected) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(selected ? 0x33FFFFFF : Color.TRANSPARENT);
        background.setCornerRadius(dp(18));
        return background;
    }

    private final class GroupCardAdapter extends RecyclerView.Adapter<GroupCardAdapter.Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_ymntv_group_card, parent, false);
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            String group = mHomeGroups.get(position);
            String title = group == null ? getString(R.string.ymntv_all_channels) : group;
            List<YmnTvChannel> channels = YmnTvPlayerOptions.filterChannels(mChannels, group, "");
            holder.title.setText(title);
            holder.count.setText(getString(R.string.ymntv_category_count, channels.size()));
            holder.itemView.setContentDescription(title + ", "
                    + getString(R.string.ymntv_category_count, channels.size()));
            YmnTvChannel representative = null;
            for (YmnTvChannel channel : channels) {
                if (!channel.getLogo().isEmpty()) {
                    representative = channel;
                    break;
                }
            }
            if (representative == null) {
                Glide.with(holder.logo).load(R.drawable.ic_ymntube_mark_default)
                        .circleCrop().into(holder.logo);
            } else {
                Glide.with(holder.logo).load(representative.getLogo()).circleCrop()
                        .placeholder(R.drawable.ic_ymntube_mark_default)
                        .error(R.drawable.ic_ymntube_mark_default)
                        .fallback(R.drawable.ic_ymntube_mark_default)
                        .into(holder.logo);
            }
            holder.itemView.setOnClickListener(v -> {
                if (group == null) showAllChannels();
                else browseGroup(group);
            });
        }

        @Override
        public int getItemCount() {
            return mHomeGroups.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final ImageView logo;
            final TextView title;
            final TextView count;

            Holder(@NonNull View itemView) {
                super(itemView);
                logo = itemView.findViewById(R.id.ymntv_group_card_logo);
                title = itemView.findViewById(R.id.ymntv_group_card_title);
                count = itemView.findViewById(R.id.ymntv_group_card_count);
            }
        }
    }

    private final class GroupFilterAdapter extends RecyclerView.Adapter<GroupFilterAdapter.Holder> {
        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            MaterialCardView chip = (MaterialCardView) LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_ymntv_group, parent, false);
            return new Holder(chip);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            String group = mHomeGroups.get(position);
            String label = group == null ? getString(R.string.ymntv_drawer_all_groups) : group;
            boolean selected = group == null ? mDrawerGroup == null : group.equals(mDrawerGroup);
            holder.title.setText(label);
            holder.title.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            holder.title.setTextColor(getColor(selected
                    ? R.color.mobile_color_link : R.color.mobile_color_on_surface));
            holder.card.setSelected(selected);
            holder.card.setCheckable(true);
            holder.card.setChecked(selected);
            holder.card.setStrokeColor(ColorStateList.valueOf(getColor(selected
                    ? R.color.mobile_color_link : R.color.mobile_color_divider)));
            holder.card.setContentDescription(label);
            holder.card.setOnClickListener(v -> {
                mDrawerGroup = group;
                mHasDrawerGroupChoice = true;
                notifyDataSetChanged();
                filterSidebarChannels();
            });
        }

        @Override
        public int getItemCount() {
            return mHomeGroups.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            final MaterialCardView card;
            final TextView title;

            Holder(@NonNull MaterialCardView itemView) {
                super(itemView);
                card = itemView;
                title = itemView.findViewById(R.id.ymntv_group_title);
            }
        }
    }

    private final class ChannelAdapter extends RecyclerView.Adapter<ChannelAdapter.Holder> {
        private final boolean mCards;
        private final boolean mRelated;

        ChannelAdapter(boolean cards, boolean related) {
            mCards = cards;
            mRelated = related;
        }

        @NonNull
        @Override
        public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            int layout = mCards ? R.layout.item_ymntv_channel_card : R.layout.item_ymntv_channel;
            View view = LayoutInflater.from(parent.getContext()).inflate(layout, parent, false);
            if (mRelated) {
                view.setLayoutParams(new RecyclerView.LayoutParams(dp(160), ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            return new Holder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull Holder holder, int position) {
            YmnTvChannel channel = mRelated ? mRelatedChannels.get(position)
                    : mCards ? mHomeChannels.get(position) : mSidebarChannels.get(position);
            boolean selected = mSelection != null && mSelection.getChannel() == channel;
            holder.name.setText(channel.getName());
            holder.group.setText(channel.getGroup());
            holder.name.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
            holder.itemView.setActivated(selected);
            if (holder.card != null) {
                holder.card.setStrokeColor(ColorStateList.valueOf(getColor(selected
                        ? R.color.mobile_color_link : R.color.mobile_color_divider)));
            }
            holder.itemView.setContentDescription(channel.getName() + ", " + channel.getGroup());
            Glide.with(holder.logo).load(channel.getLogo()).circleCrop()
                    .placeholder(R.drawable.ic_ymntube_mark_default)
                    .error(R.drawable.ic_ymntube_mark_default)
                    .fallback(R.drawable.ic_ymntube_mark_default)
                    .into(holder.logo);
            holder.itemView.setOnClickListener(v -> selectChannel(channel, mCards && !mRelated));
        }

        @Override
        public int getItemCount() {
            return mRelated ? mRelatedChannels.size() : mCards ? mHomeChannels.size() : mSidebarChannels.size();
        }

        final class Holder extends RecyclerView.ViewHolder {
            @Nullable final MaterialCardView card;
            final android.widget.ImageView logo;
            final TextView name;
            final TextView group;

            Holder(@NonNull View itemView) {
                super(itemView);
                card = itemView instanceof MaterialCardView ? (MaterialCardView) itemView : null;
                logo = itemView.findViewById(R.id.ymntv_channel_logo);
                name = itemView.findViewById(R.id.ymntv_channel_title);
                group = itemView.findViewById(R.id.ymntv_channel_group);
            }
        }
    }
}
