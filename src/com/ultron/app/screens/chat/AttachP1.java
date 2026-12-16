package com.ultron.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;

/** Reads files and folders attached in chat. Text goes to the model as text, images and PDFs as inline data. */

abstract class AttachP1 {
    static final int MAX_TEXT_FILE = 60000;

    static final int MAX_TEXT_TOTAL = 150000;

    static final int MAX_FOLDER_FILES = 60;

    static final int MAX_ENTRIES = 400;

    static final int MAX_DEPTH = 5;

    static final int MAX_INLINE = 7 * 1024 * 1024;

    static final int MAX_CTX = 40000;

    static final class Item {
        String name = "";
        boolean folder = false;
        int count = 0;
        int skipped = 0;
        String text = "";
        String mime = "";
        String b64 = "";
        int bytes = 0;
        String problem = "";

        boolean ok() {
            return problem.isEmpty() && (!text.isEmpty() || !b64.isEmpty());
        }
    }

    static final class Entry {
        String id = "";
        String name = "";
        String mime = "";
        long size = -1;
        boolean dir = false;
    }

    static final class Walk {
        final StringBuilder struct = new StringBuilder();
        final StringBuilder body = new StringBuilder();
        int read = 0;
        int skipped = 0;
        int chars = 0;
        int entries = 0;
    }

    static final HashSet<String> TEXT_EXT = new HashSet<String>(Arrays.asList(
        "txt", "md", "markdown", "json", "xml", "csv", "tsv", "log", "java", "kt", "kts", "py", "js", "mjs",
        "ts", "tsx", "jsx", "html", "htm", "css", "scss", "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "rb",
        "php", "sh", "bash", "yml", "yaml", "toml", "ini", "cfg", "conf", "properties", "gradle", "sql",
        "swift", "dart", "lua", "r", "tex", "srt", "gitignore", "bat", "ps1", "vue", "svelte"));

    static final HashSet<String> SKIP_DIRS = new HashSet<String>(Arrays.asList(
        "node_modules", "build", "dist", "out", "venv", "__pycache__"));

    // ---------- helpers ----------

    static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }

    static boolean textByName(String name, String mime) {
        if (mime != null && (mime.startsWith("text/") || mime.equals("application/json")
            || mime.equals("application/xml") || mime.equals("application/javascript")
            || mime.equals("application/x-sh"))) return true;
        return TEXT_EXT.contains(ext(name));
    }

    static String inlineMime(String name, String mime) {
        String m = mime == null ? "" : mime.toLowerCase(Locale.ROOT);
        if (m.equals("image/png") || m.equals("image/jpeg") || m.equals("image/webp")
            || m.equals("image/heic") || m.equals("image/heif") || m.equals("application/pdf")) return m;
        String e = ext(name);
        if (e.equals("png")) return "image/png";
        if (e.equals("jpg") || e.equals("jpeg")) return "image/jpeg";
        if (e.equals("webp")) return "image/webp";
        if (e.equals("heic")) return "image/heic";
        if (e.equals("heif")) return "image/heif";
        if (e.equals("pdf")) return "application/pdf";
        return "";
    }

    static String displayName(Context c, Uri uri) {
        String name = "";
        Cursor cur = null;
        try {
            cur = c.getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cur != null && cur.moveToFirst() && !cur.isNull(0)) name = cur.getString(0);
        } catch (Exception e) {
            // fall through to the path
        } finally {
            if (cur != null) cur.close();
        }
        if (name == null || name.isEmpty()) {
            String p = uri.getLastPathSegment();
            name = p == null ? "file" : p;
            int s = name.lastIndexOf('/');
            if (s >= 0) name = name.substring(s + 1);
        }
        return name;
    }

    static byte[] readBytes(Context c, Uri uri, int max) throws Exception {
        InputStream in = c.getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("cannot open");
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while (out.size() < max && (n = in.read(buf)) > 0) {
                out.write(buf, 0, Math.min(n, max - out.size()));
            }
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    static boolean binary(byte[] b) {
        int n = Math.min(b.length, 2048);
        for (int i = 0; i < n; i++) {
            if (b[i] == 0) return true;
        }
        return false;
    }

    static String decode(byte[] b, boolean cutByBytes) throws Exception {
        String s = new String(b, "UTF-8");
        boolean cut = cutByBytes;
        if (s.length() > MAX_TEXT_FILE) {
            s = s.substring(0, MAX_TEXT_FILE);
            cut = true;
        }
        return cut ? s + "\n\u2026[truncated]" : s;
    }

    // ---------- reading ----------

    static Item readFile(Context c, Uri uri) {
        Item it = new Item();
        it.name = displayName(c, uri);
        try {
            String mime = c.getContentResolver().getType(uri);
            String im = inlineMime(it.name, mime);
            if (!im.isEmpty()) {
                byte[] b = readBytes(c, uri, MAX_INLINE + 1);
                if (b.length > MAX_INLINE) {
                    it.problem = "too large (max 7 MB)";
                    return it;
                }
                it.mime = im;
                it.bytes = b.length;
                it.b64 = Base64.encodeToString(b, Base64.NO_WRAP);
                return it;
            }
            int limit = MAX_TEXT_FILE * 3;
            byte[] b = readBytes(c, uri, limit + 1);
            if (b.length == 0) {
                it.problem = "the file is empty";
                return it;
            }
            if (binary(b)) {
                it.problem = "unsupported type. Use text, code, PDF or an image";
                return it;
            }
            it.text = decode(b, b.length > limit);
        } catch (Exception e) {
            it.problem = "could not be read (" + e.getMessage() + ")";
        }
        return it;
    }
}
