package com.lg.videoletras;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputFilter;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Full free HSV color picker + Hex (#RRGGBB) + 24 quick swatches.
 * Lets the user pick literally ANY color for the screen background, letters, numbers, outlines, or glow.
 */
public final class ColorPickerDialog {
    public interface OnColorSelectedListener {
        void onColorSelected(int color);
    }

    private static final int[] SWATCHES = {
            0xFFFFFFFF, 0xFF000000, 0xFF141422, 0xFF7C4DFF, 0xFF00E5FF, 0xFFFF007F,
            0xFFFF1744, 0xFFFF5722, 0xFFFF9100, 0xFFFFEA00, 0xFF76FF03, 0xFF00E676,
            0xFF00B8D4, 0xFF2979FF, 0xFF3D5AFE, 0xFFD500F9, 0xFFFF4081, 0xFFFF80AB,
            0xFFFFE082, 0xFF80FFDB, 0xFF0E0826, 0xFF2B1055, 0xFF001220, 0xFF3E2C12
    };

    private ColorPickerDialog() {}

    public static void show(Context ctx, String title, int initialColor, final OnColorSelectedListener listener) {
        final float d = ctx.getResources().getDisplayMetrics().density;
        final float[] hsv = new float[3];
        Color.colorToHSV(initialColor, hsv);
        final int[] current = {initialColor | 0xFF000000};
        final boolean[] updatingHex = {false};

        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(16 * d);
        root.setPadding(pad, Math.round(12 * d), pad, Math.round(8 * d));
        root.setBackgroundColor(0xFF181826);

        // Title
        TextView tvTitle = new TextView(ctx);
        tvTitle.setText(title);
        tvTitle.setTextColor(0xFFFFFFFF);
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        tvTitle.setTypeface(null, android.graphics.Typeface.BOLD);
        tvTitle.setPadding(0, 0, 0, Math.round(10 * d));
        root.addView(tvTitle);

        // Preview + Hex input row
        LinearLayout topRow = new LinearLayout(ctx);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setPadding(0, 0, 0, Math.round(10 * d));

        final View previewSwatch = new View(ctx);
        final GradientDrawable previewBg = new GradientDrawable();
        previewBg.setCornerRadius(10 * d);
        previewBg.setColor(current[0]);
        previewBg.setStroke(Math.round(1.5f * d), 0x88FFFFFF);
        previewSwatch.setBackground(previewBg);
        LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(Math.round(64 * d), Math.round(42 * d));
        pLp.rightMargin = Math.round(12 * d);
        topRow.addView(previewSwatch, pLp);

        final EditText etHex = new EditText(ctx);
        etHex.setText(String.format("#%06X", (0xFFFFFF & current[0])));
        etHex.setTextColor(0xFFFFFFFF);
        etHex.setHint("#RRGGBB");
        etHex.setHintTextColor(0xFF777799);
        etHex.setSingleLine(true);
        etHex.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        GradientDrawable etBg = new GradientDrawable();
        etBg.setCornerRadius(8 * d);
        etBg.setColor(0xFF25253A);
        etBg.setStroke(Math.round(d), 0x44FFFFFF);
        etHex.setBackground(etBg);
        etHex.setPadding(Math.round(12 * d), Math.round(8 * d), Math.round(12 * d), Math.round(8 * d));
        topRow.addView(etHex, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(topRow);

        // Sat/Val Square
        final SatValView svView = new SatValView(ctx, hsv);
        LinearLayout.LayoutParams svLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(168 * d));
        svLp.bottomMargin = Math.round(10 * d);
        root.addView(svView, svLp);

        // Hue Bar
        final HueBarView hueView = new HueBarView(ctx, hsv);
        LinearLayout.LayoutParams hLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.round(30 * d));
        hLp.bottomMargin = Math.round(12 * d);
        root.addView(hueView, hLp);

        final Runnable syncUi = new Runnable() {
            @Override
            public void run() {
                current[0] = Color.HSVToColor(hsv);
                previewBg.setColor(current[0]);
                svView.setHue(hsv[0]);
                svView.invalidate();
                hueView.invalidate();
                updatingHex[0] = true;
                etHex.setText(String.format("#%06X", (0xFFFFFF & current[0])));
                etHex.setSelection(etHex.getText().length());
                updatingHex[0] = false;
            }
        };

        svView.onChange = new Runnable() {
            @Override
            public void run() {
                syncUi.run();
            }
        };
        hueView.onChange = new Runnable() {
            @Override
            public void run() {
                syncUi.run();
            }
        };

        etHex.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                if (updatingHex[0]) return;
                String raw = s.toString().trim();
                if (!raw.startsWith("#")) raw = "#" + raw;
                if (raw.length() == 7) {
                    try {
                        int parsed = Color.parseColor(raw);
                        current[0] = parsed | 0xFF000000;
                        Color.colorToHSV(current[0], hsv);
                        previewBg.setColor(current[0]);
                        svView.setHue(hsv[0]);
                        svView.invalidate();
                        hueView.invalidate();
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        });

        // Quick swatches (3 rows x 8 colors)
        for (int row = 0; row < 3; row++) {
            LinearLayout r = new LinearLayout(ctx);
            r.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, Math.round(32 * d));
            rLp.bottomMargin = Math.round(6 * d);
            for (int col = 0; col < 8; col++) {
                final int swatchColor = SWATCHES[row * 8 + col];
                View sv = new View(ctx);
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(6 * d);
                bg.setColor(swatchColor);
                bg.setStroke(Math.round(d), 0x44FFFFFF);
                sv.setBackground(bg);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
                lp.setMargins(Math.round(3 * d), 0, Math.round(3 * d), 0);
                sv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        Color.colorToHSV(swatchColor, hsv);
                        syncUi.run();
                    }
                });
                r.addView(sv, lp);
            }
            root.addView(r, rLp);
        }

        AlertDialog.Builder b = new AlertDialog.Builder(ctx);
        b.setView(root);
        final AlertDialog dialog = b.create();

        // Action buttons
        LinearLayout btns = new LinearLayout(ctx);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        btns.setPadding(0, Math.round(8 * d), 0, 0);

        Button cancel = new Button(ctx);
        cancel.setText("Cancelar");
        cancel.setTextColor(0xFFB0B3C7);
        cancel.setBackgroundColor(Color.TRANSPARENT);
        cancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dialog.dismiss(); }
        });
        btns.addView(cancel);

        Button ok = new Button(ctx);
        ok.setText("Usar Color");
        ok.setTextColor(0xFFFFFFFF);
        GradientDrawable okBg = new GradientDrawable();
        okBg.setCornerRadius(10 * d);
        okBg.setColor(0xFF7C4DFF);
        ok.setBackground(okBg);
        LinearLayout.LayoutParams okLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, Math.round(40 * d));
        okLp.leftMargin = Math.round(8 * d);
        ok.setPadding(Math.round(18 * d), 0, Math.round(18 * d), 0);
        ok.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) listener.onColorSelected(current[0]);
                dialog.dismiss();
            }
        });
        btns.addView(ok, okLp);
        root.addView(btns);

        dialog.show();
    }

    private static class SatValView extends View {
        private final float[] hsv;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursor = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader valShader;
        private int lastH = -1;
        Runnable onChange;

        SatValView(Context ctx, float[] hsv) {
            super(ctx);
            this.hsv = hsv;
            cursor.setStyle(Paint.Style.STROKE);
            cursor.setStrokeWidth(3f * ctx.getResources().getDisplayMetrics().density);
        }

        void setHue(float h) {
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (valShader == null || lastH != h) {
                lastH = h;
                valShader = new LinearGradient(0, 0, 0, h, 0x00000000, 0xFF000000, Shader.TileMode.CLAMP);
            }
            int hueColor = Color.HSVToColor(new float[]{hsv[0], 1f, 1f});
            paint.setShader(new LinearGradient(0, 0, w, 0, 0xFFFFFFFF, hueColor, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(valShader);
            c.drawRect(0, 0, w, h, paint);
            paint.setShader(null);

            float cx = hsv[1] * w;
            float cy = (1f - hsv[2]) * h;
            cursor.setColor(0xFF000000);
            c.drawCircle(cx, cy, 11f, cursor);
            cursor.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, 9f, cursor);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
                hsv[1] = Math.max(0f, Math.min(1f, e.getX() / Math.max(1, getWidth())));
                hsv[2] = Math.max(0f, Math.min(1f, 1f - e.getY() / Math.max(1, getHeight())));
                if (onChange != null) onChange.run();
                return true;
            }
            return super.onTouchEvent(e);
        }
    }

    private static class HueBarView extends View {
        private final float[] hsv;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cursor = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Shader hueShader;
        private int lastW = -1;
        Runnable onChange;

        HueBarView(Context ctx, float[] hsv) {
            super(ctx);
            this.hsv = hsv;
            cursor.setStyle(Paint.Style.STROKE);
            cursor.setStrokeWidth(3f * ctx.getResources().getDisplayMetrics().density);
            cursor.setColor(0xFFFFFFFF);
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0) return;
            if (hueShader == null || lastW != w) {
                lastW = w;
                int[] colors = {0xFFFF0000, 0xFFFFFF00, 0xFF00FF00, 0xFF00FFFF, 0xFF0000FF, 0xFFFF00FF, 0xFFFF0000};
                hueShader = new LinearGradient(0, 0, w, 0, colors, null, Shader.TileMode.CLAMP);
            }
            paint.setShader(hueShader);
            c.drawRoundRect(0, 0, w, h, h * 0.4f, h * 0.4f, paint);
            paint.setShader(null);
            float cx = (hsv[0] / 360f) * w;
            c.drawRect(cx - 4f, 2f, cx + 4f, h - 2f, cursor);
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            int act = e.getActionMasked();
            if (act == MotionEvent.ACTION_DOWN || act == MotionEvent.ACTION_MOVE) {
                getParent().requestDisallowInterceptTouchEvent(true);
                hsv[0] = Math.max(0f, Math.min(359.9f, (e.getX() / Math.max(1, getWidth())) * 360f));
                if (onChange != null) onChange.run();
                return true;
            }
            return super.onTouchEvent(e);
        }
    }
}
