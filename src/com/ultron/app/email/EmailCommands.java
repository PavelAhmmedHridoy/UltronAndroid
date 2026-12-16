package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Email commands for the Agent chat. "email send N" and "email discard N" are read ONLY by exact typed text,
 * never by the AI, so the AI can never send a mail. The AI may only write drafts (EmailWriter).
 */
final class EmailCommands {
    private static final int F = Pattern.CASE_INSENSITIVE;
    private static final Pattern SEND = Pattern.compile("^e-?mail send #?(\\d{1,9})$", F);
    private static final Pattern DISCARD = Pattern.compile("^e-?mail (?:discard|cancel) #?(\\d{1,9})$", F);
    private static final Pattern DRAFTS = Pattern.compile("^e-?mail drafts?$", F);
    private static final Pattern INBOX = Pattern.compile("^(?:e-?mail|gmail|inbox)(?: inbox| unread| check| refresh)?$", F);
    private static final Pattern READ = Pattern.compile("^e-?mail read #?(\\d)$", F);
    private static final Pattern REPLY = Pattern.compile("^e-?mail reply #?(\\d)(?:\\s+(.+))?$", F | Pattern.DOTALL);
    private static final Pattern MODE = Pattern.compile("^e-?mail mode (personal|business(?: (?:review|auto))?)$", F);
    private static final Pattern TPL_ADD = Pattern.compile("^e-?mail template add\\s+(.+?)\\s*\\|\\s*(.+?)\\s*\\|\\s*(.+)$", F | Pattern.DOTALL);
    private static final Pattern TPL_DEL = Pattern.compile("^e-?mail template (?:delete|remove) #?(\\d{1,9})$", F);
    private static final Pattern WRITE = Pattern.compile("^e-?mail (?:write|new|compose|to)\\s+.+$", F | Pattern.DOTALL);

    private static final String PARSER =
        "Extract an email command from the user's message. Reply with ONLY JSON, no markdown: "
            + "{\"cmd\":\"inbox|read|reply|new|drafts|none\",\"n\":0,\"say\":\"\"}. "
            + "inbox = check or list new mail. read = read unread mail number n. reply = answer unread mail number n "
            + "(say = what to answer, may be empty). new = write a new mail. drafts = show waiting drafts. "
            + "none = anything else. Never output send or delete.";

    private EmailCommands() {
    }

    static boolean looksLikeEmail(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        return t.matches("(?s)^e-?mail\\b.*")
            || t.matches("(?s)^(please |ultron |hey |can you |could you |now )*(send|write|compose|draft|reply|respond)\\b.*\\b(e-?mail|gmail|mail)\\b.*")
            || t.matches("(?s)^(please |ultron |hey |can you |could you )*(check|read|show)\\b.*\\b(e-?mails?|inbox|gmail)\\b.*")
            || t.matches("(?s)^(please |ultron |hey |can you |could you )*(clear|forget|reset|delete|trash|block|unblock)\\s+e-?mails?\\b.*");
    }

