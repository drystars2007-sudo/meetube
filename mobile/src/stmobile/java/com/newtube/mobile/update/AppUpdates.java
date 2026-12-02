package com.newtube.mobile.update;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.PackageManager.NameNotFoundException;
import android.content.pm.ResolveInfo;
import android.net.ConnectivityManager;
import android.net.NetworkInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import androidx.annotation.Nullable;

import com.liskovsoft.appupdatechecker2.AppUpdateChecker;
import com.liskovsoft.appupdatechecker2.ReleaseNotes;
import com.liskovsoft.appupdatechecker2.UpdateInfo;
import com.liskovsoft.appupdatechecker2.other.downloadmanager.DownloadManager;
import com.liskovsoft.sharedutils.helpers.FileHelpers;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;
import com.newtube.mobile.MobileMainApplication;
import com.newtube.mobile.ui.common.MobileSnackbar;
import com.newtube.mobile.ui.update.MobileUpdateActivity;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import okhttp3.Call;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * NEWTUBE(update-flow): the phone's in-app update, one process-wide state that the update sheet
 * ({@code MobileUpdateActivity}), the You tab (badge + update row) and the launch check share.
 *
 * <p>What changed from the shared TV flow ({@code AppUpdatePresenter}): a check only reads the
 * manifest - nothing is downloaded until the user taps Update, and then with progress (the TV flow
 * downloaded ~65 MB in silence, with no feedback, even when the user asked); the release notes are
 * shown per version before the download; and after the update the app says it happened.</p>
 *
 * <p>State changes are delivered on the main thread; network work runs in the background.</p>
 */
public final class AppUpdates {
    private static final String TAG = "AppUpdates";
    private static final String PREFS = "newtube_app_updates";
    private static final String KEY_READY_MANIFEST = "ready_manifest";
    private static final String KEY_READY_APK_PATH = "ready_apk_path";
    private static final int MAX_MANIFEST_BYTES = 1_000_000;
    private static final long MAX_APK_BYTES = 512L * 1024 * 1024;
    private static final long DOWNLOAD_TIMEOUT_MINUTES = 10;
    /** A newer version a check found, so the You tab keeps offering it across launches. */
    private static final String KEY_KNOWN_CODE = "known_version_code";
    private static final String KEY_KNOWN_NAME = "known_version_name";
    /** The newest version whose update the user has looked at: it no longer badges the You tab. */
    private static final String KEY_SEEN_CODE = "seen_version_code";
    /** Handed to Android's installer; the first launch at (or past) it says "Updated to ...". */
    private static final String KEY_INSTALLING_CODE = "installing_version_code";
    private static final String KEY_INSTALLING_NOTES = "installing_notes";
    /** The notes of the update that was installed, for "What's new". */
    private static final String KEY_WHATS_NEW_NOTES = "whats_new_notes";
    /** A result younger than this is shown as is when the update sheet opens; older ones re-check. */
    private static final long FRESH_MS = 10 * 60 * 1_000L;
    /** When the last check that reached the manifest (automatic or asked for) got its answer. */
    private static final String KEY_CHECKED_AT = "checked_at_ms";
    /**
     * How old that answer may be before the app checks again by itself, at launch and whenever Home
     * comes back to the front. The manifest is small; hourly checks avoid leaving a release unseen
     * for a day or for as long as Android kept the app in memory.
     */
    private static final long AUTO_CHECK_MS = 60 * 60 * 1_000L;
    /**
     * YmnTube(update pop-up): a found update opens its sheet by itself on Home. "Later" brings it back
     * after this long for the same version (a newer version asks at once); "Don't ask again" turns
     * the pop-up off - the You tab's row and dot and Settings > About still offer the update.
     */
    private static final long PROMPT_AGAIN_MS = 24 * 60 * 60 * 1_000L;
    private static final String KEY_PROMPT_OFF = "prompt_off";
    private static final String KEY_PROMPTED_CODE = "prompted_version_code";
    private static final String KEY_PROMPTED_AT = "prompted_at_ms";
    /** YmnTube(update notify): the version the background check last posted a notification for. */
    private static final String KEY_NOTIFIED_CODE = "notified_version_code";
    /** An automatic check that got no answer is not retried sooner than this in one run. */
    private static final long AUTO_RETRY_MS = 5 * 60 * 1_000L;
    /** A user check joins an automatic one still waiting for its answer if it is younger than this. */
    private static final long AUTO_JOIN_MS = 30 * 1_000L;

    public enum Phase {
        IDLE, CHECKING, UP_TO_DATE, CHECK_FAILED, AVAILABLE, DOWNLOADING, DOWNLOAD_FAILED, READY
    }

