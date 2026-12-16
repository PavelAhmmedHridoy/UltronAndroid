package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.util.ArrayList;
import java.util.List;

/**
 * Lets the agent RUN what it builds: opens a web page in a real (hidden) browser engine, optionally runs the
 * agent's own JavaScript (click buttons, read results) and reports console errors, failed loads, blank pages.
 */

abstract class PageTesterP1 {
    static final class Report {
        boolean clean = false;
        String text = "";
    }

    static final String INSPECT =
        "(function(){var r={};try{var b=document.body;r.title=document.title;"
        + "r.elements=document.getElementsByTagName('*').length;"
        + "r.text=(b?b.innerText:'').replace(/\\s+/g,' ').trim();"
        + "r.interactive=document.querySelectorAll('a,button,input,select,textarea,[onclick]').length;"
        + "r.canvas=document.getElementsByTagName('canvas').length;"
        + "r.media=document.querySelectorAll('img,video,svg').length;"
        + "r.brokenImages=Array.prototype.filter.call(document.images,function(i){return !i.complete||i.naturalWidth===0;})"
        + ".map(function(i){return i.getAttribute('src');}).slice(0,10);"
        + "r.overflowX=document.documentElement.scrollWidth>window.innerWidth+2;"
        + "r.viewport=window.innerWidth+'x'+window.innerHeight;}catch(e){r.error=String(e);}"
        + "return JSON.stringify(r);})()";

    static Report report(String name, boolean finished, String inspect, String scriptResult, boolean hadScript,
                                 List<String> console, List<String> failed) {
        Report rep = new Report();
        ArrayList<String> problems = new ArrayList<String>();
        StringBuilder sb = new StringBuilder("PAGE TEST of ").append(name).append('\n');
        JSONObject j = null;
        try {
            j = new JSONObject(inspect);
        } catch (Exception e) {
            // no inspection data
        }
        if (!finished || j == null) {
            problems.add("the page did not finish loading within 25 seconds");
        } else {
            String text = j.optString("text", "");
            sb.append("viewport ").append(j.optString("viewport", "?")).append(" | title \"")
                .append(j.optString("title", "")).append("\" | elements ").append(j.optInt("elements"))
                .append(" | interactive ").append(j.optInt("interactive"))
                .append(" | visible text ").append(text.length()).append(" chars\n");
            sb.append("text preview: ").append(text.length() > 300 ? text.substring(0, 300) + "..." : text).append('\n');
            if (j.has("error")) problems.add("inspection failed: " + j.optString("error"));
            if (text.length() == 0 && j.optInt("canvas") == 0 && j.optInt("media") == 0) {
                problems.add("THE PAGE IS BLANK: nothing visible is rendered");
            }
            JSONArray bi = j.optJSONArray("brokenImages");
            if (bi != null && bi.length() > 0) problems.add("broken images: " + bi.toString());
            if (j.optBoolean("overflowX")) problems.add("the page is wider than the screen (horizontal overflow)");
        }
        if (hadScript) {
            sb.append("script result: ").append(scriptResult.length() > 1500 ? scriptResult.substring(0, 1500) + "..." : scriptResult).append('\n');
            if (scriptResult.startsWith("SCRIPT ERROR")) problems.add(scriptResult);
        }
        int errs = 0;
        sb.append("console (").append(console.size()).append("):\n");
        for (String c : console) {
            sb.append("  ").append(c).append('\n');
            if (c.startsWith("[ERROR]")) errs++;
        }
        if (errs > 0) problems.add(errs + " JavaScript error(s) in the console");
        for (String f : failed) problems.add("failed to load: " + f);
        if (problems.isEmpty()) {
            sb.append("VERDICT: CLEAN");
            rep.clean = true;
        } else {
            sb.append("VERDICT: PROBLEMS");
            for (String p : problems) sb.append("\n - ").append(p);
        }
        rep.text = sb.toString();
        return rep;
    }

    static String unquote(String v) {
        if (v == null || v.equals("null")) return "";
        try {
            Object o = new JSONTokener(v).nextValue();
            return o instanceof String ? (String) o : String.valueOf(o);
        } catch (Exception e) {
            return v;
        }
    }

    static String shortName(String u) {
        if (u == null) return "";
        int i = u.lastIndexOf('/');
        return i < 0 ? u : u.substring(i + 1);
    }
}
