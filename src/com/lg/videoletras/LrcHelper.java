package com.lg.videoletras;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure Java LRC / plain text lyrics parser, exporter, and timing helpers.
 * Safe to run directly on JVM for unit testing as well as on Android.
 */
public final class LrcHelper {
    private static final Pattern TAG_PATTERN = Pattern.compile("\\[(\\d{1,3}):(\\d{2})(?:[.:](\\d{1,3}))?\\]");
    private static final Pattern META_TITLE = Pattern.compile("^\\[ti:(.+)\\]$", Pattern.CASE_INSENSITIVE);
    private static final Pattern META_ARTIST = Pattern.compile("^\\[ar:(.+)\\]$", Pattern.CASE_INSENSITIVE);
    private static final Pattern META_OFFSET = Pattern.compile("^\\[offset:([+-]?\\d+)\\]$", Pattern.CASE_INSENSITIVE);

    private LrcHelper() {}

    public static class ParseResult {
        public String title = "";
        public String artist = "";
        public List<LyricLine> lines = new ArrayList<LyricLine>();
        public boolean hadTimestamps = false;
    }

    public static ParseResult parse(String raw, long totalDurationMs) {
        ParseResult res = new ParseResult();
        if (raw == null || raw.trim().isEmpty()) {
            return res;
        }
        String normalized = raw.replace("\r\n", "\n").replace("\r", "\n");
        String[] rows = normalized.split("\n");
        long offsetMs = 0L;
        List<LyricLine> timed = new ArrayList<LyricLine>();
        List<String> plain = new ArrayList<String>();

        for (String row : rows) {
            String trimmed = row.trim();
            if (trimmed.isEmpty()) continue;

            Matcher mTitle = META_TITLE.matcher(trimmed);
            if (mTitle.matches()) {
                res.title = mTitle.group(1).trim();
                continue;
            }
            Matcher mArtist = META_ARTIST.matcher(trimmed);
            if (mArtist.matches()) {
                res.artist = mArtist.group(1).trim();
                continue;
            }
            Matcher mOffset = META_OFFSET.matcher(trimmed);
            if (mOffset.matches()) {
                try {
                    offsetMs = Long.parseLong(mOffset.group(1));
                } catch (NumberFormatException ignored) {}
                continue;
            }

            Matcher m = TAG_PATTERN.matcher(trimmed);
            List<Long> stamps = new ArrayList<Long>();
            int lastEnd = 0;
            while (m.find()) {
                long mins = Long.parseLong(m.group(1));
                long secs = Long.parseLong(m.group(2));
                String frac = m.group(3);
                long ms = 0L;
                if (frac != null) {
                    if (frac.length() == 1) ms = Long.parseLong(frac) * 100L;
                    else if (frac.length() == 2) ms = Long.parseLong(frac) * 10L;
                    else ms = Long.parseLong(frac.substring(0, 3));
                }
                long stamp = Math.max(0L, mins * 60_000L + secs * 1_000L + ms + offsetMs);
                stamps.add(stamp);
                lastEnd = m.end();
            }

            if (!stamps.isEmpty()) {
                res.hadTimestamps = true;
                String lyricText = trimmed.substring(lastEnd).trim();
                if (!lyricText.isEmpty()) {
                    for (Long s : stamps) {
                        timed.add(new LyricLine(lyricText, s, s + 3000L));
                    }
                }
            } else {
                // Skip unknown metadata tags like [al:...], [by:...]
                if (!(trimmed.startsWith("[") && trimmed.endsWith("]") && trimmed.contains(":"))) {
                    plain.add(trimmed);
                }
            }
        }

        if (res.hadTimestamps && !timed.isEmpty()) {
            Collections.sort(timed, new Comparator<LyricLine>() {
                @Override
                public int compare(LyricLine a, LyricLine b) {
                    return Long.compare(a.startMs, b.startMs);
                }
            });
            recomputeEndTimes(timed, totalDurationMs);
            res.lines = timed;
        } else {
            long dur = totalDurationMs > 0 ? totalDurationMs : Math.max(30_000L, plain.size() * 4_000L);
            res.lines = distributeEvenly(plain, 1000L, Math.max(4000L, dur - 1000L));
        }
        return res;
    }

    public static List<LyricLine> distributeEvenly(List<String> texts, long startMs, long endMs) {
        List<LyricLine> out = new ArrayList<LyricLine>();
        List<String> clean = new ArrayList<String>();
        for (String t : texts) {
            if (t != null && !t.trim().isEmpty()) clean.add(t.trim());
        }
        if (clean.isEmpty()) return out;
        long span = Math.max(clean.size() * 1000L, endMs - startMs);
        double step = (double) span / clean.size();
        for (int i = 0; i < clean.size(); i++) {
            long s = startMs + Math.round(i * step);
            long e = startMs + Math.round((i + 1) * step);
            if (e <= s) e = s + 1000L;
            out.add(new LyricLine(clean.get(i), s, e));
        }
        return out;
    }

