package com.lg.videoletras;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

public final class UiKit {
    public static final int BG = 0xFF0D0D14;
    public static final int SURFACE = 0xFF181826;
    public static final int CARD = 0xFF222236;
    public static final int CARD_HI = 0xFF2E2E48;
    public static final int ACCENT = 0xFF7C4DFF;
    public static final int CYAN = 0xFF00E5FF;
    public static final int TEXT = 0xFFFFFFFF;
    public static final int MUTED = 0xFFB0B3C7;
    public static final int DANGER = 0xFFFF5252;
    public static final int SUCCESS = 0xFF00E676;

    private UiKit() {}

    public static int dp(Context ctx, float dp) {
        return Math.round(dp * ctx.getResources().getDisplayMetrics().density);
    }

    public static GradientDrawable roundRect(int color, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static GradientDrawable roundRectBorder(int color, int strokeColor, int strokePx, float radiusPx) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setStroke(strokePx, strokeColor);
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static GradientDrawable gradientPill(int c1, int c2, float radiusPx) {
        GradientDrawable gd = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, new int[]{c1, c2});
        gd.setCornerRadius(radiusPx);
        return gd;
    }

    public static TextView sectionLabel(Context ctx, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(CYAN);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setLetterSpacing(0.06f);
        tv.setPadding(0, dp(ctx, 10), 0, dp(ctx, 6));
        return tv;
    }

    public static TextView label(Context ctx, String text, int color, float sp, boolean bold) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        if (bold) tv.setTypeface(null, Typeface.BOLD);
        return tv;
    }

    public static Button pillButton(Context ctx, String text, int bgColor, int fgColor) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(fgColor);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(roundRect(bgColor, dp(ctx, 12)));
        b.setPadding(dp(ctx, 14), dp(ctx, 6), dp(ctx, 14), dp(ctx, 6));
        b.setMinimumHeight(dp(ctx, 38));
        b.setMinimumWidth(0);
        return b;
    }

    public static Button gradientButton(Context ctx, String text, int c1, int c2) {
        Button b = new Button(ctx);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextColor(0xFFFFFFFF);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(gradientPill(c1, c2, dp(ctx, 14)));
        b.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 8));
        b.setMinimumHeight(dp(ctx, 42));
        return b;
    }

    public static TextView chip(Context ctx, String text, boolean selected) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        tv.setTypeface(null, selected ? Typeface.BOLD : Typeface.NORMAL);
        tv.setTextColor(selected ? 0xFFFFFFFF : MUTED);
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(selected
                ? roundRectBorder(ACCENT, CYAN, dp(ctx, 1), dp(ctx, 18))
                : roundRectBorder(CARD, 0x33FFFFFF, dp(ctx, 1), dp(ctx, 18)));
        tv.setPadding(dp(ctx, 13), dp(ctx, 7), dp(ctx, 13), dp(ctx, 7));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.rightMargin = dp(ctx, 7);
        tv.setLayoutParams(lp);
        return tv;
    }

    public static LinearLayout colorRow(Context ctx, String title, int color, View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundRectBorder(CARD, 0x22FFFFFF, dp(ctx, 1), dp(ctx, 12)));
        row.setPadding(dp(ctx, 12), dp(ctx, 9), dp(ctx, 12), dp(ctx, 9));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(ctx, 7);
        row.setLayoutParams(rlp);

        TextView tv = label(ctx, title, TEXT, 13.5f, false);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView hex = label(ctx, String.format("#%06X", (0xFFFFFF & color)), MUTED, 11.5f, false);
        hex.setPadding(0, 0, dp(ctx, 8), 0);
        row.addView(hex);

        View swatch = new View(ctx);
        swatch.setBackground(roundRectBorder(color | 0xFF000000, 0xAAFFFFFF, dp(ctx, 1.5f), dp(ctx, 8)));
        row.addView(swatch, new LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 26)));

        row.setOnClickListener(onClick);
        return row;
    }

    public interface FloatCallback {
        void onValue(float value);
    }

    public static LinearLayout sliderRow(Context ctx, final String title, final float min, final float max,
                                         float current, final String unit, final boolean integerOnly,
                                         final FloatCallback cb) {
        LinearLayout wrap = new LinearLayout(ctx);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setBackground(roundRect(CARD, dp(ctx, 12)));
        wrap.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 6));
        LinearLayout.LayoutParams wlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        wlp.bottomMargin = dp(ctx, 7);
        wrap.setLayoutParams(wlp);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        TextView tvName = label(ctx, title, TEXT, 13f, false);
        header.addView(tvName, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final TextView tvVal = label(ctx, formatVal(current, integerOnly, unit), CYAN, 12.5f, true);
        header.addView(tvVal);
        wrap.addView(header);

        final int steps = 1000;
        SeekBar sb = new SeekBar(ctx);
        sb.setMax(steps);
        int pos = Math.round(((current - min) / Math.max(0.0001f, max - min)) * steps);
        sb.setProgress(Math.max(0, Math.min(steps, pos)));
        sb.getProgressDrawable().setColorFilter(ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
        sb.getThumb().setColorFilter(CYAN, android.graphics.PorterDuff.Mode.SRC_IN);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (!fromUser) return;
                float val = min + (progress / (float) steps) * (max - min);
                if (integerOnly) val = Math.round(val);
                tvVal.setText(formatVal(val, integerOnly, unit));
                if (cb != null) cb.onValue(val);
            }
            @Override public void onStartTrackingTouch(SeekBar seekBar) {}
            @Override public void onStopTrackingTouch(SeekBar seekBar) {}
        });
        wrap.addView(sb);
        return wrap;
    }

    private static String formatVal(float v, boolean integerOnly, String unit) {
        if (integerOnly) return Math.round(v) + unit;
        return String.format(java.util.Locale.US, "%.2f%s", v, unit);
    }

    public static LinearLayout toggleRow(Context ctx, final String title, final boolean checked,
                                         final FloatCallback cb) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(roundRect(CARD, dp(ctx, 12)));
        row.setPadding(dp(ctx, 12), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8));
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.bottomMargin = dp(ctx, 7);
        row.setLayoutParams(rlp);

        TextView tv = label(ctx, title, TEXT, 13f, false);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        final boolean[] state = {checked};
        final TextView pill = label(ctx, checked ? "SÍ" : "NO", 0xFFFFFFFF, 12f, true);
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(ctx, 14), dp(ctx, 5), dp(ctx, 14), dp(ctx, 5));
        pill.setBackground(roundRect(checked ? ACCENT : 0xFF3A3A52, dp(ctx, 14)));
        row.addView(pill);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                state[0] = !state[0];
                pill.setText(state[0] ? "SÍ" : "NO");
                pill.setBackground(roundRect(state[0] ? ACCENT : 0xFF3A3A52, dp(ctx, 14)));
                if (cb != null) cb.onValue(state[0] ? 1f : 0f);
            }
        });
        return row;
    }

    public static boolean isColorDark(int color) {
        double lum = (0.299 * Color.red(color) + 0.587 * Color.green(color) + 0.114 * Color.blue(color)) / 255.0;
        return lum < 0.55;
    }
}
