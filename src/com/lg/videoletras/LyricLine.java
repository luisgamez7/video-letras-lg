package com.lg.videoletras;

import org.json.JSONException;
import org.json.JSONObject;

public class LyricLine {
    public String text;
    public long startMs;
    public long endMs;

    public LyricLine(String text, long startMs, long endMs) {
        this.text = text == null ? "" : text;
        this.startMs = Math.max(0L, startMs);
        this.endMs = Math.max(this.startMs, endMs);
    }

    public LyricLine copy() {
        return new LyricLine(text, startMs, endMs);
    }

    public JSONObject toJson() throws JSONException {
        JSONObject obj = new JSONObject();
        obj.put("text", text);
        obj.put("startMs", startMs);
        obj.put("endMs", endMs);
        return obj;
    }

    public static LyricLine fromJson(JSONObject obj) {
        String t = obj.optString("text", "");
        long s = obj.optLong("startMs", 0L);
        long e = obj.optLong("endMs", s + 3000L);
        return new LyricLine(t, s, e);
    }
}
