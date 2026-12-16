package com.ultron.app;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Reads files and folders attached in chat. Text goes to the model as text, images and PDFs as inline data. */

final class Attach extends AttachP1 {
    static void walk(Context c, Uri tree, String docId, String path, int depth, Walk w) {
        ArrayList<Entry> list = new ArrayList<Entry>();
        Cursor cur = null;
        try {
            Uri kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId);
            cur = c.getContentResolver().query(kids, new String[]{
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE,
                DocumentsContract.Document.COLUMN_SIZE}, null, null, null);
            while (cur != null && cur.moveToNext()) {
                Entry en = new Entry();
                en.id = cur.getString(0);
                en.name = cur.getString(1) == null ? "" : cur.getString(1);
                en.mime = cur.getString(2) == null ? "" : cur.getString(2);
                en.size = cur.isNull(3) ? -1 : cur.getLong(3);
                en.dir = DocumentsContract.Document.MIME_TYPE_DIR.equals(en.mime);
                list.add(en);
            }
        } catch (Exception ex) {
            // unreadable folder: list stays empty
        } finally {
            if (cur != null) cur.close();
        }
        Collections.sort(list, new Comparator<Entry>() {
            @Override
            public int compare(Entry a, Entry b) {
                if (a.dir != b.dir) return a.dir ? -1 : 1;
                return a.name.compareToIgnoreCase(b.name);
            }
        });
        for (Entry en : list) {
            if (w.entries >= MAX_ENTRIES) {
                w.skipped++;
                continue;
            }
            w.entries++;
            String p = path + en.name;
            if (en.dir) {
                boolean skip = en.name.startsWith(".") || SKIP_DIRS.contains(en.name) || depth >= MAX_DEPTH;
                w.struct.append(p).append(skip ? "/ (skipped)\n" : "/\n");
                if (!skip) walk(c, tree, en.id, p + "/", depth + 1, w);
                continue;
            }
            w.struct.append(p).append('\n');
            boolean tooBig = en.size > 1024 * 1024;
            if (!textByName(en.name, en.mime) || tooBig || w.read >= MAX_FOLDER_FILES || w.chars >= MAX_TEXT_TOTAL) {
                w.skipped++;
                continue;
            }
            try {
                int limit = MAX_TEXT_FILE * 3;
                byte[] b = readBytes(c, DocumentsContract.buildDocumentUriUsingTree(tree, en.id), limit + 1);
                if (b.length == 0 || binary(b)) {
                    w.skipped++;
                    continue;
                }
                String t = decode(b, b.length > limit);
                w.body.append("\n\n=== ").append(p).append(" ===\n").append(t);
                w.read++;
                w.chars += t.length();
            } catch (Exception ex) {
                w.skipped++;
            }
        }
    }

    static Item readFolder(Context c, Uri tree) {
        Item it = new Item();
        it.folder = true;
        try {
            String rootId = DocumentsContract.getTreeDocumentId(tree);
            it.name = displayName(c, DocumentsContract.buildDocumentUriUsingTree(tree, rootId));
            Walk w = new Walk();
            walk(c, tree, rootId, "", 0, w);
            it.count = w.read;
            it.skipped = w.skipped;
            if (w.read == 0) {
                it.problem = "no readable text files found";
                return it;
            }
            StringBuilder sb = new StringBuilder();
            sb.append("[Attached folder: ").append(it.name).append("]\nFile tree:\n").append(w.struct);
            sb.append("\nFile contents:").append(w.body);
            if (w.skipped > 0) {
                sb.append("\n\n(").append(w.skipped).append(" files not included: binary, large or over the limit)");
            }
            it.text = sb.toString();
        } catch (Exception e) {
            it.problem = "could not be read (" + e.getMessage() + ")";
        }
        return it;
    }

    // ---------- what the model sees ----------

    static String block(Item it) {
        if (it.folder) return it.text;
        if (it.text.isEmpty()) return "";
        return "[Attached file: " + it.name + "]\n" + it.text;
    }

    /** Text form of the attachments. cap <= 0 means no limit. */
    static String context(List<Item> items, int cap) {
        StringBuilder sb = new StringBuilder();
        for (Item it : items) {
            if (!it.ok()) continue;
            if (!it.b64.isEmpty()) {
                sb.append("[Attached ").append(it.mime.startsWith("image/") ? "image" : "PDF")
                    .append(": ").append(it.name).append("]\n\n");
            } else {
                sb.append(block(it)).append("\n\n");
            }
        }
        String s = sb.toString().trim();
        if (cap > 0 && s.length() > cap) s = s.substring(0, cap) + "\n\u2026[truncated]";
        return s;
    }

    /** One user message with inline images/PDFs first and the text after. */
    static JSONObject message(String text, List<Item> items) throws Exception {
        JSONArray parts = new JSONArray();
        for (Item it : items) {
            if (!it.ok() || it.b64.isEmpty()) continue;
            parts.put(new JSONObject().put("inlineData",
                new JSONObject().put("mimeType", it.mime).put("data", it.b64)));
        }
        String ctx = context(items, 0);
        parts.put(new JSONObject().put("text", ctx.isEmpty() ? text : text + "\n\n" + ctx));
        return new JSONObject().put("role", "user").put("parts", parts);
    }

    static String label(Item it) {
        if (it.folder) return "\uD83D\uDCC1 " + it.name + " (" + it.count + " files)";
        return "\uD83D\uDCCE " + it.name;
    }

    static String labels(List<Item> items) {
        StringBuilder sb = new StringBuilder();
        for (Item it : items) {
            if (sb.length() > 0) sb.append("   ");
            sb.append(label(it));
        }
        return sb.toString();
    }
}
