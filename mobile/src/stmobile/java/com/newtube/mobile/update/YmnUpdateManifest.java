package com.newtube.mobile.update;

import android.net.Uri;

import com.liskovsoft.appupdatechecker2.ReleaseNotes;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** The YmnTube static-hosted update feed, kept separate from appupdatechecker2's feed format. */
final class YmnUpdateManifest {
    private static final Pattern SHA256 = Pattern.compile("[a-fA-F0-9]{64}");

    enum Mode {
        OPTIONAL, FORCE
    }

    final String packageName;
    final String versionName;
    final int versionCode;
    final Mode mode;
    final String downloadUrl;
    final String sha256;
    final String releaseNotes;
    final String releaseUrl;
    final long apkSize;
    final String json;

    private YmnUpdateManifest(String packageName, String versionName, int versionCode, Mode mode,
                              String downloadUrl, String sha256, String releaseNotes, String releaseUrl,
                              long apkSize, String json) {
        this.packageName = packageName;
        this.versionName = versionName;
        this.versionCode = versionCode;
        this.mode = mode;
        this.downloadUrl = downloadUrl;
        this.sha256 = sha256.toLowerCase(Locale.ROOT);
        this.releaseNotes = releaseNotes;
        this.releaseUrl = releaseUrl;
        this.apkSize = apkSize;
        this.json = json;
    }

    static YmnUpdateManifest parse(String json, String expectedPackageName) throws JSONException {
        JSONObject root = new JSONObject(json);
        String packageName = requiredString(root, "packageName");
        if (!expectedPackageName.equals(packageName)) {
            throw new JSONException("Update package does not match this app");
        }

        String versionName = requiredString(root, "versionName");
        int versionCode = root.getInt("versionCode");
        if (versionCode <= 0) {
            throw new JSONException("Invalid update versionCode");
        }

        String modeValue = requiredString(root, "mode");
        Mode mode;
        if ("force".equalsIgnoreCase(modeValue)) {
            mode = Mode.FORCE;
        } else if ("optional".equalsIgnoreCase(modeValue)) {
            mode = Mode.OPTIONAL;
        } else {
            throw new JSONException("Invalid update mode");
        }

        String downloadUrl = requiredString(root, "downloadUrl");
        Uri downloadUri = Uri.parse(downloadUrl);
        if (!"https".equalsIgnoreCase(downloadUri.getScheme()) || downloadUri.getHost() == null) {
            throw new JSONException("Update download URL must use HTTPS");
        }

        String sha256 = requiredString(root, "sha256");
        if (!SHA256.matcher(sha256).matches()) {
            throw new JSONException("Invalid update SHA-256");
        }

        String releaseUrl = root.optString("releaseUrl", "").trim();
        if (!releaseUrl.isEmpty()) {
            Uri releaseUri = Uri.parse(releaseUrl);
            if (!"https".equalsIgnoreCase(releaseUri.getScheme()) || releaseUri.getHost() == null) {
                throw new JSONException("Update release URL must use HTTPS");
            }
        }

        long apkSize = root.optLong("apkSize", -1);
        if (root.has("apkSize") && apkSize <= 0) {
            throw new JSONException("Invalid update APK size");
        }

        return new YmnUpdateManifest(packageName, versionName, versionCode, mode, downloadUrl, sha256,
                root.optString("releaseNotes", "").trim(), releaseUrl, apkSize, json);
    }

    boolean isNewerThan(int installedVersionCode) {
        return versionCode > installedVersionCode;
    }

    List<ReleaseNotes> releaseNotesList() {
        if (releaseNotes.isEmpty()) {
            return Collections.emptyList();
        }

        List<String> lines = new ArrayList<>();
        for (String line : releaseNotes.split("\\r?\\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return Collections.singletonList(new ReleaseNotes(versionName, versionCode, lines));
    }

    private static String requiredString(JSONObject object, String key) throws JSONException {
        String value = object.optString(key, "").trim();
        if (value.isEmpty() || "null".equals(value)) {
            throw new JSONException("Missing update field: " + key);
        }
        return value;
    }
}
