package com.newtube.mobile;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;

final class MobilePrefsMigration {
    private static final String[] PREF_SUFFIXES = {
            "app", "app_icon", "audio", "background", "channel_avatars", "downloads",
            "fixed_bars", "font", "loader", "nav_tabs", "performance", "player",
            "player_ui", "shorts", "shorts_seen", "ui", "usage", "youtube_mode"
    };

    private MobilePrefsMigration() {
    }

    static void migrate(Context context) {
        SharedPreferences migrations = context.getSharedPreferences("newtube_migrations", Context.MODE_PRIVATE);
        if (migrations.getBoolean("ymntube_prefs_migrated", false)) {
            return;
        }

        for (String suffix : PREF_SUFFIXES) {
            String oldName = "mee" + "tube_" + suffix;
            SharedPreferences oldPrefs = context.getSharedPreferences(oldName, Context.MODE_PRIVATE);
            Map<String, ?> oldValues = oldPrefs.getAll();
            if (oldValues.isEmpty()) {
                continue;
            }

            SharedPreferences newPrefs = context.getSharedPreferences("ymntube_" + suffix, Context.MODE_PRIVATE);
            Map<String, ?> newValues = newPrefs.getAll();
            SharedPreferences.Editor editor = newPrefs.edit();
            boolean changed = false;
            for (Map.Entry<String, ?> entry : oldValues.entrySet()) {
                if (!newValues.containsKey(entry.getKey())) {
                    put(editor, entry.getKey(), entry.getValue());
                    changed = true;
                }
            }
            if (changed && !editor.commit()) {
                throw new IllegalStateException("Could not migrate YmnTube preferences");
            }
        }

        if (!migrations.edit().putBoolean("ymntube_prefs_migrated", true).commit()) {
            throw new IllegalStateException("Could not record YmnTube preference migration");
        }
    }

    private static void put(SharedPreferences.Editor editor, String key, Object value) {
        if (value instanceof Boolean) {
            editor.putBoolean(key, (Boolean) value);
        } else if (value instanceof Integer) {
            editor.putInt(key, (Integer) value);
        } else if (value instanceof Long) {
            editor.putLong(key, (Long) value);
        } else if (value instanceof Float) {
            editor.putFloat(key, (Float) value);
        } else if (value instanceof String) {
            editor.putString(key, (String) value);
        } else if (value instanceof Set<?>) {
            Set<String> strings = new HashSet<>();
            for (Object item : (Set<?>) value) {
                if (!(item instanceof String)) {
                    throw new IllegalStateException("Unsupported YmnTube preference value");
                }
                strings.add((String) item);
            }
            editor.putStringSet(key, strings);
        } else {
            throw new IllegalStateException("Unsupported YmnTube preference value");
        }
    }
}
