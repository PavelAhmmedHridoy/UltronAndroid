package com.ultron.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/** One person in the company: Ultron (manager), an HR head, a team leader or a worker. */
final class OrgNode {
    static final int MANAGER = 0, HR = 1, LEAD = 2, WORKER = 3;
    static final int PENDING = 0, WORKING = 1, TESTING = 2, DONE = 3, FAILED = 4;

    final int level;
    String title;
    String brief;
    int status = PENDING;
    boolean planned;
    int tries;
    String result = "";
    String report = "";
    final ArrayList<OrgNode> kids = new ArrayList<OrgNode>();

    OrgNode(int level, String title, String brief) {
        this.level = level;
        this.title = title;
        this.brief = brief;
    }

    static String role(int level) {
        switch (level) {
            case MANAGER:
                return "Ultron";
            case HR:
                return "HR";
            case LEAD:
                return "Team leader";
            default:
                return "Worker";
        }
    }

    boolean finished() {
        return status == DONE || status == FAILED;
    }

    int leavesFinished() {
        if (level == WORKER) return finished() ? 1 : 0;
        int n = 0;
        for (OrgNode k : kids) n += k.leavesFinished();
        return n;
    }

    int leavesFailed() {
        if (level == WORKER) return status == FAILED ? 1 : 0;
        int n = 0;
        for (OrgNode k : kids) n += k.leavesFailed();
        return n;
    }

    /** Sections planned so far, plus a guess for the parts not planned yet. */
    int estLeaves() {
        if (level == WORKER) return 1;
        if (!planned) return level == MANAGER ? 180 : (level == HR ? 60 : 6);
        int n = 0;
        for (OrgNode k : kids) n += k.estLeaves();
        return n;
    }

    int kidsFinished() {
        int n = 0;
        for (OrgNode k : kids) if (k.finished()) n++;
        return n;
    }

    JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("l", level).put("t", title).put("b", brief).put("s", status).put("p", planned)
            .put("tr", tries).put("r", result).put("rep", report);
        JSONArray a = new JSONArray();
        for (OrgNode k : kids) a.put(k.toJson());
        o.put("k", a);
        return o;
    }

    static OrgNode fromJson(JSONObject o) {
        OrgNode n = new OrgNode(o.optInt("l"), o.optString("t"), o.optString("b"));
        n.status = o.optInt("s");
        n.planned = o.optBoolean("p");
        n.tries = o.optInt("tr");
        n.result = o.optString("r");
        n.report = o.optString("rep");
        JSONArray a = o.optJSONArray("k");
        if (a != null) {
            for (int i = 0; i < a.length(); i++) {
                JSONObject c = a.optJSONObject(i);
                if (c != null) n.kids.add(fromJson(c));
            }
        }
        return n;
    }
}
