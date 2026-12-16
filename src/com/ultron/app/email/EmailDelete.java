package com.ultron.app;

import java.util.ArrayList;

/** "email delete N": the owner's own typed command. The AI can never reach this. Deletes one unread mail (to Trash when possible). */
final class EmailDelete {
    private EmailDelete() {
    }

    static String run(android.content.Context c, int n) throws Exception {
        if (!EmailConfig.configured(c)) return "Email is not connected. Settings > Email.";
        if (n < 1 || n > 5) return "Which mail? Type: email inbox, then use its number, like: email delete 2";
        if (System.currentTimeMillis() - EmailReader.checkedAt(c) > 2L * 60 * 1000) EmailReader.refreshNow(c);
        ArrayList<EmailClient.Msg> list = EmailReader.cached(c);
        if (n > list.size()) return "I do not see unread mail number " + n + ". Type: email inbox";
        EmailClient.Msg msg = list.get(n - 1);
        boolean gmail = EmailConfig.provider(c) == 0;
        String[] trash = gmail
            ? new String[]{"[Gmail]/Trash", "[Google Mail]/Trash", "[Gmail]/Bin", "[Google Mail]/Bin"}
            : new String[]{"Trash", "INBOX.Trash", "Deleted Messages", "Deleted Items"};
        String moved;
        try {
            moved = EmailFull.deleteNth(EmailConfig.host(c), EmailConfig.PORT, EmailConfig.address(c), EmailConfig.password(c),
                n, msg.from, msg.subject, trash, gmail);
        } catch (EmailClient.AuthException e) {
            return "\u26A0\uFE0F The mail server refused the login. Check your app password in Settings > Email.";
        } catch (java.io.IOException e) {
            return "\u26A0\uFE0F " + EmailMime.clean(String.valueOf(e.getMessage()), 160);
        }
        EmailReader.refreshNow(c);
        EmailBiz.log(c, "DELETED mail: " + EmailMime.clean(msg.subject, 50));
        return "\uD83D\uDDD1\uFE0F Deleted \"" + EmailMime.clean(msg.subject, 60) + "\" from " + msg.from
            + (moved.isEmpty() ? " (taken out of the inbox, still in All Mail)" : " (moved to " + moved + ")");
    }
}
