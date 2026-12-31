package com.lg.videoletras;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.text.TextPaint;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Shared WYSIWYG renderer used by BOTH the live phone preview and the MP4 exporter.
 * Every color, font, shape, effect, animation, visualizer, and number overlay matches 1:1.
 */
public class LyricCanvasRenderer {
    private final Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint vizPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint boxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint strokePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final TextPaint metaPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Path sharedPath = new Path();
    private final RectF sharedRect = new RectF();
    private final Rect textBounds = new Rect();

    private String cachedBgPath = "";
    private Bitmap cachedBgBitmap = null;
    private String cachedFontPath = "";
    private Typeface cachedCustomFont = null;

    // Cached shader parameters to avoid allocations every frame
    private int shW, shH, shC1, shC2, shDir;
    private Shader cachedBgShader = null;

    public void release() {
        if (cachedBgBitmap != null) {
            cachedBgBitmap.recycle();
            cachedBgBitmap = null;
        }
        cachedBgPath = "";
        cachedCustomFont = null;
        cachedFontPath = "";
        cachedBgShader = null;
    }

    public Typeface resolveTypeface(LyricProject p) {
        int style = Typeface.NORMAL;
        if (p.bold && p.italic) style = Typeface.BOLD_ITALIC;
        else if (p.bold) style = Typeface.BOLD;
        else if (p.italic) style = Typeface.ITALIC;

        if (p.fontId == -1 && p.customFontPath != null && !p.customFontPath.isEmpty()) {
            if (!p.customFontPath.equals(cachedFontPath)) {
                cachedFontPath = p.customFontPath;
                try {
                    File f = new File(p.customFontPath);
                    cachedCustomFont = f.exists() ? Typeface.createFromFile(f) : null;
                } catch (Exception e) {
                    cachedCustomFont = null;
                }
            }
            if (cachedCustomFont != null) {
                return Typeface.create(cachedCustomFont, style);
            }
        }

        Typeface base;
        switch (p.fontId) {
            case 0: base = Typeface.create("sans-serif", style); break;
            case 1: base = Typeface.create("sans-serif-black", p.italic ? Typeface.ITALIC : Typeface.NORMAL); break;
            case 2: base = Typeface.create("sans-serif-condensed", style); break;
            case 3: base = Typeface.create("sans-serif-light", style); break;
            case 4: base = Typeface.create(Typeface.SERIF, style); break;
            case 5: base = Typeface.create("serif", Typeface.BOLD | (p.italic ? Typeface.ITALIC : 0)); break;
            case 6: base = Typeface.create(Typeface.MONOSPACE, style); break;
            case 7: base = Typeface.create("cursive", style); break;
            case 8: base = Typeface.create("casual", style); break;
            case 9: base = Typeface.create("sans-serif-smallcaps", style); break;
            case 10: base = Typeface.create("sans-serif-medium", style); break;
            case 11: base = Typeface.create("serif-monospace", style); break;
            default: base = Typeface.create(Typeface.SANS_SERIF, style); break;
        }
        return base;
    }

    public void drawFrame(Canvas c, int w, int h, LyricProject p, long posMs, float energy) {
        if (c == null || w <= 0 || h <= 0 || p == null) return;
        float scale = Math.min(w, h) / 720f;
        float pulse = p.bgPulse ? Math.max(0f, Math.min(1f, energy)) : 0f;

        // 1) Background (solid color, 2-color gradient, or image + tint)
        drawBackground(c, w, h, p, pulse);

        // 2) Optional audio visualizer (bars, wave, or circle)
        if (p.vizMode != LyricProject.VIZ_NONE && p.vizOpacity > 0) {
            drawVisualizer(c, w, h, p, posMs, pulse, scale);
        }

        // 3) Optional header song title & artist
        Typeface tf = resolveTypeface(p);
        if (p.showHeaderTitle && (p.title != null && !p.title.trim().isEmpty())) {
            drawHeader(c, w, h, p, tf, scale);
        }

        // 4) Active lyric line (or stylized 3-2-1 countdown before first lyric!)
        int activeIdx = LrcHelper.findActiveIndex(p.lines, posMs);
        boolean drewCountdown = false;
        if (p.showCountdown && p.lines != null && !p.lines.isEmpty()) {
            long firstStart = p.lines.get(0).startMs;
            long remaining = firstStart - posMs;
            if (firstStart >= 1500L && remaining > 0L && remaining <= 3000L) {
                int num = (int) Math.ceil(remaining / 1000.0);
                float sub = 1f - ((remaining % 1000L) / 1000f);
                drawCountdownNumber(c, w, h, p, tf, String.valueOf(num), sub, scale);
                drewCountdown = true;
            }
        }

        if (!drewCountdown && activeIdx >= 0 && p.lines != null && activeIdx < p.lines.size()) {
            drawLyricsBlock(c, w, h, p, tf, activeIdx, posMs, scale);
        } else if (!drewCountdown && (p.lines == null || p.lines.isEmpty())) {
            // Subtle guidance inside editor preview when no lines exist yet
            drawStyledLineText(c, w, h, p, tf, "Escribe tu letra aquí", w * 0.5f, h * p.posY,
                    1f, 0.7f, 0f, p.textSize * scale, 0.5f, scale, false);
        }

        // 5) Optional numbers & overlays (timer + line number + progress bar)
        drawOverlays(c, w, h, p, tf, activeIdx, posMs, scale);
    }

