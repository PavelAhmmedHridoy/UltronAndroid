package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Helpers for live tasks: schema text for the AI, reading the fields, formatting. */
final class LiveTasks {
    private LiveTasks() {
    }

    static final String SCHEMA_EXTRA =
        " LIVE TASKS: if the user wants something repeated or watched (every N seconds or minutes, keep telling me, monitor, "
        + "track a price, until I stop), add these keys to the same JSON: \"every\": seconds between runs (a number, 2 or more; "
        + "0 for a normal one-time task), \"for_minutes\": how long to keep going (0 = until the user stops it), "
        + "\"url\": a free public API or web address that needs no key and returns the live data (for the bitcoin price use "
        + "https://api.binance.com/api/v3/ticker/price?symbol=BTCUSDT ), or \"\" if none is needed, "
        + "\"path\": for a JSON url the dotted path to the value (for the example above: price), "
        + "\"format\": the text to show where {v} is the value (for example: Bitcoin: ${v}), "
        + "\"ai\": true only if every run needs the AI to think or summarise (it then runs at most every 30 seconds), otherwise false. "
        + "For a live task leave \"due\" empty unless the user gave a start time.";

    static String chatHint() {
        return "\n\nLIVE TASKS: create_task can also make a LIVE task that repeats and fetches real data. Use it whenever the user says "
            + "every N seconds or minutes, keep telling me, monitor, track, watch, until I stop. Set every (seconds), url (a free public "
            + "API without a key, for the bitcoin price: https://api.binance.com/api/v3/ticker/price?symbol=BTCUSDT), path (price), "
            + "format (Bitcoin: ${v}). It updates one notification with a Stop button. Never say you cannot do repeating tasks.";
    }

    static void addProps(JSONObject props) throws org.json.JSONException {
        props.put("every", new JSONObject().put("type", "NUMBER").put("description",
            "LIVE task: seconds between runs (2 or more). 0 or omit for a normal one-time task"));
        props.put("for_minutes", new JSONObject().put("type", "NUMBER").put("description",
            "LIVE task: stop after this many minutes, 0 = until the user stops it"));
        props.put("url", new JSONObject().put("type", "STRING").put("description",
            "LIVE task: free public API or web address (no key) that returns the live data, e.g. https://api.binance.com/api/v3/ticker/price?symbol=BTCUSDT"));
        props.put("path", new JSONObject().put("type", "STRING").put("description",
            "LIVE task: dotted path of the value inside the JSON answer, e.g. price"));
        props.put("format", new JSONObject().put("type", "STRING").put("description",
            "LIVE task: text to show, {v} is the value, e.g. Bitcoin: ${v}"));
        props.put("ai", new JSONObject().put("type", "BOOLEAN").put("description",
            "LIVE task: true only if every run needs the AI to think or summarise (runs at most every 30 s)"));
    }

    private static String clean(String s) {
        if (s == null) return "";
        String t = s.trim();
        return "null".equalsIgnoreCase(t) ? "" : t;
    }

    /** Reads the live fields from the AI's JSON into the task. */
    static void read(JSONObject o, Task t) {
        long every = (long) o.optDouble("every", 0);
        if (every <= 0) return;
        t.url = clean(o.optString("url"));
        t.path = clean(o.optString("path"));
        t.format = clean(o.optString("format"));
        t.ai = o.optBoolean("ai", false) || (t.url.isEmpty() && !t.question.isEmpty());
        if (every < 2) every = 2;
        if (t.ai && every < 30) every = 30;
        t.every = every;
        long mins = (long) o.optDouble("for_minutes", 0);
        t.untilAt = mins > 0 ? System.currentTimeMillis() + mins * 60000L : 0;
        t.remind = false;
    }

    static String every(long s) {
        if (s % 3600 == 0) return (s / 3600) + " h";
        if (s % 60 == 0) return (s / 60) + " min";
        return s + " s";
    }

    static String confirm(Task t) {
        return "\u23F1 Live task started: " + t.title + " \u00B7 every " + every(t.every)
            + (t.untilAt > 0 ? "" : " \u00B7 until you stop it")
            + "\nIt updates one notification. Tap Stop on it to end.";
    }

    /** Value at a dotted path inside a JSON text, or null. */
    static String extract(String body, String path) {
        Object cur;
        String s = body.trim();
        try {
            cur = s.startsWith("[") ? new JSONArray(s) : new JSONObject(s);
        } catch (Exception e) {
            return null;
        }
        for (String k : path.split("\\.")) {
            if (k.isEmpty()) continue;
            if (cur instanceof JSONObject) {
                cur = ((JSONObject) cur).opt(k);
            } else if (cur instanceof JSONArray) {
                try {
                    cur = ((JSONArray) cur).opt(Integer.parseInt(k));
                } catch (Exception e) {
                    return null;
                }
            } else {
                return null;
            }
            if (cur == null) return null;
        }
        return String.valueOf(cur);
    }

    /** 67123.45000000 -> 67123.45 ; 0.00001230 stays precise. */
    static String pretty(String v) {
        try {
            BigDecimal b = new BigDecimal(v.trim());
            if (b.abs().compareTo(BigDecimal.ONE) >= 0 && b.scale() > 2) b = b.setScale(2, RoundingMode.HALF_UP);
            return b.stripTrailingZeros().toPlainString();
        } catch (Exception e) {
            return v;
        }
    }
}
