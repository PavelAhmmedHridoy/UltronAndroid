package com.ultron.app;

import android.util.Base64;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Minimal SMTP client (TLS 465 or STARTTLS 587, AUTH PLAIN). Sends ONE plain-text mail to ONE address.
 * It is only called by EmailCommands.send, which only runs on the exact typed command "email send N".
 */
final class EmailSmtp {
    private Socket sock;
    private InputStream in;
    private OutputStream out;
    private String host;

    private EmailSmtp() {
    }

    /** Blocking. Call from a background thread. Throws if anything is not accepted by the server. */
    static void send(String host, int port, String user, String pass, String to, String subject, String body,
                     String inReplyTo, String refs) throws Exception {
        send(host, port, user, pass, to, subject, body, inReplyTo, refs, false);
    }

    /** auto = true adds "Auto-Submitted: auto-replied" so other auto-responders never answer it (stops endless mail loops). */
    static void send(String host, int port, String user, String pass, String to, String subject, String body,
                     String inReplyTo, String refs, boolean auto) throws Exception {
        if (!EmailSend.valid(user) || !EmailSend.valid(to)) throw new IOException("Bad email address");
        if (pass.matches("(?s).*[\\r\\n].*")) throw new EmailClient.AuthException("bad characters");
        EmailSmtp s = new EmailSmtp();
        s.host = host;
        try {
            s.open(host, port);
            s.cmd("EHLO localhost", 250);
            if (port != 465) {
                s.cmd("STARTTLS", 220);
                s.upgrade(port);
                s.cmd("EHLO localhost", 250);
            }
            s.auth(user, pass);
            s.cmd("MAIL FROM:<" + user + ">", 250);
            s.cmd("RCPT TO:<" + to + ">", 250, 251);
            s.cmd("DATA", 354);
            s.out.write(message(user, to, subject, body, inReplyTo, refs, auto).getBytes("UTF-8"));
            s.out.write(".\r\n".getBytes("UTF-8"));
            s.out.flush();
            s.expect(250);
        } finally {
            s.close();
        }
    }

    private void open(String h, int port) throws Exception {
        Socket raw = new Socket();
        raw.connect(new InetSocketAddress(h, port), 12000);
        raw.setSoTimeout(20000);
        sock = port == 465 ? tls(raw, h, port) : raw;
        in = new BufferedInputStream(sock.getInputStream());
        out = sock.getOutputStream();
        expect(220);
    }

