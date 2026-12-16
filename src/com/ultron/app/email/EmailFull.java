package com.ultron.app;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Reads ONE unread mail in full (headers and, if asked, the text). Read only: EXAMINE + BODY.PEEK, so the mail
 * is NOT marked as read. Uses the position in the unread list (1 = newest) and checks that sender and subject
 * still match what the owner saw, so a changed inbox can never make Ultron answer the wrong mail.
 */
final class EmailFull {
    static final class Mail {
        String from = "", replyTo = "", subject = "", messageId = "", refs = "", date = "", body = "";
        boolean bulk = false; // list or automatic mail: never auto-answered
    }

    private SSLSocket sock;
    private InputStream in;
    private OutputStream out;
    private int tag = 0;

    private EmailFull() {
    }

    /** Blocking. n = 1 is the newest unread mail. expFrom / expSubject = what the owner's list showed. */
    static Mail nthUnread(String host, int port, String user, String pass, int n, boolean wantBody,
                          String expFrom, String expSubject) throws Exception {
        EmailFull c = new EmailFull();
        try {
            c.open(host, port);
            if (user.matches("(?s).*[\\r\\n].*") || pass.matches("(?s).*[\\r\\n].*")) throw new EmailClient.AuthException("bad characters");
            try {
                c.run("LOGIN " + quote(user) + " " + quote(pass));
            } catch (IOException e) {
                throw new EmailClient.AuthException(e.getMessage());
            }
            c.run("EXAMINE INBOX");
            ArrayList<Integer> ids = new ArrayList<Integer>();
            for (String s : c.run("SEARCH UNSEEN")) {
                if (!s.startsWith("* SEARCH")) continue;
                for (String x : s.substring(8).trim().split("\\s+")) {
                    try {
                        ids.add(Integer.parseInt(x));
                    } catch (NumberFormatException e) {
                        // skip
                    }
                }
            }
            if (n < 1 || n > ids.size()) throw new IOException("That unread mail is gone. Type: email inbox");
            Collections.sort(ids);
            int seq = ids.get(ids.size() - n);
            String block = c.literal(c.run("FETCH " + seq
                + " (BODY.PEEK[HEADER.FIELDS (FROM REPLY-TO SUBJECT DATE MESSAGE-ID REFERENCES AUTO-SUBMITTED PRECEDENCE LIST-ID LIST-UNSUBSCRIBE CONTENT-TYPE CONTENT-TRANSFER-ENCODING)])"));
            block = utf8(block);
            String from = EmailMime.clean(EmailMime.person(EmailMime.header(block, "From")), 40);
            String subj = EmailMime.clean(EmailMime.decode(EmailMime.header(block, "Subject")), 90);
            if (subj.isEmpty()) subj = "(no subject)";
            if (!from.equals(expFrom) || !subj.equals(expSubject)) {
                throw new IOException("Your inbox changed since the last check. Type: email inbox");
            }
            Mail m = new Mail();
            m.from = EmailMime.header(block, "From");
            m.replyTo = EmailMime.header(block, "Reply-To");
            m.subject = EmailMime.clean(EmailMime.decode(EmailMime.header(block, "Subject")), 150);
            m.messageId = EmailMime.header(block, "Message-ID");
            m.refs = EmailMime.header(block, "References");
            m.date = EmailMime.clean(EmailMime.header(block, "Date"), 40);
            String autoSub = EmailMime.header(block, "Auto-Submitted").trim().toLowerCase(java.util.Locale.ROOT);
            String prec = EmailMime.header(block, "Precedence").trim().toLowerCase(java.util.Locale.ROOT);
            m.bulk = (!autoSub.isEmpty() && !autoSub.equals("no")) || prec.equals("bulk") || prec.equals("list") || prec.equals("junk")
                || !EmailMime.header(block, "List-Id").isEmpty() || !EmailMime.header(block, "List-Unsubscribe").isEmpty();
            if (wantBody) {
                String raw = c.literal(c.run("FETCH " + seq + " (BODY.PEEK[TEXT]<0.60000>)"));
                if (raw.endsWith(")")) raw = raw.substring(0, raw.length() - 1);
                m.body = EmailBody.plain(EmailMime.header(block, "Content-Type"),
                    EmailMime.header(block, "Content-Transfer-Encoding"), raw);
            }
            return m;
        } finally {
            c.close();
        }
    }

