package com.lg.videoletras;

import android.content.Context;
import android.database.Cursor;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.provider.OpenableColumns;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

public final class ProjectStore {
    private static final String DIR_PROJECTS = "projects";
    private static final String FILE_JSON = "project.json";

    private ProjectStore() {}

    public static File getProjectsRoot(Context ctx) {
        File dir = new File(ctx.getFilesDir(), DIR_PROJECTS);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File getProjectDir(Context ctx, String projectId) {
        File dir = new File(getProjectsRoot(ctx), projectId);
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static void save(Context ctx, LyricProject project) {
        try {
            project.updatedAt = System.currentTimeMillis();
            File dir = getProjectDir(ctx, project.id);
            File target = new File(dir, FILE_JSON);
            File tmp = new File(dir, FILE_JSON + ".tmp");
            byte[] data = project.toJson().toString(2).getBytes(StandardCharsets.UTF_8);
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
                fos.flush();
            }
            if (!tmp.renameTo(target)) {
                try (FileOutputStream fos = new FileOutputStream(target)) {
                    fos.write(data);
                }
                tmp.delete();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static LyricProject load(Context ctx, String projectId) {
        try {
            File f = new File(getProjectDir(ctx, projectId), FILE_JSON);
            if (!f.exists()) return null;
            String text = readFileUtf8(f);
            return LyricProject.fromJson(new JSONObject(text));
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    public static List<LyricProject> listAll(Context ctx) {
        List<LyricProject> out = new ArrayList<LyricProject>();
        File root = getProjectsRoot(ctx);
        File[] children = root.listFiles();
        if (children == null) return out;
        for (File c : children) {
            if (!c.isDirectory()) continue;
            File jf = new File(c, FILE_JSON);
            if (!jf.exists()) continue;
            try {
                LyricProject p = LyricProject.fromJson(new JSONObject(readFileUtf8(jf)));
                out.add(p);
            } catch (Exception ignored) {}
        }
        Collections.sort(out, new Comparator<LyricProject>() {
            @Override
            public int compare(LyricProject a, LyricProject b) {
                return Long.compare(b.updatedAt, a.updatedAt);
            }
        });
        return out;
    }

    public static LyricProject duplicate(Context ctx, LyricProject src) {
        LyricProject copy = src.copy();
        copy.id = UUID.randomUUID().toString().substring(0, 8);
        copy.title = src.title + " (copia)";
        copy.createdAt = System.currentTimeMillis();
        copy.updatedAt = copy.createdAt;
        File dstDir = getProjectDir(ctx, copy.id);
        copy.audioPath = copyAssetFile(src.audioPath, dstDir, "audio.mp3");
        copy.bgImagePath = copyAssetFile(src.bgImagePath, dstDir, "bg_image.bin");
        copy.customFontPath = copyAssetFile(src.customFontPath, dstDir, "custom_font.ttf");
        save(ctx, copy);
        return copy;
    }

    private static String copyAssetFile(String srcPath, File dstDir, String name) {
        if (srcPath == null || srcPath.isEmpty()) return "";
        File src = new File(srcPath);
        if (!src.exists()) return "";
        File dst = new File(dstDir, name);
        try (InputStream in = new FileInputStream(src);
             FileOutputStream out = new FileOutputStream(dst)) {
            byte[] buf = new byte[16 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return dst.getAbsolutePath();
        } catch (Exception e) {
            return "";
        }
    }

    public static void delete(Context ctx, String projectId) {
        File dir = new File(getProjectsRoot(ctx), projectId);
        deleteRecursive(dir);
    }

    private static void deleteRecursive(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File c : children) deleteRecursive(c);
            }
        }
        f.delete();
    }

    public static String copyUriToProject(Context ctx, String projectId, Uri uri, String targetName) throws Exception {
        File dst = new File(getProjectDir(ctx, projectId), targetName);
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(dst)) {
            if (in == null) throw new Exception("No se pudo abrir el archivo seleccionado");
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
        }
        return dst.getAbsolutePath();
    }

    public static String readUriText(Context ctx, Uri uri) throws Exception {
        try (InputStream in = ctx.getContentResolver().openInputStream(uri);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            if (in == null) throw new Exception("No se pudo leer el archivo");
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    public static String getDisplayName(Context ctx, Uri uri, String fallback) {
        try (Cursor cursor = ctx.getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0) {
                    String name = cursor.getString(idx);
                    if (name != null && !name.trim().isEmpty()) return name;
                }
            }
        } catch (Exception ignored) {}
        return fallback;
    }

    public static void populateAudioMetadata(LyricProject project, String filePath, String fallbackName) {
        MediaMetadataRetriever mmr = new MediaMetadataRetriever();
        try {
            mmr.setDataSource(filePath);
            String dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (dur != null) {
                long ms = Long.parseLong(dur);
                if (ms > 0) project.durationMs = ms;
            }
            String title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE);
            String artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST);
            if (title != null && !title.trim().isEmpty()) {
                project.title = title.trim();
            } else if (fallbackName != null && !fallbackName.trim().isEmpty()) {
                project.title = stripExtension(fallbackName.trim());
            }
            if (artist != null && !artist.trim().isEmpty()) {
                project.artist = artist.trim();
            }
        } catch (Exception ignored) {
            if (fallbackName != null && !fallbackName.trim().isEmpty()) {
                project.title = stripExtension(fallbackName.trim());
            }
        } finally {
            try { mmr.release(); } catch (Exception ignored) {}
        }
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    private static String readFileUtf8(File f) throws Exception {
        try (FileInputStream fis = new FileInputStream(f);
             ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return new String(bos.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
