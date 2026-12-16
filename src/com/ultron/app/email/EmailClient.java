package com.ultron.app;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minimal READ-ONLY IMAP client (TLS, port 993). It only uses LOGIN, EXAMINE (read-only open),
 * SEARCH UNSEEN, FETCH BODY.PEEK of three headers, LOGOUT. It never sends mail, never deletes, never marks as read.
 */
final class EmailClient {
    static final class Msg {
        String from = "", subject = "";
        long when;
    }

    static final class Result {
        int unread;
        ArrayList<Msg> list = new ArrayList<Msg>();
    }

    static final class AuthException extends Exception {
        AuthException(String m) {
            super(m);
        }
    }

    private SSLSocket sock;
    private InputStream in;
    private OutputStream out;
    private int tag = 0;

    private EmailClient() {
    }

    /** Blocking. Call from a background thread. */
    static Result check(String host, int port, String user, String pass, int max) throws Exception {
        EmailClient c = new EmailClient();
        try {
            c.open(host, port);
            c.login(user, pass);
            return c.inbox(max);
        } finally {
            c.close();
        }
    }

    private void open(String host, int port) throws IOException {
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(host, port), 12000);
        raw.setSoTimeout(15000);
        sock = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, host, port, true);
        sock.startHandshake();
        // SSLSocket does not check the server name by itself: do it, or anyone could pose as the mail server.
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

    private void login(String user, String pass) throws Exception {
        if (user.matches(".*[\\r\\n].*") || pass.matches(".*[\\r\\n].*")) throw new AuthException("bad characters");
        try {
            run("LOGIN " + quote(user) + " " + quote(pass));
        } catch (IOException e) {
            throw new AuthException(e.getMessage());
        }
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }

    private Result inbox(int max) throws Exception {
        run("EXAMINE INBOX"); // read-only: nothing can be changed
        ArrayList<Integer> ids = new ArrayList<Integer>();
        for (String s : run("SEARCH UNSEEN")) {
            if (!s.startsWith("* SEARCH")) continue;
            for (String n : s.substring(8).trim().split("\\s+")) {
                try {
                    ids.add(Integer.parseInt(n));
                } catch (NumberFormatException e) {
                    // skip
                }
            }
        }
        Result r = new Result();
        r.unread = ids.size();
        if (ids.isEmpty()) return r;
        Collections.sort(ids);
        StringBuilder set = new StringBuilder();
        for (int i = Math.max(0, ids.size() - max); i < ids.size(); i++) {
            if (set.length() > 0) set.append(',');
            set.append(ids.get(i));
        }
        Pattern num = Pattern.compile("^\\* (\\d+) FETCH");
        final ArrayList<Integer> order = new ArrayList<Integer>();
        final ArrayList<Msg> got = new ArrayList<Msg>();
        for (String s : run("FETCH " + set + " (BODY.PEEK[HEADER.FIELDS (FROM SUBJECT DATE)])")) {
            Matcher m = num.matcher(s);
            int nl = s.indexOf('\n');
            if (!m.find() || nl < 0) continue;
            String block = s.substring(nl + 1);
            Msg g = new Msg();
            g.from = EmailMime.clean(EmailMime.person(EmailMime.header(block, "From")), 40);
            g.subject = EmailMime.clean(EmailMime.decode(EmailMime.header(block, "Subject")), 90);
            if (g.subject.isEmpty()) g.subject = "(no subject)";
            g.when = parseDate(EmailMime.header(block, "Date"));
            order.add(Integer.parseInt(m.group(1)));
            got.add(g);
        }
        // newest first (higher sequence number = arrived later)
        while (!got.isEmpty()) {
            int best = 0;
            for (int i = 1; i < got.size(); i++) if (order.get(i) > order.get(best)) best = i;
            r.list.add(got.remove(best));
            order.remove(best);
        }
        return r;
    }

    private static long parseDate(String d) {
        String t = d.replaceAll("\\s*\\(.*\\)\\s*$", "").trim();
        String[] fmts = {"EEE, d MMM yyyy HH:mm:ss Z", "d MMM yyyy HH:mm:ss Z", "EEE, d MMM yyyy HH:mm Z"};
        for (String f : fmts) {
            try {
                return new SimpleDateFormat(f, Locale.US).parse(t).getTime();
            } catch (Exception e) {
                // try next
            }
        }
        return 0;
    }

    /** Sends one command, returns the untagged answers (with any {n} literals joined after a newline). */
    private ArrayList<String> run(String cmd) throws IOException {
        String t = "u" + (++tag);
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
                if (n > 200000) throw new IOException("Header too large");
                item.append('\n').append(literal(n));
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
        return new String(b.toByteArray(), "UTF-8");
    }

    private String literal(int n) throws IOException {
        byte[] buf = new byte[n];
        int got = 0;
        while (got < n) {
            int r = in.read(buf, got, n - got);
            if (r < 0) throw new IOException("Connection closed");
            got += r;
        }
        return new String(buf, "UTF-8");
    }
}