    public interface Listener {
        void onUpdateStateChanged();
    }

    @SuppressLint("StaticFieldLeak") // holds the application context only
    private static AppUpdates sInstance;

    private final Context mContext;
    /** Retained for the existing user's automatic-check preference. */
    private final AppUpdateChecker mChecker;
    private final String mManifestUrl;
    private final SharedPreferences mPrefs;
    private final int mInstalledCode;
    private final String mInstalledName;
    private final List<Listener> mListeners = new ArrayList<>();
    private final OkHttpClient mHttpClient = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .callTimeout(DOWNLOAD_TIMEOUT_MINUTES, TimeUnit.MINUTES)
            .build();
    private final ExecutorService mNetwork = Executors.newSingleThreadExecutor();
    private final Handler mMain = new Handler(Looper.getMainLooper());

    private Phase mPhase = Phase.IDLE;
    @Nullable private UpdateInfo mInfo;
    @Nullable private YmnUpdateManifest mManifest;
    @Nullable private volatile Call mActiveCall;
    private long mInfoAtMs;
    /** The check in flight was asked for by the user (a failure is shown, not swallowed). */
    private boolean mUserCheck;
    private long mBytes;
    private long mTotal = -1;
    private boolean mCancelling;
    private boolean mJustUpdated;
    /** elapsedRealtime of the last automatic check this run; 0 = none. */
    private long mAutoCheckAtMs;
    /** That check hasn't answered yet. */
    private boolean mAutoCheckInFlight;

    public static AppUpdates instance(Context context) {
        if (sInstance == null) {
            sInstance = new AppUpdates(context.getApplicationContext());
        }

        return sInstance;
    }

    private AppUpdates(Context context) {
        mContext = context;
        mPrefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        mChecker = new AppUpdateChecker(context, null);
        mManifestUrl = manifestUrl(context);
        mInstalledCode = installedVersionCode(context);
        mInstalledName = installedVersionName(context);
        settleInstall();
    }

    /**
     * Debug builds can point the updater at a Ymn-format test manifest using
     * {@code adb shell setprop debug.arc.update_manifest http://10.0.2.2:8000/update.json}.
     */
    private static String manifestUrl(Context context) {
        String override = BuildConfig.DEBUG ? MobileMainApplication.getDebugSystemProperty("debug.arc.update_manifest") : "";

        if (!override.isEmpty()) {
            Log.w(TAG, "update manifest overridden (debug): " + override);
            return override;
        }

        return context.getString(R.string.ymn_update_manifest_url);
    }

    /** First run after an update we handed to the installer: remember to say so, once. */
    private void settleInstall() {
        int installing = mPrefs.getInt(KEY_INSTALLING_CODE, 0);

        if (installing > 0 && mInstalledCode >= installing) {
            mJustUpdated = true;
            mPrefs.edit()
                    .putString(KEY_WHATS_NEW_NOTES, mPrefs.getString(KEY_INSTALLING_NOTES, null))
                    .remove(KEY_INSTALLING_CODE)
                    .remove(KEY_INSTALLING_NOTES)
                    .apply();
            String readyPath = mPrefs.getString(KEY_READY_APK_PATH, null);
            if (readyPath != null) {
                deleteCachedUpdate(new File(readyPath), installing);
            }
            clearReadyMetadata();
        }

        if (mPrefs.getInt(KEY_KNOWN_CODE, 0) <= mInstalledCode) {
            mPrefs.edit().remove(KEY_KNOWN_CODE).remove(KEY_KNOWN_NAME).apply();
        }

        if (installing == 0 || mInstalledCode < installing) {
            restoreDownloaded();
        }
    }

    // ---------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------

    /** The launch check: quiet, and only when automatic checks are on and the last one is old. */
    public void checkOnLaunch() {
        mChecker.discardInstalledUpdate();
        checkIfDue("launch");
    }

    /**
     * Quiet automatic check (launch, Home back in front): only when automatic checks are on, the
     * user isn't in the flow, and the last answer is older than {@link #AUTO_CHECK_MS}. A newer
     * version shows up as the You tab's row and dot; nothing else is said.
     */
    public boolean checkIfDue(String reason) {
        if (!BuildConfig.IN_APP_UPDATES) {
            return false; // store build (-Pfdroid): the store delivers updates, nothing is checked
        }

        // Only while nothing is on offer: don't replace the manifest version while its APK downloads.
        if ((mPhase != Phase.IDLE && mPhase != Phase.UP_TO_DATE) || !mChecker.isUpdateCheckEnabled()
                || !isOnline()) {
            return false; // offline: the shared checker would toast "Internet connection not available!"
        }

        long lastAnswerAt = mPrefs.getLong(KEY_CHECKED_AT, 0);
        long now = SystemClock.elapsedRealtime();

        if (!isAutoCheckDue(System.currentTimeMillis(), lastAnswerAt, now, mAutoCheckAtMs)) {
            return false;
        }

        mAutoCheckAtMs = now;
        mAutoCheckInFlight = true;
        Log.d(TAG, "auto check reason=" + reason + " last-answer-min="
                + (lastAnswerAt > 0 ? (System.currentTimeMillis() - lastAnswerAt) / 60_000 : -1));
        requestManifest();
        return true;
    }

