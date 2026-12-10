package com.newtube.mobile.ui.ymntv;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One channel from YmnTV's remote playlist. */
public final class YmnTvChannel {
    private final String mName;
    private final String mLogo;
    private final String mGroup;
    private final String mTvgId;
    private final Map<String, String> mServers;

    private YmnTvChannel(String name, String logo, String group, String tvgId,
                         Map<String, String> servers) {
        mName = name;
        mLogo = logo;
        mGroup = group;
        mTvgId = tvgId;
        mServers = Collections.unmodifiableMap(new LinkedHashMap<>(servers));
    }

    public String getName() {
        return mName;
    }

    public String getLogo() {
        return mLogo;
    }

    public String getGroup() {
        return mGroup;
    }

    public String getTvgId() {
        return mTvgId;
    }

    @NonNull
    public List<String> getServerLabels() {
        return new ArrayList<>(mServers.keySet());
    }

    public int getServerCount() {
        return mServers.size();
    }

    @NonNull
    public String getServerLabel(int index) {
        if (index < 0 || index >= mServers.size()) return "";
        return getServerLabels().get(index);
    }

    @NonNull
    public String getServerUrl(int index) {
        String label = getServerLabel(index);
        return label.isEmpty() ? "" : mServers.get(label);
    }

    /**
     * Accepts the current {"channels":[...]} format and a top-level array. Bad rows and invalid
     * URLs are ignored; incomplete metadata gets safe display defaults.
     */
    @NonNull
    public static List<YmnTvChannel> parsePlaylist(@NonNull String json) throws JSONException {
        Object root = new JSONTokener(json).nextValue();
        JSONArray entries;
        if (root instanceof JSONArray) {
            entries = (JSONArray) root;
        } else if (root instanceof JSONObject) {
            JSONObject object = (JSONObject) root;
            entries = object.optJSONArray("channels");
            if (entries == null) entries = object.optJSONArray("items");
            if (entries == null) return Collections.emptyList();
        } else {
            return Collections.emptyList();
        }

        List<YmnTvChannel> channels = new ArrayList<>();
        for (int i = 0; i < entries.length(); i++) {
            JSONObject row = entries.optJSONObject(i);
            if (row == null) continue;

            String tvgId = text(row.opt("tvg_id"));
            String name = text(row.opt("name"));
            if (name.isEmpty()) name = tvgId.isEmpty() ? "Channel " + (i + 1) : tvgId;
            String logo = httpUrl(text(row.opt("logo")));
            String group = text(row.opt("group"));
            if (group.isEmpty()) group = "Other";

            Map<String, String> servers = new LinkedHashMap<>();
            JSONObject serverObject = row.optJSONObject("servers");
            if (serverObject != null) {
                JSONArray names = serverObject.names();
                if (names != null) {
                    for (int j = 0; j < names.length(); j++) {
                        String label = text(names.opt(j));
                        String url = httpUrl(text(serverObject.opt(label)));
                        if (!url.isEmpty()) {
                            if (label.isEmpty()) label = "Server " + (j + 1);
                            servers.put(label, url);
                        }
                    }
                }
            }
            channels.add(new YmnTvChannel(name, logo, group, tvgId, servers));
        }
        return Collections.unmodifiableList(channels);
    }

    private static String text(Object value) {
        if (!(value instanceof String)) return "";
        return ((String) value).trim();
    }

    private static String httpUrl(String value) {
        if (value.isEmpty()) return "";
        try {
            URI uri = new URI(value);
            String scheme = uri.getScheme();
            return uri.getHost() != null && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme))
                    ? value : "";
        } catch (URISyntaxException ignored) {
            return "";
        }
    }
}