    public static void redistributeExisting(List<LyricLine> lines, long startMs, long endMs) {
        if (lines == null || lines.isEmpty()) return;
        long safeStart = Math.max(0L, startMs);
        long safeEnd = Math.max(safeStart + lines.size() * 1000L, endMs);
        double step = (double) (safeEnd - safeStart) / lines.size();
        for (int i = 0; i < lines.size(); i++) {
            long s = safeStart + Math.round(i * step);
            long e = safeStart + Math.round((i + 1) * step);
            lines.get(i).startMs = s;
            lines.get(i).endMs = Math.max(s + 500L, e);
        }
    }

    public static void recomputeEndTimes(List<LyricLine> lines, long totalDurationMs) {
        if (lines == null || lines.isEmpty()) return;
        for (int i = 0; i < lines.size(); i++) {
            LyricLine cur = lines.get(i);
            if (i < lines.size() - 1) {
                long nextStart = lines.get(i + 1).startMs;
                cur.endMs = Math.max(cur.startMs + 300L, nextStart);
            } else {
                long fallback = cur.startMs + 4000L;
                if (totalDurationMs > cur.startMs + 500L) {
                    cur.endMs = Math.min(totalDurationMs, cur.startMs + 6000L);
                } else {
                    cur.endMs = fallback;
                }
            }
        }
    }

    /**
     * Shifts every lyric line forward or backward by deltaMs to align global intro differences.
     */
    public static void shiftAllLines(List<LyricLine> lines, long deltaMs, long totalDurationMs) {
        if (lines == null || lines.isEmpty() || deltaMs == 0L) return;
        for (LyricLine l : lines) {
            l.startMs = Math.max(0L, l.startMs + deltaMs);
            l.endMs = Math.max(l.startMs + 300L, l.endMs + deltaMs);
        }
        recomputeEndTimes(lines, totalDurationMs);
    }

    public static int findActiveIndex(List<LyricLine> lines, long posMs) {
        if (lines == null || lines.isEmpty()) return -1;
        int found = -1;
        for (int i = 0; i < lines.size(); i++) {
            LyricLine l = lines.get(i);
            if (posMs >= l.startMs) {
                found = i;
            } else {
                break;
            }
        }
        if (found >= 0) {
            LyricLine cur = lines.get(found);
            // Hide line shortly after its explicit end if it's the last line
            if (found == lines.size() - 1 && posMs > cur.endMs + 2000L) {
                return -1;
            }
        }
        return found;
    }

    public static String toLrc(String title, String artist, List<LyricLine> lines) {
        StringBuilder sb = new StringBuilder();
        if (title != null && !title.trim().isEmpty()) {
            sb.append("[ti:").append(title.trim()).append("]\n");
        }
        if (artist != null && !artist.trim().isEmpty()) {
            sb.append("[ar:").append(artist.trim()).append("]\n");
        }
        if (lines != null) {
            for (LyricLine l : lines) {
                sb.append("[").append(formatLrcTime(l.startMs)).append("]").append(l.text).append("\n");
            }
        }
        return sb.toString();
    }

    public static String formatLrcTime(long ms) {
        long safe = Math.max(0L, ms);
        long mins = safe / 60_000L;
        long secs = (safe % 60_000L) / 1000L;
        long centis = (safe % 1000L) / 10L;
        return String.format(Locale.US, "%02d:%02d.%02d", mins, secs, centis);
    }

    public static String formatTimeShort(long ms) {
        long safe = Math.max(0L, ms);
        long mins = safe / 60_000L;
        long secs = (safe % 60_000L) / 1000L;
        return String.format(Locale.US, "%02d:%02d", mins, secs);
    }

    public static String formatTimeTenths(long ms) {
        long safe = Math.max(0L, ms);
        long mins = safe / 60_000L;
        long secs = (safe % 60_000L) / 1000L;
        long tenths = (safe % 1000L) / 100L;
        return String.format(Locale.US, "%02d:%02d.%d", mins, secs, tenths);
    }

    public static String applyCase(String text, int caseMode) {
        if (text == null) return "";
        switch (caseMode) {
            case 1:
                return text.toUpperCase(Locale.getDefault());
            case 2:
                return text.toLowerCase(Locale.getDefault());
            case 3: {
                String[] words = text.toLowerCase(Locale.getDefault()).split("\\s+");
                StringBuilder sb = new StringBuilder();
                for (int i = 0; i < words.length; i++) {
                    String w = words[i];
                    if (w.isEmpty()) continue;
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(Character.toUpperCase(w.charAt(0)));
                    if (w.length() > 1) sb.append(w.substring(1));
                }
                return sb.toString();
            }
            default:
                return text;
        }
    }
}
