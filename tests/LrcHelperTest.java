package com.lg.videoletras;

import java.util.List;

/**
 * Minimal standalone JVM unit test runner for LrcHelper & LyricLine.
 */
public class LrcHelperTest {
    private static int passed = 0;

    private static void check(boolean cond, String msg) {
        if (!cond) throw new AssertionError("FAIL: " + msg);
        passed++;
    }

    public static void main(String[] args) {
        // 1) Parse standard LRC with metadata and multiple tags
        String lrc = "[ti:Mi Cancion]\n"
                + "[ar:Luis]\n"
                + "[00:05.50]Primera linea\n"
                + "[00:10.00][00:25.25]Coro repetido\n"
                + "[00:15.100]Tercera linea\n";
        LrcHelper.ParseResult pr = LrcHelper.parse(lrc, 30_000L);
        check(pr.hadTimestamps, "hadTimestamps must be true");
        check("Mi Cancion".equals(pr.title), "title parsed");
        check("Luis".equals(pr.artist), "artist parsed");
        check(pr.lines.size() == 4, "4 lines expanded from multi-tag: got " + pr.lines.size());
        check(pr.lines.get(0).startMs == 5500L, "first startMs=5500");
        check(pr.lines.get(1).startMs == 10000L, "second startMs=10000");
        check(pr.lines.get(2).startMs == 15100L, "third startMs=15100 (sorted)");
        check(pr.lines.get(3).startMs == 25250L, "fourth startMs=25250");
        check(pr.lines.get(0).endMs == 10000L, "endMs links to next startMs");

        // 2) Active index lookup
        check(LrcHelper.findActiveIndex(pr.lines, 2000L) == -1, "before first line -> -1");
        check(LrcHelper.findActiveIndex(pr.lines, 5500L) == 0, "exact start -> 0");
        check(LrcHelper.findActiveIndex(pr.lines, 12000L) == 1, "mid song -> 1");
        check(LrcHelper.findActiveIndex(pr.lines, 26000L) == 3, "chorus repeat -> 3");

        // 3) Plain text auto-distribution
        String plain = "Hola mundo\nSegunda frase\nTercera frase\n";
        LrcHelper.ParseResult pr2 = LrcHelper.parse(plain, 14_000L);
        check(!pr2.hadTimestamps, "plain text has no timestamps");
        check(pr2.lines.size() == 3, "3 plain lines");
        check(pr2.lines.get(0).startMs >= 1000L, "starts after 1s");
        check(pr2.lines.get(2).endMs > pr2.lines.get(0).startMs, "increasing endMs");

        // 4) Round-trip export to LRC
        String exported = LrcHelper.toLrc("Demo", "LG", pr.lines);
        check(exported.contains("[00:05.50]Primera linea"), "exported contains formatted timestamp");
        check(exported.contains("[ti:Demo]"), "exported contains title");

        // 5) Formatting & case helpers
        check("02:05".equals(LrcHelper.formatTimeShort(125_400L)), "formatTimeShort");
        check("02:05.4".equals(LrcHelper.formatTimeTenths(125_400L)), "formatTimeTenths");
        check("HOLA MUNDO".equals(LrcHelper.applyCase("hola mundo", 1)), "uppercase");
        check("Hola Mundo".equals(LrcHelper.applyCase("hOLA mUnDo", 3)), "title case");

        // 6) Offset tag support
        LrcHelper.ParseResult prOff = LrcHelper.parse("[offset:500]\n[00:01.00]Linea", 10_000L);
        check(prOff.lines.get(0).startMs == 1500L, "offset applied +500ms");

        System.out.println("ALL " + passed + " CHECKS PASSED!");
    }
}