    private SSLSocket tls(Socket raw, String h, int port) throws IOException {
        SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, h, port, true);
        s.startHandshake();
        // SSLSocket does not check the server name by itself: do it, or anyone could pose as the mail server.
        if (!HttpsURLConnection.getDefaultHostnameVerifier().verify(h, s.getSession())) {
            throw new IOException("The mail server's certificate does not match " + h);
        }
        return s;
    }

    private void upgrade(int port) throws IOException {
        sock = tls(sock, host, port);
        in = new BufferedInputStream(sock.getInputStream());
        out = sock.getOutputStream();
    }

    private void close() {
        try {
            if (out != null) write("QUIT");
        } catch (Exception e) {
            // ignore
        }
        try {
            if (sock != null) sock.close();
        } catch (Exception e) {
            // ignore
        }
    }

    private void auth(String user, String pass) throws Exception {
        String tok = Base64.encodeToString(("\0" + user + "\0" + pass).getBytes("UTF-8"), Base64.NO_WRAP);
        write("AUTH PLAIN " + tok);
        StringBuilder t = new StringBuilder();
        int code = reply(t);
        if (code == 235) return;
        String m = EmailMime.clean(t.toString(), 80);
        if (code == 535 || code == 534 || code == 530 || code == 538) throw new EmailClient.AuthException(m);
        throw new IOException("Server said: " + m);
    }

    private void cmd(String c, int... ok) throws Exception {
        write(c);
        expect(ok);
    }

    private void expect(int... ok) throws Exception {
        StringBuilder t = new StringBuilder();
        int code = reply(t);
        for (int k : ok) if (k == code) return;
        throw new IOException("Server said: " + EmailMime.clean(t.toString(), 100));
    }

    private void write(String s) throws IOException {
        out.write((s + "\r\n").getBytes("UTF-8"));
        out.flush();
    }

    private int reply(StringBuilder text) throws IOException {
        while (true) {
            String l = line();
            if (l.length() < 3) throw new IOException("Bad answer from the mail server");
            int code;
            try {
                code = Integer.parseInt(l.substring(0, 3));
            } catch (NumberFormatException e) {
                throw new IOException("Bad answer from the mail server");
            }
            text.append(l).append('\n');
            if (l.length() == 3 || l.charAt(3) != '-') return code;
        }
    }

    private String line() throws IOException {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int ch;
        while ((ch = in.read()) != -1) {
            if (ch == '\n') break;
            if (ch != '\r') b.write(ch);
            if (b.size() > 4000) throw new IOException("Line too long");
        }
        if (ch == -1 && b.size() == 0) throw new IOException("Connection closed");
        return new String(b.toByteArray(), "ISO-8859-1");
    }

    // ---------- the message itself ----------

    private static String message(String from, String to, String subject, String body, String irt, String refs, boolean auto) throws Exception {
        StringBuilder h = new StringBuilder();
        h.append("From: ").append(from).append("\r\n");
        h.append("To: ").append(to).append("\r\n");
        h.append("Subject: ").append(subjectHeader(subject)).append("\r\n");
        h.append("Date: ").append(new SimpleDateFormat("EEE, d MMM yyyy HH:mm:ss Z", Locale.US).format(new Date())).append("\r\n");
        h.append("Message-ID: <").append(UUID.randomUUID().toString()).append('@').append(from.substring(from.indexOf('@') + 1)).append(">\r\n");
        if (auto) h.append("Auto-Submitted: auto-replied\r\n");
        String r = ids(irt, 1);
        if (!r.isEmpty()) {
            h.append("In-Reply-To: ").append(r).append("\r\n");
            h.append("References: ").append(ids(refs + " " + irt, 10)).append("\r\n");
        }
        h.append("MIME-Version: 1.0\r\nContent-Type: text/plain; charset=UTF-8\r\nContent-Transfer-Encoding: base64\r\n\r\n");
        String b64 = Base64.encodeToString(body.replace("\r\n", "\n").replace("\n", "\r\n").getBytes("UTF-8"), Base64.NO_WRAP);
        for (int i = 0; i < b64.length(); i += 76) {
            h.append(b64, i, Math.min(b64.length(), i + 76)).append("\r\n");
        }
        return h.toString();
    }

    /** Keeps only well-formed <id@host> tokens (last `max` of them), so no header can be injected. */
    private static String ids(String s, int max) {
        Matcher m = Pattern.compile("<[^<>\\s@]+@[^<>\\s]+>").matcher(s == null ? "" : s);
        List<String> all = new ArrayList<String>();
        while (m.find()) all.add(m.group());
        StringBuilder o = new StringBuilder();
        for (int i = Math.max(0, all.size() - max); i < all.size(); i++) {
            if (o.length() > 0) o.append(' ');
            o.append(all.get(i));
        }
        return o.toString();
    }

    private static String subjectHeader(String s) throws Exception {
        String t = s.replaceAll("\\p{Cntrl}+", " ").trim();
        if (t.matches("[\\x20-\\x7E]*")) return t;
        StringBuilder o = new StringBuilder();
        StringBuilder cur = new StringBuilder();
        int bytes = 0;
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i);
            String ch = new String(Character.toChars(cp));
            int n = ch.getBytes("UTF-8").length;
            if (bytes + n > 42 && cur.length() > 0) {
                word(o, cur);
                bytes = 0;
            }
            cur.append(ch);
            bytes += n;
            i += Character.charCount(cp);
        }
        word(o, cur);
        return o.toString();
    }

    private static void word(StringBuilder o, StringBuilder cur) throws Exception {
        if (cur.length() == 0) return;
        if (o.length() > 0) o.append("\r\n ");
        o.append("=?UTF-8?B?").append(Base64.encodeToString(cur.toString().getBytes("UTF-8"), Base64.NO_WRAP)).append("?=");
        cur.setLength(0);
    }
}
