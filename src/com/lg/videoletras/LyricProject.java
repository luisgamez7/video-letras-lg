package com.lg.videoletras;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class LyricProject {
    // Background modes
    public static final int BG_SOLID = 0;
    public static final int BG_GRADIENT = 1;
    public static final int BG_IMAGE = 2;

    // Gradient directions
    public static final int GRAD_VERTICAL = 0;
    public static final int GRAD_HORIZONTAL = 1;
    public static final int GRAD_DIAGONAL = 2;
    public static final int GRAD_RADIAL = 3;

    // Visualizer modes
    public static final int VIZ_NONE = 0;
    public static final int VIZ_BARS = 1;
    public static final int VIZ_WAVE = 2;
    public static final int VIZ_CIRCLE = 3;

    // Text case modes
    public static final int CASE_ORIGINAL = 0;
    public static final int CASE_UPPER = 1;
    public static final int CASE_LOWER = 2;
    public static final int CASE_TITLE = 3;

    // Text align
    public static final int ALIGN_LEFT = 0;
    public static final int ALIGN_CENTER = 1;
    public static final int ALIGN_RIGHT = 2;

    // Text shapes (for BOTH letters and numbers!)
    public static final int SHAPE_STRAIGHT = 0;
    public static final int SHAPE_ARC_UP = 1;
    public static final int SHAPE_ARC_DOWN = 2;
    public static final int SHAPE_WAVE = 3;
    public static final int SHAPE_TILT = 4;
    public static final int SHAPE_CIRCLE = 5;

    // Text visual effects
    public static final int EFFECT_CLEAN = 0;
    public static final int EFFECT_OUTLINE = 1;
    public static final int EFFECT_SHADOW_3D = 2;
    public static final int EFFECT_NEON = 3;
    public static final int EFFECT_RETRO = 4;
    public static final int EFFECT_PILL = 5;
    public static final int EFFECT_FRAME = 6;

    // Lyric transition animations
    public static final int ANIM_CUT = 0;
    public static final int ANIM_FADE = 1;
    public static final int ANIM_SLIDE_UP = 2;
    public static final int ANIM_ZOOM = 3;
    public static final int ANIM_BOUNCE = 4;
    public static final int ANIM_TYPEWRITER = 5;
    public static final int ANIM_KARAOKE = 6;

    public static final String[] FONT_LABELS = {
            "Moderna",
            "Fuerte / Impacto",
            "Condensada",
            "Fina / Light",
            "Elegante Serif",
            "Editorial",
            "Máquina Mono",
            "Cursiva / Firma",
            "Casual",
            "Display",
            "Sans Media",
            "Serif Mono"
    };

    public static final String[] SHAPE_LABELS = {
            "Recto", "Arco ↑", "Arco ↓", "Onda", "Inclinado", "Círculo"
    };

    public static final String[] EFFECT_LABELS = {
            "Limpio", "Borde", "3D", "Neón", "Retro", "Pastilla", "Marco"
    };

    public static final String[] ANIM_LABELS = {
            "Corte", "Fundido", "Subir", "Zoom", "Rebote", "Escribir", "Karaoke"
    };

    public static final String[] PRESET_NAMES = {
            "Neón Cyber",
            "Minimal Negro",
            "Oro Gala",
            "Fuego Urbano",
            "Pastel Pop",
            "Retro VHS",
            "Océano",
            "Esmeralda",
            "Atardecer",
            "Papel Blanco"
    };

    // Identity & media
    public String id;
    public String title;
    public String artist;
    public String audioPath;
    public long durationMs;
    public long trimStartMs;
    public long trimEndMs;
    public long createdAt;
    public long updatedAt;

    // Video output format
    public String aspectRatio; // "9:16", "16:9", "1:1"
    public boolean fullHd;     // false = 720p (rápido), true = 1080p
    public int fps;            // 24 or 30

    // Screen / background
    public int bgMode;
    public int bgColor1;
    public int bgColor2;
    public int bgGradientDir;
    public String bgImagePath;
    public int bgDimAlpha;
    public boolean bgPulse;

    // Audio wave / equalizer
    public int vizMode;
    public int vizColor;
    public int vizOpacity;

    // Colors for letters & accents
    public int textColor;
    public int highlightColor;
    public int strokeColor;
    public int shadowColor;
    public int boxColor;
    public int boxAlpha;

    // Typography, shape, style & size
    public int fontId;          // 0..11 or -1 custom
    public String customFontPath;
    public float textSize;      // 14..140 (normalized to 720px short side)
    public boolean bold;
    public boolean italic;
    public int textCase;
    public float letterSpacing; // -0.05..0.40
    public float lineSpacing;   // 0.85..2.0
    public int textAlign;
    public float posY;          // 0.12..0.88
    public int textShape;
    public float shapeStrength; // 0.15..1.0
    public int textEffect;
    public float strokeWidth;   // 1..22
    public float shadowRadius;  // 1..32
    public int animationMode;
    public boolean showPrevNext;
    public int prevNextAlpha;

    // Numbers & extra overlays (customizable in style/shape/color/size!)
    public boolean showTimer;
    public boolean showLineNumber;
    public boolean showCountdown;
    public boolean showProgressBar;
    public boolean showHeaderTitle;
    public float numberScale;   // 0.45..1.8
    public int numberColor;

    public List<LyricLine> lines;
    public boolean lyricsSynced;

    public LyricProject() {
        long now = System.currentTimeMillis();
        this.id = UUID.randomUUID().toString().substring(0, 8);
        this.title = "Mi Video Lyric";
        this.artist = "Artista";
        this.audioPath = "";
        this.durationMs = 30_000L;
        this.trimStartMs = 0L;
        this.trimEndMs = 0L; // 0 = full song
        this.createdAt = now;
        this.updatedAt = now;

        this.aspectRatio = "9:16";
        this.fullHd = false;
        this.fps = 30;

        this.bgMode = BG_GRADIENT;
        this.bgColor1 = 0xFF0A0A14;
        this.bgColor2 = 0xFF1F1638;
        this.bgGradientDir = GRAD_VERTICAL;
        this.bgImagePath = "";
        this.bgDimAlpha = 110;
        this.bgPulse = false;

        this.vizMode = VIZ_NONE;
        this.vizColor = 0xFF00E5FF;
        this.vizOpacity = 160;

        this.textColor = 0xFFFFFFFF;
        this.highlightColor = 0xFF00E5FF;
        this.strokeColor = 0xFF000000;
        this.shadowColor = 0xFF000000;
        this.boxColor = 0xFF000000;
        this.boxAlpha = 150;

        this.fontId = 10; // Sans Media: clean, crisp, readable on every phone!
        this.customFontPath = "";
        this.textSize = 46f;
        this.bold = true;
        this.italic = false;
        this.textCase = CASE_ORIGINAL;
        this.letterSpacing = 0.01f;
        this.lineSpacing = 1.32f;
        this.textAlign = ALIGN_CENTER;
        this.posY = 0.50f;
        this.textShape = SHAPE_STRAIGHT;
        this.shapeStrength = 0.55f;
        this.textEffect = EFFECT_CLEAN;
        this.strokeWidth = 5f;
        this.shadowRadius = 12f;
        this.animationMode = ANIM_FADE;
        this.showPrevNext = false;
        this.prevNextAlpha = 95;

        this.showTimer = false;
        this.showLineNumber = false;
        this.showCountdown = false;
        this.showProgressBar = false;
        this.showHeaderTitle = false;
        this.numberScale = 0.72f;
        this.numberColor = 0xFF00E5FF;

        this.lines = new ArrayList<LyricLine>();
        this.lyricsSynced = false;
    }

    /**
     * One-tap ultra-clean lyric video mode: ONLY screen color + crisp synced lyrics.
     */
    public void applyCleanMode() {
        this.showTimer = false;
        this.showLineNumber = false;
        this.showCountdown = false;
        this.showProgressBar = false;
        this.showHeaderTitle = false;
        this.showPrevNext = false;
        this.vizMode = VIZ_NONE;
        this.bgPulse = false;
        this.textShape = SHAPE_STRAIGHT;
        if (this.textEffect == EFFECT_NEON || this.textEffect == EFFECT_RETRO) {
            this.textEffect = EFFECT_CLEAN;
        }
    }

    public static LyricProject createStarterProject() {
        LyricProject p = new LyricProject();
        p.title = "Demo Video Letras LG";
        p.artist = "Toca MP3 para cargar tu canción";
        p.durationMs = 24_000L;
        p.lines.add(new LyricLine("Sube tu canción favorita en MP3", 2500L, 6500L));
        p.lines.add(new LyricLine("Cambia la pantalla a cualquier color", 6500L, 10500L));
        p.lines.add(new LyricLine("Letras y números en cualquier forma", 10500L, 15000L));
        p.lines.add(new LyricLine("Sincroniza al ritmo con un toque", 15000L, 19500L));
        p.lines.add(new LyricLine("¡Exporta tu video listo para compartir!", 19500L, 23500L));
        return p;
    }

    public long getEffectiveTrimEnd() {
        if (trimEndMs > trimStartMs + 500L && trimEndMs <= durationMs + 500L) {
            return Math.min(trimEndMs, durationMs);
        }
        return durationMs > 0 ? durationMs : 30_000L;
    }

    public int getExportWidth() {
        if ("16:9".equals(aspectRatio)) return fullHd ? 1920 : 1280;
        if ("1:1".equals(aspectRatio)) return fullHd ? 1080 : 720;
        return fullHd ? 1080 : 720;
    }

    public int getExportHeight() {
        if ("16:9".equals(aspectRatio)) return fullHd ? 1080 : 720;
        if ("1:1".equals(aspectRatio)) return fullHd ? 1080 : 720;
        return fullHd ? 1920 : 1280;
    }

    public void applyPreset(int idx) {
        switch (idx) {
            case 0: // Neón Cyber
                bgMode = BG_GRADIENT; bgColor1 = 0xFF0E0826; bgColor2 = 0xFF2B1055; bgGradientDir = GRAD_DIAGONAL;
                textColor = 0xFFFFFFFF; highlightColor = 0xFF00E5FF; strokeColor = 0xFF000000; shadowColor = 0xFF7C4DFF;
                vizColor = 0xFF00E5FF; numberColor = 0xFF00E5FF; textEffect = EFFECT_NEON; vizMode = VIZ_BARS;
                fontId = 1; bold = true; italic = false; textShape = SHAPE_STRAIGHT; animationMode = ANIM_KARAOKE;
                break;
            case 1: // Minimal Negro
                bgMode = BG_SOLID; bgColor1 = 0xFF0A0A0D; bgColor2 = 0xFF0A0A0D;
                textColor = 0xFFFFFFFF; highlightColor = 0xFFFFFFFF; strokeColor = 0xFF000000; shadowColor = 0xFF000000;
                vizColor = 0xFF888899; numberColor = 0xFF9EA4B8; textEffect = EFFECT_CLEAN; vizMode = VIZ_WAVE;
                fontId = 0; bold = true; italic = false; textShape = SHAPE_STRAIGHT; animationMode = ANIM_FADE;
                break;
            case 2: // Oro Gala
                bgMode = BG_GRADIENT; bgColor1 = 0xFF1A140B; bgColor2 = 0xFF3E2C12; bgGradientDir = GRAD_RADIAL;
                textColor = 0xFFFFE082; highlightColor = 0xFFFFB300; strokeColor = 0xFF261700; shadowColor = 0xFFFFA000;
                vizColor = 0xFFFFD54F; numberColor = 0xFFFFCA28; textEffect = EFFECT_SHADOW_3D; vizMode = VIZ_CIRCLE;
                fontId = 4; bold = true; italic = false; textShape = SHAPE_ARC_UP; animationMode = ANIM_ZOOM;
                break;
            case 3: // Fuego Urbano
                bgMode = BG_GRADIENT; bgColor1 = 0xFF200406; bgColor2 = 0xFFD53F0B; bgGradientDir = GRAD_VERTICAL;
                textColor = 0xFFFFFFFF; highlightColor = 0xFFFFEA00; strokeColor = 0xFF1A0000; shadowColor = 0xFFFF3D00;
                vizColor = 0xFFFFD600; numberColor = 0xFFFFAB00; textEffect = EFFECT_OUTLINE; vizMode = VIZ_BARS;
                fontId = 1; bold = true; italic = true; textShape = SHAPE_TILT; animationMode = ANIM_BOUNCE;
                break;
            case 4: // Pastel Pop
                bgMode = BG_GRADIENT; bgColor1 = 0xFFFFB6D9; bgColor2 = 0xFF9BD4FF; bgGradientDir = GRAD_DIAGONAL;
                textColor = 0xFF231942; highlightColor = 0xFFFF006E; strokeColor = 0xFFFFFFFF; shadowColor = 0xFFFFFFFF;
                boxColor = 0xFFFFFFFF; boxAlpha = 185; vizColor = 0xFFFF006E; numberColor = 0xFF5E548E;
                textEffect = EFFECT_PILL; vizMode = VIZ_WAVE; fontId = 8; bold = true; italic = false;
                textShape = SHAPE_STRAIGHT; animationMode = ANIM_SLIDE_UP;
                break;
            case 5: // Retro VHS
                bgMode = BG_GRADIENT; bgColor1 = 0xFF110022; bgColor2 = 0xFF003344; bgGradientDir = GRAD_VERTICAL;
                textColor = 0xFFFFF59D; highlightColor = 0xFFFF4081; strokeColor = 0xFF00E5FF; shadowColor = 0xFFFF007F;
                vizColor = 0xFFFF4081; numberColor = 0xFF00E5FF; textEffect = EFFECT_RETRO; vizMode = VIZ_BARS;
                fontId = 6; bold = true; italic = false; textShape = SHAPE_WAVE; animationMode = ANIM_TYPEWRITER;
                break;
            case 6: // Océano
                bgMode = BG_GRADIENT; bgColor1 = 0xFF001220; bgColor2 = 0xFF006D77; bgGradientDir = GRAD_VERTICAL;
                textColor = 0xFFE0FBFC; highlightColor = 0xFF80FFDB; strokeColor = 0xFF001220; shadowColor = 0xFF48CAE4;
                vizColor = 0xFF80FFDB; numberColor = 0xFF90E0EF; textEffect = EFFECT_NEON; vizMode = VIZ_WAVE;
                fontId = 3; bold = false; italic = false; textShape = SHAPE_STRAIGHT; animationMode = ANIM_FADE;
                break;
            case 7: // Esmeralda
                bgMode = BG_GRADIENT; bgColor1 = 0xFF062016; bgColor2 = 0xFF0F5132; bgGradientDir = GRAD_DIAGONAL;
                textColor = 0xFFFFFFFF; highlightColor = 0xFF69F0AE; strokeColor = 0xFF03140D; shadowColor = 0xFF00E676;
                boxColor = 0xFF000000; boxAlpha = 135; vizColor = 0xFF69F0AE; numberColor = 0xFF69F0AE;
                textEffect = EFFECT_FRAME; vizMode = VIZ_BARS; fontId = 2; bold = true; italic = false;
                textShape = SHAPE_STRAIGHT; animationMode = ANIM_KARAOKE;
                break;
            case 8: // Atardecer
                bgMode = BG_GRADIENT; bgColor1 = 0xFFFF5F6D; bgColor2 = 0xFFFFC371; bgGradientDir = GRAD_VERTICAL;
                textColor = 0xFFFFFFFF; highlightColor = 0xFF2B1055; strokeColor = 0xFF3E1025; shadowColor = 0xFF4A0E2E;
                vizColor = 0xFFFFFFFF; numberColor = 0xFFFFFFFF; textEffect = EFFECT_SHADOW_3D; vizMode = VIZ_CIRCLE;
                fontId = 7; bold = true; italic = false; textShape = SHAPE_ARC_DOWN; animationMode = ANIM_SLIDE_UP;
                break;
            case 9: // Papel Blanco
                bgMode = BG_SOLID; bgColor1 = 0xFFF7F7FA; bgColor2 = 0xFFF7F7FA;
                textColor = 0xFF141422; highlightColor = 0xFF7C4DFF; strokeColor = 0xFFFFFFFF; shadowColor = 0xFFCCCCCC;
                vizColor = 0xFF7C4DFF; numberColor = 0xFF7C4DFF; textEffect = EFFECT_CLEAN; vizMode = VIZ_BARS;
                fontId = 5; bold = true; italic = false; textShape = SHAPE_STRAIGHT; animationMode = ANIM_KARAOKE;
                break;
        }
    }

    public LyricProject copy() {
        try {
            return fromJson(toJson());
        } catch (JSONException e) {
            return new LyricProject();
        }
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("title", title);
        o.put("artist", artist);
        o.put("audioPath", audioPath == null ? "" : audioPath);
        o.put("durationMs", durationMs);
        o.put("trimStartMs", trimStartMs);
        o.put("trimEndMs", trimEndMs);
        o.put("createdAt", createdAt);
        o.put("updatedAt", updatedAt);

        o.put("aspectRatio", aspectRatio);
        o.put("fullHd", fullHd);
        o.put("fps", fps);

        o.put("bgMode", bgMode);
        o.put("bgColor1", bgColor1);
        o.put("bgColor2", bgColor2);
        o.put("bgGradientDir", bgGradientDir);
        o.put("bgImagePath", bgImagePath == null ? "" : bgImagePath);
        o.put("bgDimAlpha", bgDimAlpha);
        o.put("bgPulse", bgPulse);

        o.put("vizMode", vizMode);
        o.put("vizColor", vizColor);
        o.put("vizOpacity", vizOpacity);

        o.put("textColor", textColor);
        o.put("highlightColor", highlightColor);
        o.put("strokeColor", strokeColor);
        o.put("shadowColor", shadowColor);
        o.put("boxColor", boxColor);
        o.put("boxAlpha", boxAlpha);

        o.put("fontId", fontId);
        o.put("customFontPath", customFontPath == null ? "" : customFontPath);
        o.put("textSize", textSize);
        o.put("bold", bold);
        o.put("italic", italic);
        o.put("textCase", textCase);
        o.put("letterSpacing", letterSpacing);
        o.put("lineSpacing", lineSpacing);
        o.put("textAlign", textAlign);
        o.put("posY", posY);
        o.put("textShape", textShape);
        o.put("shapeStrength", shapeStrength);
        o.put("textEffect", textEffect);
        o.put("strokeWidth", strokeWidth);
        o.put("shadowRadius", shadowRadius);
        o.put("animationMode", animationMode);
        o.put("showPrevNext", showPrevNext);
        o.put("prevNextAlpha", prevNextAlpha);

        o.put("showTimer", showTimer);
        o.put("showLineNumber", showLineNumber);
        o.put("showCountdown", showCountdown);
        o.put("showProgressBar", showProgressBar);
        o.put("showHeaderTitle", showHeaderTitle);
        o.put("numberScale", numberScale);
        o.put("numberColor", numberColor);

        JSONArray arr = new JSONArray();
        if (lines != null) {
            for (LyricLine l : lines) {
                arr.put(l.toJson());
            }
        }
        o.put("lines", arr);
        o.put("lyricsSynced", lyricsSynced);
        return o;
    }

    public static LyricProject fromJson(JSONObject o) {
        LyricProject p = new LyricProject();
        p.id = o.optString("id", p.id);
        p.title = o.optString("title", p.title);
        p.artist = o.optString("artist", p.artist);
        p.audioPath = o.optString("audioPath", "");
        p.durationMs = o.optLong("durationMs", 30_000L);
        p.trimStartMs = o.optLong("trimStartMs", 0L);
        p.trimEndMs = o.optLong("trimEndMs", 0L);
        p.createdAt = o.optLong("createdAt", System.currentTimeMillis());
        p.updatedAt = o.optLong("updatedAt", System.currentTimeMillis());

        p.aspectRatio = o.optString("aspectRatio", "9:16");
        p.fullHd = o.optBoolean("fullHd", false);
        p.fps = o.optInt("fps", 30);

        p.bgMode = o.optInt("bgMode", BG_GRADIENT);
        p.bgColor1 = o.optInt("bgColor1", p.bgColor1);
        p.bgColor2 = o.optInt("bgColor2", p.bgColor2);
        p.bgGradientDir = o.optInt("bgGradientDir", GRAD_VERTICAL);
        p.bgImagePath = o.optString("bgImagePath", "");
        p.bgDimAlpha = o.optInt("bgDimAlpha", 110);
        p.bgPulse = o.optBoolean("bgPulse", false);

        p.vizMode = o.optInt("vizMode", VIZ_NONE);
        p.vizColor = o.optInt("vizColor", p.vizColor);
        p.vizOpacity = o.optInt("vizOpacity", 160);

        p.textColor = o.optInt("textColor", p.textColor);
        p.highlightColor = o.optInt("highlightColor", p.highlightColor);
        p.strokeColor = o.optInt("strokeColor", p.strokeColor);
        p.shadowColor = o.optInt("shadowColor", p.shadowColor);
        p.boxColor = o.optInt("boxColor", p.boxColor);
        p.boxAlpha = o.optInt("boxAlpha", 150);

        p.fontId = o.optInt("fontId", 10);
        p.customFontPath = o.optString("customFontPath", "");
        p.textSize = (float) o.optDouble("textSize", 46.0);
        p.bold = o.optBoolean("bold", true);
        p.italic = o.optBoolean("italic", false);
        p.textCase = o.optInt("textCase", CASE_ORIGINAL);
        p.letterSpacing = (float) o.optDouble("letterSpacing", 0.01);
        p.lineSpacing = (float) o.optDouble("lineSpacing", 1.32);
        p.textAlign = o.optInt("textAlign", ALIGN_CENTER);
        p.posY = (float) o.optDouble("posY", 0.50);
        p.textShape = o.optInt("textShape", SHAPE_STRAIGHT);
        p.shapeStrength = (float) o.optDouble("shapeStrength", 0.55);
        p.textEffect = o.optInt("textEffect", EFFECT_CLEAN);
        p.strokeWidth = (float) o.optDouble("strokeWidth", 5.0);
        p.shadowRadius = (float) o.optDouble("shadowRadius", 12.0);
        p.animationMode = o.optInt("animationMode", ANIM_FADE);
        p.showPrevNext = o.optBoolean("showPrevNext", false);
        p.prevNextAlpha = o.optInt("prevNextAlpha", 95);

        p.showTimer = o.optBoolean("showTimer", false);
        p.showLineNumber = o.optBoolean("showLineNumber", false);
        p.showCountdown = o.optBoolean("showCountdown", false);
        p.showProgressBar = o.optBoolean("showProgressBar", false);
        p.showHeaderTitle = o.optBoolean("showHeaderTitle", false);
        p.numberScale = (float) o.optDouble("numberScale", 0.72);
        p.numberColor = o.optInt("numberColor", p.highlightColor);
        p.lyricsSynced = o.optBoolean("lyricsSynced", false);

        p.lines = new ArrayList<LyricLine>();
        JSONArray arr = o.optJSONArray("lines");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject lo = arr.optJSONObject(i);
                if (lo != null) p.lines.add(LyricLine.fromJson(lo));
            }
        }
        return p;
    }
}
