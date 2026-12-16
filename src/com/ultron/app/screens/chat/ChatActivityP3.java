package com.ultron.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

abstract class ChatActivityP3 extends ChatActivityP2 {
    abstract void finishTyper();

    void buildChips() {
        for (final String s : SUGGESTIONS) {
            LinearLayout chip = new LinearLayout(this);
            chip.setGravity(Gravity.CENTER_VERTICAL);
            chip.setBackgroundResource(R.drawable.chip);
            chip.setPadding(dp(16), dp(14), dp(16), dp(14));
            IconView ic = new IconView(this);
            ic.setType(IconView.SPARK);
            ic.setColor(Theme.CYAN);
            chip.addView(ic, Ui.lp(dp(14), dp(14)));
            chip.addView(Ui.text(this, s, 14.5f, Theme.TEXT2), Ui.lp(-2, -2, dp(12), 0, 0, 0));
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    send(s);
                }
            });
            chips.addView(chip, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        }
    }

    // ---------- history ----------

    void loadHistory() {
        try {
            history = new JSONArray(Store.history(this));
        } catch (JSONException e) {
            history = new JSONArray();
        }
        for (int i = 0; i < history.length(); i++) {
            JSONObject m = history.optJSONObject(i);
            if (m != null) addMessage(m.optString("role"), m.optString("text"), m.optLong("t", 0), false, false);
        }
    }

    void putHistory(String role, String text, long t) {
        putHistory(role, text, t, "");
    }

    void putHistory(String role, String text, long t, String ctx) {
        try {
            JSONObject o = new JSONObject().put("role", role).put("text", text).put("t", t);
            if (ctx != null && !ctx.isEmpty()) o.put("ctx", ctx);
            history.put(o);
        } catch (JSONException e) {
            // ignore
        }
        Store.setHistory(this, history.toString());
    }

    JSONArray buildContents() {
        JSONArray out = new JSONArray();
        int start = Math.max(0, history.length() - MAX_CONTEXT);
        for (int i = start; i < history.length(); i++) {
            JSONObject m = history.optJSONObject(i);
            if (m == null) continue;
            String role = m.optString("role");
            if (out.length() == 0 && !"user".equals(role)) continue;
            String body = m.optString("text");
            String cx = m.optString("ctx", "");
            if (!cx.isEmpty() && i >= history.length() - 8) body = body + "\n\n" + cx;
            out.put(Api.msg(role, body));
        }
        return out;
    }

    void newChat() {
        if (history.length() == 0) return;
        Sheet.confirm(this, "Start a new chat?", "This clears the current conversation.",
            "New chat", true, new Runnable() {
                @Override
                public void run() {
                    finishTyper();
                    history = new JSONArray();
                    Store.setHistory(ChatActivityP3.this, "[]");
                    messages.removeAllViews();
                    typingRow = null;
                    errorRow = null;
                    updateEmpty();
                }
            });
    }

    // ---------- message views ----------

    String fmtTime(long t) {
        if (t <= 0) return "";
        return new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(t));
    }

    void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Ultron", s));
        Ui.haptic(messages, Store.haptics(this));
        Ui.toast(this, "Copied to clipboard");
    }

    View addMessage(final String role, final String text, long t, boolean animate, boolean typewriter) {
        boolean user = "user".equals(role);
        CharSequence shown = user ? text : Md.format(text);

        TextView bubble = new TextView(this);
        bubble.setTextSize(16.5f);
        bubble.setLineSpacing(0, 1.18f);
        bubble.setTextColor(user ? 0xFFFFFFFF : Theme.TEXT);
        bubble.setBackgroundResource(user ? R.drawable.bubble_user : R.drawable.bubble_bot);
        bubble.setPadding(dp(16), dp(12), dp(16), dp(12));
        int sw = getResources().getDisplayMetrics().widthPixels;
        int maxW = user ? (int) ((sw - dp(20)) * 0.92f) : sw - dp(20) - dp(42);
        int want = (int) Math.ceil(android.text.Layout.getDesiredWidth(shown, bubble.getPaint())) + dp(38);
        final int bw = Math.max(dp(52), Math.min(maxW, want));
        bubble.setOnLongClickListener(new View.OnLongClickListener() {
            @Override
            public boolean onLongClick(View v) {
                copyText(text);
                return true;
            }
        });

        LinearLayout row = new LinearLayout(this);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(bubble, new LinearLayout.LayoutParams(-1, -2));

        if (user) {
            row.setGravity(Gravity.END);
            col.setGravity(Gravity.END);
            TextView stamp = Ui.text(this, fmtTime(t), 11, Theme.MUTED);
            col.addView(stamp, Ui.lp(-2, -2, 0, dp(4), dp(4), 0));
        } else {
            row.setGravity(Gravity.START);
            OrbView av = new OrbView(this);
            av.setAnimated(false);
            row.addView(av, Ui.lp(dp(30), dp(30), 0, dp(2), dp(10), 0));
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.CENTER_VERTICAL);
            IconView cp = new IconView(this);
            cp.setType(IconView.COPY);
            cp.setColor(Theme.MUTED);
            cp.setPadding(dp(2), dp(2), dp(2), dp(2));
            cp.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    copyText(text);
                }
            });
            actions.addView(cp, Ui.lp(dp(20), dp(20)));
            actions.addView(Ui.text(this, fmtTime(t), 11, Theme.MUTED), Ui.lp(-2, -2, dp(8), 0, 0, 0));
            col.addView(actions, Ui.lp(-2, -2, dp(4), dp(6), 0, 0));
        }
        row.addView(col, new LinearLayout.LayoutParams(bw, -2));
        messages.addView(row, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        if (animate) Ui.enter(row);
        scrollToBottom(true);

        if (!user && typewriter) startTypewriter(bubble, shown);
        else bubble.setText(shown);
        return row;
    }

    void addErrorRow(String msg) {
        TextView tv = Ui.text(this, msg, 14, 0xFFFECACA);
        tv.setBackground(Theme.rect(this, Theme.RED_BG, 16, 0x66F87171, 1));
        tv.setPadding(dp(14), dp(10), dp(14), dp(10));
        tv.setMaxWidth((int) (getResources().getDisplayMetrics().widthPixels * 0.9f));
        messages.addView(tv, Ui.lp(-2, -2, 0, dp(10), 0, 0));
        Ui.enter(tv);
        errorRow = tv;
        scrollToBottom(true);
    }

    void showTyping() {
        LinearLayout row = new LinearLayout(this);
        OrbView av = new OrbView(this);
        av.setAnimated(false);
        row.addView(av, Ui.lp(dp(30), dp(30), 0, dp(2), dp(10), 0));
        LinearLayout bubble = new LinearLayout(this);
        bubble.setBackgroundResource(R.drawable.bubble_bot);
        bubble.setPadding(dp(16), dp(12), dp(16), dp(12));
        bubble.addView(new DotsView(this));
        row.addView(bubble);
        messages.addView(row, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        Ui.enter(row);
        typingRow = row;
        scrollToBottom(true);
    }

    void hideTyping() {
        if (typingRow != null) {
            messages.removeView(typingRow);
            typingRow = null;
        }
    }

    void scrollToBottom(final boolean smooth) {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                View child = scroll.getChildAt(0);
                if (child == null) return;
                if (smooth) scroll.smoothScrollTo(0, child.getHeight());
                else scroll.scrollTo(0, child.getHeight());
            }
        });
    }

    // ---------- typewriter ----------

    void startTypewriter(final TextView tv, final CharSequence full) {
        finishTyper();
        final int total = full.length();
        final int step = Math.max(3, total / 70);
        final int[] pos = {0};
        typerView = tv;
        typerFull = full;
        typer = new Runnable() {
            @Override
            public void run() {
                pos[0] = Math.min(total, pos[0] + step);
                tv.setText(full.subSequence(0, pos[0]));
                scrollToBottom(false);
                if (pos[0] < total) handler.postDelayed(this, 18);
                else typer = null;
            }
        };
        typer.run();
    }
}
