package com.newtube.mobile.ui.common;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.liskovsoft.smartyoutubetv2.tv.R;

/** Subtle gap and hairline between cards in a horizontal shelf. */
public final class HorizontalCardSeparatorDecoration extends RecyclerView.ItemDecoration {
    private static final int GAP_DP = 8;

    private final int mGapPx;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public HorizontalCardSeparatorDecoration(@NonNull Context context) {
        this(context, ContextCompat.getColor(context, R.color.mobile_color_divider));
    }

    public HorizontalCardSeparatorDecoration(@NonNull Context context, int dividerColor) {
        float density = context.getResources().getDisplayMetrics().density;
        mGapPx = Math.max(1, Math.round(GAP_DP * density));
        mPaint.setColor(dividerColor);
        mPaint.setStrokeWidth(Math.max(1f, density));
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent,
            @NonNull RecyclerView.State state) {
        outRect.set(0, 0, 0, 0);
        RecyclerView.Adapter<?> adapter = parent.getAdapter();
        int position = parent.getChildAdapterPosition(view);
        if (adapter == null || position < 0 || position >= adapter.getItemCount() - 1) {
            return;
        }
        if (ViewCompat.getLayoutDirection(parent) == ViewCompat.LAYOUT_DIRECTION_RTL) {
            outRect.left = mGapPx;
        } else {
            outRect.right = mGapPx;
        }
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        RecyclerView.Adapter<?> adapter = parent.getAdapter();
        if (adapter == null) {
            return;
        }
        boolean rtl = ViewCompat.getLayoutDirection(parent) == ViewCompat.LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            int position = parent.getChildAdapterPosition(child);
            if (position < 0 || position >= adapter.getItemCount() - 1) {
                continue;
            }
            float x = rtl
                    ? child.getLeft() + child.getTranslationX() - mGapPx / 2f
                    : child.getRight() + child.getTranslationX() + mGapPx / 2f;
            float top = child.getTop() + child.getTranslationY();
            float bottom = child.getBottom() + child.getTranslationY();
            canvas.drawLine(x, top, x, bottom, mPaint);
        }
    }
}