    /**
     * The automatic check's time rule: the last answer (wall clock, 0 = never) is older than
     * {@link #AUTO_CHECK_MS} - or lies in the future, after a clock change - and no automatic check
     * went out in this run (elapsedRealtime, 0 = none) in the last {@link #AUTO_RETRY_MS}.
     */
    static boolean isAutoCheckDue(long nowMs, long lastAnswerAtMs, long nowElapsedMs, long lastAutoCheckElapsedMs) {
        long sinceAnswer = nowMs - lastAnswerAtMs;

        if (lastAnswerAtMs > 0 && sinceAnswer >= 0 && sinceAnswer < AUTO_CHECK_MS) {
            return false;
        }

        return lastAutoCheckElapsedMs == 0 || nowElapsedMs - lastAutoCheckElapsedMs >= AUTO_RETRY_MS;
    }

    /** The update sheet opened: check, unless what it would show is already current. */
    public void refreshForScreen() {
        if (restoreDownloaded()) {
            return;
        }

        switch (mPhase) {
            case CHECKING:
            case DOWNLOADING:
            case READY:
                return;
            case AVAILABLE:
            case UP_TO_DATE:
                if (SystemClock.elapsedRealtime() - mInfoAtMs < FRESH_MS) {
                    return;
                }
                break;
        }

        check();
    }

    public void check() {
        if (mPhase == Phase.CHECKING || mPhase == Phase.DOWNLOADING) {
            return;
        }

        restoreDownloaded(); // so a failed check can still fall back to a verified download

        mUserCheck = true;
        setPhase(Phase.CHECKING);

        if (mAutoCheckInFlight && SystemClock.elapsedRealtime() - mAutoCheckAtMs < AUTO_JOIN_MS) {
            return; // the automatic check's answer is this one's: one request, one answer
        }

        if (!isOnline()) {
            onCheckError(null, new IOException("Internet connection not available"));
            return;
        }

        requestManifest();
    }

    /** Avoid starting an automatic or user-requested manifest read while offline. */
    @SuppressWarnings("deprecation")
    private boolean isOnline() {
        ConnectivityManager cm = (ConnectivityManager) mContext.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkInfo info = cm != null ? cm.getActiveNetworkInfo() : null;
        return info != null && info.isConnected();
    }

    public void download() {
        if (mInfo == null || mPhase == Phase.DOWNLOADING || mPhase == Phase.CHECKING) {
            return;
        }

        if (mInfo.apkPath != null) {
            setPhase(Phase.READY);
            return;
        }

        mBytes = 0;
        mTotal = mInfo.downloadSize;
        mCancelling = false;
        setPhase(Phase.DOWNLOADING);
        YmnUpdateManifest manifest = mManifest;
        if (manifest == null) {
            Log.e(TAG, "cannot download update without its manifest");
            setPhase(Phase.DOWNLOAD_FAILED);
            return;
        }

        File directory = new File(mContext.getCacheDir(), "updates");
        if (!directory.exists() && !directory.mkdirs()) {
            Log.e(TAG, "cannot create update cache directory");
            setPhase(Phase.DOWNLOAD_FAILED);
            return;
        }
        File apk = apkFile(manifest.versionCode);
        File partial = partialApkFile(manifest.versionCode);
        if (partial.exists() && !partial.delete()) {
            Log.e(TAG, "cannot remove incomplete update APK");
            setPhase(Phase.DOWNLOAD_FAILED);
            return;
        }

        Call call = mHttpClient.newCall(new Request.Builder().url(manifest.downloadUrl).get().build());
        mActiveCall = call;
        mNetwork.execute(() -> downloadApk(call, manifest, partial, apk));

        if (mPhase == Phase.DOWNLOADING) {
            // Keeps the transfer alive if the user leaves the app (Android cuts a background app's network)
            UpdateDownloadService.start(mContext);
        }
    }