    private void drawBackground(Canvas c, int w, int h, LyricProject p, float pulse) {
        if (p.bgMode == LyricProject.BG_IMAGE && p.bgImagePath != null && !p.bgImagePath.isEmpty()) {
            ensureBgBitmap(p.bgImagePath);
            if (cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) {
                drawCenterCrop(c, cachedBgBitmap, w, h);
                if (p.bgDimAlpha > 0) {
                    dimPaint.setColor(Color.argb(Math.min(240, p.bgDimAlpha),
                            Color.red(p.bgColor1), Color.green(p.bgColor1), Color.blue(p.bgColor1)));
                    c.drawRect(0, 0, w, h, dimPaint);
                }
            } else {
                bgPaint.setShader(null);
                bgPaint.setColor(p.bgColor1);
                c.drawRect(0, 0, w, h, bgPaint);
            }
        } else if (p.bgMode == LyricProject.BG_GRADIENT) {
            if (cachedBgShader == null || shW != w || shH != h
                    || shC1 != p.bgColor1 || shC2 != p.bgColor2 || shDir != p.bgGradientDir) {
                shW = w; shH = h; shC1 = p.bgColor1; shC2 = p.bgColor2; shDir = p.bgGradientDir;
                if (p.bgGradientDir == LyricProject.GRAD_HORIZONTAL) {
                    cachedBgShader = new LinearGradient(0, 0, w, 0, p.bgColor1, p.bgColor2, Shader.TileMode.CLAMP);
                } else if (p.bgGradientDir == LyricProject.GRAD_DIAGONAL) {
                    cachedBgShader = new LinearGradient(0, 0, w, h, p.bgColor1, p.bgColor2, Shader.TileMode.CLAMP);
                } else if (p.bgGradientDir == LyricProject.GRAD_RADIAL) {
                    float rad = Math.max(w, h) * 0.72f;
                    cachedBgShader = new RadialGradient(w * 0.5f, h * 0.45f, rad, p.bgColor2, p.bgColor1, Shader.TileMode.CLAMP);
                } else {
                    cachedBgShader = new LinearGradient(0, 0, 0, h, p.bgColor1, p.bgColor2, Shader.TileMode.CLAMP);
                }
            }
            bgPaint.setShader(cachedBgShader);
            c.drawRect(0, 0, w, h, bgPaint);
        } else {
            bgPaint.setShader(null);
            bgPaint.setColor(p.bgColor1);
            c.drawRect(0, 0, w, h, bgPaint);
        }

        // Subtle rhythmic glow vignette pulse when playing
        if (pulse > 0.02f) {
            int alpha = (int) (pulse * 42f);
            RadialGradient rg = new RadialGradient(
                    w * 0.5f, h * p.posY, Math.max(w, h) * 0.58f,
                    Color.argb(alpha, Color.red(p.highlightColor), Color.green(p.highlightColor), Color.blue(p.highlightColor)),
                    Color.TRANSPARENT, Shader.TileMode.CLAMP);
            dimPaint.setShader(rg);
            c.drawRect(0, 0, w, h, dimPaint);
            dimPaint.setShader(null);
        }
    }

