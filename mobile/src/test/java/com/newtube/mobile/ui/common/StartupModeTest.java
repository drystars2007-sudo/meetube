package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;

import android.content.Context;

import com.newtube.mobile.ui.browse.MobileBrowseActivity;
import com.newtube.mobile.ui.meetune.MeeTuneActivity;
import com.newtube.mobile.ui.ymntv.YmnTvActivity;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, manifest = Config.NONE)
public class StartupModeTest {
    private Context mContext;

    @Before
    public void clearStartupMode() {
        mContext = RuntimeEnvironment.getApplication();
        mContext.getSharedPreferences("ymntube_startup_mode", Context.MODE_PRIVATE)
                .edit().clear().commit();
    }

    @Test
    public void missingPreferenceDefaultsToYmnTube() {
        assertFalse(mContext.getSharedPreferences("ymntube_startup_mode", Context.MODE_PRIVATE).contains("mode"));
        assertEquals(StartupMode.YMN_TUBE, StartupMode.get(mContext));
        assertEquals(MobileBrowseActivity.class, StartupMode.activityClass(mContext));
    }

    @Test
    public void savedModeSelectsTheMatchingStartupActivity() {
        StartupMode.set(mContext, StartupMode.MEETUNE);
        assertEquals(StartupMode.MEETUNE, StartupMode.get(mContext));
        assertEquals(MeeTuneActivity.class, StartupMode.activityClass(mContext));

        StartupMode.set(mContext, StartupMode.YMNTV);
        assertEquals(StartupMode.YMNTV, StartupMode.get(mContext));
        assertEquals(YmnTvActivity.class, StartupMode.activityClass(mContext));
    }

    @Test
    public void invalidModeFallsBackToYmnTube() {
        StartupMode.set(mContext, -1);
        assertEquals(StartupMode.YMN_TUBE, StartupMode.get(mContext));
        assertEquals(MobileBrowseActivity.class, StartupMode.activityClass(mContext));
    }
}