    static String handle(Context c, String text) {
        String t = text.trim();
        String one = t.replaceAll("\\s+", " ");
        try {
            if (!EmailConfig.configured(c)) {
                return "\uD83D\uDCED Email is not connected. Open Settings > Email, enter your address and app password, then tap Save and test.";
            }
            Matcher m = SEND.matcher(one);
            if (m.matches()) return send(c, Long.parseLong(m.group(1)));
            m = DISCARD.matcher(one);
            if (m.matches()) {
                long id = Long.parseLong(m.group(1));
                if (EmailDrafts.get(c, id) == null) return "There is no draft #" + id + ". Type: email drafts";
                EmailDrafts.remove(c, id);
                return "\uD83D\uDDD1\uFE0F Draft #" + id + " thrown away.";
            }
            m = MODE.matcher(one);
            if (m.matches()) return mode(c, m.group(1).toLowerCase(Locale.ROOT));
            if (one.matches("(?i)^e-?mail auto(?:-?reply)? (on|off)$")) {
                boolean on = one.toLowerCase(Locale.ROOT).endsWith(" on");
                EmailAutoOn.set(c, on);
                if (!on) {
                    EmailSend.setAuto(c, false);
                    return "\u23F9\uFE0F Auto-reply is OFF. Ultron only reads now.";
                }
                if (!BgPower.on(c)) return "\u26A1 Auto-reply is saved ON, but Background power is OFF, so Ultron waits. Turn Background power ON in the Assistant screen and Ultron "
                    + "reads and replies to new mail by itself. Check once now: email business run";
                return "\u26A1 Auto-reply is ON. From now on Ultron reads every NEW mail, answers the ones that need an answer and sends it by itself "
                    + "(no permission). The rest is only read. Old mail is not touched. No daily limit. "
                    + "Runs in the background about every 5-15 minutes. Check: email log. Stop: email auto off";
            }
            Matcher st = Pattern.compile("^e-?mail style(?:\\s+(.+))?$", F | Pattern.DOTALL).matcher(one);
            if (st.matches()) {
                String v = st.group(1) == null ? "" : st.group(1).trim();
                if (v.isEmpty()) return "\u270D\uFE0F Reply style: " + (EmailSend.style(c).isEmpty() ? "(default: thoughtful and creative)" : EmailSend.style(c))
                    + "\nChange it: email style friendly, funny, short\nReset: email style clear";
                if (v.equalsIgnoreCase("clear")) {
                    EmailSend.setStyle(c, "");
                    return "\u270D\uFE0F Reply style reset to default.";
                }
                EmailSend.setStyle(c, v);
                return "\u270D\uFE0F Auto-replies will now be written in this style: " + EmailSend.style(c);
            }
            if (one.equalsIgnoreCase("email auto off")) return mode(c, "business review");
            m = TPL_ADD.matcher(t);
            if (m.matches()) {
                String why = EmailTemplates.add(c, m.group(1), m.group(2), m.group(3));
                return why != null ? "\u26A0\uFE0F " + why : "\u2705 Template saved.\n" + templates(c);
            }
            m = TPL_DEL.matcher(one);
            if (m.matches()) return EmailTemplates.remove(c, Long.parseLong(m.group(1))) ? "Template deleted.\n" + templates(c) : "There is no template #" + m.group(1);
            if (one.matches("(?i)^e-?mail templates?$")) return templates(c);
            String mem = EmailMemoryCommands.handle(c, one);
            if (mem != null) return mem;
            if (one.matches("(?i)^e-?mail auto(?:-?reply)? status$")) return autoStatus(c);
            if (one.matches("(?i)^e-?mail (?:business|business status|status)$")) return status(c);
            if (one.matches("(?i)^e-?mail (?:business run|run)$")) return EmailBiz.runNow(c);
            if (one.matches("(?i)^e-?mail (?:log|business log)$")) return EmailBiz.logText(c);
            if (DRAFTS.matcher(one).matches()) return drafts(c);
            if (INBOX.matcher(one).matches()) return inbox(c);
            m = READ.matcher(one);
            if (m.matches()) return read(c, Integer.parseInt(m.group(1)));
            m = REPLY.matcher(t);
            if (m.matches()) return EmailWriter.reply(c, Integer.parseInt(m.group(1)), m.group(2) == null ? "" : m.group(2));
            if (WRITE.matcher(t).matches()) return EmailWriter.newMail(c, t);
            return viaAi(c, t);
        } catch (Exception e) {
            if (e instanceof EmailClient.AuthException) return "\u26A0\uFE0F " + EmailReader.friendly(e);
            String msg = e.getMessage() == null ? "Email error." : EmailMime.clean(e.getMessage(), 160);
            return "\u26A0\uFE0F " + msg;
        }
    }

    private static String viaAi(Context c, String text) throws Exception {
        String raw = Api.generate(Store.key(c), Store.model(c), Api.single(text), PARSER, 0.1f);
        int i = raw.indexOf('{');
        int j = raw.lastIndexOf('}');
        if (i < 0 || j <= i) return help();
        JSONObject r = new JSONObject(raw.substring(i, j + 1));
        String cmd = r.optString("cmd", "none");
        int n = r.optInt("n", 0);
        if ("inbox".equals(cmd)) return inbox(c);
        if ("drafts".equals(cmd)) return drafts(c);
        if ("new".equals(cmd)) return EmailWriter.newMail(c, text);
        if ("read".equals(cmd) || "reply".equals(cmd)) {
            if (n < 1 || n > 5) return "Which mail? Type: email inbox, then use its number, like: email " + cmd + " 1";
            return "read".equals(cmd) ? read(c, n) : EmailWriter.reply(c, n, r.optString("say", ""));
        }
        return help();
    }

