package com.newtube.mobile.ui.common;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.liskovsoft.smartyoutubetv2.tv.BuildConfig;
import com.liskovsoft.smartyoutubetv2.tv.R;

/** The branded startup screen shown for ordinary launcher starts. */
public final class MobileLaunchSplash {
    public static final long LOGO_BEAT_MS = 1_000;
    public static final long PROGRESS_PHASE_MS = 1_400;
    public static final long EXIT_FADE_MS = 220;
    public static final long DISPLAY_MS = LOGO_BEAT_MS + PROGRESS_PHASE_MS;
    public static final long EXIT_FADE_START_MS = DISPLAY_MS - EXIT_FADE_MS;

    private MobileLaunchSplash() {
    }

    public static boolean isLauncherIntent(Intent intent) {
        return intent != null
                && Intent.ACTION_MAIN.equals(intent.getAction())
                && intent.hasCategory(Intent.CATEGORY_LAUNCHER);
    }

    public static View create(Activity activity) {
        FrameLayout root = new FrameLayout(activity);
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xFF100608, activity.getColor(R.color.mobile_splash_background)}));
        root.setClickable(true);
        root.setFocusableInTouchMode(true);

        GradientDrawable glowDrawable = new GradientDrawable();
        glowDrawable.setShape(GradientDrawable.OVAL);
        glowDrawable.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glowDrawable.setGradientRadius(dp(activity, 170));
        glowDrawable.setColors(new int[]{0x44FF453A, 0x00FF453A});
        View glow = new View(activity);
        glow.setBackground(glowDrawable);
        glow.setTranslationY(-dp(activity, 38));
        FrameLayout.LayoutParams glowParams = new FrameLayout.LayoutParams(dp(activity, 340), dp(activity, 340),
                Gravity.CENTER);
        root.addView(glow, glowParams);

        ImageView logo = new ImageView(activity);
        logo.setImageResource(R.drawable.splash_logo);
        logo.setContentDescription(activity.getString(R.string.app_name));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setAlpha(0f);
        logo.setScaleX(0.92f);
        logo.setScaleY(0.92f);
        logo.setTranslationY(-dp(activity, 18));
        FrameLayout.LayoutParams logoParams = new FrameLayout.LayoutParams(dp(activity, 280), dp(activity, 58),
                Gravity.CENTER);
        root.addView(logo, logoParams);

        TextView version = new TextView(activity);
        version.setText(activity.getString(R.string.mobile_splash_version, BuildConfig.VERSION_NAME));
        version.setTextColor(0x99FFFFFF);
        version.setTextSize(12);
        version.setLetterSpacing(0.04f);
        version.setIncludeFontPadding(false);

        TextView credit = new TextView(activity);
        credit.setText(R.string.mobile_splash_credit);
        credit.setTextColor(Color.WHITE);
        credit.setTextSize(14);
        credit.setLetterSpacing(0.025f);
        credit.setIncludeFontPadding(false);
        LinearLayout footer = new LinearLayout(activity);
        footer.setGravity(Gravity.CENTER_HORIZONTAL);
        footer.setOrientation(LinearLayout.VERTICAL);
        footer.setAlpha(0f);
        footer.setTranslationY(dp(activity, 8));
        footer.addView(version);
        LinearLayout.LayoutParams creditParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        creditParams.topMargin = dp(activity, 8);
        footer.addView(credit, creditParams);
        FrameLayout.LayoutParams footerParams = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        footerParams.bottomMargin = dp(activity, 48);
        root.addView(footer, footerParams);

        View progressTrack = new View(activity);
        GradientDrawable trackDrawable = new GradientDrawable();
        trackDrawable.setColor(0x33FFFFFF);
        trackDrawable.setCornerRadius(dp(activity, 3));
        progressTrack.setBackground(trackDrawable);
        progressTrack.setAlpha(0f);
        FrameLayout.LayoutParams trackParams = new FrameLayout.LayoutParams(dp(activity, 208), dp(activity, 3),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        trackParams.bottomMargin = dp(activity, 104);
        root.addView(progressTrack, trackParams);

        View progress = new View(activity);
        GradientDrawable progressDrawable = new GradientDrawable();
        progressDrawable.setColor(0xFFFF453A);
        progressDrawable.setCornerRadius(dp(activity, 3));
        progress.setBackground(progressDrawable);
        progress.setAlpha(0f);
        progress.setScaleX(0f);
        progress.setPivotX(0f);
        FrameLayout.LayoutParams progressParams = new FrameLayout.LayoutParams(dp(activity, 208), dp(activity, 3),
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        progressParams.bottomMargin = dp(activity, 104);
        root.addView(progress, progressParams);

        root.post(() -> {
            logo.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(380)
                    .setInterpolator(Motion.EMPHASIZED_DECELERATE).start();
            footer.animate().alpha(1f).translationY(0f).setStartDelay(LOGO_BEAT_MS).setDuration(300)
                    .setInterpolator(Motion.EMPHASIZED_DECELERATE).start();
            progressTrack.animate().alpha(1f).setStartDelay(LOGO_BEAT_MS).setDuration(160)
                    .setInterpolator(Motion.STANDARD).start();
            progress.animate().alpha(1f).scaleX(1f).setStartDelay(LOGO_BEAT_MS).setDuration(PROGRESS_PHASE_MS)
                    .setInterpolator(new LinearInterpolator()).start();
        });

        return root;
    }

    private static int dp(Activity activity, float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}
