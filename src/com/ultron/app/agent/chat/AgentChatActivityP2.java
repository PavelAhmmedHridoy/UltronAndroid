package com.ultron.app;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Chat with Ultron the manager. Same look as the normal chat, but this one is only for the agent:
 * it answers, sets reminders through Task AI, or hands big goals to the company (HR > leaders > workers).
 * A pinned card at the top shows the live progress of the project.
 */

abstract class AgentChatActivityP2 extends AgentChatActivityP1 {
    void newChat() {
        if (OrgEngine.running && !OrgStore.paused(this)) {
            Ui.toast(this, "A project is running. Say \"pause\" first");
            return;
        }
        OrgStore.clearProject(this);
        OrgStore.clearChat(this);
        messages.removeAllViews();
        typingRow = null;
        shown = 0;
        cardSig = "";
        syncChat();
        renderCard();
    }

    void setBusy(boolean b) {
        busy = b;
        sendIcon.setType(b ? IconView.STOP : IconView.SEND);
        updateSendState();
        syncChat();
        refreshStatus();
    }

    void updateSendState() {
        boolean has = input.getText().toString().trim().length() > 0;
        sendBtn.setAlpha(busy || has ? 1f : 0.45f);
    }

    // ---------- status and empty state ----------

    String stateWord() {
        if (AgentService.busy) {
            String n = AgentService.liveNote;
            return "Phone \u00B7 step " + AgentService.step + (n == null || n.isEmpty() ? "" : " \u00B7 "
                + (n.length() > 40 ? n.substring(0, 40) + "..." : n));
        }
        OrgNode r = OrgStore.root(this);
        if (r == null) return "Manager \u00B7 ready";
        if (r.status == OrgNode.DONE) return "Project finished";
        if (OrgEngine.running) return "Company working";
        return OrgStore.paused(this) ? "Project paused" : "Project waiting";
    }

    void refreshStatus() {
        statusLine.setText(stateWord());
        headerOrb.setThinking(busy || OrgEngine.running || AgentService.busy);
    }

    void updateEmpty() {
        boolean noKey = Store.key(this).isEmpty();
        empty.setVisibility(shown == 0 ? View.VISIBLE : View.GONE);
        emptySub.setText(noKey ? "Connect your Gemini API key to unlock the agent."
            : "Give me a goal. I split it between my HR heads, team leaders and workers, and report back.");
        emptyBtn.setVisibility(noKey ? View.VISIBLE : View.GONE);
        chips.setVisibility(noKey ? View.GONE : View.VISIBLE);
    }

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

    // ---------- messages (same bubbles as the normal chat) ----------

    void syncChat() {
        List<String[]> fresh = OrgStore.chatFrom(this, shown);
        if (fresh.isEmpty() && (typingRow != null) == busy) {
            updateEmpty();
            return;
        }
        hideTyping();
        for (String[] m : fresh) {
            long t = 0;
            try {
                t = Long.parseLong(m[2]);
            } catch (Exception e) {
                t = 0;
            }
            addMessage(m[0], m[1], t);
            shown++;
        }
        if (busy) showTyping();
        updateEmpty();
    }

    String fmtTime(long t) {
        return t <= 0 ? "" : new SimpleDateFormat("h:mm a", Locale.getDefault()).format(new Date(t));
    }

    void copyText(String s) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Ultron", s));
        Ui.toast(this, "Copied to clipboard");
    }

    void addMessage(final String role, final String text, long t) {
        boolean user = "user".equals(role);
        CharSequence shownText = user ? text : Md.format(text);

        TextView bubble = new TextView(this);
        bubble.setTextSize(16.5f);
        bubble.setLineSpacing(0, 1.18f);
        bubble.setTextColor(user ? 0xFFFFFFFF : Theme.TEXT);
        bubble.setBackgroundResource(user ? R.drawable.bubble_user : R.drawable.bubble_bot);
        bubble.setPadding(dp(16), dp(12), dp(16), dp(12));
        int sw = getResources().getDisplayMetrics().widthPixels;
        int maxW = user ? (int) ((sw - dp(20)) * 0.92f) : sw - dp(20) - dp(42);
        int want = (int) Math.ceil(android.text.Layout.getDesiredWidth(shownText, bubble.getPaint())) + dp(38);
        int bw = Math.max(dp(52), Math.min(maxW, want));
        bubble.setText(shownText);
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
            col.addView(Ui.text(this, fmtTime(t), 11, Theme.MUTED), Ui.lp(-2, -2, 0, dp(4), dp(4), 0));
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
        Ui.enter(row);
        scrollToBottom();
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
        typingRow = row;
        scrollToBottom();
    }

    void hideTyping() {
        if (typingRow != null) {
            messages.removeView(typingRow);
            typingRow = null;
        }
    }

    void scrollToBottom() {
        scroll.post(new Runnable() {
            @Override
            public void run() {
                View child = scroll.getChildAt(0);
                if (child != null) scroll.smoothScrollTo(0, child.getHeight());
            }
        });
    }

    // ---------- the pinned project card ----------

    String symbol(OrgNode n) {
        if (n.status == OrgNode.DONE) return "\u2713";
        if (n.status == OrgNode.FAILED) return "\u2715";
        return n.status == OrgNode.PENDING ? "\u25CB" : "\u25CF";
    }

    int symbolColor(OrgNode n) {
        if (n.status == OrgNode.DONE) return Theme.GREEN;
        if (n.status == OrgNode.FAILED) return Theme.RED;
        return n.status == OrgNode.PENDING ? Theme.MUTED : Theme.CYAN;
    }
}
