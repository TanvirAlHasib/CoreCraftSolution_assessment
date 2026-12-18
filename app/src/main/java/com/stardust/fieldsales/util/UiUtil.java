package com.stardust.fieldsales.util;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.View;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Small UI helpers shared across Rep and Manager screens to avoid duplicated
 * window-inset handling and status pill styling logic.
 */
public class UiUtil {

    /**
     * Applies system bar insets as padding while preserving any initial padding on the root view.
     */
    public static void applySystemBarInsets(View rootView) {
        final int initialLeft = rootView.getPaddingLeft();
        final int initialTop = rootView.getPaddingTop();
        final int initialRight = rootView.getPaddingRight();
        final int initialBottom = rootView.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(
                    initialLeft + bars.left,
                    initialTop + bars.top,
                    initialRight + bars.right,
                    initialBottom + bars.bottom
            );
            return insets;
        });
    }

    /**
     * Styles a rounded status pill {@link TextView} with background tint and text color.
     */
    public static void styleBadge(TextView badge, int bgColorRes, int textColorRes) {
        Context ctx = badge.getContext();
        badge.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(ctx, bgColorRes)));
        badge.setTextColor(ContextCompat.getColor(ctx, textColorRes));
    }
}
