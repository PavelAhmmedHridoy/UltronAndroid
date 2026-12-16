package com.ultron.app;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;

import java.util.List;
import java.util.Locale;

/**
 * Ultron's "hands and eyes". The user must switch it on in Android's Accessibility settings.
 * It can describe the current screen as text and perform ONE action at a time (open app, tap, type,
 * scroll, back, home). It does nothing on its own: every action is refused unless
 * {@link #actionsAllowed} has been set to true by Ultron's agent, and setting it to false at any time
 * (Stop button, revoked, disconnected) immediately blocks everything.
 */

public class UltronAccessibilityService extends UltronAccessibilityServiceP1 {
    /** Opens a web address in the default browser (web links only). */
    String openUrl(String url) {
        if (!actionsAllowed) return BLOCKED;
        String u = url == null ? "" : url.trim();
        if (u.length() == 0) return "error: no address";
        if (u.contains("://") && !u.startsWith("http://") && !u.startsWith("https://")) {
            return "refused: only web addresses can be opened";
        }
        if (!u.contains("://")) u = "https://" + u;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ResolveInfo ri = getPackageManager().resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY);
            if (ri != null && ri.activityInfo != null && excluded(ri.activityInfo.packageName)) {
                return "blocked: " + ri.loadLabel(getPackageManager()) + " is switched OFF for Ultron by the user";
            }
            startActivity(i);
        } catch (RuntimeException e) {
            return "error: could not open " + u;
        }
        return "ok: opened " + u;
    }

    /** Opens an installed app by its name (e.g. "YouTube"). Exact name first, then partial match. */
    String openApp(String name) {
        if (!actionsAllowed) return BLOCKED;
        if (name == null || name.trim().length() == 0) return "error: no app name";
        String want = name.trim().toLowerCase(Locale.ROOT);
        PackageManager pm = getPackageManager();
        Intent q = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> apps = pm.queryIntentActivities(q, 0);
        ResolveInfo exact = null, partial = null;
        for (ResolveInfo ri : apps) {
            String label = String.valueOf(ri.loadLabel(pm)).toLowerCase(Locale.ROOT);
            if (label.equals(want)) {
                exact = ri;
                break;
            }
            if (partial == null && label.contains(want)) partial = ri;
        }
        ResolveInfo hit = exact != null ? exact : partial;
        if (hit == null) return "error: no installed app named \"" + name + "\"";
        if (excluded(hit.activityInfo.packageName)) return "blocked: " + hit.loadLabel(pm) + " is switched OFF for Ultron by the user";
        Intent launch = pm.getLaunchIntentForPackage(hit.activityInfo.packageName);
        if (launch == null) return "error: cannot launch " + name;
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(launch);
        } catch (RuntimeException e) {
            return "error: Android blocked opening " + name;
        }
        return "ok: opened " + hit.loadLabel(pm);
    }
}
