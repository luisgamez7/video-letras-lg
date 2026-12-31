package com.lg.videoletras;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.media.PlaybackParams;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class EditorActivity extends Activity {
    private static final int REQ_MP3 = 201;
    private static final int REQ_BG_IMAGE = 202;
    private static final int REQ_FONT = 203;
    private static final int REQ_IMPORT_LYRICS = 204;
    private static final int REQ_EXPORT_LRC = 205;

    private static final String[] TAB_NAMES = {"🎵 MP3", "📝 Letras", "🎨 Color", "🔤 Estilo", "⏱ Sincro"};

    private LyricProject project;
    private int activeTab = 2; // Start on Color tab so user immediately sees screen & text colors!
    private boolean syncTapMode = true;
    private int syncCursor = 0;
    private float playbackSpeed = 1.0f;

    // Media / playback clock
    private MediaPlayer mediaPlayer;
    private boolean playerPrepared = false;
    private boolean isPlaying = false;
    private long playPosMs = 0L;
    private long syntheticStartClock = 0L;
    private long syntheticStartPos = 0L;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean userScrubbing = false;

    // Core UI refs
    private LyricPreviewView previewView;
    private TextView tvTopTitle;
    private TextView tvRatioChip;
    private Button btnPlay;
    private SeekBar seekBar;
    private TextView tvTime;
    private View dotBgColor;
    private View dotTextColor;
    private LinearLayout tabBar;
    private LinearLayout tabContent;
    private TextView tvSyncCurrent;
    private TextView tvSyncNext;
    private TextView tvSyncClock;
    private TextView tvSyncProgress;

    private final Runnable tickRunnable = new Runnable() {
        @Override
        public void run() {
            if (isPlaying) {
                long endMs = Math.max(1000L, project.getEffectiveTrimEnd());
                if (playerPrepared && mediaPlayer != null) {
                    try {
                        playPosMs = mediaPlayer.getCurrentPosition();
                        if (!mediaPlayer.isPlaying() || playPosMs >= endMs) {
                            pausePlayback();
                            playPosMs = project.trimStartMs;
                            if (playerPrepared && mediaPlayer != null) {
                                mediaPlayer.seekTo((int) playPosMs);
                            }
                        }
                    } catch (Exception ignored) {
                        pausePlayback();
                    }
                } else {
                    long elapsed = Math.round((SystemClock.elapsedRealtime() - syntheticStartClock) * playbackSpeed);
                    playPosMs = syntheticStartPos + elapsed;
                    if (playPosMs >= endMs) {
                        playPosMs = project.trimStartMs;
                        syntheticStartPos = playPosMs;
                        syntheticStartClock = SystemClock.elapsedRealtime();
                    }
                }
                updatePlaybackUi();
                handler.postDelayed(this, 33L);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String id = getIntent().getStringExtra("project_id");
        if (id != null) project = ProjectStore.load(this, id);
        if (project == null) {
            project = LyricProject.createStarterProject();
            ProjectStore.save(this, project);
        }
        playPosMs = project.trimStartMs;
        // Start preview right on first lyric line if stopped so screen looks alive immediately
        if (project.lines != null && !project.lines.isEmpty() && playPosMs < project.lines.get(0).startMs) {
            playPosMs = project.lines.get(0).startMs + 800L;
        }
        buildUi();
        prepareAudioIfPresent();
        renderActiveTab();
        updatePlaybackUi();
    }

    @Override
    protected void onPause() {
        super.onPause();
        pausePlayback();
        saveProject();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(tickRunnable);
        releasePlayer();
    }

    private void saveProject() {
        if (project != null) {
            ProjectStore.save(this, project);
        }
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG);

        // Top toolbar
        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setBackgroundColor(UiKit.SURFACE);
        top.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));

        Button btnBack = UiKit.pillButton(this, "←", UiKit.CARD, 0xFFFFFFFF);
        btnBack.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        top.addView(btnBack, new LinearLayout.LayoutParams(UiKit.dp(this, 40), UiKit.dp(this, 36)));

        tvTopTitle = UiKit.label(this, project.title, 0xFFFFFFFF, 14.5f, true);
        tvTopTitle.setSingleLine(true);
        tvTopTitle.setPadding(UiKit.dp(this, 10), 0, UiKit.dp(this, 6), 0);
        tvTopTitle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRenameDialog(); }
        });
        top.addView(tvTopTitle, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        tvRatioChip = UiKit.label(this, project.aspectRatio, UiKit.CYAN, 11.5f, true);
        tvRatioChip.setBackground(UiKit.roundRectBorder(UiKit.CARD, 0x4400E5FF, UiKit.dp(this, 1), UiKit.dp(this, 12)));
        tvRatioChip.setPadding(UiKit.dp(this, 9), UiKit.dp(this, 5), UiKit.dp(this, 9), UiKit.dp(this, 5));
        tvRatioChip.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { cycleAspectRatio(); }
        });
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rLp.rightMargin = UiKit.dp(this, 7);
        top.addView(tvRatioChip, rLp);

        Button btnExport = UiKit.gradientButton(this, "Exportar", UiKit.ACCENT, 0xFF00B8D4);
        btnExport.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        btnExport.setPadding(UiKit.dp(this, 12), 0, UiKit.dp(this, 12), 0);
        btnExport.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExportDialog(); }
        });
        top.addView(btnExport, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 36)));
        root.addView(top);

        // Live preview stage
        FrameLayout stage = new FrameLayout(this);
        stage.setBackgroundColor(0xFF07070C);
        stage.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 8), UiKit.dp(this, 6));
        previewView = new LyricPreviewView(this);
        previewView.setProject(project);
        previewView.setListener(new LyricPreviewView.OnPreviewListener() {
            @Override public void onTogglePlay() { togglePlay(); }
            @Override public void onPosYChanged(float newPosY) { saveProject(); }
        });
        FrameLayout.LayoutParams pvLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER);
        stage.addView(previewView, pvLp);
        root.addView(stage, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.44f));

        // Compact playback & instant-color strip
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setBackgroundColor(0xFF13131F);
        strip.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 5), UiKit.dp(this, 10), UiKit.dp(this, 5));

        btnPlay = UiKit.pillButton(this, "▶", UiKit.ACCENT, 0xFFFFFFFF);
        btnPlay.setPadding(0, 0, 0, 0);
        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { togglePlay(); }
        });
        strip.addView(btnPlay, new LinearLayout.LayoutParams(UiKit.dp(this, 38), UiKit.dp(this, 34)));

        tvTime = UiKit.label(this, "00:00", 0xFFFFFFFF, 11.5f, true);
        tvTime.setPadding(UiKit.dp(this, 8), 0, UiKit.dp(this, 4), 0);
        strip.addView(tvTime);

        seekBar = new SeekBar(this);
        seekBar.getProgressDrawable().setColorFilter(UiKit.ACCENT, android.graphics.PorterDuff.Mode.SRC_IN);
        seekBar.getThumb().setColorFilter(UiKit.CYAN, android.graphics.PorterDuff.Mode.SRC_IN);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                if (!fromUser) return;
                playPosMs = progress;
                if (playerPrepared && mediaPlayer != null) {
                    try { mediaPlayer.seekTo(progress); } catch (Exception ignored) {}
                } else {
                    syntheticStartPos = progress;
                    syntheticStartClock = SystemClock.elapsedRealtime();
                }
                updatePlaybackUi();
            }
            @Override public void onStartTrackingTouch(SeekBar sb) { userScrubbing = true; }
            @Override public void onStopTrackingTouch(SeekBar sb) { userScrubbing = false; }
        });
        strip.addView(seekBar, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // 1-tap Screen Color dot
        dotBgColor = makeQuickColorDot("Fondo", project.bgColor1, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de la Pantalla (Fondo)", project.bgColor1,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) {
                                project.bgColor1 = color;
                                if (project.bgMode == LyricProject.BG_IMAGE) project.bgMode = LyricProject.BG_SOLID;
                                refreshAllVisuals();
                            }
                        });
            }
        });
        LinearLayout.LayoutParams d1 = new LinearLayout.LayoutParams(UiKit.dp(this, 26), UiKit.dp(this, 26));
        d1.leftMargin = UiKit.dp(this, 6);
        strip.addView(dotBgColor, d1);

        // 1-tap Text Color dot
        dotTextColor = makeQuickColorDot("Letra", project.textColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de las Letras", project.textColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) {
                                project.textColor = color;
                                refreshAllVisuals();
                            }
                        });
            }
        });
        LinearLayout.LayoutParams d2 = new LinearLayout.LayoutParams(UiKit.dp(this, 26), UiKit.dp(this, 26));
        d2.leftMargin = UiKit.dp(this, 6);
        strip.addView(dotTextColor, d2);
        root.addView(strip);

        // Tabs bar
        HorizontalScrollView hTab = new HorizontalScrollView(this);
        hTab.setHorizontalScrollBarEnabled(false);
        hTab.setBackgroundColor(UiKit.SURFACE);
        tabBar = new LinearLayout(this);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        tabBar.setPadding(UiKit.dp(this, 8), UiKit.dp(this, 6), UiKit.dp(this, 8), UiKit.dp(this, 6));
        hTab.addView(tabBar);
        root.addView(hTab);

        // Scrollable tab panel
        ScrollView panelScroll = new ScrollView(this);
        panelScroll.setBackgroundColor(UiKit.BG);
        tabContent = new LinearLayout(this);
        tabContent.setOrientation(LinearLayout.VERTICAL);
        tabContent.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 8), UiKit.dp(this, 14), UiKit.dp(this, 26));
        panelScroll.addView(tabContent);
        root.addView(panelScroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 0.56f));

        setContentView(root);
    }

    private View makeQuickColorDot(String desc, int color, View.OnClickListener listener) {
        View v = new View(this);
        v.setContentDescription(desc);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(color | 0xFF000000);
        gd.setStroke(UiKit.dp(this, 2), 0xDDFFFFFF);
        v.setBackground(gd);
        v.setOnClickListener(listener);
        return v;
    }

    private void updateQuickColorDots() {
        if (dotBgColor != null) {
            GradientDrawable gd = (GradientDrawable) dotBgColor.getBackground();
            gd.setColor(project.bgColor1 | 0xFF000000);
        }
        if (dotTextColor != null) {
            GradientDrawable gd = (GradientDrawable) dotTextColor.getBackground();
            gd.setColor(project.textColor | 0xFF000000);
        }
    }

    private void refreshAllVisuals() {
        saveProject();
        updateQuickColorDots();
        previewView.setProject(project);
        renderActiveTab();
    }

    private void renderTabBar() {
        tabBar.removeAllViews();
        for (int i = 0; i < TAB_NAMES.length; i++) {
            final int idx = i;
            TextView tv = UiKit.chip(this, TAB_NAMES[i], i == activeTab);
            tv.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    activeTab = idx;
                    renderActiveTab();
                }
            });
            tabBar.addView(tv);
        }
    }

    private void renderActiveTab() {
        renderTabBar();
        tabContent.removeAllViews();
        tvSyncCurrent = null;
        tvSyncNext = null;
        tvSyncClock = null;
        tvSyncProgress = null;

        switch (activeTab) {
            case 0: buildMp3Tab(); break;
            case 1: buildLyricsTab(); break;
            case 2: buildColorTab(); break;
            case 3: buildStyleTab(); break;
            case 4: buildSyncTab(); break;
        }
    }

    // ==================== TAB 0: MP3 & RECORTE ====================
    private void buildMp3Tab() {
        boolean hasMp3 = project.audioPath != null && !project.audioPath.isEmpty() && new File(project.audioPath).exists();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiKit.roundRectBorder(UiKit.SURFACE, 0x337C4DFF, UiKit.dp(this, 1), UiKit.dp(this, 14)));
        card.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));

        card.addView(UiKit.label(this, hasMp3 ? "🎵 MP3 cargado" : "Sin canción MP3 todavía",
                hasMp3 ? UiKit.SUCCESS : 0xFFFFD54F, 14, true));
        card.addView(UiKit.label(this,
                project.title + " • Duración: " + LrcHelper.formatTimeShort(project.durationMs),
                UiKit.MUTED, 12.5f, false));

        Button pickMp3 = UiKit.gradientButton(this, hasMp3 ? "Cambiar canción MP3" : "Subir canción MP3", UiKit.ACCENT, 0xFF00B8D4);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 44));
        lp.topMargin = UiKit.dp(this, 10);
        pickMp3.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(REQ_MP3, "audio/*", new String[]{"audio/mpeg", "audio/mp3", "audio/*"}); }
        });
        card.addView(pickMp3, lp);

        if (hasMp3) {
            Button btnFindAuto = UiKit.pillButton(this, "🔍 Buscar Letra Sincronizada (Auto)", UiKit.CARD_HI, UiKit.CYAN);
            LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42));
            flp.topMargin = UiKit.dp(this, 8);
            btnFindAuto.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showLrclibSearchDialog(); }
            });
            card.addView(btnFindAuto, flp);
        }
        tabContent.addView(card);

        tabContent.addView(UiKit.sectionLabel(this, "DATOS DEL VIDEO"));
        LinearLayout rowMeta = new LinearLayout(this);
        rowMeta.setOrientation(LinearLayout.HORIZONTAL);
        Button btnTitle = UiKit.pillButton(this, "Editar Título", UiKit.CARD, 0xFFFFFFFF);
        btnTitle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showRenameDialog(); }
        });
        LinearLayout.LayoutParams m1 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f);
        m1.rightMargin = UiKit.dp(this, 8);
        rowMeta.addView(btnTitle, m1);

        Button btnArtist = UiKit.pillButton(this, "Editar Artista", UiKit.CARD, 0xFFFFFFFF);
        btnArtist.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showArtistDialog(); }
        });
        rowMeta.addView(btnArtist, new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f));
        tabContent.addView(rowMeta);

        tabContent.addView(UiKit.sectionLabel(this, "FORMATO DE PANTALLA"));
        HorizontalScrollView hsv = new HorizontalScrollView(this);
        LinearLayout ratios = new LinearLayout(this);
        ratios.setOrientation(LinearLayout.HORIZONTAL);
        final String[] rVals = {"9:16", "16:9", "1:1"};
        final String[] rLbls = {"9:16 Vertical (TikTok/Reels)", "16:9 Horizontal (YouTube)", "1:1 Cuadrado"};
        for (int i = 0; i < rVals.length; i++) {
            final String rv = rVals[i];
            TextView ch = UiKit.chip(this, rLbls[i], rv.equals(project.aspectRatio));
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    project.aspectRatio = rv;
                    tvRatioChip.setText(rv);
                    previewView.requestLayout();
                    refreshAllVisuals();
                }
            });
            ratios.addView(ch);
        }
        hsv.addView(ratios);
        tabContent.addView(hsv);

        tabContent.addView(UiKit.sectionLabel(this, "RECORTE DE VIDEO (OPCIONAL)"));
        float durSec = Math.max(5f, project.durationMs / 1000f);
        float startSec = Math.min(durSec - 1f, project.trimStartMs / 1000f);
        float endSec = project.getEffectiveTrimEnd() / 1000f;
        tabContent.addView(UiKit.sliderRow(this, "Inicio del video", 0f, Math.max(1f, durSec - 2f), startSec, " s", true,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) {
                        project.trimStartMs = Math.round(v * 1000f);
                        if (project.trimEndMs > 0 && project.trimEndMs <= project.trimStartMs + 1000L) {
                            project.trimEndMs = Math.min(project.durationMs, project.trimStartMs + 10_000L);
                        }
                        saveProject();
                    }
                }));
        tabContent.addView(UiKit.sliderRow(this, "Fin del video", 2f, durSec, endSec, " s", true,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) {
                        project.trimEndMs = Math.max(project.trimStartMs + 1000L, Math.round(v * 1000f));
                        saveProject();
                    }
                }));

        tabContent.addView(UiKit.sectionLabel(this, "ARCHIVOS DE LETRA (.LRC)"));
        LinearLayout lrcRow = new LinearLayout(this);
        lrcRow.setOrientation(LinearLayout.HORIZONTAL);
        Button btnImp = UiKit.pillButton(this, "📥 Importar .LRC/.TXT", UiKit.CARD, UiKit.CYAN);
        btnImp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(REQ_IMPORT_LYRICS, "text/*", new String[]{"text/*", "*/*"}); }
        });
        LinearLayout.LayoutParams l1 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f);
        l1.rightMargin = UiKit.dp(this, 8);
        lrcRow.addView(btnImp, l1);

        Button btnExp = UiKit.pillButton(this, "💾 Guardar .LRC", UiKit.CARD, 0xFFFFFFFF);
        btnExp.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { exportLrcFile(); }
        });
        lrcRow.addView(btnExp, new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f));
        tabContent.addView(lrcRow);
    }

    // ==================== TAB 1: LETRAS ====================
    private void buildLyricsTab() {
        // Automatic LRCLIB synced lyrics finder
        LinearLayout autoCard = new LinearLayout(this);
        autoCard.setOrientation(LinearLayout.VERTICAL);
        autoCard.setBackground(UiKit.roundRectBorder(UiKit.SURFACE, 0x5500E5FF, UiKit.dp(this, 1.2f), UiKit.dp(this, 14)));
        autoCard.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
        LinearLayout.LayoutParams acLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        acLp.bottomMargin = UiKit.dp(this, 8);
        autoCard.setLayoutParams(acLp);

        int count = project.lines != null ? project.lines.size() : 0;
        String statusText = project.lyricsSynced
                ? "✅ " + count + " líneas sincronizadas — listas para exportar"
                : (count > 0 ? "⚠️ " + count + " líneas (aún sin sincronizar exacto)" : "Sin letra todavía");
        autoCard.addView(UiKit.label(this, statusText,
                project.lyricsSynced ? UiKit.SUCCESS : 0xFFFFD54F, 12.5f, true));

        Button btnAutoFind = UiKit.gradientButton(this, "🔍 Buscar Letra YA Sincronizada (Gratis)", UiKit.ACCENT, 0xFF00B8D4);
        LinearLayout.LayoutParams bfLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 44));
        bfLp.topMargin = UiKit.dp(this, 8);
        btnAutoFind.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLrclibSearchDialog(); }
        });
        autoCard.addView(btnAutoFind, bfLp);
        autoCard.addView(UiKit.label(this,
                "Descarga letra oficial + tiempos exactos de LRCLIB (los tiempos NO salen en el video).",
                UiKit.MUTED, 11, false));
        tabContent.addView(autoCard);

        tabContent.addView(UiKit.sectionLabel(this, "O ESCRIBE / PEGA LA LETRA MANUALMENTE"));

        final EditText et = new EditText(this);
        et.setGravity(Gravity.TOP | Gravity.START);
        et.setTextColor(0xFFFFFFFF);
        et.setHintTextColor(0xFF777799);
        et.setHint("Pega aquí la letra de tu canción...\nCada renglón aparecerá como una frase.");
        et.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        et.setMinLines(6);
        et.setBackground(UiKit.roundRectBorder(UiKit.SURFACE, 0x33FFFFFF, UiKit.dp(this, 1), UiKit.dp(this, 12)));
        et.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));

        StringBuilder sb = new StringBuilder();
        if (project.lines != null) {
            for (int i = 0; i < project.lines.size(); i++) {
                if (i > 0) sb.append('\n');
                sb.append(project.lines.get(i).text);
            }
        }
        et.setText(sb.toString());
        tabContent.addView(et, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rlp.topMargin = UiKit.dp(this, 10);
        row.setLayoutParams(rlp);

        Button btnApply = UiKit.pillButton(this, "Aplicar Letra", UiKit.ACCENT, 0xFFFFFFFF);
        btnApply.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                applyLyricsText(et.getText().toString(), false);
            }
        });
        LinearLayout.LayoutParams a1 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 42), 1.2f);
        a1.rightMargin = UiKit.dp(this, 8);
        row.addView(btnApply, a1);

        Button btnAuto = UiKit.pillButton(this, "Auto-Distribuir", UiKit.CARD_HI, UiKit.CYAN);
        btnAuto.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                applyLyricsText(et.getText().toString(), true);
            }
        });
        row.addView(btnAuto, new LinearLayout.LayoutParams(0, UiKit.dp(this, 42), 1f));
        tabContent.addView(row);

        LinearLayout row2 = new LinearLayout(this);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        r2lp.topMargin = UiKit.dp(this, 8);
        row2.setLayoutParams(r2lp);

        Button btnImport = UiKit.pillButton(this, "📥 Cargar .TXT / .LRC", UiKit.CARD, 0xFFFFFFFF);
        btnImport.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(REQ_IMPORT_LYRICS, "text/*", new String[]{"text/*", "*/*"}); }
        });
        LinearLayout.LayoutParams i1 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f);
        i1.rightMargin = UiKit.dp(this, 8);
        row2.addView(btnImport, i1);

        Button btnGoSync = UiKit.pillButton(this, "⏱ Ir a Sincro →", UiKit.CARD, UiKit.SUCCESS);
        btnGoSync.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                applyLyricsText(et.getText().toString(), false);
                activeTab = 4;
                renderActiveTab();
            }
        });
        row2.addView(btnGoSync, new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f));
        tabContent.addView(row2);
    }

    private void applyLyricsText(String raw, boolean forceRedistribute) {
        if (raw == null || raw.trim().isEmpty()) {
            project.lines = new ArrayList<LyricLine>();
            project.lyricsSynced = false;
            refreshAllVisuals();
            Toast.makeText(this, "Letra limpiada", Toast.LENGTH_SHORT).show();
            return;
        }
        LrcHelper.ParseResult pr = LrcHelper.parse(raw, project.durationMs);
        if (pr.hadTimestamps) {
            project.lines = pr.lines;
            project.lyricsSynced = true;
            if (!pr.title.isEmpty()) project.title = pr.title;
            if (!pr.artist.isEmpty()) project.artist = pr.artist;
            if (!pr.lines.isEmpty()) seekTo(pr.lines.get(0).startMs + 200L);
            Toast.makeText(this, "✅ " + pr.lines.size() + " líneas sincronizadas desde LRC", Toast.LENGTH_SHORT).show();
        } else {
            List<LyricLine> old = project.lines != null ? project.lines : new ArrayList<LyricLine>();
            if (!forceRedistribute && old.size() == pr.lines.size()) {
                for (int i = 0; i < old.size(); i++) {
                    old.get(i).text = pr.lines.get(i).text;
                }
                Toast.makeText(this, "✅ Texto actualizado (tiempos conservados)", Toast.LENGTH_SHORT).show();
            } else {
                long start = Math.max(0L, project.trimStartMs);
                long end = Math.max(start + pr.lines.size() * 1000L, project.getEffectiveTrimEnd());
                LrcHelper.redistributeExisting(pr.lines, start + 1000L, end - 1000L);
                project.lines = pr.lines;
                project.lyricsSynced = false;
                Toast.makeText(this, "✅ " + pr.lines.size() + " líneas distribuidas (ajusta en Sincro)", Toast.LENGTH_SHORT).show();
            }
        }
        syncCursor = 0;
        refreshAllVisuals();
    }

    // ==================== TAB 2: COLOR (PANTALLA, LETRAS, PRESETS) ====================
    private void buildColorTab() {
        Button btnClean = UiKit.pillButton(this, "✨ Modo Solo Letra Limpia (sin reloj ni barras)", UiKit.CARD_HI, UiKit.CYAN);
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40));
        clp.bottomMargin = UiKit.dp(this, 8);
        btnClean.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                project.applyCleanMode();
                refreshAllVisuals();
                Toast.makeText(EditorActivity.this, "✨ Solo letra limpia activada", Toast.LENGTH_SHORT).show();
            }
        });
        tabContent.addView(btnClean, clp);

        // One-tap presets
        tabContent.addView(UiKit.sectionLabel(this, "ESTILOS RÁPIDOS (1 TOQUE)"));
        HorizontalScrollView hsvPresets = new HorizontalScrollView(this);
        hsvPresets.setHorizontalScrollBarEnabled(false);
        LinearLayout presetsRow = new LinearLayout(this);
        presetsRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricProject.PRESET_NAMES.length; i++) {
            final int idx = i;
            TextView ch = UiKit.chip(this, LyricProject.PRESET_NAMES[i], false);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    project.applyPreset(idx);
                    refreshAllVisuals();
                }
            });
            presetsRow.addView(ch);
        }
        hsvPresets.addView(presetsRow);
        tabContent.addView(hsvPresets);

        // Background mode
        tabContent.addView(UiKit.sectionLabel(this, "PANTALLA / FONDO (CUALQUIER COLOR)"));
        LinearLayout bgModes = new LinearLayout(this);
        bgModes.setOrientation(LinearLayout.HORIZONTAL);
        String[] bm = {"Color Sólido", "Degradado", "Imagen"};
        for (int i = 0; i < bm.length; i++) {
            final int mode = i;
            TextView ch = UiKit.chip(this, bm[i], project.bgMode == mode);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (mode == LyricProject.BG_IMAGE && (project.bgImagePath == null || project.bgImagePath.isEmpty())) {
                        openPicker(REQ_BG_IMAGE, "image/*", new String[]{"image/*"});
                    } else {
                        project.bgMode = mode;
                        refreshAllVisuals();
                    }
                }
            });
            bgModes.addView(ch);
        }
        tabContent.addView(bgModes);

        View sp = new View(this);
        tabContent.addView(sp, new LinearLayout.LayoutParams(1, UiKit.dp(this, 8)));

        tabContent.addView(UiKit.colorRow(this, "Color de Pantalla (Principal)", project.bgColor1, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de Pantalla", project.bgColor1,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.bgColor1 = color; refreshAllVisuals(); }
                        });
            }
        }));

        if (project.bgMode == LyricProject.BG_GRADIENT) {
            tabContent.addView(UiKit.colorRow(this, "Segundo Color (Degradado)", project.bgColor2, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ColorPickerDialog.show(EditorActivity.this, "Segundo Color del Fondo", project.bgColor2,
                            new ColorPickerDialog.OnColorSelectedListener() {
                                @Override public void onColorSelected(int color) { project.bgColor2 = color; refreshAllVisuals(); }
                            });
                }
            }));
            LinearLayout dirs = new LinearLayout(this);
            dirs.setOrientation(LinearLayout.HORIZONTAL);
            String[] dLabels = {"Vertical", "Horizontal", "Diagonal", "Radial"};
            for (int i = 0; i < dLabels.length; i++) {
                final int d = i;
                TextView ch = UiKit.chip(this, dLabels[i], project.bgGradientDir == d);
                ch.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { project.bgGradientDir = d; refreshAllVisuals(); }
                });
                dirs.addView(ch);
            }
            HorizontalScrollView hd = new HorizontalScrollView(this);
            hd.setPadding(0, 0, 0, UiKit.dp(this, 6));
            hd.addView(dirs);
            tabContent.addView(hd);
        } else if (project.bgMode == LyricProject.BG_IMAGE) {
            Button btnPickImg = UiKit.pillButton(this, "🖼️ Elegir / Cambiar Foto de Fondo", UiKit.CARD_HI, 0xFFFFFFFF);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 40));
            ilp.bottomMargin = UiKit.dp(this, 7);
            btnPickImg.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { openPicker(REQ_BG_IMAGE, "image/*", new String[]{"image/*"}); }
            });
            tabContent.addView(btnPickImg, ilp);
            tabContent.addView(UiKit.sliderRow(this, "Oscurecer foto (contraste)", 0, 230, project.bgDimAlpha, "", true,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.bgDimAlpha = Math.round(v); previewView.invalidate(); saveProject(); }
                    }));
        }

        tabContent.addView(UiKit.toggleRow(this, "Pulso de luz al ritmo", project.bgPulse, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.bgPulse = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));

        // Letter colors
        tabContent.addView(UiKit.sectionLabel(this, "COLORES DE LETRAS Y EFECTOS"));
        tabContent.addView(UiKit.colorRow(this, "Color de las Letras", project.textColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de las Letras", project.textColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.textColor = color; refreshAllVisuals(); }
                        });
            }
        }));
        tabContent.addView(UiKit.colorRow(this, "Color Resaltado / Karaoke", project.highlightColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color Karaoke / Resaltado", project.highlightColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.highlightColor = color; refreshAllVisuals(); }
                        });
            }
        }));
        tabContent.addView(UiKit.colorRow(this, "Color de Borde / Trazo", project.strokeColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color del Borde", project.strokeColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.strokeColor = color; refreshAllVisuals(); }
                        });
            }
        }));
        tabContent.addView(UiKit.colorRow(this, "Color de Sombra / Neón", project.shadowColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de Sombra / Neón", project.shadowColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.shadowColor = color; refreshAllVisuals(); }
                        });
            }
        }));
        tabContent.addView(UiKit.colorRow(this, "Color de Caja / Pastilla", project.boxColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de la Caja", project.boxColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.boxColor = color; refreshAllVisuals(); }
                        });
            }
        }));
        tabContent.addView(UiKit.colorRow(this, "Color de los Números", project.numberColor, new View.OnClickListener() {
            @Override public void onClick(View v) {
                ColorPickerDialog.show(EditorActivity.this, "Color de los Números", project.numberColor,
                        new ColorPickerDialog.OnColorSelectedListener() {
                            @Override public void onColorSelected(int color) { project.numberColor = color; refreshAllVisuals(); }
                        });
            }
        }));

        // Visualizer
        tabContent.addView(UiKit.sectionLabel(this, "ONDA MUSICAL / ECUALIZADOR"));
        HorizontalScrollView hv = new HorizontalScrollView(this);
        LinearLayout vizRow = new LinearLayout(this);
        vizRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] vl = {"Ninguno", "Barras", "Onda", "Círculo"};
        for (int i = 0; i < vl.length; i++) {
            final int m = i;
            TextView ch = UiKit.chip(this, vl[i], project.vizMode == m);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.vizMode = m; refreshAllVisuals(); }
            });
            vizRow.addView(ch);
        }
        hv.setPadding(0, 0, 0, UiKit.dp(this, 8));
        hv.addView(vizRow);
        tabContent.addView(hv);

        if (project.vizMode != LyricProject.VIZ_NONE) {
            tabContent.addView(UiKit.colorRow(this, "Color de la Onda", project.vizColor, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ColorPickerDialog.show(EditorActivity.this, "Color de la Onda Musical", project.vizColor,
                            new ColorPickerDialog.OnColorSelectedListener() {
                                @Override public void onColorSelected(int color) { project.vizColor = color; refreshAllVisuals(); }
                            });
                }
            }));
            tabContent.addView(UiKit.sliderRow(this, "Transparencia de Onda", 20, 255, project.vizOpacity, "", true,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.vizOpacity = Math.round(v); previewView.invalidate(); saveProject(); }
                    }));
        }
    }

    // ==================== TAB 3: ESTILO, FORMA, TAMAÑO Y NÚMEROS ====================
    private void buildStyleTab() {
        // Font family
        tabContent.addView(UiKit.sectionLabel(this, "FUENTE / ESTILO DE LETRAS Y NÚMEROS"));
        HorizontalScrollView hf = new HorizontalScrollView(this);
        hf.setHorizontalScrollBarEnabled(false);
        LinearLayout fontRow = new LinearLayout(this);
        fontRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricProject.FONT_LABELS.length; i++) {
            final int fi = i;
            TextView ch = UiKit.chip(this, LyricProject.FONT_LABELS[i], project.fontId == fi);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.fontId = fi; refreshAllVisuals(); }
            });
            fontRow.addView(ch);
        }
        TextView chCustom = UiKit.chip(this, "＋ Fuente .TTF", project.fontId == -1);
        chCustom.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPicker(REQ_FONT, "*/*", new String[]{"font/ttf", "font/otf", "application/x-font-ttf", "*/*"}); }
        });
        fontRow.addView(chCustom);
        hf.addView(fontRow);
        tabContent.addView(hf);

        // Size & spacing
        tabContent.addView(UiKit.sectionLabel(this, "TAMAÑO Y FORMATO"));
        tabContent.addView(UiKit.sliderRow(this, "Tamaño de letra", 18, 130, project.textSize, " pt", true,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) { project.textSize = v; previewView.invalidate(); saveProject(); }
                }));

        LinearLayout fmtRow = new LinearLayout(this);
        fmtRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView chB = UiKit.chip(this, "B Negrita", project.bold);
        chB.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { project.bold = !project.bold; refreshAllVisuals(); }
        });
        TextView chI = UiKit.chip(this, "I Cursiva", project.italic);
        chI.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { project.italic = !project.italic; refreshAllVisuals(); }
        });
        fmtRow.addView(chB);
        fmtRow.addView(chI);
        String[] caseLbl = {"Original", "MAYÚS", "minús", "Título"};
        for (int i = 0; i < caseLbl.length; i++) {
            final int cm = i;
            TextView ch = UiKit.chip(this, caseLbl[i], project.textCase == cm);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.textCase = cm; refreshAllVisuals(); }
            });
            fmtRow.addView(ch);
        }
        HorizontalScrollView hFmt = new HorizontalScrollView(this);
        hFmt.setPadding(0, 0, 0, UiKit.dp(this, 6));
        hFmt.addView(fmtRow);
        tabContent.addView(hFmt);

        LinearLayout alignRow = new LinearLayout(this);
        alignRow.setOrientation(LinearLayout.HORIZONTAL);
        String[] alLbl = {"⟸ Izquierda", "Centro", "Derecha ⟹"};
        for (int i = 0; i < alLbl.length; i++) {
            final int al = i;
            TextView ch = UiKit.chip(this, alLbl[i], project.textAlign == al);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.textAlign = al; refreshAllVisuals(); }
            });
            alignRow.addView(ch);
        }
        alignRow.setPadding(0, 0, 0, UiKit.dp(this, 6));
        tabContent.addView(alignRow);

        tabContent.addView(UiKit.sliderRow(this, "Espaciado entre letras", -0.04f, 0.35f, project.letterSpacing, "", false,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) { project.letterSpacing = v; previewView.invalidate(); saveProject(); }
                }));
        tabContent.addView(UiKit.sliderRow(this, "Altura vertical (o arrastra)", 0.16f, 0.84f, project.posY, "", false,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) { project.posY = v; previewView.invalidate(); saveProject(); }
                }));

        // Shapes
        tabContent.addView(UiKit.sectionLabel(this, "FORMA (LETRAS Y NÚMEROS)"));
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout shapeRow = new LinearLayout(this);
        shapeRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricProject.SHAPE_LABELS.length; i++) {
            final int sh = i;
            TextView ch = UiKit.chip(this, LyricProject.SHAPE_LABELS[i], project.textShape == sh);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.textShape = sh; refreshAllVisuals(); }
            });
            shapeRow.addView(ch);
        }
        hs.setPadding(0, 0, 0, UiKit.dp(this, 6));
        hs.addView(shapeRow);
        tabContent.addView(hs);

        if (project.textShape != LyricProject.SHAPE_STRAIGHT) {
            tabContent.addView(UiKit.sliderRow(this, "Intensidad de la forma", 0.15f, 1.0f, project.shapeStrength, "", false,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.shapeStrength = v; previewView.invalidate(); saveProject(); }
                    }));
        }

        // Visual effects
        tabContent.addView(UiKit.sectionLabel(this, "EFECTO VISUAL"));
        HorizontalScrollView he = new HorizontalScrollView(this);
        he.setHorizontalScrollBarEnabled(false);
        LinearLayout efRow = new LinearLayout(this);
        efRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricProject.EFFECT_LABELS.length; i++) {
            final int ef = i;
            TextView ch = UiKit.chip(this, LyricProject.EFFECT_LABELS[i], project.textEffect == ef);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.textEffect = ef; refreshAllVisuals(); }
            });
            efRow.addView(ch);
        }
        he.setPadding(0, 0, 0, UiKit.dp(this, 6));
        he.addView(efRow);
        tabContent.addView(he);

        if (project.textEffect == LyricProject.EFFECT_OUTLINE || project.textEffect == LyricProject.EFFECT_RETRO
                || project.textEffect == LyricProject.EFFECT_FRAME || project.textEffect == LyricProject.EFFECT_NEON) {
            tabContent.addView(UiKit.sliderRow(this, "Grosor de borde / trazo", 1, 20, project.strokeWidth, " px", true,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.strokeWidth = v; previewView.invalidate(); saveProject(); }
                    }));
        }
        if (project.textEffect == LyricProject.EFFECT_NEON || project.textEffect == LyricProject.EFFECT_SHADOW_3D) {
            tabContent.addView(UiKit.sliderRow(this, "Intensidad sombra / neón", 2, 32, project.shadowRadius, "", true,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.shadowRadius = v; previewView.invalidate(); saveProject(); }
                    }));
        }
        if (project.textEffect == LyricProject.EFFECT_PILL || project.textEffect == LyricProject.EFFECT_FRAME) {
            tabContent.addView(UiKit.sliderRow(this, "Opacidad de caja", 30, 255, project.boxAlpha, "", true,
                    new UiKit.FloatCallback() {
                        @Override public void onValue(float v) { project.boxAlpha = Math.round(v); previewView.invalidate(); saveProject(); }
                    }));
        }

        // Animation
        tabContent.addView(UiKit.sectionLabel(this, "ANIMACIÓN ENTRE FRASES"));
        HorizontalScrollView ha = new HorizontalScrollView(this);
        ha.setHorizontalScrollBarEnabled(false);
        LinearLayout anRow = new LinearLayout(this);
        anRow.setOrientation(LinearLayout.HORIZONTAL);
        for (int i = 0; i < LyricProject.ANIM_LABELS.length; i++) {
            final int am = i;
            TextView ch = UiKit.chip(this, LyricProject.ANIM_LABELS[i], project.animationMode == am);
            ch.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { project.animationMode = am; refreshAllVisuals(); }
            });
            anRow.addView(ch);
        }
        ha.addView(anRow);
        tabContent.addView(ha);

        // Numbers & overlays
        tabContent.addView(UiKit.sectionLabel(this, "NÚMEROS Y ELEMENTOS EXTRA"));
        tabContent.addView(UiKit.toggleRow(this, "Mostrar reloj / tiempo (00:12)", project.showTimer, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showTimer = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.toggleRow(this, "Mostrar número de línea (#01)", project.showLineNumber, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showLineNumber = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.toggleRow(this, "Cuenta regresiva (3 - 2 - 1)", project.showCountdown, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showCountdown = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.toggleRow(this, "Mostrar barra de progreso", project.showProgressBar, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showProgressBar = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.toggleRow(this, "Mostrar título arriba", project.showHeaderTitle, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showHeaderTitle = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.toggleRow(this, "Mostrar frase anterior y siguiente", project.showPrevNext, new UiKit.FloatCallback() {
            @Override public void onValue(float v) { project.showPrevNext = v > 0.5f; previewView.invalidate(); saveProject(); }
        }));
        tabContent.addView(UiKit.sliderRow(this, "Tamaño de los números", 0.45f, 1.80f, project.numberScale, "×", false,
                new UiKit.FloatCallback() {
                    @Override public void onValue(float v) { project.numberScale = v; previewView.invalidate(); saveProject(); }
                }));
    }

    // ==================== TAB 4: SINCRONIZACIÓN (AUTO LRCLIB + DESFASE GLOBAL + MANUAL) ====================
    private void buildSyncTab() {
        Button btnAutoSync = UiKit.gradientButton(this, "🔍 Buscar Letra YA Sincronizada (LRCLIB)", UiKit.ACCENT, 0xFF00B8D4);
        LinearLayout.LayoutParams asLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 44));
        asLp.bottomMargin = UiKit.dp(this, 8);
        btnAutoSync.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showLrclibSearchDialog(); }
        });
        tabContent.addView(btnAutoSync, asLp);

        if (project.lines != null && !project.lines.isEmpty()) {
            // Global offset bar: shifts ALL lines at once for intro differences!
            LinearLayout offCard = new LinearLayout(this);
            offCard.setOrientation(LinearLayout.VERTICAL);
            offCard.setBackground(UiKit.roundRect(UiKit.SURFACE, UiKit.dp(this, 12)));
            offCard.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));
            LinearLayout.LayoutParams oLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            oLp.bottomMargin = UiKit.dp(this, 10);
            offCard.setLayoutParams(oLp);

            offCard.addView(UiKit.label(this, "DESFASE GLOBAL (mueve TODA la letra a la vez)", UiKit.CYAN, 11, true));
            LinearLayout oRow = new LinearLayout(this);
            oRow.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams orLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            orLp.topMargin = UiKit.dp(this, 6);
            oRow.setLayoutParams(orLp);

            final long[] deltas = {-1000L, -500L, -100L, 100L, 500L, 1000L};
            final String[] dLabels = {"-1s", "-0.5s", "-0.1s", "+0.1s", "+0.5s", "+1s"};
            for (int i = 0; i < deltas.length; i++) {
                final long delta = deltas[i];
                final String lbl = dLabels[i];
                Button b = UiKit.pillButton(this, lbl, UiKit.CARD_HI, 0xFFFFFFFF);
                b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                b.setPadding(UiKit.dp(this, 4), 0, UiKit.dp(this, 4), 0);
                b.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { applyGlobalOffset(delta); }
                });
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 34), 1f);
                if (i < deltas.length - 1) blp.rightMargin = UiKit.dp(this, 4);
                oRow.addView(b, blp);
            }
            offCard.addView(oRow);
            tabContent.addView(offCard);
        }

        LinearLayout modeRow = new LinearLayout(this);
        modeRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView chTap = UiKit.chip(this, "⚡ Al Ritmo (1 Toque)", syncTapMode);
        chTap.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { syncTapMode = true; renderActiveTab(); }
        });
        TextView chList = UiKit.chip(this, "🎯 Ajuste Fino (Lista)", !syncTapMode);
        chList.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { syncTapMode = false; renderActiveTab(); }
        });
        modeRow.addView(chTap);
        modeRow.addView(chList);
        modeRow.setPadding(0, 0, 0, UiKit.dp(this, 8));
        tabContent.addView(modeRow);

        if (project.lines == null || project.lines.isEmpty()) {
            tabContent.addView(UiKit.label(this, "Toca el botón de arriba para buscar la letra ya sincronizada o pégala en «Letras».", UiKit.MUTED, 13.5f, false));
            return;
        }

        if (syncTapMode) {
            if (syncCursor >= project.lines.size()) syncCursor = 0;

            LinearLayout pad = new LinearLayout(this);
            pad.setOrientation(LinearLayout.VERTICAL);
            pad.setGravity(Gravity.CENTER_HORIZONTAL);
            pad.setBackground(UiKit.roundRectBorder(UiKit.SURFACE, UiKit.ACCENT, UiKit.dp(this, 1.5f), UiKit.dp(this, 16)));
            pad.setPadding(UiKit.dp(this, 14), UiKit.dp(this, 12), UiKit.dp(this, 14), UiKit.dp(this, 12));

            tvSyncClock = UiKit.label(this, LrcHelper.formatTimeTenths(playPosMs), UiKit.CYAN, 20, true);
            pad.addView(tvSyncClock);

            tvSyncProgress = UiKit.label(this, "Línea " + (syncCursor + 1) + " de " + project.lines.size(), UiKit.MUTED, 12, false);
            pad.addView(tvSyncProgress);

            tvSyncCurrent = UiKit.label(this, project.lines.get(syncCursor).text, 0xFFFFFFFF, 17, true);
            tvSyncCurrent.setGravity(Gravity.CENTER);
            tvSyncCurrent.setPadding(0, UiKit.dp(this, 10), 0, UiKit.dp(this, 4));
            pad.addView(tvSyncCurrent);

            String nextStr = (syncCursor + 1 < project.lines.size()) ? "Siguiente: " + project.lines.get(syncCursor + 1).text : "(Última línea)";
            tvSyncNext = UiKit.label(this, nextStr, 0xFF888CA8, 12.5f, false);
            tvSyncNext.setGravity(Gravity.CENTER);
            tvSyncNext.setPadding(0, 0, 0, UiKit.dp(this, 12));
            pad.addView(tvSyncNext);

            Button btnMark = UiKit.gradientButton(this, "⏱ MARCAR ESTA LÍNEA", 0xFF7C4DFF, 0xFFFF007F);
            btnMark.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            btnMark.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { markCurrentLine(); }
            });
            pad.addView(btnMark, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 56)));
            tabContent.addView(pad);

            // Control row
            LinearLayout ctrl = new LinearLayout(this);
            ctrl.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = UiKit.dp(this, 10);
            ctrl.setLayoutParams(clp);

            Button btnStart = UiKit.pillButton(this, "▶ Desde inicio", UiKit.CARD_HI, UiKit.SUCCESS);
            btnStart.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    syncCursor = 0;
                    seekAndPlay(project.trimStartMs);
                    updateSyncPad();
                }
            });
            LinearLayout.LayoutParams c1 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1.2f);
            c1.rightMargin = UiKit.dp(this, 6);
            ctrl.addView(btnStart, c1);

            Button btnUndo = UiKit.pillButton(this, "↶ Anterior", UiKit.CARD, 0xFFFFFFFF);
            btnUndo.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (syncCursor > 0) {
                        syncCursor--;
                        seekTo(Math.max(0L, project.lines.get(syncCursor).startMs - 500L));
                        updateSyncPad();
                    }
                }
            });
            LinearLayout.LayoutParams c2 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 40), 1f);
            c2.rightMargin = UiKit.dp(this, 6);
            ctrl.addView(btnUndo, c2);

            Button btnSpeed = UiKit.pillButton(this, playbackSpeed < 0.9f ? "0.75×" : "1.0×", UiKit.CARD, UiKit.CYAN);
            btnSpeed.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    playbackSpeed = playbackSpeed < 0.9f ? 1.0f : 0.75f;
                    applyPlaybackSpeed();
                    renderActiveTab();
                }
            });
            ctrl.addView(btnSpeed, new LinearLayout.LayoutParams(UiKit.dp(this, 64), UiKit.dp(this, 40)));
            tabContent.addView(ctrl);

            TextView hint = UiKit.label(this,
                    "1. Toca «▶ Desde inicio» para escuchar el MP3.\n2. Toca «MARCAR ESTA LÍNEA» justo cuando empiece cada frase.\n3. Si te adelantas, usa «↶ Anterior» o cambia a «Ajuste Fino».",
                    UiKit.MUTED, 11.5f, false);
            hint.setPadding(UiKit.dp(this, 4), UiKit.dp(this, 10), UiKit.dp(this, 4), 0);
            tabContent.addView(hint);
        } else {
            // Fine list mode
            for (int i = 0; i < project.lines.size(); i++) {
                final int idx = i;
                final LyricLine line = project.lines.get(i);
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.VERTICAL);
                row.setBackground(UiKit.roundRect(UiKit.CARD, UiKit.dp(this, 12)));
                row.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 8), UiKit.dp(this, 10), UiKit.dp(this, 8));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.bottomMargin = UiKit.dp(this, 7);
                row.setLayoutParams(rlp);

                TextView tvTxt = UiKit.label(this,
                        String.format(Locale.US, "#%02d  [%s]  %s", idx + 1, LrcHelper.formatLrcTime(line.startMs), line.text),
                        0xFFFFFFFF, 13, false);
                tvTxt.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { showEditLineDialog(idx); }
                });
                row.addView(tvTxt);

                LinearLayout btns = new LinearLayout(this);
                btns.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                blp.topMargin = UiKit.dp(this, 6);
                btns.setLayoutParams(blp);

                Button bPlay = UiKit.pillButton(this, "▶", UiKit.ACCENT, 0xFFFFFFFF);
                bPlay.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { seekAndPlay(line.startMs); }
                });
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(UiKit.dp(this, 44), UiKit.dp(this, 32));
                lp1.rightMargin = UiKit.dp(this, 6);
                btns.addView(bPlay, lp1);

                Button bMinus = UiKit.pillButton(this, "-0.1s", UiKit.CARD_HI, 0xFFFFFFFF);
                bMinus.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { nudgeLine(idx, -100L); }
                });
                LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 32), 1f);
                lp2.rightMargin = UiKit.dp(this, 5);
                btns.addView(bMinus, lp2);

                Button bPlus = UiKit.pillButton(this, "+0.1s", UiKit.CARD_HI, 0xFFFFFFFF);
                bPlus.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) { nudgeLine(idx, 100L); }
                });
                LinearLayout.LayoutParams lp3 = new LinearLayout.LayoutParams(0, UiKit.dp(this, 32), 1f);
                lp3.rightMargin = UiKit.dp(this, 5);
                btns.addView(bPlus, lp3);

                Button bNow = UiKit.pillButton(this, "Ahora", UiKit.CARD_HI, UiKit.CYAN);
                bNow.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        line.startMs = Math.max(0L, playPosMs);
                        LrcHelper.recomputeEndTimes(project.lines, project.durationMs);
                        refreshAllVisuals();
                    }
                });
                btns.addView(bNow, new LinearLayout.LayoutParams(0, UiKit.dp(this, 32), 1f));
                row.addView(btns);
                tabContent.addView(row);
            }
        }
    }

    private void markCurrentLine() {
        if (project.lines == null || project.lines.isEmpty()) return;
        if (!isPlaying) togglePlay();
        long now = Math.max(0L, playPosMs);
        project.lines.get(syncCursor).startMs = now;
        if (syncCursor > 0) {
            project.lines.get(syncCursor - 1).endMs = Math.max(project.lines.get(syncCursor - 1).startMs + 300L, now);
        }
        LrcHelper.recomputeEndTimes(project.lines, project.durationMs);
        saveProject();
        previewView.invalidate();

        if (syncCursor < project.lines.size() - 1) {
            syncCursor++;
            updateSyncPad();
        } else {
            project.lyricsSynced = true;
            saveProject();
            Toast.makeText(this, "🎉 ¡Todas las líneas sincronizadas!", Toast.LENGTH_SHORT).show();
            syncCursor = 0;
            updateSyncPad();
        }
    }

    private void nudgeLine(int idx, long deltaMs) {
        LyricLine l = project.lines.get(idx);
        l.startMs = Math.max(0L, l.startMs + deltaMs);
        LrcHelper.recomputeEndTimes(project.lines, project.durationMs);
        seekTo(l.startMs);
        refreshAllVisuals();
    }

    private void updateSyncPad() {
        if (tvSyncCurrent == null || project.lines == null || project.lines.isEmpty()) return;
        int i = Math.max(0, Math.min(project.lines.size() - 1, syncCursor));
        tvSyncProgress.setText("Línea " + (i + 1) + " de " + project.lines.size()
                + "  •  [" + LrcHelper.formatLrcTime(project.lines.get(i).startMs) + "]");
        tvSyncCurrent.setText(project.lines.get(i).text);
        tvSyncNext.setText(i + 1 < project.lines.size() ? "Siguiente: " + project.lines.get(i + 1).text : "(Última línea)");
    }

    // ==================== AUDIO PLAYBACK ====================
    private void prepareAudioIfPresent() {
        releasePlayer();
        if (project.audioPath == null || project.audioPath.isEmpty()) return;
        File f = new File(project.audioPath);
        if (!f.exists()) return;
        try {
            mediaPlayer = new MediaPlayer();
            mediaPlayer.setDataSource(f.getAbsolutePath());
            mediaPlayer.prepare();
            playerPrepared = true;
            long dur = mediaPlayer.getDuration();
            if (dur > 0) project.durationMs = dur;
            if (playPosMs < project.durationMs) {
                mediaPlayer.seekTo((int) playPosMs);
            }
            applyPlaybackSpeed();
        } catch (Exception e) {
            releasePlayer();
        }
    }

    private void applyPlaybackSpeed() {
        if (playerPrepared && mediaPlayer != null) {
            try {
                PlaybackParams pp = mediaPlayer.getPlaybackParams();
                pp.setSpeed(playbackSpeed);
                mediaPlayer.setPlaybackParams(pp);
                if (!isPlaying && mediaPlayer.isPlaying()) mediaPlayer.pause();
            } catch (Exception ignored) {}
        }
    }

    private void releasePlayer() {
        playerPrepared = false;
        if (mediaPlayer != null) {
            try { mediaPlayer.stop(); } catch (Exception ignored) {}
            try { mediaPlayer.release(); } catch (Exception ignored) {}
            mediaPlayer = null;
        }
    }

    private void togglePlay() {
        if (isPlaying) pausePlayback();
        else startPlayback();
    }

    private void startPlayback() {
        isPlaying = true;
        btnPlay.setText("❚❚");
        if (playPosMs >= project.getEffectiveTrimEnd() - 200L) {
            playPosMs = project.trimStartMs;
        }
        if (playerPrepared && mediaPlayer != null) {
            try {
                mediaPlayer.seekTo((int) playPosMs);
                mediaPlayer.start();
            } catch (Exception ignored) {}
        } else {
            syntheticStartPos = playPosMs;
            syntheticStartClock = SystemClock.elapsedRealtime();
        }
        handler.removeCallbacks(tickRunnable);
        handler.post(tickRunnable);
    }

    private void pausePlayback() {
        isPlaying = false;
        if (btnPlay != null) btnPlay.setText("▶");
        handler.removeCallbacks(tickRunnable);
        if (playerPrepared && mediaPlayer != null) {
            try {
                if (mediaPlayer.isPlaying()) mediaPlayer.pause();
            } catch (Exception ignored) {}
        }
    }

    private void seekTo(long ms) {
        playPosMs = Math.max(0L, Math.min(Math.max(1000L, project.durationMs), ms));
        if (playerPrepared && mediaPlayer != null) {
            try { mediaPlayer.seekTo((int) playPosMs); } catch (Exception ignored) {}
        } else {
            syntheticStartPos = playPosMs;
            syntheticStartClock = SystemClock.elapsedRealtime();
        }
        updatePlaybackUi();
    }

    private void seekAndPlay(long ms) {
        seekTo(ms);
        if (!isPlaying) startPlayback();
    }

    private void updatePlaybackUi() {
        int max = (int) Math.max(1000L, project.durationMs);
        if (seekBar != null && !userScrubbing) {
            seekBar.setMax(max);
            seekBar.setProgress((int) Math.min(max, playPosMs));
        }
        if (tvTime != null) tvTime.setText(LrcHelper.formatTimeShort(playPosMs));
        if (tvSyncClock != null) tvSyncClock.setText(LrcHelper.formatTimeTenths(playPosMs));
        float energy = isPlaying ? (float) (0.35 + 0.55 * Math.abs(Math.sin(playPosMs / 240.0))) : 0.25f;
        if (previewView != null) previewView.setPlaybackState(playPosMs, energy);
    }

    // ==================== DIALOGS & PICKERS ====================
    private void cycleAspectRatio() {
        if ("9:16".equals(project.aspectRatio)) project.aspectRatio = "16:9";
        else if ("16:9".equals(project.aspectRatio)) project.aspectRatio = "1:1";
        else project.aspectRatio = "9:16";
        tvRatioChip.setText(project.aspectRatio);
        previewView.requestLayout();
        refreshAllVisuals();
    }

    private void showRenameDialog() {
        final EditText et = new EditText(this);
        et.setText(project.title);
        et.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Título de la canción")
                .setView(et)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String t = et.getText().toString().trim();
                        if (!t.isEmpty()) {
                            project.title = t;
                            tvTopTitle.setText(t);
                            refreshAllVisuals();
                        }
                    }
                }).show();
    }

    private void showArtistDialog() {
        final EditText et = new EditText(this);
        et.setText(project.artist);
        et.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Nombre del artista")
                .setView(et)
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        project.artist = et.getText().toString().trim();
                        refreshAllVisuals();
                    }
                }).show();
    }

    private void showEditLineDialog(final int idx) {
        final LyricLine line = project.lines.get(idx);
        final EditText et = new EditText(this);
        et.setText(line.text);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        new AlertDialog.Builder(this)
                .setTitle("Editar línea #" + (idx + 1))
                .setView(et)
                .setNeutralButton("Borrar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        project.lines.remove(idx);
                        LrcHelper.recomputeEndTimes(project.lines, project.durationMs);
                        refreshAllVisuals();
                    }
                })
                .setNegativeButton("Cancelar", null)
                .setPositiveButton("Guardar", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) {
                        String s = et.getText().toString().trim();
                        if (!s.isEmpty()) {
                            line.text = s;
                            refreshAllVisuals();
                        }
                    }
                }).show();
    }

    private void openPicker(int reqCode, String mime, String[] extraMimes) {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType(mime);
        if (extraMimes != null) i.putExtra(Intent.EXTRA_MIME_TYPES, extraMimes);
        try {
            startActivityForResult(i, reqCode);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el selector", Toast.LENGTH_SHORT).show();
        }
    }

    private void exportLrcFile() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("text/plain");
        String name = project.title.replaceAll("[^a-zA-Z0-9_\\- ]", "").trim();
        if (name.isEmpty()) name = "letra";
        i.putExtra(Intent.EXTRA_TITLE, name + ".lrc");
        try {
            startActivityForResult(i, REQ_EXPORT_LRC);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo guardar el archivo LRC", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (req == REQ_MP3) {
                pausePlayback();
                String name = ProjectStore.getDisplayName(this, uri, "cancion.mp3");
                String path = ProjectStore.copyUriToProject(this, project.id, uri, "audio.mp3");
                project.audioPath = path;
                project.trimStartMs = 0L;
                project.trimEndMs = 0L;
                ProjectStore.populateAudioMetadata(project, path, name);
                tvTopTitle.setText(project.title);
                playPosMs = 0L;
                prepareAudioIfPresent();
                refreshAllVisuals();
                new AlertDialog.Builder(this)
                        .setTitle("🎵 MP3 cargado")
                        .setMessage("«" + project.title + "» listo.\n\n¿Quieres buscar la letra YA sincronizada automáticamente en internet (gratis)?")
                        .setNegativeButton("Más tarde", null)
                        .setPositiveButton("🔍 Buscar ahora", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) { showLrclibSearchDialog(); }
                        }).show();
            } else if (req == REQ_BG_IMAGE) {
                project.bgImagePath = ProjectStore.copyUriToProject(this, project.id, uri, "bg_image.bin");
                project.bgMode = LyricProject.BG_IMAGE;
                refreshAllVisuals();
                Toast.makeText(this, "Imagen de fondo cargada", Toast.LENGTH_SHORT).show();
            } else if (req == REQ_FONT) {
                project.customFontPath = ProjectStore.copyUriToProject(this, project.id, uri, "custom_font.ttf");
                project.fontId = -1;
                refreshAllVisuals();
                Toast.makeText(this, "Fuente personalizada cargada", Toast.LENGTH_SHORT).show();
            } else if (req == REQ_IMPORT_LYRICS) {
                String text = ProjectStore.readUriText(this, uri);
                applyLyricsText(text, false);
            } else if (req == REQ_EXPORT_LRC) {
                String lrc = LrcHelper.toLrc(project.title, project.artist, project.lines);
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os != null) {
                        os.write(lrc.getBytes(StandardCharsets.UTF_8));
                        os.flush();
                    }
                }
                Toast.makeText(this, "Archivo .LRC guardado", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Error: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    // ==================== REAL MP4 EXPORT FLOW ====================
    private void showExportDialog() {
        pausePlayback();
        saveProject();

        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(UiKit.SURFACE);
        int p = UiKit.dp(this, 16);
        box.setPadding(p, UiKit.dp(this, 12), p, UiKit.dp(this, 10));

        box.addView(UiKit.label(this, "🎬 Exportar Video MP4", 0xFFFFFFFF, 18, true));
        box.addView(UiKit.label(this, "Se guardará en tu Galería (Movies/VideoLetrasLG) sin marca de agua.", UiKit.MUTED, 12, false));

        // Format selector
        final boolean[] hdSel = {project.fullHd};
        final int[] fpsSel = {project.fps == 24 ? 24 : 30};
        final String[] ratioSel = {project.aspectRatio};

        box.addView(UiKit.sectionLabel(this, "FORMATO"));
        final LinearLayout rRow = new LinearLayout(this);
        rRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView[] rChips = new TextView[3];
        final String[] rVals = {"9:16", "16:9", "1:1"};
        final String[] rNames = {"9:16", "16:9", "1:1"};
        for (int i = 0; i < 3; i++) {
            final int idx = i;
            rChips[i] = UiKit.chip(this, rNames[i], rVals[i].equals(ratioSel[0]));
            rChips[i].setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    ratioSel[0] = rVals[idx];
                    for (int k = 0; k < 3; k++) {
                        rChips[k].setBackground(k == idx
                                ? UiKit.roundRectBorder(UiKit.ACCENT, UiKit.CYAN, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18))
                                : UiKit.roundRectBorder(UiKit.CARD, 0x33FFFFFF, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18)));
                        rChips[k].setTextColor(k == idx ? 0xFFFFFFFF : UiKit.MUTED);
                    }
                }
            });
            rRow.addView(rChips[i]);
        }
        box.addView(rRow);

        box.addView(UiKit.sectionLabel(this, "CALIDAD"));
        final LinearLayout qRow = new LinearLayout(this);
        qRow.setOrientation(LinearLayout.HORIZONTAL);
        final TextView ch720 = UiKit.chip(this, "720p Rápido", !hdSel[0]);
        final TextView ch1080 = UiKit.chip(this, "1080p Full HD", hdSel[0]);
        ch720.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hdSel[0] = false;
                ch720.setBackground(UiKit.roundRectBorder(UiKit.ACCENT, UiKit.CYAN, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18)));
                ch720.setTextColor(0xFFFFFFFF);
                ch1080.setBackground(UiKit.roundRectBorder(UiKit.CARD, 0x33FFFFFF, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18)));
                ch1080.setTextColor(UiKit.MUTED);
            }
        });
        ch1080.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hdSel[0] = true;
                ch1080.setBackground(UiKit.roundRectBorder(UiKit.ACCENT, UiKit.CYAN, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18)));
                ch1080.setTextColor(0xFFFFFFFF);
                ch720.setBackground(UiKit.roundRectBorder(UiKit.CARD, 0x33FFFFFF, UiKit.dp(EditorActivity.this, 1), UiKit.dp(EditorActivity.this, 18)));
                ch720.setTextColor(UiKit.MUTED);
            }
        });
        qRow.addView(ch720);
        qRow.addView(ch1080);
        box.addView(qRow);

        long startMs = project.trimStartMs;
        long endMs = project.getEffectiveTrimEnd();
        long durSec = Math.max(1L, (endMs - startMs) / 1000L);
        box.addView(UiKit.label(this, "Duración a exportar: " + LrcHelper.formatTimeShort(endMs - startMs) + " (" + durSec + "s)",
                UiKit.CYAN, 12.5f, true));

        final AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();

        Button btnFull = UiKit.gradientButton(this, "🎬 Exportar Video Completo", UiKit.ACCENT, 0xFF00B8D4);
        LinearLayout.LayoutParams fLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 46));
        fLp.topMargin = UiKit.dp(this, 14);
        btnFull.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                project.aspectRatio = ratioSel[0];
                project.fullHd = hdSel[0];
                project.fps = fpsSel[0];
                tvRatioChip.setText(project.aspectRatio);
                saveProject();
                dlg.dismiss();
                runVideoExport(project.trimStartMs, project.getEffectiveTrimEnd());
            }
        });
        box.addView(btnFull, fLp);

        Button btnTest = UiKit.pillButton(this, "⚡ Prueba Rápida (10 seg)", UiKit.CARD_HI, UiKit.CYAN);
        LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, UiKit.dp(this, 42));
        tLp.topMargin = UiKit.dp(this, 8);
        btnTest.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                project.aspectRatio = ratioSel[0];
                project.fullHd = hdSel[0];
                project.fps = fpsSel[0];
                saveProject();
                dlg.dismiss();
                long s = project.trimStartMs;
                long e = Math.min(project.getEffectiveTrimEnd(), s + 10_000L);
                runVideoExport(s, Math.max(s + 2000L, e));
            }
        });
        box.addView(btnTest, tLp);

        Button btnCancel = UiKit.pillButton(this, "Cerrar", Color.TRANSPARENT, UiKit.MUTED);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        box.addView(btnCancel);

        dlg.show();
    }

    private void runVideoExport(long startMs, long endMs) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.SURFACE);
        int p = UiKit.dp(this, 18);
        root.setPadding(p, p, p, p);

        final TextView tvStatus = UiKit.label(this, "Iniciando exportador…", 0xFFFFFFFF, 15, true);
        root.addView(tvStatus);

        final ProgressBar pb = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        pb.setMax(100);
        pb.setProgress(0);
        LinearLayout.LayoutParams pblp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pblp.topMargin = UiKit.dp(this, 12);
        pblp.bottomMargin = UiKit.dp(this, 12);
        root.addView(pb, pblp);

        final AlertDialog dlg = new AlertDialog.Builder(this)
                .setView(root)
                .setCancelable(false)
                .create();

        final VideoExporter[] expRef = new VideoExporter[1];
        Button btnCancel = UiKit.pillButton(this, "Cancelar", UiKit.CARD_HI, UiKit.DANGER);
        btnCancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (expRef[0] != null) expRef[0].cancel();
                tvStatus.setText("Cancelando…");
            }
        });
        root.addView(btnCancel);
        dlg.show();

        VideoExporter exporter = new VideoExporter(this, project, startMs, endMs, new VideoExporter.Callback() {
            @Override
            public void onProgress(int percent, String statusText) {
                pb.setProgress(percent);
                tvStatus.setText(statusText);
            }

            @Override
            public void onComplete(final Uri savedUri, String displayLocation) {
                dlg.dismiss();
                new AlertDialog.Builder(EditorActivity.this)
                        .setTitle("✅ ¡Video guardado!")
                        .setMessage("Tu video lyric ya está listo en tu Galería:\n\n" + displayLocation)
                        .setNegativeButton("Cerrar", null)
                        .setNeutralButton("📤 Compartir", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                Intent share = new Intent(Intent.ACTION_SEND);
                                share.setType("video/mp4");
                                share.putExtra(Intent.EXTRA_STREAM, savedUri);
                                share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(share, "Compartir video lyric"));
                            }
                        })
                        .setPositiveButton("▶ Ver Video", new DialogInterface.OnClickListener() {
                            @Override public void onClick(DialogInterface d, int w) {
                                try {
                                    Intent view = new Intent(Intent.ACTION_VIEW);
                                    view.setDataAndType(savedUri, "video/mp4");
                                    view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                    startActivity(view);
                                } catch (Exception e) {
                                    Toast.makeText(EditorActivity.this, "Abre tu app de Galería para verlo", Toast.LENGTH_LONG).show();
                                }
                            }
                        }).show();
            }

            @Override
            public void onError(String message) {
                dlg.dismiss();
                new AlertDialog.Builder(EditorActivity.this)
                        .setTitle("No se pudo exportar")
                        .setMessage(message)
                        .setPositiveButton("Entendido", null)
                        .show();
            }

            @Override
            public void onCancelled() {
                dlg.dismiss();
                Toast.makeText(EditorActivity.this, "Exportación cancelada", Toast.LENGTH_SHORT).show();
            }
        });
        expRef[0] = exporter;
        exporter.start();
    }

    // ==================== LRCLIB AUTO-SYNC & GLOBAL OFFSET (v1.1) ====================
    private void applyGlobalOffset(long deltaMs) {
        if (project.lines == null || project.lines.isEmpty()) return;
        LrcHelper.shiftAllLines(project.lines, deltaMs, project.durationMs);
        saveProject();
        previewView.invalidate();
        if (!syncTapMode) renderActiveTab();
        String sign = deltaMs > 0 ? "+" : "";
        Toast.makeText(this, "Toda la letra movida " + sign + String.format(Locale.US, "%.1fs", deltaMs / 1000.0),
                Toast.LENGTH_SHORT).show();
    }

    private void showLrclibSearchDialog() {
        String[] parts = LrclibClient.splitArtistTitle(project.title, project.artist);
        String defaultQuery = parts[0].isEmpty() ? parts[1] : (parts[0] + " - " + parts[1]);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundColor(UiKit.SURFACE);
        int p = UiKit.dp(this, 16);
        box.setPadding(p, UiKit.dp(this, 12), p, UiKit.dp(this, 8));

        box.addView(UiKit.label(this, "🔍 Buscar letra sincronizada", 0xFFFFFFFF, 17, true));
        box.addView(UiKit.label(this,
                "Gratis desde LRCLIB (sin cuenta). Los tiempos [00:12] NO aparecen en tu video.",
                UiKit.MUTED, 12, false));

        final EditText etQuery = new EditText(this);
        etQuery.setText(defaultQuery);
        etQuery.setHint("Artista - Nombre de la canción");
        etQuery.setHintTextColor(0xFF777799);
        etQuery.setTextColor(0xFFFFFFFF);
        etQuery.setSingleLine(true);
        etQuery.setBackground(UiKit.roundRectBorder(UiKit.CARD, 0x4400E5FF, UiKit.dp(this, 1), UiKit.dp(this, 10)));
        etQuery.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 10), UiKit.dp(this, 12), UiKit.dp(this, 10));
        LinearLayout.LayoutParams elp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        elp.topMargin = UiKit.dp(this, 12);
        box.addView(etQuery, elp);

        final AlertDialog dlg = new AlertDialog.Builder(this).setView(box).create();

        LinearLayout btns = new LinearLayout(this);
        btns.setOrientation(LinearLayout.HORIZONTAL);
        btns.setGravity(Gravity.END);
        LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        blp.topMargin = UiKit.dp(this, 14);
        btns.setLayoutParams(blp);

        Button bCancel = UiKit.pillButton(this, "Cerrar", Color.TRANSPARENT, UiKit.MUTED);
        bCancel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { dlg.dismiss(); }
        });
        btns.addView(bCancel);

        Button bSearch = UiKit.gradientButton(this, "Buscar ahora", UiKit.ACCENT, 0xFF00B8D4);
        bSearch.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String q = etQuery.getText().toString().trim();
                if (q.isEmpty()) {
                    Toast.makeText(EditorActivity.this, "Escribe el nombre de la canción", Toast.LENGTH_SHORT).show();
                    return;
                }
                dlg.dismiss();
                performLrclibSearch(q);
            }
        });
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, UiKit.dp(this, 40));
        slp.leftMargin = UiKit.dp(this, 8);
        btns.addView(bSearch, slp);
        box.addView(btns);
        dlg.show();
    }

    private void performLrclibSearch(final String query) {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.HORIZONTAL);
        root.setGravity(Gravity.CENTER_VERTICAL);
        root.setBackgroundColor(UiKit.SURFACE);
        int p = UiKit.dp(this, 18);
        root.setPadding(p, p, p, p);
        root.addView(new ProgressBar(this));
        TextView tv = UiKit.label(this, "Buscando letra sincronizada…", 0xFFFFFFFF, 14, true);
        tv.setPadding(UiKit.dp(this, 14), 0, 0, 0);
        root.addView(tv);

        final AlertDialog loading = new AlertDialog.Builder(this).setView(root).setCancelable(false).create();
        loading.show();

        final String artistHint = project.artist;
        final long durMs = project.durationMs;
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    final List<LrclibClient.Result> list = LrclibClient.search(query, artistHint, durMs);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            loading.dismiss();
                            if (list.isEmpty()) {
                                new AlertDialog.Builder(EditorActivity.this)
                                        .setTitle("Sin resultados")
                                        .setMessage("No encontramos «" + query + "» en LRCLIB.\n\nPrueba escribiendo solo «Artista Canción» sin paréntesis ni adornos.")
                                        .setNegativeButton("Cerrar", null)
                                        .setPositiveButton("Reintentar", new DialogInterface.OnClickListener() {
                                            @Override public void onClick(DialogInterface d, int w) { showLrclibSearchDialog(); }
                                        }).show();
                            } else {
                                showLrclibResultsDialog(list);
                            }
                        }
                    });
                } catch (final Exception e) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            loading.dismiss();
                            new AlertDialog.Builder(EditorActivity.this)
                                    .setTitle("Error de conexión")
                                    .setMessage("Revisa que tengas internet y vuelve a intentarlo.\n(" + e.getMessage() + ")")
                                    .setPositiveButton("Entendido", null)
                                    .show();
                        }
                    });
                }
            }
        }, "LrclibSearch").start();
    }

    private void showLrclibResultsDialog(final List<LrclibClient.Result> list) {
        final int maxShow = Math.min(12, list.size());
        final String[] labels = new String[maxShow];
        for (int i = 0; i < maxShow; i++) {
            LrclibClient.Result r = list.get(i);
            String badge = r.isSynced() ? "✅ SINCRONIZADA" : "Solo texto";
            String durInfo = r.durationMs > 0 ? LrcHelper.formatTimeShort(r.durationMs) : "--:--";
            if (project.durationMs > 5000L && r.durationMs > 0) {
                long diffSec = Math.round((r.durationMs - project.durationMs) / 1000.0);
                if (Math.abs(diffSec) <= 2) durInfo += " ✓ igual";
                else durInfo += (diffSec > 0 ? " (+" + diffSec + "s)" : " (" + diffSec + "s)");
            }
            labels[i] = badge + "  •  " + durInfo + "\n" + r.trackName + " — " + r.artistName;
        }

        new AlertDialog.Builder(this)
                .setTitle("Elige la mejor coincidencia")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LrclibClient.Result picked = list.get(which);
                        if (picked.isSynced()) {
                            LrcHelper.ParseResult pr = LrcHelper.parse(picked.syncedLyrics, project.durationMs);
                            project.lines = pr.lines;
                            project.lyricsSynced = true;
                            if (!picked.trackName.isEmpty() && project.title.startsWith("Nuevo")) {
                                project.title = picked.trackName;
                                tvTopTitle.setText(project.title);
                            }
                            if (!picked.artistName.isEmpty() && (project.artist.isEmpty() || "Artista".equals(project.artist))) {
                                project.artist = picked.artistName;
                            }
                            if (!pr.lines.isEmpty()) seekTo(pr.lines.get(0).startMs + 200L);
                            syncCursor = 0;
                            refreshAllVisuals();
                            Toast.makeText(EditorActivity.this,
                                    "🎉 ¡Listo! " + pr.lines.size() + " líneas sincronizadas automáticamente",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            applyLyricsText(picked.plainLyrics, true);
                        }
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }
}
