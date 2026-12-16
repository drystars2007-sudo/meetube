package com.newtube.mobile.ui.common;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MobileLaunchSplashTest {
    @Test
    public void progressAndExitPhasesFinishAtTheTwoPointFourSecondMark() {
        assertEquals(1_000L, MobileLaunchSplash.LOGO_BEAT_MS);
        assertEquals(1_400L, MobileLaunchSplash.PROGRESS_PHASE_MS);
        assertEquals(2_400L, MobileLaunchSplash.DISPLAY_MS);
        assertEquals(2_180L, MobileLaunchSplash.EXIT_FADE_START_MS);
        assertEquals(MobileLaunchSplash.DISPLAY_MS,
                MobileLaunchSplash.EXIT_FADE_START_MS + MobileLaunchSplash.EXIT_FADE_MS);
    }
}
