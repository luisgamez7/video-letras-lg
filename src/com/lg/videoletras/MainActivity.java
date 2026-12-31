package com.lg.videoletras;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_PICK_MP3_HOME = 101;
    private LinearLayout projectsContainer;
    private TextView tvCount;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        ensureStarterIfEmpty();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshProjects();
    }

    private void ensureStarterIfEmpty() {
        if (ProjectStore.listAll(this).isEmpty()) {
            LyricProject demo = LyricProject.createStarterProject();
            ProjectStore.save(this, demo);
        }
        refreshProjects();
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(UiKit.BG);

        // Hero header
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.VERTICAL);
        header.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 22), UiKit.dp(this, 20), UiKit.dp(this, 18));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF1F1246, 0xFF0E1D38, 0xFF0D0D14});
        header.setBackground(heroBg);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView logo = new TextView(this);
        logo.setText("🎬");
        logo.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        logo.setPadding(0, 0, UiKit.dp(this, 10), 0);
        titleRow.addView(logo);

        LinearLayout titleCol = new LinearLayout(this);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        titleCol.addView(UiKit.label(this, "Video Letras LG", 0xFFFFFFFF, 24, true));
        titleCol.addView(UiKit.label(this, "Crea video lyrics con tus MP3, rápido y fácil", UiKit.CYAN, 12.5f, false));
        titleRow.addView(titleCol, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = UiKit.label(this, "v1.1", 0xFFFFFFFF, 11, true);
        badge.setBackground(UiKit.roundRectBorder(0x337C4DFF, UiKit.CYAN, UiKit.dp(this, 1), UiKit.dp(this, 12)));
        badge.setPadding(UiKit.dp(this, 10), UiKit.dp(this, 4), UiKit.dp(this, 10), UiKit.dp(this, 4));
        titleRow.addView(badge);
        header.addView(titleRow);

        // Quick action buttons
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actLp.topMargin = UiKit.dp(this, 16);
        actions.setLayoutParams(actLp);

        Button btnMp3 = UiKit.gradientButton(this, "🎵 Subir MP3 y Crear", UiKit.ACCENT, 0xFF00B8D4);
        btnMp3.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pickMp3AndCreate();
            }
        });
        LinearLayout.LayoutParams b1Lp = new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1.4f);
        b1Lp.rightMargin = UiKit.dp(this, 8);
        actions.addView(btnMp3, b1Lp);

        Button btnBlank = UiKit.pillButton(this, "＋ En blanco", UiKit.CARD_HI, 0xFFFFFFFF);
        btnBlank.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LyricProject p = LyricProject.createStarterProject();
                p.title = "Nuevo Video Lyric";
                p.artist = "";
                ProjectStore.save(MainActivity.this, p);
                openEditor(p.id);
            }
        });
        actions.addView(btnBlank, new LinearLayout.LayoutParams(0, UiKit.dp(this, 48), 1f));
        header.addView(actions);

        root.addView(header);

        // Projects header bar
        LinearLayout listHdr = new LinearLayout(this);
        listHdr.setOrientation(LinearLayout.HORIZONTAL);
        listHdr.setGravity(Gravity.CENTER_VERTICAL);
        listHdr.setPadding(UiKit.dp(this, 20), UiKit.dp(this, 12), UiKit.dp(this, 20), UiKit.dp(this, 6));
        TextView tvMy = UiKit.label(this, "MIS PROYECTOS", UiKit.MUTED, 12, true);
        tvMy.setLetterSpacing(0.08f);
        listHdr.addView(tvMy, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        tvCount = UiKit.label(this, "", UiKit.CYAN, 12, true);
        listHdr.addView(tvCount);
        root.addView(listHdr);

        // Scrollable project list
        ScrollView sv = new ScrollView(this);
        projectsContainer = new LinearLayout(this);
        projectsContainer.setOrientation(LinearLayout.VERTICAL);
        projectsContainer.setPadding(UiKit.dp(this, 16), UiKit.dp(this, 4), UiKit.dp(this, 16), UiKit.dp(this, 20));
        sv.addView(projectsContainer);
        root.addView(sv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Footer
        TextView footer = UiKit.label(this,
                "100% gratis • Sin anuncios • Sin marca de agua • LRCLIB opcional",
                0xFF757996, 11, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 8), UiKit.dp(this, 12), UiKit.dp(this, 12));
        footer.setBackgroundColor(0xFF0A0A10);
        root.addView(footer);

        setContentView(root);
    }

    private void pickMp3AndCreate() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
        i.setType("audio/*");
        i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"audio/mpeg", "audio/mp3", "audio/*"});
        try {
            startActivityForResult(i, REQ_PICK_MP3_HOME);
        } catch (Exception e) {
            Toast.makeText(this, "No se pudo abrir el selector de archivos", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_PICK_MP3_HOME && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            try {
                LyricProject p = new LyricProject();
                String displayName = ProjectStore.getDisplayName(this, uri, "cancion.mp3");
                String path = ProjectStore.copyUriToProject(this, p.id, uri, "audio.mp3");
                p.audioPath = path;
                ProjectStore.populateAudioMetadata(p, path, displayName);
                p.lines.add(new LyricLine("Toca la pestaña Letras para escribir o pegar la letra", 1000L, 6000L));
                ProjectStore.save(this, p);
                Toast.makeText(this, "Canción cargada: " + p.title, Toast.LENGTH_SHORT).show();
                openEditor(p.id);
            } catch (Exception e) {
                Toast.makeText(this, "Error al cargar el MP3: " + e.getMessage(), Toast.LENGTH_LONG).show();
            }
        }
    }

    private void refreshProjects() {
        if (projectsContainer == null) return;
        projectsContainer.removeAllViews();
        List<LyricProject> list = ProjectStore.listAll(this);
        tvCount.setText(list.size() + (list.size() == 1 ? " proyecto" : " proyectos"));

        if (list.isEmpty()) {
            TextView empty = UiKit.label(this,
                    "Aún no tienes proyectos.\nToca «Subir MP3 y Crear» para hacer tu primer video lyric.",
                    UiKit.MUTED, 14, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(UiKit.dp(this, 24), UiKit.dp(this, 48), UiKit.dp(this, 24), UiKit.dp(this, 48));
            projectsContainer.addView(empty);
            return;
        }

        SimpleDateFormat sdf = new SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault());
        for (final LyricProject p : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackground(UiKit.roundRectBorder(UiKit.SURFACE, 0x22FFFFFF, UiKit.dp(this, 1), UiKit.dp(this, 16)));
            card.setPadding(UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12), UiKit.dp(this, 12));
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.bottomMargin = UiKit.dp(this, 10);
            card.setLayoutParams(clp);

            // Color thumbnail showing the project's actual screen & letter colors!
            TextView thumb = new TextView(this);
            thumb.setText("Aa");
            thumb.setTextColor(p.textColor);
            thumb.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            thumb.setTypeface(null, Typeface.BOLD);
            thumb.setGravity(Gravity.CENTER);
            GradientDrawable tbg = p.bgMode == LyricProject.BG_GRADIENT
                    ? new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{p.bgColor1, p.bgColor2})
                    : UiKit.roundRect(p.bgColor1, UiKit.dp(this, 12));
            tbg.setCornerRadius(UiKit.dp(this, 12));
            tbg.setStroke(UiKit.dp(this, 1), 0x44FFFFFF);
            thumb.setBackground(tbg);
            LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(UiKit.dp(this, 58), UiKit.dp(this, 68));
            tLp.rightMargin = UiKit.dp(this, 12);
            card.addView(thumb, tLp);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            TextView tvTitle = UiKit.label(this, p.title, 0xFFFFFFFF, 15.5f, true);
            tvTitle.setSingleLine(true);
            info.addView(tvTitle);

            String sub = (p.artist != null && !p.artist.trim().isEmpty() ? p.artist + " • " : "")
                    + LrcHelper.formatTimeShort(p.durationMs);
            info.addView(UiKit.label(this, sub, UiKit.MUTED, 12, false));

            boolean hasMp3 = p.audioPath != null && !p.audioPath.isEmpty() && new java.io.File(p.audioPath).exists();
            String meta = (hasMp3 ? "🎵 MP3  " : "📝 Demo  ")
                    + p.aspectRatio + "  •  "
                    + (p.lines != null ? p.lines.size() : 0) + " líneas  •  "
                    + sdf.format(new Date(p.updatedAt));
            TextView tvMeta = UiKit.label(this, meta, hasMp3 ? UiKit.CYAN : 0xFFFFD54F, 11, false);
            tvMeta.setPadding(0, UiKit.dp(this, 3), 0, 0);
            info.addView(tvMeta);
            card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            Button btnMore = UiKit.pillButton(this, "⋮", UiKit.CARD, 0xFFFFFFFF);
            btnMore.setPadding(UiKit.dp(this, 10), 0, UiKit.dp(this, 10), 0);
            btnMore.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showProjectMenu(p);
                }
            });
            card.addView(btnMore, new LinearLayout.LayoutParams(UiKit.dp(this, 36), UiKit.dp(this, 36)));

            card.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openEditor(p.id);
                }
            });
            projectsContainer.addView(card);
        }
    }

    private void showProjectMenu(final LyricProject p) {
        final String[] opts = {"✏️ Abrir editor", "📋 Duplicar proyecto", "🗑️ Eliminar"};
        new AlertDialog.Builder(this)
                .setTitle(p.title)
                .setItems(opts, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        if (which == 0) {
                            openEditor(p.id);
                        } else if (which == 1) {
                            ProjectStore.duplicate(MainActivity.this, p);
                            refreshProjects();
                            Toast.makeText(MainActivity.this, "Proyecto duplicado", Toast.LENGTH_SHORT).show();
                        } else if (which == 2) {
                            new AlertDialog.Builder(MainActivity.this)
                                    .setTitle("¿Eliminar proyecto?")
                                    .setMessage("Se borrará «" + p.title + "» de la app. (Tu MP3 original en el teléfono no se toca.)")
                                    .setNegativeButton("Cancelar", null)
                                    .setPositiveButton("Eliminar", new DialogInterface.OnClickListener() {
                                        @Override
                                        public void onClick(DialogInterface d, int w) {
                                            ProjectStore.delete(MainActivity.this, p.id);
                                            refreshProjects();
                                        }
                                    }).show();
                        }
                    }
                }).show();
    }

    private void openEditor(String projectId) {
        Intent i = new Intent(this, EditorActivity.class);
        i.putExtra("project_id", projectId);
        startActivity(i);
    }
}