    private static String help() {
        return "\u2709\uFE0F Email commands:\n"
            + "email inbox  (check unread)\n"
            + "email read 2  (show the text of unread mail 2)\n"
            + "email reply 2 <what to say>  (I write a draft)\n"
            + "email write to name@site.com <what to say>  (new draft)\n"
            + "email drafts\n"
            + "email send 3  (only you can send)\n"
            + "email discard 3\n\n"
            + "Business (repeated questions):\n"
            + "email mode personal | business | business auto\n"
            + "email template add <name> | <when to use> | <reply with {topic} {place}>\n"
            + "email templates  \u00B7  email template delete N\n"
            + "email style <how to write>  (e.g. friendly, funny, short)\n"
            + "email stats | graph | history  (what came in, replied, pending, topics)\n"
            + "email clear data | clear topic X | clear person X\n"
            + "email block name@site.com | unblock | blocked\n"
            + "email delete 2  (deletes unread mail 2, only you can)\n"
            + "email auto status  (why is it not replying?)\n"
            + "email auto on | off  (reads, answers and sends by itself)\n"
            + "email business run  \u00B7  email log  \u00B7  email auto off";
    }

    private static String mode(Context c, String what) {
        if (what.equals("personal")) {
            EmailSend.setBusiness(c, false);
            EmailSend.setAuto(c, false);
            return "\uD83D\uDC64 Personal mode. Nothing is answered by itself; you review every mail.";
        }
        if (EmailTemplates.list(c).isEmpty()) {
            return "Add a template first:\nemail template add Price | someone asks the price of a tour | Hello {name}, the price for {topic} in {place} is $50. Regards {owner}";
        }
        EmailSend.setBusiness(c, true);
        boolean auto = what.endsWith("auto");
        EmailSend.setAuto(c, auto);
        if (!auto) return "\uD83D\uDCBC Business mode, REVIEW first. Ultron writes drafts from your templates; you send with: email send N";
        String warn = EmailSend.sendOn(c) ? "" : "\nBut sending is OFF in Settings > Email, so it will only make drafts until you switch on \"Let Ultron send mail\".";
        return "\uD83D\uDCBC Business mode, AUTO-SEND. Ultron answers by itself when a template clearly fits (no daily limit). To stop: email auto off" + warn;
    }