    /**
     * After a restart nothing is in memory, but the APK an earlier download left may still be there:
     * offer it (READY) rather than make the user wait for - or, offline, fail - a check first.
     * @return true when it moved to READY
     */
    private boolean restoreDownloaded() {
        if (mInfo != null || mPhase != Phase.IDLE && mPhase != Phase.CHECK_FAILED) {
            return false;
        }

        String manifestJson = mPrefs.getString(KEY_READY_MANIFEST, null);
        String path = mPrefs.getString(KEY_READY_APK_PATH, null);
        if (manifestJson == null || path == null) {
            return false;
        }

        File apk = new File(path);
        try {
            YmnUpdateManifest manifest = YmnUpdateManifest.parse(manifestJson, mContext.getPackageName());
            if (!manifest.isNewerThan(mInstalledCode) || !verifyApk(apk, manifest)) {
                Log.w(TAG, "discarding invalid or installed cached update");
                deleteCachedUpdate(apk, manifest.versionCode);
                clearReadyMetadata();
                return false;
            }

            mManifest = manifest;
            mInfo = updateInfo(manifest, apk.getAbsolutePath());
        } catch (JSONException | IOException e) {
            Log.w(TAG, "cached update could not be verified: " + e);
            if (apk.exists() && !apk.delete()) {
                Log.w(TAG, "could not delete unverifiable cached update: " + apk);
            }
            clearReadyMetadata();
            return false;
        }
        mInfoAtMs = SystemClock.elapsedRealtime();
        Log.d(TAG, "verified update restored: " + mInfo.versionName);
        setPhase(Phase.READY);
        return true;
    }

    /** Ends when the download reports back (at once: the transfer is aborted, not left to time out). */
    public void cancelDownload() {
        if (mPhase != Phase.DOWNLOADING || mCancelling || isForcedUpdate()) {
            return;
        }

        mCancelling = true;
        notifyListeners();
        Call call = mActiveCall;
        if (call != null) {
            call.cancel();
        }
    }

    /**
     * Hands the downloaded APK to Android's installer, from {@code activity} so its screen stacks on
     * ours (Cancel comes back to the sheet). The caller has checked the "install unknown apps"
     * permission. @return false when there is nothing to install or no installer
     */
    public boolean install(Activity activity) {
        String path = mInfo != null ? mInfo.apkPath : null;
        if (path == null || mManifest == null) {
            return false;
        }

        try {
            if (!verifyApk(new File(path), mManifest)) {
                Log.e(TAG, "cached update failed verification before install");
                deleteCachedUpdate(new File(path), mManifest.versionCode);
                clearReadyMetadata();
                mInfo = updateInfo(mManifest, null);
                setPhase(Phase.DOWNLOAD_FAILED);
                return false;
            }
        } catch (IOException e) {
            Log.e(TAG, "could not verify update before install", e);
            deleteCachedUpdate(new File(path), mManifest.versionCode);
            clearReadyMetadata();
            mInfo = updateInfo(mManifest, null);
            setPhase(Phase.DOWNLOAD_FAILED);
            return false;
        }

        Uri uri = path != null ? FileHelpers.getFileUri(activity, path) : null;

        if (uri == null) {
            return false;
        }

        Intent intent = new Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        String installer = systemInstaller(activity.getPackageManager(), intent);

        if (installer != null) {
            intent.setPackage(installer);
        }

        try {
            activity.startActivity(intent);
        } catch (ActivityNotFoundException | SecurityException e) {
            Log.e(TAG, "no installer for the update: " + e);
            return false;
        }

        // Only now: a launch that failed must not make a later install (by other means) look like ours
        mPrefs.edit()
                .putInt(KEY_INSTALLING_CODE, mInfo.versionCode)
                .putString(KEY_INSTALLING_NOTES, toJson(mInfo.newReleases))
                .apply();
        Log.d(TAG, "installer opened for " + mInfo.versionName);
        return true;
    }

    /**
     * The system app that installs {@code view}'s APK, or null to let Android choose, as before.
     * Apps that also open APK files (a file manager, Termux; three of them on the owner's Pixel 9,
     * 2026-09-29) otherwise turn the install into an "Open with" chooser, where any other pick
     * installs nothing. Only installers declare ACTION_INSTALL_PACKAGE, so a system one wins; else
     * the view intent's system handler if it is the only one (a system file manager may be one
     * too). The stmobile manifest's queries make them visible from Android 11.
     */
    @SuppressWarnings("deprecation") // ACTION_INSTALL_PACKAGE: resolved, never started
    @Nullable
    static String systemInstaller(PackageManager pm, Intent view) {
        Intent install = new Intent(Intent.ACTION_INSTALL_PACKAGE).setDataAndType(view.getData(), view.getType());
        List<String> installers = systemHandlers(pm, install);

        if (!installers.isEmpty()) {
            return installers.get(0);
        }

        List<String> viewers = systemHandlers(pm, view);
        return viewers.size() == 1 ? viewers.get(0) : null;
    }

