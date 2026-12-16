package com.ultron.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.List;

/** Saves the company (the whole tree of work) and the Agent chat. All access goes through here. */
final class OrgStore {
    private static OrgNode root;
    private static JSONArray chat;
    private static volatile long version = 1;

    private OrgStore() {
    }

    private static File dir(Context c) {
        return c.getApplicationContext().getFilesDir();
    }

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("ultron_company", Context.MODE_PRIVATE);
    }

    static long version() {
        return version;
    }

    static boolean paused(Context c) {
        return sp(c).getBoolean("paused", false);
    }

    static void setPaused(Context c, boolean v) {
        sp(c).edit().putBoolean("paused", v).commit();
        version++;
    }

    // ---------- the company ----------

    static synchronized OrgNode root(Context c) {
        if (root == null) {
            try {
                File f = new File(dir(c), "company.json");
                if (f.isFile()) root = OrgNode.fromJson(new JSONObject(read(f)));
            } catch (Exception e) {
                WorkerLog.err(c, "read company", e);
            }
        }
        return root;
    }

    static synchronized boolean exists(Context c) {
        return root(c) != null;
    }

    static synchronized boolean finished(Context c) {
        OrgNode r = root(c);
        return r != null && r.status == OrgNode.DONE;
    }

    static synchronized void create(Context c, String goal) {
        String t = goal.length() > 120 ? goal.substring(0, 120) + "..." : goal;
        root = new OrgNode(OrgNode.MANAGER, t, goal);
        root.status = OrgNode.WORKING;
        sp(c).edit().putBoolean("paused", false).commit();
        save(c);
    }

    static synchronized void save(Context c) {
        if (root != null) {
            try {
                write(new File(dir(c), "company.json"), root.toJson().toString());
            } catch (Exception e) {
                WorkerLog.err(c, "save company", e);
            }
        }
        version++;
    }

    static synchronized void clearProject(Context c) {
        root = null;
        new File(dir(c), "company.json").delete();
        sp(c).edit().putBoolean("paused", false).commit();
        version++;
    }

    // ---------- the Agent chat ----------

    private static JSONArray chatArr(Context c) {
        if (chat == null) {
            try {
                File f = new File(dir(c), "agent_chat.json");
                chat = f.isFile() ? new JSONArray(read(f)) : new JSONArray();
            } catch (Exception e) {
                chat = new JSONArray();
            }
        }
        return chat;
    }

    static synchronized void post(Context c, String role, String text) {
        try {
            chatArr(c).put(new JSONObject().put("role", role).put("text", text).put("t", System.currentTimeMillis()));
            write(new File(dir(c), "agent_chat.json"), chat.toString());
        } catch (Exception e) {
            WorkerLog.err(c, "save agent chat", e);
        }
        version++;
    }

    /** Messages from index 'from' on, as {role, text, time}. A copy, so it is safe on any thread. */
    static synchronized List<String[]> chatFrom(Context c, int from) {
        ArrayList<String[]> out = new ArrayList<String[]>();
        JSONArray a = chatArr(c);
        for (int i = from; i < a.length(); i++) {
            JSONObject m = a.optJSONObject(i);
            if (m != null) out.add(new String[]{m.optString("role"), m.optString("text"), String.valueOf(m.optLong("t"))});
            else out.add(new String[]{"model", "", "0"});
        }
        return out;
    }

    static synchronized void clearChat(Context c) {
        chat = new JSONArray();
        new File(dir(c), "agent_chat.json").delete();
        version++;
    }

    // ---------- the finished document ----------

    /** Writes every section, test result and confirmation to one readable file. Returns its path. */
    static synchronized String exportMarkdown(Context c) {
        OrgNode r = root(c);
        if (r == null) return "";
        StringBuilder s = new StringBuilder();
        s.append("# ").append(r.title).append("\n\n");
        if (!r.report.isEmpty()) s.append("## Final report\n\n").append(r.report).append("\n\n");
        for (OrgNode d : r.kids) {
            s.append("## Department: ").append(d.title).append("\n\n");
            if (!d.report.isEmpty()) s.append("HR confirmation: ").append(d.report).append("\n\n");
            int i = 0;
            for (OrgNode st : d.kids) {
                s.append("### Step ").append(++i).append(": ").append(st.title).append("\n\n");
                if (!st.report.isEmpty()) s.append("Team leader confirmation: ").append(st.report).append("\n\n");
                for (OrgNode w : st.kids) {
                    s.append("#### ").append(w.title).append("\n\n").append(w.result).append("\n\n");
                    if (!w.report.isEmpty()) s.append("Test: ").append(w.report).append("\n\n");
                }
            }
        }
        try {
            File f = new File(CodeAgent.base(c), "company_report.md");
            write(f, s.toString());
            return f.getAbsolutePath();
        } catch (Exception e) {
            WorkerLog.err(c, "export report", e);
            return "";
        }
    }

    // ---------- files ----------

    private static String read(File f) throws Exception {
        FileInputStream in = new FileInputStream(f);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) out.write(b, 0, n);
            return new String(out.toByteArray(), "UTF-8");
        } finally {
            in.close();
        }
    }

    private static void write(File f, String s) throws Exception {
        File tmp = new File(f.getPath() + ".tmp");
        FileOutputStream o = new FileOutputStream(tmp);
        try {
            o.write(s.getBytes("UTF-8"));
        } finally {
            o.close();
        }
        if (!tmp.renameTo(f)) {
            f.delete();
            tmp.renameTo(f);
        }
    }
}