    private static String autoStatus(Context c) {
        long tick = EmailSend.p(c).getLong("tick_at", 0);
        long chk = EmailReader.checkedAt(c);
        String err = EmailReader.error(c);
        return "\u26A1 Auto-reply: " + (EmailSend.autoOn(c) ? "ON and ACTIVE" : EmailSend.autoAi(c) ? "saved ON but SLEEPING (Background power is OFF)" : "OFF")
            + "\nBackground power: " + (BgPower.on(c) ? "ON" : "OFF (turn it ON in the Assistant screen)")
            + "\nEmail service: " + (EmailAutoService.running ? "running" : "NOT running (open the app once, or type: email auto off, then email auto on)")
            + "\nService heartbeat: " + (EmailAutoService.beat == 0 ? "none yet" : EmailReader.ago(EmailAutoService.beat))
            + "\nLast auto check: " + (tick == 0 ? "never" : EmailReader.ago(tick))
            + "\nInbox read: " + (chk == 0 ? "never" : EmailReader.ago(chk)) + "  \u00B7  unread: " + EmailReader.unread(c)
            + "\nAnswers only mail that arrived after: " + new java.text.SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new java.util.Date(EmailSend.autoSince(c)))
            + "\nAuto-sent today: " + EmailSend.autoToday(c) + " (no limit)"
            + (err.isEmpty() ? "" : "\nInbox error: " + err)
            + "\nSee what happened: email log";
    }

    private static String status(Context c) {
        String m = EmailSend.autoAi(c) ? "AUTO-REPLY (AI answers and sends by itself)" : !EmailSend.business(c) ? "Personal (you review every mail)"
            : EmailSend.auto(c) ? "Business, AUTO-SEND" : "Business, review first";
        return "\uD83D\uDCBC Mode: " + m + "\nTemplates: " + EmailTemplates.list(c).size() + "  \u00B7  Sending switch: "
            + (EmailSend.sendOn(c) ? "ON" : "OFF") + "  \u00B7  Auto sent today: " + EmailSend.autoToday(c);
    }

    private static String templates(Context c) {
        ArrayList<EmailTemplates.Tpl> all = EmailTemplates.list(c);
        if (all.isEmpty()) return "No templates yet. Example:\nemail template add Price | someone asks the price of a tour | Hello {name}, the price for {topic} in {place} is $50. Regards {owner}";
        StringBuilder sb = new StringBuilder("\uD83D\uDCC4 Templates:\n");
        for (EmailTemplates.Tpl t : all) {
            sb.append('#').append(t.id).append(' ').append(t.name).append(" - when: ").append(EmailMime.clean(t.when, 60))
                .append(" - holes: ").append(EmailTemplates.holes(t.text)).append('\n');
        }
        return sb.toString().trim();
    }

    private static String inbox(Context c) {
        boolean ok = EmailReader.refreshNow(c);
        String err = EmailReader.error(c);
        if (!ok && !err.isEmpty()) return "\u26A0\uFE0F " + err;
        ArrayList<EmailClient.Msg> list = EmailReader.cached(c);
        int unread = EmailReader.unread(c);
        if (unread == 0 || list.isEmpty()) return "\uD83D\uDCED No unread mail.";
        StringBuilder sb = new StringBuilder("\uD83D\uDCEC ").append(unread).append(" unread (checked ")
            .append(EmailReader.ago(EmailReader.checkedAt(c))).append(")\n");
        for (int i = 0; i < list.size(); i++) {
            EmailClient.Msg m = list.get(i);
            sb.append(i + 1).append(") ").append(m.from).append(" - ").append(m.subject);
            if (m.when > 0) sb.append(" (").append(EmailReader.ago(m.when)).append(')');
            sb.append('\n');
        }
        sb.append("\nemail read N  \u00B7  email reply N <what to say>");
        return sb.toString();
    }

    private static String read(Context c, int n) throws Exception {
        if (System.currentTimeMillis() - EmailReader.checkedAt(c) > 2L * 60 * 1000) EmailReader.refreshNow(c);
        ArrayList<EmailClient.Msg> list = EmailReader.cached(c);
        if (n < 1 || n > list.size()) return "I do not see unread mail number " + n + ". Type: email inbox";
        EmailClient.Msg msg = list.get(n - 1);
        EmailFull.Mail m = EmailFull.nthUnread(EmailConfig.host(c), EmailConfig.PORT, EmailConfig.address(c),
            EmailConfig.password(c), n, true, msg.from, msg.subject);
        // Shown to the owner only. It is not sent to the AI and the mail stays unread.
        return "\u2709\uFE0F From: " + EmailMime.clean(EmailMime.decode(m.from), 120) + "\nSubject: " + m.subject
            + "\nDate: " + m.date + "\n\n" + m.body + "\n\n(still unread)  \u00B7  email reply " + n + " <what to say>";
    }

    private static String drafts(Context c) {
        ArrayList<EmailDrafts.Draft> all = EmailDrafts.list(c);
        if (all.isEmpty()) return "No drafts waiting.";
        StringBuilder sb = new StringBuilder("\u2709\uFE0F Drafts (not sent):\n");
        for (EmailDrafts.Draft d : all) {
            sb.append('#').append(d.id).append("  to ").append(d.to).append(" - ").append(EmailMime.clean(d.subject, 50)).append('\n');
        }
        sb.append("\nemail send N  \u00B7  email discard N");
        return sb.toString();
    }

    /** The ONLY place a mail is sent. Reached only by the exact typed text "email send N". */
    private static String send(Context c, long id) {
        if (!EmailSend.sendOn(c)) {
            return "\uD83D\uDD12 Sending is OFF. Turn on \"Let Ultron send mail\" in Settings > Email, then type the command again.";
        }
        EmailDrafts.Draft d = EmailDrafts.get(c, id);
        if (d == null) return "There is no draft #" + id + ". Type: email drafts";
        try {
            EmailSmtp.send(EmailSend.smtpHost(c), EmailSend.smtpPort(c), EmailConfig.address(c), EmailConfig.password(c),
                d.to, d.subject, d.body, d.irt, d.refs);
        } catch (EmailClient.AuthException e) {
            return "\u26A0\uFE0F The mail server refused the login for sending. Check the app password in Settings > Email. Nothing was sent; draft #" + id + " is saved.";
        } catch (Exception e) {
            String why = e.getMessage() == null ? "unknown problem" : EmailMime.clean(e.getMessage(), 100);
            return "\u26A0\uFE0F Could not send: " + why + ". Draft #" + id + " is still saved. If unsure, look in your Sent folder before trying again.";
        }
        EmailDrafts.remove(c, id);
        EmailSend.countSend(c);
        return "\u2705 Sent to " + d.to + "\nSubject: " + d.subject;
    }
}
