package com.ultron.app;

import android.content.Context;
import android.content.Intent;

import java.util.ArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Typed commands for the email memory. Everything here is the owner's own exact text, never decided by the AI:
 *   email stats | graph | history
 *   email clear data | clear topic X | clear person X
 *   email block X | unblock X | blocked
 *   email delete N   (deletes one unread mail)
 * Also understands the word order "clear email data", "delete email 2", "block email a@b.com".
 */
final class EmailMemoryCommands {
    private static final int F = Pattern.CASE_INSENSITIVE | Pattern.DOTALL;
    private static final Pattern STATS = Pattern.compile("^e-?mail (?:show )?(?:stats?|statistics|report|summary|memory)$", F);
    private static final Pattern GRAPH = Pattern.compile("^e-?mail (?:show )?(?:graph|chart|graph paper|dashboard)$", F);
    private static final Pattern HISTORY = Pattern.compile("^e-?mail (?:show )?history$", F);
    private static final Pattern CLEAR_ALL = Pattern.compile("^e-?mail (?:clear|forget|reset|delete) (?:all |my )?(?:data|stats|statistics|memory|history|everything)$", F);
    private static final Pattern CLEAR_TOPIC = Pattern.compile("^e-?mail (?:clear|forget|remove|delete) topic (.+)$", F);
    private static final Pattern CLEAR_PERSON = Pattern.compile("^e-?mail (?:clear|forget|remove|delete) (?:person|sender|from|contact) (.+)$", F);
    private static final Pattern BLOCK = Pattern.compile("^e-?mail block (.+)$", F);
    private static final Pattern UNBLOCK = Pattern.compile("^e-?mail unblock (.+)$", F);
    private static final Pattern BLOCKED = Pattern.compile("^e-?mail (?:show )?(?:blocked|block list|blocklist)$", F);
    private static final Pattern DELETE = Pattern.compile("^e-?mail (?:delete|trash) #?(\\d)$", F);

    private EmailMemoryCommands() {
    }

    /** Returns the answer, or null when the text is not one of these commands. */
    static String handle(Context c, String text) throws Exception {
        String one = text.trim();
        // "clear email data" -> "email clear data"
        one = one.replaceFirst("(?is)^(?:please |ultron |hey )*(clear|forget|reset|delete|trash|block|unblock|show) e-?mails?\\s+", "email $1 ");
        Matcher m;
        if (STATS.matcher(one).matches()) return EmailStats.summary(c);
        if (HISTORY.matcher(one).matches()) return EmailStats.history(c);
        if (GRAPH.matcher(one).matches()) {
            Intent i = new Intent(c, EmailStatsActivity.class);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return "\uD83D\uDCCA Opening your email graph.\n\n" + EmailStats.summary(c);
        }
        if (CLEAR_ALL.matcher(one).matches()) {
            int n = EmailStats.clearAll(c);
            return "\uD83E\uDDF9 Email memory cleared (" + n + " mail record(s)). Mails Ultron already handled are NOT answered again.";
        }
        m = CLEAR_TOPIC.matcher(one);
        if (m.matches()) {
            int n = EmailStats.clearTopic(c, m.group(1));
            return n == 0 ? "No topic like \"" + m.group(1).trim() + "\" in the memory. Type: email stats"
                : "\uD83E\uDDF9 Cleared " + n + " mail record(s) of topic \"" + m.group(1).trim() + "\".";
        }
        m = CLEAR_PERSON.matcher(one);
        if (m.matches()) {
            int n = EmailStats.clearPerson(c, m.group(1));
            return n == 0 ? "Nobody like \"" + m.group(1).trim() + "\" in the memory. Type: email stats"
                : "\uD83E\uDDF9 Cleared " + n + " mail record(s) of \"" + m.group(1).trim() + "\".";
        }
        if (BLOCKED.matcher(one).matches()) {
            ArrayList<String> l = EmailStats.blocked(c);
            if (l.isEmpty()) return "No blocked senders. Block one: email block name@site.com";
            StringBuilder sb = new StringBuilder("\u26D4 Blocked (Ultron only reads their mail, never answers):\n");
            for (String s : l) sb.append(s).append('\n');
            return sb.toString().trim() + "\n\nemail unblock name@site.com";
        }
        m = BLOCK.matcher(one);
        if (m.matches()) {
            String e = EmailStats.block(c, m.group(1));
            return e.isEmpty() ? "That is not an email address. Type: email block name@site.com  (or a whole site: email block @site.com)"
                : "\u26D4 Blocked " + e + ". Ultron will only read their mail and never answer it. Undo: email unblock " + e;
        }
        m = UNBLOCK.matcher(one);
        if (m.matches()) {
            return EmailStats.unblock(c, m.group(1)) ? "\u2705 Unblocked " + m.group(1).trim() + "."
                : m.group(1).trim() + " is not in the block list. Type: email blocked";
        }
        m = DELETE.matcher(one);
        if (m.matches()) return EmailDelete.run(c, Integer.parseInt(m.group(1)));
        return null;
    }
}