    private static List<String> systemHandlers(PackageManager pm, Intent intent) {
        List<String> packages = new ArrayList<>();

        for (ResolveInfo info : pm.queryIntentActivities(intent, 0)) {
            if (info.activityInfo != null && info.activityInfo.applicationInfo != null
                    && (info.activityInfo.applicationInfo.flags & ApplicationInfo.FLAG_SYSTEM) != 0
                    && !packages.contains(info.activityInfo.packageName)) {
                packages.add(info.activityInfo.packageName);
            }
        }

        return packages;
    }

    /** The newest version's update is no longer news: the You tab drops its badge. */
    public void markSeen() {
        int code = getUpdateVersionCode();

        if (code > mPrefs.getInt(KEY_SEEN_CODE, 0)) {
            mPrefs.edit().putInt(KEY_SEEN_CODE, code).apply();
            notifyListeners();
        }
    }

    /** true once, on the first launch after an update this app installed. */
    public boolean takeJustUpdated() {
        boolean justUpdated = mJustUpdated;
        mJustUpdated = false;
        return justUpdated;
    }

    // ---------------------------------------------------------------------------------
    // State
    // ---------------------------------------------------------------------------------

    public Phase getPhase() {
        return mPhase;
    }

    @Nullable
    public UpdateInfo getInfo() {
        return mInfo;
    }

    public long getDownloadedBytes() {
        return mBytes;
    }

    /** -1 when unknown. */
    public long getDownloadTotal() {
        return mTotal;
    }

    public boolean isCancelling() {
        return mCancelling;
    }

    public String getInstalledVersionName() {
        return mInstalledName;
    }

    /**
     * A newer version exists: found by a check in this run, or by an earlier launch's check while
     * automatic checks are still on (with them off, a remembered update doesn't keep nudging).
     */
    public boolean hasUpdate() {
        if (mInfo != null) {
            return mInfo.versionCode > mInstalledCode;
        }

        return mChecker.isUpdateCheckEnabled() && mPrefs.getInt(KEY_KNOWN_CODE, 0) > mInstalledCode;
    }

    /** YmnTube(update pop-up): a freshly found update the user hasn't been asked about lately. */
    public boolean shouldPrompt() {
        if (!BuildConfig.IN_APP_UPDATES || mPhase != Phase.AVAILABLE || !hasUpdate()) {
            return false;
        }
        if (isForcedUpdate()) {
            return true;
        }
        if (isPromptOff()) {
            return false;
        }
        long since = System.currentTimeMillis() - mPrefs.getLong(KEY_PROMPTED_AT, 0);
        return getUpdateVersionCode() != mPrefs.getInt(KEY_PROMPTED_CODE, 0) || since < 0 || since >= PROMPT_AGAIN_MS;
    }

    public void markPrompted() {
        mPrefs.edit().putInt(KEY_PROMPTED_CODE, getUpdateVersionCode())
                .putLong(KEY_PROMPTED_AT, System.currentTimeMillis()).apply();
    }

    public boolean isPromptOff() {
        return mPrefs.getBoolean(KEY_PROMPT_OFF, false);
    }

    public boolean isForcedUpdate() {
        return mManifest != null && mManifest.mode == YmnUpdateManifest.Mode.FORCE
                && hasUpdate();
    }

    public void setPromptOff(boolean off) {
        mPrefs.edit().putBoolean(KEY_PROMPT_OFF, off).apply();
    }

    /**
     * YmnTube(update notify): a found update the user hasn't opened and hasn't been notified of.
     * One notification per version: "Notify about updates" off means no checks, so none at all.
     */
    boolean shouldNotify() {
        return BuildConfig.IN_APP_UPDATES && hasUnseenUpdate()
                && getUpdateVersionCode() != mPrefs.getInt(KEY_NOTIFIED_CODE, 0);
    }

    void markNotified() {
        mPrefs.edit().putInt(KEY_NOTIFIED_CODE, getUpdateVersionCode()).apply();
    }

    /** The newest release's notes, for the notification (null when the check carried none). */
    @Nullable
    ReleaseNotes getNewestNotes() {
        return mInfo != null && mInfo.newReleases != null && !mInfo.newReleases.isEmpty() ? mInfo.newReleases.get(0) : null;
    }

    /** ...and the user hasn't opened its update sheet yet. */
    public boolean hasUnseenUpdate() {
        return hasUpdate() && getUpdateVersionCode() > mPrefs.getInt(KEY_SEEN_CODE, 0);
    }

    @Nullable
    public String getUpdateVersionName() {
        if (mInfo != null && mInfo.versionCode > mInstalledCode) {
            return mInfo.versionName;
        }

        return mPrefs.getString(KEY_KNOWN_NAME, null);
    }

