package com.lg.videoletras;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Free, zero-API-key LRCLIB client to fetch real pre-synced .LRC lyrics.
 * Also includes pure-Java filename/title cleaners and JSON parsers for unit testing.
 */
public final class LrclibClient {
    private static final String BASE = "https://lrclib.net/api";
    private static final String USER_AGENT = "VideoLetrasLG/1.1 (https://github.com/luisgamez7/video-letras-lg)";

    private static final Pattern EXT_PATTERN = Pattern.compile("\\.(mp3|m4a|wav|flac|ogg|aac)$", Pattern.CASE_INSENSITIVE);
    private static final Pattern BRACKETS_NOISE = Pattern.compile(
            "[\\(\\[]\\s*(official|oficial|video|audio|lyric|lyrics|letra|letras|visualizer|hd|4k|hq|mv|mp3|descargar|free|live|en vivo|remaster\\w*|version|versión|feat\\.?[^\\)\\]]*|ft\\.?[^\\)\\]]*)[^\\)\\]]*[\\)\\]]",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern URL_NOISE = Pattern.compile("(www\\.\\S+|y2mate\\S*|mp3\\S*\\.com)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MULTI_SPACE = Pattern.compile("\\s+");

    private LrclibClient() {}

    public static class Result {
        public int id;
        public String trackName = "";
        public String artistName = "";
        public String albumName = "";
        public long durationMs = 0L;
        public String syncedLyrics = "";
        public String plainLyrics = "";

        public boolean isSynced() {
            return syncedLyrics != null && !syncedLyrics.trim().isEmpty();
        }
    }

    public static String cleanQuery(String raw) {
        if (raw == null) return "";
        String s = raw.trim();
        s = EXT_PATTERN.matcher(s).replaceAll("");
        s = URL_NOISE.matcher(s).replaceAll(" ");
        s = BRACKETS_NOISE.matcher(s).replaceAll(" ");
        s = s.replace('_', ' ');
        // Strip leading track numbers like "01 - " or "03. "
        s = s.replaceAll("^\\d{1,3}\\s*[\\-\\.]\\s*", "");
        s = MULTI_SPACE.matcher(s).replaceAll(" ").trim();
        // Remove trailing stray dash
        while (s.endsWith("-") || s.endsWith("–")) {
            s = s.substring(0, s.length() - 1).trim();
        }
        return s;
    }

    /**
     * Returns [artist, title]. Splits "Artist - Title" automatically if artist is blank/generic.
     */
    public static String[] splitArtistTitle(String rawTitle, String rawArtist) {
        String title = cleanQuery(rawTitle);
        String artist = cleanQuery(rawArtist);
        if (artist.equalsIgnoreCase("Artista") || artist.equalsIgnoreCase("<unknown>")
                || artist.equalsIgnoreCase("Unknown Artist") || artist.equalsIgnoreCase("Desconocido")
                || artist.contains("Toca MP3")) {
            artist = "";
        }
        if (artist.isEmpty()) {
            int dash = title.indexOf(" - ");
            if (dash < 0) dash = title.indexOf(" – ");
            if (dash > 0 && dash < title.length() - 3) {
                artist = title.substring(0, dash).trim();
                title = title.substring(dash + 3).trim();
            }
        }
        return new String[]{artist, title};
    }

    public static List<Result> search(String rawQuery, String optionalArtist, long mp3DurationMs) throws Exception {
        List<Result> results = new ArrayList<Result>();
        String cleaned = cleanQuery(rawQuery);
        if (cleaned.isEmpty()) return results;

        String[] parts = splitArtistTitle(cleaned, optionalArtist);
        String artist = parts[0];
        String title = parts[1];

        // 1) Try exact match first when we have artist + title + duration
        if (!artist.isEmpty() && !title.isEmpty() && mp3DurationMs > 5000L) {
            try {
                long sec = Math.round(mp3DurationMs / 1000.0);
                String exactUrl = BASE + "/get?artist_name=" + enc(artist)
                        + "&track_name=" + enc(title)
                        + "&duration=" + sec;
                String json = httpGet(exactUrl);
                if (json != null && !json.trim().isEmpty()) {
                    Result exact = parseOne(new JSONObject(json));
                    if (exact != null && (exact.isSynced() || !exact.plainLyrics.isEmpty())) {
                        results.add(exact);
                    }
                }
            } catch (Exception ignored) {
                // Fall back to fuzzy search below
            }
        }

        // 2) Full search query
        String q = (!artist.isEmpty() && !title.isEmpty()) ? (artist + " " + title) : cleaned;
        addSearchResults(results, BASE + "/search?q=" + enc(q));

        // 3) If nothing found and we had artist+title, retry with title only
        if (results.isEmpty() && !title.isEmpty() && !title.equalsIgnoreCase(q)) {
            addSearchResults(results, BASE + "/search?q=" + enc(title));
        }

        sortResults(results, mp3DurationMs);
        return results;
    }

    private static void addSearchResults(List<Result> out, String url) throws Exception {
        String body = httpGet(url);
        if (body == null || body.trim().isEmpty()) return;
        JSONArray arr = new JSONArray(body);
        for (int i = 0; i < arr.length(); i++) {
            JSONObject obj = arr.optJSONObject(i);
            Result r = parseOne(obj);
            if (r == null) continue;
            if (!r.isSynced() && (r.plainLyrics == null || r.plainLyrics.trim().isEmpty())) continue;
            boolean dup = false;
            for (Result existing : out) {
                if (existing.id == r.id && r.id != 0) {
                    dup = true;
                    break;
                }
            }
            if (!dup) out.add(r);
        }
    }

    public static Result parseOne(JSONObject obj) {
        if (obj == null) return null;
        Result r = new Result();
        r.id = obj.optInt("id", 0);
        r.trackName = obj.optString("trackName", "");
        r.artistName = obj.optString("artistName", "");
        r.albumName = obj.optString("albumName", "");
        double durSec = obj.optDouble("duration", 0.0);
        r.durationMs = Math.round(durSec * 1000.0);
        r.syncedLyrics = obj.isNull("syncedLyrics") ? "" : obj.optString("syncedLyrics", "");
        r.plainLyrics = obj.isNull("plainLyrics") ? "" : obj.optString("plainLyrics", "");
        return r;
    }

    public static void sortResults(List<Result> results, final long targetDurMs) {
        Collections.sort(results, new Comparator<Result>() {
            @Override
            public int compare(Result a, Result b) {
                // Synced lyrics ALWAYS first!
                boolean sa = a.isSynced();
                boolean sb = b.isSynced();
                if (sa != sb) return sa ? -1 : 1;
                // Closest duration to user's MP3 first
                if (targetDurMs > 0 && a.durationMs > 0 && b.durationMs > 0) {
                    long da = Math.abs(a.durationMs - targetDurMs);
                    long db = Math.abs(b.durationMs - targetDurMs);
                    return Long.compare(da, db);
                }
                return 0;
            }
        });
    }

    private static String enc(String s) throws Exception {
        return URLEncoder.encode(s == null ? "" : s.trim(), "UTF-8");
    }

    private static String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = null;
        try {
            URL url = new URL(urlStr);
            conn = (HttpURLConnection) url.openConnection();
            conn.setRequestMethod("GET");
            conn.setRequestProperty("User-Agent", USER_AGENT);
            conn.setRequestProperty("Accept", "application/json");
            conn.setConnectTimeout(10_000);
            conn.setReadTimeout(12_000);
            int code = conn.getResponseCode();
            if (code == 404) return "";
            if (code < 200 || code >= 300) {
                throw new Exception("Servidor respondió código " + code);
            }
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                return new String(bos.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            if (conn != null) conn.disconnect();
        }
    }
}
