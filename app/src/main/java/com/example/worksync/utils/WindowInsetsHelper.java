package com.example.worksync.utils;

import android.view.View;
import android.view.ViewGroup;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Applies system status-bar & navigation-bar insets cleanly across Activities so Toolbars
 * and top panels never overlap behind the notification bar on Android 15/16 edge-to-edge.
 */
public final class WindowInsetsHelper {

    private WindowInsetsHelper() {}

    public static void applySystemBarInsets(@NonNull View rootView, @Nullable View headerBarView) {
        final int rootPadLeft = rootView.getPaddingLeft();
        final int rootPadTop = rootView.getPaddingTop();
        final int rootPadRight = rootView.getPaddingRight();
        final int rootPadBottom = rootView.getPaddingBottom();

        final int headerPadLeft = headerBarView != null ? headerBarView.getPaddingLeft() : 0;
        final int headerPadTop = headerBarView != null ? headerBarView.getPaddingTop() : 0;
        final int headerPadRight = headerBarView != null ? headerBarView.getPaddingRight() : 0;
        final int headerPadBottom = headerBarView != null ? headerBarView.getPaddingBottom() : 0;
        final int headerBaseHeight = (headerBarView != null && headerBarView.getLayoutParams() != null)
                ? headerBarView.getLayoutParams().height
                : 0;

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            if (headerBarView != null) {
                headerBarView.setPadding(headerPadLeft, headerPadTop + bars.top, headerPadRight, headerPadBottom);
                ViewGroup.LayoutParams lp = headerBarView.getLayoutParams();
                if (headerBaseHeight > 0 && lp != null) {
                    lp.height = headerBaseHeight + bars.top;
                    headerBarView.setLayoutParams(lp);
                }
                v.setPadding(rootPadLeft + bars.left, rootPadTop, rootPadRight + bars.right, rootPadBottom + bars.bottom);
            } else {
                v.setPadding(rootPadLeft + bars.left, rootPadTop + bars.top, rootPadRight + bars.right, rootPadBottom + bars.bottom);
            }
            return WindowInsetsCompat.CONSUMED;
        });
        ViewCompat.requestApplyInsets(rootView);
    }
}
