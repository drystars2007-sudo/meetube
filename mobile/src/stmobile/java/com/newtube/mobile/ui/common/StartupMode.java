package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;

import androidx.annotation.NonNull;

import com.newtube.mobile.ui.browse.MobileBrowseActivity;
import com.newtube.mobile.ui.meetune.MeeTune;
import com.newtube.mobile.ui.meetune.MeeTuneActivity;
import com.newtube.mobile.ui.ymntv.YmnTvActivity;

/** The app experience opened on a normal launch, and the shared selector in Settings. */
public final class StartupMode {
    public static final int YMN_TUBE = 0;
    public static final int MEETUNE = 1;
    public static final int YMNTV = 2;

    private static final String PREFS = "ymntube_startup_mode";
    private static final String KEY_MODE = "mode";

    private StartupMode() {
    }

    public static int get(@NonNull Context context) {
        return sanitize(context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_MODE, YMN_TUBE));
    }

    public static void set(@NonNull Context context, int mode) {
        context.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putInt(KEY_MODE, sanitize(mode)).apply();
    }

    /** The root activity used by SplashPresenter when the app is launched normally. */
    @NonNull
    public static Class<? extends Activity> activityClass(@NonNull Context context) {
        switch (get(context)) {
            case MEETUNE:
                return MeeTuneActivity.class;
            case YMNTV:
                return YmnTvActivity.class;
            case YMN_TUBE:
            default:
                return MobileBrowseActivity.class;
        }
    }

    /** Save the new default, then use the existing animated app-mode transitions immediately. */
    public static void selectFromSettings(@NonNull Context context, int mode) {
        Activity activity = findActivity(context);
        int selected = sanitize(mode);
        set(activity, selected);
        switch (selected) {
            case MEETUNE:
                MeeTune.openFromSettings(activity);
                break;
            case YMNTV:
                MeeTune.openYmnTvFromSettings(activity);
                break;
            case YMN_TUBE:
            default:
                MeeTune.openYmnTubeFromSettings(activity);
                break;
        }
    }

    @NonNull
    private static Activity findActivity(@NonNull Context context) {
        Context current = context;
        while (!(current instanceof Activity) && current instanceof ContextWrapper) {
            current = ((ContextWrapper) current).getBaseContext();
        }
        if (current instanceof Activity) {
            return (Activity) current;
        }
        throw new IllegalStateException("Startup mode selection requires an Activity context");
    }

    private static int sanitize(int mode) {
        return mode == MEETUNE || mode == YMNTV ? mode : YMN_TUBE;
    }
}