    private int getUpdateVersionCode() {
        if (mInfo != null) {
            return mInfo.versionCode;
        }

        return mPrefs.getInt(KEY_KNOWN_CODE, 0);
    }

    /** The notes of the update installed last, newest version first (empty when unknown). */
    public List<ReleaseNotes> getWhatsNew() {
        return fromJson(mPrefs.getString(KEY_WHATS_NEW_NOTES, null));
    }

    public String getReleasePageUrl(String versionName) {
        if (mManifest != null && mManifest.versionName.equals(versionName) && !mManifest.releaseUrl.isEmpty()) {
            return mManifest.releaseUrl;
        }
        return mContext.getString(R.string.about_source_code_url) + "/releases/tag/v" + versionName;
    }

    public boolean isOnMeteredNetwork() {
        return DownloadManager.isActiveNetworkMetered(mContext);
    }

    public void addListener(Listener listener) {
        if (!mListeners.contains(listener)) {
            mListeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        mListeners.remove(listener);
    }

    private void setPhase(Phase phase) {
        mPhase = phase;
        notifyListeners();
    }

    private void notifyListeners() {
        for (Listener listener : new ArrayList<>(mListeners)) {
            listener.onUpdateStateChanged();
        }
    }

    // ---------------------------------------------------------------------------------
    // Ymn update feed
    // ---------------------------------------------------------------------------------

    private void requestManifest() {
        final Call call;
        try {
            Request request = new Request.Builder()
                    .url(mManifestUrl)
                    .header("Cache-Control", "no-cache")
                    .get()
                    .build();
            if (!BuildConfig.DEBUG && !request.url().isHttps()) {
                throw new IllegalArgumentException("The update manifest URL must use HTTPS");
            }
            call = mHttpClient.newCall(request);
        } catch (IllegalArgumentException e) {
            onCheckError(null, e);
            return;
        }

        mActiveCall = call;
        mNetwork.execute(() -> {
            try (Response response = call.execute()) {
                if (!response.isSuccessful()) {
                    throw new IOException("Update manifest request failed (" + response.code() + ")");
                }
                if (!BuildConfig.DEBUG && !response.request().url().isHttps()) {
                    throw new IOException("Update manifest redirected to a non-HTTPS URL");
                }

                ResponseBody body = response.body();
                if (body == null || body.contentLength() > MAX_MANIFEST_BYTES) {
                    throw new IOException("Update manifest is empty or too large");
                }
                String json = new String(readLimited(body.byteStream(), MAX_MANIFEST_BYTES), StandardCharsets.UTF_8);
                YmnUpdateManifest manifest = YmnUpdateManifest.parse(json, mContext.getPackageName());
                mMain.post(() -> handleManifestResponse(call, manifest));
            } catch (Exception e) {
                mMain.post(() -> onCheckError(call, e));
            }
        });
    }

    private static byte[] readLimited(InputStream input, int maxBytes) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8 * 1024];
        int count;
        while ((count = input.read(buffer)) != -1) {
            if (output.size() + count > maxBytes) {
                throw new IOException("Update manifest is too large");
            }
            output.write(buffer, 0, count);
        }
        return output.toByteArray();
    }

    private void handleManifestResponse(Call call, YmnUpdateManifest manifest) {
        if (mActiveCall != call) {
            return;
        }
        mActiveCall = null;
        mUserCheck = false;
        mAutoCheckInFlight = false;

        if (mPhase == Phase.DOWNLOADING) {
            return;
        }

        String cachedPath = mInfo != null ? mInfo.apkPath : null;
        boolean reuseCachedApk = false;
        if (cachedPath != null && mInfo != null && manifest.isNewerThan(mInstalledCode)
                && mInfo.versionCode == manifest.versionCode) {
            try {
                reuseCachedApk = verifyApk(new File(cachedPath), manifest);
            } catch (IOException e) {
                Log.w(TAG, "cached update failed revalidation: " + e);
            }
        }
        if (cachedPath != null && !reuseCachedApk) {
            deleteCachedUpdate(new File(cachedPath), mInfo != null ? mInfo.versionCode : manifest.versionCode);
            clearReadyMetadata();
        }

        mManifest = manifest;
        mInfoAtMs = SystemClock.elapsedRealtime();
        mPrefs.edit().putLong(KEY_CHECKED_AT, System.currentTimeMillis()).apply();
        if (manifest.isNewerThan(mInstalledCode)) {
            mInfo = updateInfo(manifest, reuseCachedApk ? cachedPath : null);
            mPrefs.edit()
                    .putInt(KEY_KNOWN_CODE, manifest.versionCode)
                    .putString(KEY_KNOWN_NAME, manifest.versionName)
                    .apply();
            if (reuseCachedApk) {
                mPrefs.edit()
                        .putString(KEY_READY_MANIFEST, manifest.json)
                        .putString(KEY_READY_APK_PATH, cachedPath)
                        .apply();
            }
            Log.d(TAG, "update available: " + manifest.versionName + " (code " + manifest.versionCode
                    + ", mode=" + manifest.mode.name().toLowerCase(Locale.ROOT) + ")");
            setPhase(reuseCachedApk ? Phase.READY : Phase.AVAILABLE);
        } else {
            mInfo = new UpdateInfo(mInstalledName, mInstalledCode, Collections.emptyList(), null, -1, null);
            mPrefs.edit().remove(KEY_KNOWN_CODE).remove(KEY_KNOWN_NAME).apply();
            Log.d(TAG, "no update: manifest code " + manifest.versionCode + ", installed code " + mInstalledCode);
            setPhase(Phase.UP_TO_DATE);
        }
    }

    private void onCheckError(@Nullable Call call, Exception error) {
        if (call != null && mActiveCall != call) {
            return;
        }
        mActiveCall = null;
        boolean userCheck = mUserCheck;
        mUserCheck = false;
        mAutoCheckInFlight = false;

        if (mPhase != Phase.CHECKING) {
            Log.w(TAG, "automatic update check failed: " + error);
            notifyListeners();
            return;
        }

        Log.e(TAG, "update check failed: " + error);
        if (mInfo != null && mInfo.apkPath != null && mInfo.versionCode > mInstalledCode) {
            setPhase(Phase.READY);
        } else {
            setPhase(userCheck ? Phase.CHECK_FAILED : Phase.IDLE);
        }
    }

    private void downloadApk(Call call, YmnUpdateManifest manifest, File partial, File apk) {
        try (Response response = call.execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("APK download failed (" + response.code() + ")");
            }
            if (!response.request().url().isHttps()) {
                throw new IOException("APK download redirected to a non-HTTPS URL");
            }

            ResponseBody body = response.body();
            if (body == null) {
                throw new IOException("APK download returned an empty body");
            }
            long total = manifest.apkSize > 0 ? manifest.apkSize : body.contentLength();
            long downloaded = 0;
            long lastProgressAt = 0;
            byte[] buffer = new byte[32 * 1024];
            try (InputStream input = body.byteStream(); FileOutputStream output = new FileOutputStream(partial)) {
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (call.isCanceled()) {
                        throw new IOException("APK download cancelled");
                    }
                    if (downloaded + count > MAX_APK_BYTES
                            || manifest.apkSize > 0 && downloaded + count > manifest.apkSize) {
                        throw new IOException("APK download exceeded the expected size");
                    }
                    output.write(buffer, 0, count);
                    downloaded += count;
                    long now = SystemClock.elapsedRealtime();
                    if (now - lastProgressAt >= 150) {
                        lastProgressAt = now;
                        postDownloadProgress(call, downloaded, total);
                    }
                }
                output.getFD().sync();
            }

            if (manifest.apkSize > 0 && downloaded != manifest.apkSize) {
                throw new IOException("APK size does not match the update manifest");
            }
            if (!verifyApk(partial, manifest)) {
                throw new IOException("APK SHA-256, package name, or versionCode verification failed");
            }
            if (call.isCanceled()) {
                throw new IOException("APK download cancelled");
            }

            if (apk.exists() && !apk.delete()) {
                throw new IOException("Cannot replace the cached update APK");
            }
            if (!partial.renameTo(apk)) {
                throw new IOException("Cannot finalize the downloaded update APK");
            }
            mMain.post(() -> handleDownloadedApk(call, manifest, apk));
        } catch (Exception e) {
            if (partial.exists() && !partial.delete()) {
                Log.w(TAG, "could not remove incomplete APK: " + partial);
            }
            mMain.post(() -> onDownloadError(call, manifest, e));
        }
    }

    private void postDownloadProgress(Call call, long bytes, long total) {
        mMain.post(() -> {
            if (mActiveCall != call || mPhase != Phase.DOWNLOADING) {
                return;
            }
            mBytes = bytes;
            mTotal = total;
            notifyListeners();
        });
    }

    private void handleDownloadedApk(Call call, YmnUpdateManifest manifest, File apk) {
        if (mActiveCall != call || mPhase != Phase.DOWNLOADING) {
            return;
        }
        mActiveCall = null;
        mCancelling = false;
        mManifest = manifest;
        mInfo = updateInfo(manifest, apk.getAbsolutePath());
        mPrefs.edit()
                .putString(KEY_READY_MANIFEST, manifest.json)
                .putString(KEY_READY_APK_PATH, apk.getAbsolutePath())
                .apply();
        setPhase(Phase.READY);

        if (!MobileUpdateActivity.isShowing()) {
            if (Helpers.isAppInForeground()) {
                MobileSnackbar.show(mContext, mContext.getString(R.string.mobile_update_downloaded),
                        mContext.getString(R.string.mobile_update_install), () -> MobileUpdateActivity.startInstall(mContext),
                        MobileSnackbar.NOTICE_DURATION_MS);
            } else {
                UpdateDownloadService.postReady(mContext, mInfo);
            }
        }
    }

    private void onDownloadError(Call call, YmnUpdateManifest manifest, Exception error) {
        if (mActiveCall != call || mPhase != Phase.DOWNLOADING) {
            return;
        }
        mActiveCall = null;
        boolean cancelled = mCancelling;
        mCancelling = false;
        if (!cancelled) {
            Log.e(TAG, "update download failed: " + error);
        }
        deleteCachedUpdate(partialApkFile(manifest.versionCode), manifest.versionCode);
        setPhase(cancelled ? Phase.AVAILABLE : Phase.DOWNLOAD_FAILED);
    }

    private UpdateInfo updateInfo(YmnUpdateManifest manifest, @Nullable String apkPath) {
        return new UpdateInfo(manifest.versionName, manifest.versionCode, manifest.releaseNotesList(),
                null, manifest.apkSize, apkPath);
    }

    private boolean verifyApk(File apk, YmnUpdateManifest manifest) throws IOException {
        if (!YmnApkVerifier.matchesSha256(apk, manifest.sha256)) {
            return false;
        }
        PackageManager packageManager = mContext.getPackageManager();
        @SuppressWarnings("deprecation")
        android.content.pm.PackageInfo archive = packageManager.getPackageArchiveInfo(apk.getAbsolutePath(), 0);
        if (archive == null) {
            return false;
        }
        long versionCode = android.os.Build.VERSION.SDK_INT >= 28
                ? archive.getLongVersionCode() : archive.versionCode;
        return YmnApkVerifier.matchesIdentity(archive.packageName, versionCode,
                manifest.packageName, manifest.versionCode);
    }

    private File apkFile(int versionCode) {
        return new File(new File(mContext.getCacheDir(), "updates"), "ymntube-update-" + versionCode + ".apk");
    }

    private File partialApkFile(int versionCode) {
        return new File(new File(mContext.getCacheDir(), "updates"), "ymntube-update-" + versionCode + ".apk.part");
    }

    private void deleteCachedUpdate(File apk, int versionCode) {
        if (apk.exists() && !apk.delete()) {
            Log.w(TAG, "could not delete cached update APK: " + apk);
        }
        File partial = partialApkFile(versionCode);
        if (partial.exists() && !partial.delete()) {
            Log.w(TAG, "could not delete partial update APK: " + partial);
        }
    }

    private void clearReadyMetadata() {
        mPrefs.edit()
                .remove(KEY_READY_MANIFEST)
                .remove(KEY_READY_APK_PATH)
                .apply();
    }

    // ---------------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------------

    @SuppressWarnings("deprecation")
    private static int installedVersionCode(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionCode;
        } catch (NameNotFoundException e) {
            return 0;
        }
    }

    private static String installedVersionName(Context context) {
        try {
            return context.getPackageManager().getPackageInfo(context.getPackageName(), 0).versionName;
        } catch (NameNotFoundException e) {
            return "";
        }
    }

    private static String toJson(List<ReleaseNotes> releases) {
        JSONArray array = new JSONArray();

        try {
            for (ReleaseNotes release : releases) {
                array.put(new JSONObject()
                        .put("name", release.versionName)
                        .put("code", release.versionCode)
                        .put("lines", new JSONArray(release.lines)));
            }
        } catch (JSONException e) {
            return null;
        }

        return array.toString();
    }

    private static List<ReleaseNotes> fromJson(@Nullable String json) {
        if (json == null) {
            return Collections.emptyList();
        }

        List<ReleaseNotes> releases = new ArrayList<>();

        try {
            JSONArray array = new JSONArray(json);

            for (int i = 0; i < array.length(); i++) {
                JSONObject release = array.getJSONObject(i);
                JSONArray lines = release.getJSONArray("lines");
                List<String> text = new ArrayList<>();

                for (int j = 0; j < lines.length(); j++) {
                    text.add(lines.getString(j));
                }

                releases.add(new ReleaseNotes(release.getString("name"), release.getInt("code"), text));
            }
        } catch (JSONException e) {
            return Collections.emptyList();
        }

        return releases;
    }
}
