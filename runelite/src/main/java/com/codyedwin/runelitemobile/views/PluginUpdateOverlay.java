package com.codyedwin.runelitemobile.views;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

/**
 * Bottom-centre panel shown while the custom plugin jars are downloaded.
 * Text shows the current jar and count, with a determinate progress bar.
 */
public final class PluginUpdateOverlay extends LinearLayout {
    private final TextView text;
    private final ProgressBar bar;
    private long doneAt;

    private PluginUpdateOverlay(Activity activity) {
        super(activity);
        float density = activity.getResources().getDisplayMetrics().density;
        setOrientation(VERTICAL);
        int pad = (int) (10 * density);
        setPadding(pad, (int) (6 * density), pad, (int) (8 * density));
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(0xE6111118);
        bg.setCornerRadius(10 * density);
        bg.setStroke(Math.max(1, (int) density), 0x889B4DFF);
        setBackground(bg);
        setElevation(30f);
        setVisibility(GONE);
        setClickable(true);
        setOnClickListener(v -> {
            doneAt = 0;
            setVisibility(GONE);
        });

        text = new TextView(activity);
        text.setText("Updating plugins…");
        text.setTextColor(0xFFF3E9FF);
        text.setTextSize(12);
        text.setTypeface(Typeface.DEFAULT_BOLD);
        text.setShadowLayer(2, 1, 1, 0xFF000000);
        text.setMaxWidth((int) (260 * density));
        LayoutParams textLp = new LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.bottomMargin = (int) (6 * density);
        addView(text, textLp);

        bar = new ProgressBar(activity, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        bar.setIndeterminate(true);
        bar.setProgressTintList(ColorStateList.valueOf(0xFFE8C15A));
        bar.setIndeterminateTintList(ColorStateList.valueOf(0xFF9B4DFF));
        addView(bar, new LayoutParams((int) (220 * density), ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    /** Adds the overlay to the activity's content view and returns it. */
    public static PluginUpdateOverlay attach(Activity activity) {
        PluginUpdateOverlay overlay = new PluginUpdateOverlay(activity);
        ViewGroup content = activity.findViewById(android.R.id.content);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        float density = activity.getResources().getDisplayMetrics().density;
        lp.bottomMargin = (int) (56 * density);
        content.addView(overlay, lp);
        if (Build.VERSION.SDK_INT >= 28) {
            final int baseBottom = lp.bottomMargin;
            overlay.setOnApplyWindowInsetsListener((v, insets) -> {
                int bottom = Build.VERSION.SDK_INT >= 30
                        ? insets.getInsets(WindowInsets.Type.systemBars()).bottom
                        : insets.getSystemWindowInsetBottom();
                lp.bottomMargin = baseBottom + bottom;
                v.setLayoutParams(lp);
                return insets;
            });
            overlay.requestApplyInsets();
        }
        return overlay;
    }

    /** Shows the panel with an indeterminate bar while the release list is fetched. */
    public void showProgress() {
        doneAt = Long.MAX_VALUE;
        text.setText("Updating plugins…");
        bar.setIndeterminate(true);
        setVisibility(VISIBLE);
        setAlpha(0f);
        animate().alpha(1f).setDuration(150).start();
    }

    /** Updates the current jar/count and advances the bar. */
    public void update(int completed, int total, String current) {
        if (getVisibility() != VISIBLE || total <= 0) return;
        int done = Math.max(0, Math.min(completed, total));
        bar.setIndeterminate(false);
        bar.setMax(total);
        bar.setProgress(done);
        if (current == null || current.isEmpty()) {
            text.setText("Updating plugins… " + done + "/" + total);
        } else {
            text.setText("Updating " + current + "… " + Math.min(done + 1, total) + "/" + total);
        }
    }

    /** Shows the result, then fades the panel out after a short delay. */
    public void finish(String result) {
        if (getVisibility() != VISIBLE) return;
        bar.setIndeterminate(false);
        bar.setProgress(bar.getMax());
        text.setText(result);
        doneAt = System.currentTimeMillis() + 3000;
        postDelayed(() -> {
            if (System.currentTimeMillis() < doneAt) return;
            animate().alpha(0f).setDuration(200).withEndAction(() -> {
                setVisibility(GONE);
                setAlpha(1f);
            }).start();
        }, 3000);
    }
}