    /**
     * Deletes ONE unread mail (typed command "email delete N" only). Moves it to the Trash folder first, then removes it from the inbox.
     * Same safety as nthUnread: sender and subject must still match what the owner saw. Returns the Trash folder used ("" = none).
     * Without a Trash folder only Gmail goes on (the mail is then only taken out of the inbox and stays in All Mail); other providers stop, nothing is lost.
     */
    static String deleteNth(String host, int port, String user, String pass, int n, String expFrom, String expSubject,
                            String[] trashNames, boolean gmail) throws Exception {
        EmailFull c = new EmailFull();
        try {
            c.open(host, port);
            if (user.matches("(?s).*[\\r\\n].*") || pass.matches("(?s).*[\\r\\n].*")) throw new EmailClient.AuthException("bad characters");
            try {
                c.run("LOGIN " + quote(user) + " " + quote(pass));
            } catch (IOException e) {
                throw new EmailClient.AuthException(e.getMessage());
            }
            c.run("SELECT INBOX");
            ArrayList<Integer> ids = new ArrayList<Integer>();
            for (String s : c.run("SEARCH UNSEEN")) {
                if (!s.startsWith("* SEARCH")) continue;
                for (String x : s.substring(8).trim().split("\\s+")) {
                    try {
                        ids.add(Integer.parseInt(x));
                    } catch (NumberFormatException e) {
                        // skip
                    }
                }
            }
            if (n < 1 || n > ids.size()) throw new IOException("That unread mail is gone. Type: email inbox");
            Collections.sort(ids);
            int seq = ids.get(ids.size() - n);
            String block = c.literal(c.run("FETCH " + seq + " (BODY.PEEK[HEADER.FIELDS (FROM SUBJECT)])"));
            block = utf8(block);
            String from = EmailMime.clean(EmailMime.person(EmailMime.header(block, "From")), 40);
            String subj = EmailMime.clean(EmailMime.decode(EmailMime.header(block, "Subject")), 90);
            if (subj.isEmpty()) subj = "(no subject)";
            if (!from.equals(expFrom) || !subj.equals(expSubject)) {
                throw new IOException("Your inbox changed since the last check. Nothing was deleted. Type: email inbox");
            }
            String moved = "";
            for (String t : trashNames) {
                try {
                    c.run("COPY " + seq + " " + quote(t));
                    moved = t;
                    break;
                } catch (IOException e) {
                    // that folder name does not exist here: try the next one
                }
            }
            if (moved.isEmpty() && !gmail) throw new IOException("Could not find the Trash folder, so nothing was deleted.");
            c.run("STORE " + seq + " +FLAGS.SILENT (\\Deleted)");
            c.run("EXPUNGE");
            return moved;
        } finally {
            c.close();
        }
    }

    private static String utf8(String latin1) {
        try {
            return new String(latin1.getBytes("ISO-8859-1"), "UTF-8");
        } catch (Exception e) {
            return latin1;
        }
    }

    /** The {n} literal part of the first FETCH answer ("" if none). Text stays ISO-8859-1 until decoded. */
    private String literal(ArrayList<String> items) {
        for (String s : items) {
            int nl = s.indexOf('\n');
            if (s.startsWith("* ") && nl >= 0) return s.substring(nl + 1);
        }
        return "";
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private void open(String host, int port) throws IOException {
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(host, port), 12000);
        raw.setSoTimeout(20000);
        sock = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, port, true);
        sock.startHandshake();
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(host, sock.getSession())) {
            throw new IOException("The mail server's certificate does not match " + host);
        }
        in = new BufferedInputStream(sock.getInputStream());
        out = sock.getOutputStream();
        String hello = line();
        if (!hello.startsWith("* OK") && !hello.startsWith("* PREAUTH")) throw new IOException("Unexpected greeting");
    }

    private void close() {
        try {
            if (out != null) run("LOGOUT");
        } catch (Exception e) {
            // ignore
        }
        try {
            if (sock != null) sock.close();
        } catch (Exception e) {
            // ignore
        }
    }

    private ArrayList<String> run(String cmd) throws IOException {
        String t = "f" + (++tag);
        out.write((t + " " + cmd + "\r\n").getBytes("UTF-8"));
        out.flush();
        ArrayList<String> items = new ArrayList<String>();
        Pattern lit = Pattern.compile("\\{(\\d+)\\}$");
        while (true) {
            String l = line();
            if (l.startsWith(t + " ")) {
                if (!l.startsWith(t + " OK")) throw new IOException(l.substring(t.length() + 1));
                return items;
            }
            StringBuilder item = new StringBuilder(l);
            Matcher m = lit.matcher(l);
            int guard = 0;
            while (m.find() && guard++ < 8) {
                int n = Integer.parseInt(m.group(1));
                if (n > 200000) throw new IOException("Mail part too large");
                item.append('\n').append(bytes(n));
                l = line();
                item.append(l);
                m = lit.matcher(l);
            }
            items.add(item.toString());
        }
    }

    private String line() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int ch;
        while ((ch = in.read()) != -1) {
            if (ch == '\n') break;
            if (ch != '\r') b.write(ch);
            if (b.size() > 200000) throw new IOException("Line too long");
        }
        if (ch == -1 && b.size() == 0) throw new IOException("Connection closed");
        return new String(b.toByteArray(), "ISO-8859-1");
    }

    private String bytes(int n) throws IOException {
        byte[] buf = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(buf, got, n - got);
            if (r < 0) throw new IOException("Connection closed");
            got += r;
        }
        return new String(buf, "ISO-8859-1");
    }
}