    private void ensureBgBitmap(String path) {
        if (path.equals(cachedBgPath) && cachedBgBitmap != null && !cachedBgBitmap.isRecycled()) return;
        if (cachedBgBitmap != null) {
            cachedBgBitmap.recycle();
            cachedBgBitmap = null;
        }
        cachedBgPath = path;
        try {
            File f = new File(path);
            if (!f.exists()) return;
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            int sample = 1;
            int maxDim = 1440;
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2;
            }
            BitmapFactory.Options opts = new BitmapFactory.Options();
            opts.inSampleSize = sample;
            opts.inPreferredConfig = Bitmap.Config.ARGB_8888;
            cachedBgBitmap = BitmapFactory.decodeFile(path, opts);
        } catch (Exception e) {
            cachedBgBitmap = null;
        }
    }

    private void drawCenterCrop(Canvas c, Bitmap bmp, int w, int h) {
        float bw = bmp.getWidth();
        float bh = bmp.getHeight();
        float scale = Math.max(w / bw, h / bh);
        float dw = bw * scale;
        float dh = bh * scale;
        float left = (w - dw) * 0.5f;
        float top = (h - dh) * 0.5f;
        sharedRect.set(left, top, left + dw, top + dh);
        c.drawBitmap(bmp, null, sharedRect, bgPaint);
    }

    private void drawVisualizer(Canvas c, int w, int h, LyricProject p, long posMs, float pulse, float scale) {
        double t = posMs / 1000.0;
        int col = Color.argb(p.vizOpacity, Color.red(p.vizColor), Color.green(p.vizColor), Color.blue(p.vizColor));
        vizPaint.setColor(col);
        vizPaint.setStyle(Paint.Style.FILL);
        float baseEnergy = 0.35f + pulse * 0.65f;

        if (p.vizMode == LyricProject.VIZ_BARS) {
            int bars = 28;
            float totalW = w * 0.84f;
            float startX = (w - totalW) * 0.5f;
            float gap = totalW / bars;
            float barW = Math.max(2f * scale, gap * 0.56f);
            float baseY = h * 0.84f;
            float maxBarH = h * 0.11f;
            for (int i = 0; i < bars; i++) {
                double n = (i - bars * 0.5) / (bars * 0.5);
                double env = 1.0 - Math.min(1.0, Math.abs(n) * 0.62);
                double wave = 0.5 + 0.5 * Math.sin(t * 5.2 + i * 0.75) * Math.cos(t * 2.9 - i * 0.35);
                float bh = (float) (Math.max(0.08, wave * env) * maxBarH * baseEnergy);
                float x = startX + i * gap + (gap - barW) * 0.5f;
                sharedRect.set(x, baseY - bh, x + barW, baseY + 4f * scale);
                c.drawRoundRect(sharedRect, barW * 0.5f, barW * 0.5f, vizPaint);
            }
        } else if (p.vizMode == LyricProject.VIZ_WAVE) {
            vizPaint.setStyle(Paint.Style.STROKE);
            vizPaint.setStrokeWidth(4f * scale);
            vizPaint.setStrokeCap(Paint.Cap.ROUND);
            sharedPath.reset();
            float baseY = h * 0.82f;
            float amp = h * 0.045f * baseEnergy;
            int steps = 64;
            for (int i = 0; i <= steps; i++) {
                float u = i / (float) steps;
                float x = w * (0.06f + u * 0.88f);
                double env = Math.sin(u * Math.PI);
                float y = baseY + (float) (Math.sin(u * 14.0 + t * 5.5) * Math.cos(u * 5.0 - t * 2.2) * amp * env);
                if (i == 0) sharedPath.moveTo(x, y);
                else sharedPath.lineTo(x, y);
            }
            c.drawPath(sharedPath, vizPaint);
        } else if (p.vizMode == LyricProject.VIZ_CIRCLE) {
            vizPaint.setStyle(Paint.Style.STROKE);
            vizPaint.setStrokeWidth(4f * scale);
            vizPaint.setStrokeCap(Paint.Cap.ROUND);
            float cx = w * 0.5f;
            float cy = h * p.posY;
            float rad = Math.min(w, h) * 0.30f;
            int rays = 40;
            for (int i = 0; i < rays; i++) {
                double ang = (Math.PI * 2.0 * i) / rays - Math.PI * 0.5;
                double wave = 0.35 + 0.65 * Math.abs(Math.sin(t * 4.5 + i * 0.55));
                float len = (float) (wave * 34f * scale * baseEnergy);
                float x1 = cx + (float) Math.cos(ang) * rad;
                float y1 = cy + (float) Math.sin(ang) * rad;
                float x2 = cx + (float) Math.cos(ang) * (rad + len);
                float y2 = cy + (float) Math.sin(ang) * (rad + len);
                c.drawLine(x1, y1, x2, y2, vizPaint);
            }
        }
    }

    private void drawHeader(Canvas c, int w, int h, LyricProject p, Typeface tf, float scale) {
        metaPaint.setTypeface(tf);
        metaPaint.setLetterSpacing(Math.max(0f, p.letterSpacing));
        metaPaint.setTextAlign(Paint.Align.CENTER);
        metaPaint.setTextSize(26f * scale);
        metaPaint.setColor(Color.argb(215, Color.red(p.textColor), Color.green(p.textColor), Color.blue(p.textColor)));
        float topY = h * 0.085f;
        String title = p.title.trim();
        if (title.length() > 36) title = title.substring(0, 35) + "…";
        c.drawText(title, w * 0.5f, topY, metaPaint);

        if (p.artist != null && !p.artist.trim().isEmpty()) {
            metaPaint.setTextSize(19f * scale);
            metaPaint.setColor(Color.argb(150, Color.red(p.textColor), Color.green(p.textColor), Color.blue(p.textColor)));
            String art = p.artist.trim();
            if (art.length() > 40) art = art.substring(0, 39) + "…";
            c.drawText(art, w * 0.5f, topY + 28f * scale, metaPaint);
        }
    }

    private void drawCountdownNumber(Canvas c, int w, int h, LyricProject p, Typeface tf,
                                     String numText, float subProgress, float scale) {
        float popScale = 1.35f - subProgress * 0.35f;
        float alpha = Math.max(0.1f, Math.min(1f, 1.15f - subProgress * 0.7f));
        float sizePx = Math.max(48f, p.textSize * 2.1f * p.numberScale) * scale;
        int origTextColor = p.textColor;
        p.textColor = p.numberColor;
        drawStyledLineText(c, w, h, p, tf, numText, w * 0.5f, h * p.posY,
                popScale, alpha, 0f, sizePx, 1f, scale, false);
        p.textColor = origTextColor;
    }

    private void drawLyricsBlock(Canvas c, int w, int h, LyricProject p, Typeface tf,
                                 int activeIdx, long posMs, float scale) {
        LyricLine cur = p.lines.get(activeIdx);
        long lineDur = Math.max(300L, cur.endMs - cur.startMs);
        long elapsed = Math.max(0L, posMs - cur.startMs);
        float progress = Math.max(0f, Math.min(1f, elapsed / (float) lineDur));
        float enterDur = Math.min(380f, lineDur * 0.35f);
        float enterT = Math.max(0f, Math.min(1f, elapsed / Math.max(1f, enterDur)));
        float exitStart = Math.max(0f, lineDur - 220f);
        float exitT = elapsed > exitStart ? Math.max(0f, Math.min(1f, (lineDur - elapsed) / 220f)) : 1f;

        float textPx = p.textSize * scale;
        float maxW = w * 0.84f;
        String displayCur = LrcHelper.applyCase(cur.text, p.textCase);

        // Compute animation transforms
        float animScale = 1f;
        float animAlpha = 1f;
        float animOffsetY = 0f;
        boolean typewriter = false;
        boolean karaoke = false;

        switch (p.animationMode) {
            case LyricProject.ANIM_FADE:
                animAlpha = easeOut(enterT) * exitT;
                break;
            case LyricProject.ANIM_SLIDE_UP:
                animAlpha = easeOut(enterT) * exitT;
                animOffsetY = (1f - easeOut(enterT)) * (56f * scale);
                break;
            case LyricProject.ANIM_ZOOM:
                animScale = 0.68f + 0.32f * easeOut(enterT);
                animAlpha = easeOut(enterT) * exitT;
                break;
            case LyricProject.ANIM_BOUNCE:
                animScale = 0.55f + 0.45f * easeOutBack(enterT);
                animAlpha = Math.min(1f, enterT * 2.2f) * exitT;
                break;
            case LyricProject.ANIM_TYPEWRITER:
                typewriter = true;
                animAlpha = exitT;
                break;
            case LyricProject.ANIM_KARAOKE:
                karaoke = true;
                animAlpha = Math.min(1f, 0.35f + enterT * 0.65f);
                animOffsetY = (1f - easeOut(enterT)) * (16f * scale);
                break;
            default:
                break;
        }

        if (typewriter) {
            float revealP = Math.min(1f, progress * 1.35f);
            int count = Math.max(1, Math.round(displayCur.length() * revealP));
            displayCur = displayCur.substring(0, Math.min(displayCur.length(), count));
        }

        // Measure wrapped active lines
        configureBaseTextPaint(textPaint, tf, p, textPx);
        List<String> wrapped = wrapText(displayCur, textPaint, maxW);
        float lineH = textPx * p.lineSpacing;
        float blockH = wrapped.size() * lineH;
        float centerX = p.textAlign == LyricProject.ALIGN_LEFT ? w * 0.08f
                : p.textAlign == LyricProject.ALIGN_RIGHT ? w * 0.92f : w * 0.5f;
        float baseCenterY = h * p.posY + animOffsetY;

        // Draw optional previous / next lines (dimmed)
        if (p.showPrevNext && p.prevNextAlpha > 0) {
            float smallPx = Math.max(18f * scale, textPx * 0.58f);
            float dimA = p.prevNextAlpha / 255f;
            if (activeIdx > 0) {
                String prevText = LrcHelper.applyCase(p.lines.get(activeIdx - 1).text, p.textCase);
                drawSimpleDimLine(c, w, p, tf, prevText, centerX, baseCenterY - blockH * 0.5f - lineH * 0.72f,
                        smallPx, maxW, dimA * 0.85f);
            }
            if (activeIdx < p.lines.size() - 1) {
                String nextText = LrcHelper.applyCase(p.lines.get(activeIdx + 1).text, p.textCase);
                drawSimpleDimLine(c, w, p, tf, nextText, centerX, baseCenterY + blockH * 0.5f + lineH * 0.78f,
                        smallPx, maxW, dimA);
            }
        }

        // Draw box/pill behind full multi-line block once
        if (p.textEffect == LyricProject.EFFECT_PILL || p.textEffect == LyricProject.EFFECT_FRAME) {
            float widest = 0f;
            for (String s : wrapped) {
                widest = Math.max(widest, textPaint.measureText(s));
            }
            float padX = 28f * scale;
            float padY = 18f * scale;
            float boxL = centerX - widest * 0.5f - padX;
            if (p.textAlign == LyricProject.ALIGN_LEFT) boxL = centerX - padX;
            else if (p.textAlign == LyricProject.ALIGN_RIGHT) boxL = centerX - widest - padX;
            float boxT = baseCenterY - blockH * 0.5f - padY;
            sharedRect.set(boxL, boxT, boxL + widest + padX * 2f, boxT + blockH + padY * 2f);
            int ba = Math.round(p.boxAlpha * animAlpha);
            boxPaint.setStyle(Paint.Style.FILL);
            boxPaint.setColor(Color.argb(ba, Color.red(p.boxColor), Color.green(p.boxColor), Color.blue(p.boxColor)));
            float radius = p.textEffect == LyricProject.EFFECT_PILL ? 26f * scale : 10f * scale;
            c.drawRoundRect(sharedRect, radius, radius, boxPaint);
            if (p.textEffect == LyricProject.EFFECT_FRAME) {
                borderPaint.setStyle(Paint.Style.STROKE);
                borderPaint.setStrokeWidth(Math.max(2f, p.strokeWidth * 0.65f) * scale);
                borderPaint.setColor(applyAlpha(p.highlightColor, animAlpha));
                c.drawRoundRect(sharedRect, radius, radius, borderPaint);
                sharedRect.inset(8f * scale, 8f * scale);
                borderPaint.setStrokeWidth(Math.max(1.5f, p.strokeWidth * 0.35f) * scale);
                borderPaint.setColor(applyAlpha(p.textColor, animAlpha * 0.7f));
                c.drawRoundRect(sharedRect, Math.max(2f, radius - 4f * scale), Math.max(2f, radius - 4f * scale), borderPaint);
            }
        }

        // Compute karaoke per-line progress
        int totalChars = 0;
        for (String s : wrapped) totalChars += Math.max(1, s.length());
        int charsBefore = 0;

        float startY = baseCenterY - (blockH * 0.5f) + (lineH * 0.5f);
        for (int i = 0; i < wrapped.size(); i++) {
            String lineStr = wrapped.get(i);
            float ly = startY + i * lineH;
            int lineLen = Math.max(1, lineStr.length());
            float kStart = charsBefore / (float) totalChars;
            float kEnd = (charsBefore + lineLen) / (float) totalChars;
            float lineKaraokeP = karaoke ? Math.max(0f, Math.min(1f, (progress - kStart) / Math.max(0.01f, kEnd - kStart))) : 0f;
            charsBefore += lineLen;

            drawStyledLineText(c, w, h, p, tf, lineStr, centerX, ly,
                    animScale, animAlpha, 0f, textPx, lineKaraokeP, scale, karaoke);
        }
    }

    private void drawSimpleDimLine(Canvas c, int w, LyricProject p, Typeface tf,
                                   String text, float x, float y, float sizePx, float maxW, float alpha) {
        if (text == null || text.isEmpty() || alpha <= 0.01f) return;
        configureBaseTextPaint(metaPaint, tf, p, sizePx);
        metaPaint.setColor(applyAlpha(p.textColor, alpha));
        String shown = text;
        if (metaPaint.measureText(shown) > maxW) {
            int fit = metaPaint.breakText(shown, true, maxW - metaPaint.measureText("…"), null);
            if (fit > 1) shown = shown.substring(0, fit).trim() + "…";
        }
        c.drawText(shown, x, y + getBaselineOffset(metaPaint), metaPaint);
    }

    /**
     * Draws a single line of text (letters OR numbers!) with full effect, shape/warp, and karaoke support.
     */
    private void drawStyledLineText(Canvas c, int w, int h, LyricProject p, Typeface tf,
                                    String text, float cx, float cy,
                                    float animScale, float alpha, float rotationDeg,
                                    float textPx, float karaokeProgress, float scale, boolean useKaraoke) {
        if (text == null || text.isEmpty() || alpha <= 0.01f) return;

        c.save();
        c.translate(cx, cy);
        if (Math.abs(animScale - 1f) > 0.002f) c.scale(animScale, animScale);
        if (Math.abs(rotationDeg) > 0.01f) c.rotate(rotationDeg);
        if (p.textShape == LyricProject.SHAPE_TILT) {
            float deg = -10f * (0.4f + p.shapeStrength * 1.1f);
            c.rotate(deg);
            c.skew(-0.16f * p.shapeStrength, 0f);
        }

        configureBaseTextPaint(textPaint, tf, p, textPx);
        configureBaseTextPaint(strokePaint, tf, p, textPx);
        float baseline = getBaselineOffset(textPaint);
        float width = textPaint.measureText(text);
        float sw = Math.max(1f, p.strokeWidth * scale);
        float sr = Math.max(1f, p.shadowRadius * scale);

        boolean curved = (p.textShape == LyricProject.SHAPE_ARC_UP
                || p.textShape == LyricProject.SHAPE_ARC_DOWN
                || p.textShape == LyricProject.SHAPE_WAVE
                || p.textShape == LyricProject.SHAPE_CIRCLE);

        Path warpPath = null;
        if (curved) {
            warpPath = buildShapePath(p.textShape, p.shapeStrength, width, textPx, scale);
        }

        // Effect layers behind main fill
        if (p.textEffect == LyricProject.EFFECT_SHADOW_3D) {
            int depth = Math.max(2, Math.round(sr * 0.45f));
            textPaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(applyAlpha(p.shadowColor, alpha * 0.85f));
            for (int d = depth; d >= 1; d--) {
                float off = d * 1.4f * scale;
                drawTextAt(c, text, warpPath, off, baseline + off, textPaint);
            }
        } else if (p.textEffect == LyricProject.EFFECT_RETRO) {
            float off = Math.max(3f, sw * 0.9f);
            textPaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(applyAlpha(p.strokeColor, alpha * 0.82f));
            drawTextAt(c, text, warpPath, -off, baseline - off * 0.3f, textPaint);
            textPaint.setColor(applyAlpha(p.shadowColor, alpha * 0.82f));
            drawTextAt(c, text, warpPath, off, baseline + off * 0.3f, textPaint);
        } else if (p.textEffect == LyricProject.EFFECT_NEON) {
            glowPaint.set(textPaint);
            glowPaint.setStyle(Paint.Style.FILL_AND_STROKE);
            glowPaint.setStrokeWidth(sw * 1.2f);
            glowPaint.setColor(applyAlpha(p.shadowColor, alpha * 0.92f));
            glowPaint.setMaskFilter(new BlurMaskFilter(sr * 1.15f, BlurMaskFilter.Blur.NORMAL));
            drawTextAt(c, text, warpPath, 0f, baseline, glowPaint);
            glowPaint.setStrokeWidth(sw * 0.5f);
            glowPaint.setColor(applyAlpha(p.highlightColor, alpha * 0.72f));
            glowPaint.setMaskFilter(new BlurMaskFilter(sr * 0.5f, BlurMaskFilter.Blur.NORMAL));
            drawTextAt(c, text, warpPath, 0f, baseline, glowPaint);
            glowPaint.setMaskFilter(null);
        }

        if (p.textEffect == LyricProject.EFFECT_OUTLINE || p.textEffect == LyricProject.EFFECT_RETRO) {
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeJoin(Paint.Join.ROUND);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeWidth(sw * 1.6f);
            strokePaint.setColor(applyAlpha(p.strokeColor, alpha));
            drawTextAt(c, text, warpPath, 0f, baseline, strokePaint);
        }

        // Main fill (with subtle crisp readability shadow for EFFECT_CLEAN)
        textPaint.setStyle(Paint.Style.FILL);
        if (p.textEffect == LyricProject.EFFECT_CLEAN) {
            int shCol = UiKit.isColorDark(p.textColor)
                    ? Color.argb(Math.round(70 * alpha), 255, 255, 255)
                    : Color.argb(Math.round(115 * alpha), 0, 0, 0);
            textPaint.setColor(shCol);
            drawTextAt(c, text, warpPath, 0f, baseline + 2.5f * scale, textPaint);
        }
        textPaint.setColor(applyAlpha(p.textColor, alpha));
        drawTextAt(c, text, warpPath, 0f, baseline, textPaint);

        // Karaoke progressive highlight sweep
        if (useKaraoke && karaokeProgress > 0.01f && !curved) {
            float left = p.textAlign == LyricProject.ALIGN_LEFT ? 0f
                    : p.textAlign == LyricProject.ALIGN_RIGHT ? -width : -width * 0.5f;
            float clipRight = left + width * karaokeProgress;
            c.save();
            c.clipRect(left - 4f, -textPx * 1.4f, clipRight, textPx * 1.4f);
            textPaint.setColor(applyAlpha(p.highlightColor, alpha));
            drawTextAt(c, text, null, 0f, baseline, textPaint);
            c.restore();
        } else if (useKaraoke && karaokeProgress > 0.01f && curved) {
            // For curved paths, tint characters progressively
            int litCount = Math.max(1, Math.round(text.length() * karaokeProgress));
            String prefix = text.substring(0, Math.min(text.length(), litCount));
            textPaint.setColor(applyAlpha(p.highlightColor, alpha));
            drawTextAt(c, prefix, warpPath, 0f, baseline, textPaint);
        }

        c.restore();
    }

    private void drawTextAt(Canvas c, String text, Path path, float dx, float dy, Paint paint) {
        if (path != null) {
            c.save();
            c.translate(dx, dy);
            Paint.Align prev = paint.getTextAlign();
            paint.setTextAlign(Paint.Align.CENTER);
            c.drawTextOnPath(text, path, 0f, 0f, paint);
            paint.setTextAlign(prev);
            c.restore();
        } else {
            c.drawText(text, dx, dy, paint);
        }
    }

    private Path buildShapePath(int shape, float strength, float textWidth, float textPx, float scale) {
        Path path = new Path();
        float safeW = Math.max(textPx * 2.5f, textWidth * 1.08f);
        float half = safeW * 0.5f;

        if (shape == LyricProject.SHAPE_ARC_UP || shape == LyricProject.SHAPE_ARC_DOWN) {
            float curve = Math.max(16f * scale, textPx * (0.4f + strength * 1.65f));
            float dir = shape == LyricProject.SHAPE_ARC_UP ? -1f : 1f;
            path.moveTo(-half, -dir * curve * 0.25f);
            path.quadTo(0f, dir * curve * 1.25f, half, -dir * curve * 0.25f);
        } else if (shape == LyricProject.SHAPE_WAVE) {
            float amp = textPx * (0.18f + strength * 0.45f);
            int steps = 28;
            for (int i = 0; i <= steps; i++) {
                float u = i / (float) steps;
                float x = -half + u * safeW;
                float y = (float) Math.sin(u * Math.PI * 2.0) * amp;
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
        } else if (shape == LyricProject.SHAPE_CIRCLE) {
            float radius = Math.max(textPx * 1.6f, safeW / (float) (Math.PI * 1.35));
            RectF oval = new RectF(-radius, -radius, radius, radius);
            path.addArc(oval, -210f, 300f);
        }
        return path;
    }

    private void drawOverlays(Canvas c, int w, int h, LyricProject p, Typeface tf,
                              int activeIdx, long posMs, float scale) {
        long end = p.getEffectiveTrimEnd();
        long start = p.trimStartMs;
        float songSpan = Math.max(1f, end - start);
        float songProg = Math.max(0f, Math.min(1f, (posMs - start) / songSpan));

        // Progress bar at bottom
        if (p.showProgressBar) {
            float barW = w * 0.84f;
            float barH = 6f * scale;
            float bx = (w - barW) * 0.5f;
            float by = h * 0.905f;
            boxPaint.setStyle(Paint.Style.FILL);
            boxPaint.setColor(Color.argb(70, 255, 255, 255));
            sharedRect.set(bx, by, bx + barW, by + barH);
            c.drawRoundRect(sharedRect, barH * 0.5f, barH * 0.5f, boxPaint);
            boxPaint.setColor(p.numberColor);
            sharedRect.set(bx, by, bx + barW * songProg, by + barH);
            c.drawRoundRect(sharedRect, barH * 0.5f, barH * 0.5f, boxPaint);
        }

        // Stylized numbers: timer + optional line number (inherit chosen font, color, size, shape!)
        float numPx = Math.max(18f * scale, 26f * p.numberScale * scale);
        metaPaint.setTypeface(tf);
        metaPaint.setTextSize(numPx);
        metaPaint.setLetterSpacing(Math.max(0f, p.letterSpacing));
        metaPaint.setColor(p.numberColor);

        if (p.showTimer) {
            String timer = LrcHelper.formatTimeShort(posMs) + " / " + LrcHelper.formatTimeShort(end);
            metaPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText(timer, w * 0.08f, h * 0.945f, metaPaint);
        }

        if (p.showLineNumber && activeIdx >= 0 && p.lines != null && !p.lines.isEmpty()) {
            String numBadge = String.format(java.util.Locale.US, "#%02d / %02d", activeIdx + 1, p.lines.size());
            metaPaint.setTextAlign(Paint.Align.RIGHT);
            c.drawText(numBadge, w * 0.92f, h * 0.945f, metaPaint);
        }
    }

    private void configureBaseTextPaint(TextPaint tp, Typeface tf, LyricProject p, float textPx) {
        tp.setTypeface(tf);
        tp.setTextSize(textPx);
        tp.setLetterSpacing(p.letterSpacing);
        tp.setMaskFilter(null);
        tp.setShadowLayer(0f, 0f, 0f, 0);
        if (p.textAlign == LyricProject.ALIGN_LEFT) tp.setTextAlign(Paint.Align.LEFT);
        else if (p.textAlign == LyricProject.ALIGN_RIGHT) tp.setTextAlign(Paint.Align.RIGHT);
        else tp.setTextAlign(Paint.Align.CENTER);
    }

    private float getBaselineOffset(Paint p) {
        Paint.FontMetrics fm = p.getFontMetrics();
        return -(fm.ascent + fm.descent) * 0.5f;
    }

    private List<String> wrapText(String text, TextPaint tp, float maxWidth) {
        List<String> out = new ArrayList<String>();
        if (text == null || text.isEmpty()) return out;
        String[] paragraphs = text.split("\n");
        for (String para : paragraphs) {
            String trimmed = para.trim();
            if (trimmed.isEmpty()) continue;
            float fullW = tp.measureText(trimmed);
            if (fullW <= maxWidth) {
                out.add(trimmed);
                continue;
            }
            String[] words = trimmed.split("\\s+");
            if (words.length >= 2 && fullW <= maxWidth * 1.92f) {
                // Balanced 2-line split so we never leave an ugly orphan word on line 2!
                int bestSplit = 1;
                float bestDiff = Float.MAX_VALUE;
                for (int i = 1; i < words.length; i++) {
                    String a = joinWords(words, 0, i);
                    String b = joinWords(words, i, words.length);
                    float wa = tp.measureText(a);
                    float wb = tp.measureText(b);
                    if (wa <= maxWidth && wb <= maxWidth) {
                        float diff = Math.abs(wa - wb);
                        if (diff < bestDiff) {
                            bestDiff = diff;
                            bestSplit = i;
                        }
                    }
                }
                if (bestDiff < Float.MAX_VALUE) {
                    out.add(joinWords(words, 0, bestSplit));
                    out.add(joinWords(words, bestSplit, words.length));
                    continue;
                }
            }
            StringBuilder cur = new StringBuilder();
            for (String word : words) {
                String test = cur.length() == 0 ? word : cur + " " + word;
                if (tp.measureText(test) <= maxWidth) {
                    cur.setLength(0);
                    cur.append(test);
                } else {
                    if (cur.length() > 0) out.add(cur.toString());
                    cur.setLength(0);
                    cur.append(word);
                }
            }
            if (cur.length() > 0) out.add(cur.toString());
        }
        return out;
    }

    private String joinWords(String[] words, int from, int to) {
        StringBuilder sb = new StringBuilder();
        for (int i = from; i < to; i++) {
            if (i > from) sb.append(' ');
            sb.append(words[i]);
        }
        return sb.toString();
    }

    private int applyAlpha(int color, float factor) {
        int a = Math.max(0, Math.min(255, Math.round(Color.alpha(color) * factor)));
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color));
    }

    private float easeOut(float t) {
        float u = 1f - t;
        return 1f - u * u * u;
    }

    private float easeOutBack(float t) {
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        return 1f + c3 * (float) Math.pow(t - 1f, 3) + c1 * (float) Math.pow(t - 1f, 2);
    }
}
