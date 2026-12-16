package com.ultron.app;

import android.os.Handler;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayList;

/**
 * Settings > Email, in the order a person needs it: live status, account, Auto-reply (switch + writing style),
 * memory summary, sending and privacy, business mode, how to connect (collapsed).
 */
public class EmailSettingsActivity extends PageActivity {
    private int prov;
    private String addr = "", pass = "", host = "";
    private boolean loaded = false;
    private boolean testing = false;
    private EditText fAddr, fPass, fHost;
    private TextView status;
    private LinearLayout bannerHost;
    private final Handler handler = new Handler();
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            refreshLive();
            handler.postDelayed(this, 4000);
        }
    };
    private final Runnable rebuild = new Runnable() {
        @Override public void run() {
            grab();
            content.removeAllViews();
            build(content);
        }
    };

    @Override protected String pageTitle() { return "Email"; }
    @Override protected String pageSubtitle() { return "Read, reply and keep a memory of your mail"; }

    @Override
    protected void onResume() {
        super.onResume();
        refreshLive();
        handler.removeCallbacks(tick);
        handler.postDelayed(tick, 4000);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(tick);
        super.onPause();
    }

    /** Only the status banner and the connection line change by themselves, so typing in a field is never interrupted. */
    private void refreshLive() {
        if (bannerHost != null) {
            bannerHost.removeAllViews();
            bannerHost.addView(EmailUi.banner(this, rebuild));
        }
        if (status != null && !testing) status.setText(current());
    }

    @Override
    protected void build(LinearLayout c) {
        if (!loaded) {
            loaded = true;
            prov = EmailConfig.provider(this);
            addr = EmailConfig.address(this);
            pass = EmailConfig.password(this);
            host = EmailConfig.customHost(this);
        }
        bannerHost = new LinearLayout(this);
        bannerHost.setOrientation(LinearLayout.VERTICAL);
        bannerHost.addView(EmailUi.banner(this, rebuild));
        c.addView(bannerHost, Ui.lp(-1, -2, 0, 0, 0, dp(14)));

        accountSection(c);
        autoReplySection(c);
        memorySection(c);

        c.addView(Ui.label(this, "Sending and privacy"), Ui.lp(-2, -2, dp(4), dp(8), 0, dp(10)));
        LinearLayout priv = Ui.card(this);
        priv.addView(Ui.toggleRow(this, "Let the AI see sender and subject",
            "Only sender and subject of your newest unread mail go to your AI provider. Never the message text.",
            EmailConfig.share(this), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) { EmailConfig.setShare(EmailSettingsActivity.this, on); }
            }));
        EmailSendToggles.addSending(this, priv);
        c.addView(priv, Ui.lp(-1, -2, 0, 0, 0, dp(12)));

        c.addView(Ui.label(this, "Business mode (templates)"), Ui.lp(-2, -2, dp(4), dp(8), 0, dp(10)));
        LinearLayout biz = Ui.card(this);
        EmailSendToggles.addBusiness(this, biz);
        c.addView(biz, Ui.lp(-1, -2, 0, 0, 0, dp(12)));

        helpSection(c);
    }

    // ---------- sections ----------

    private void accountSection(LinearLayout c) {
        c.addView(Ui.label(this, "Account"), Ui.lp(-2, -2, dp(4), 0, 0, dp(10)));
        LinearLayout card = Ui.card(this);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        LinearLayout chips = new LinearLayout(this);
        for (int i = 0; i < EmailConfig.NAMES.length; i++) {
            final int idx = i;
            TextView chip = EmailUi.chip(this, EmailConfig.NAMES[i], i == prov);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    grab();
                    prov = idx;
                    content.removeAllViews();
                    build(content);
                }
            });
            chips.addView(chip, Ui.lp(-2, -2, 0, 0, dp(8), 0));
        }
        hs.addView(chips);
        card.addView(hs);

        fAddr = Ui.field(this, "Email address", false);
        fAddr.setSingleLine(true);
        fAddr.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        fAddr.setText(addr);
        card.addView(fAddr, Ui.lp(-1, dp(46), 0, dp(14), 0, 0));
        fPass = Ui.field(this, "App password", true);
        fPass.setText(pass);
        card.addView(fPass, Ui.lp(-1, dp(46), 0, dp(10), 0, 0));
        fHost = Ui.field(this, "IMAP server, like imap.example.com", false);
        fHost.setSingleLine(true);
        fHost.setText(host);
        if (prov == EmailConfig.NAMES.length - 1) card.addView(fHost, Ui.lp(-1, dp(46), 0, dp(10), 0, 0));

        status = Ui.text(this, current(), 12.5f, Theme.MUTED);
        card.addView(status, Ui.lp(-1, -2, 0, dp(12), 0, 0));

        LinearLayout btns = new LinearLayout(this);
        Button save = Ui.button(this, "Save and test", Ui.PRIMARY, 14);
        save.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { saveAndTest(); }
        });
        btns.addView(save, new LinearLayout.LayoutParams(0, dp(46), 1f));
        Button off = Ui.button(this, "Disconnect", Ui.DANGER, 14);
        off.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                EmailConfig.clear(EmailSettingsActivity.this);
                EmailDrafts.clearAll(EmailSettingsActivity.this);
                addr = "";
                pass = "";
                host = "";
                content.removeAllViews();
                build(content);
                Ui.toast(EmailSettingsActivity.this, "Email disconnected and cleared");
            }
        });
        btns.addView(off, Ui.lp(dp(120), dp(46), dp(10), 0, 0, 0));
        card.addView(btns, Ui.lp(-1, -2, 0, dp(14), 0, 0));
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void autoReplySection(LinearLayout c) {
        c.addView(Ui.label(this, "Auto-reply"), Ui.lp(-2, -2, dp(4), dp(8), 0, dp(10)));
        LinearLayout card = Ui.card(this);
        EmailSendToggles.addAuto(this, card);
        card.addView(Ui.divider(this), Ui.lp(-1, dp(1), 0, dp(12), 0, dp(12)));
        card.addView(Ui.text(this, "Writing style", 13.5f, Theme.TEXT));
        card.addView(Ui.text(this, "How replies should sound. Empty = thoughtful and creative.", 12, Theme.MUTED), Ui.lp(-1, -2, 0, dp(2), 0, dp(8)));
        final EditText style = Ui.field(this, "like: friendly, funny, short", false);
        style.setSingleLine(true);
        style.setText(EmailSend.style(this));
        card.addView(style, Ui.lp(-1, dp(46)));
        Button saveStyle = Ui.button(this, "Save style", Ui.GHOST, 13);
        saveStyle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                EmailSend.setStyle(EmailSettingsActivity.this, style.getText().toString());
                Ui.toast(EmailSettingsActivity.this, EmailSend.style(EmailSettingsActivity.this).isEmpty() ? "Style reset" : "Style saved");
            }
        });
        card.addView(saveStyle, Ui.lp(-1, dp(42), 0, dp(10), 0, 0));
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void memorySection(LinearLayout c) {
        c.addView(Ui.label(this, "Email memory"), Ui.lp(-2, -2, dp(4), dp(8), 0, dp(10)));
        LinearLayout card = Ui.card(this);
        ArrayList<EmailStats.Rec> all = EmailStats.all(this);
        int rep = EmailStats.count(all, "replied");
        LinearLayout row = new LinearLayout(this);
        row.addView(EmailUi.tile(this, "Received", String.valueOf(all.size()), "all time", Theme.BLUE), new LinearLayout.LayoutParams(0, -2, 1f));
        View gap1 = new View(this);
        row.addView(gap1, new LinearLayout.LayoutParams(dp(8), 1));
        row.addView(EmailUi.tile(this, "Replied", String.valueOf(rep), all.isEmpty() ? "-" : (rep * 100 / all.size()) + "% answered", Theme.GREEN), new LinearLayout.LayoutParams(0, -2, 1f));
        View gap2 = new View(this);
        row.addView(gap2, new LinearLayout.LayoutParams(dp(8), 1));
        row.addView(EmailUi.tile(this, "Pending", String.valueOf(EmailStats.pending(this)), "waiting", Theme.AMBER), new LinearLayout.LayoutParams(0, -2, 1f));
        card.addView(row);
        Button open = Ui.button(this, "Open memory and graph", Ui.GHOST, 14);
        open.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openPage(EmailStatsActivity.class); }
        });
        card.addView(open, Ui.lp(-1, dp(46), 0, dp(14), 0, 0));
        c.addView(card, Ui.lp(-1, -2, 0, 0, 0, dp(12)));
    }

    private void helpSection(LinearLayout c) {
        final LinearLayout help = Ui.card(this);
        final TextView head = Ui.text(this, "How to connect  \u25B8", 13.5f, Theme.TEXT);
        final TextView body = Ui.text(this,
            "Gmail: turn on 2-Step Verification, then create an App password (Google Account > Security > App passwords). "
            + "Paste that 16-letter code here, not your normal password. IMAP must be on in Gmail settings.\n\n"
            + "Yahoo and iCloud: also need an app password from their security page.\n\n"
            + "Outlook and Hotmail no longer accept a password for IMAP, so they are not supported yet.\n\n"
            + "Ultron can write a draft for you, but it sends nothing until you type the send command yourself, and only if you switch sending on above. "
            + "Auto-reply is the one exception: you switch it on yourself, and then it sends without asking. Sending uses the same app password. "
            + "It deletes a mail only when you type email delete N yourself. "
            + "The password is kept in Ultron's private app storage on this phone, not encrypted.", 13, Theme.TEXT2);
        body.setVisibility(View.GONE);
        help.addView(head);
        help.addView(body, Ui.lp(-1, -2, 0, dp(10), 0, 0));
        help.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean show = body.getVisibility() != View.VISIBLE;
                body.setVisibility(show ? View.VISIBLE : View.GONE);
                head.setText(show ? "How to connect  \u25BE" : "How to connect  \u25B8");
            }
        });
        c.addView(help, Ui.lp(-1, -2));
    }

    // ---------- connection ----------

    private String current() {
        if (!EmailConfig.configured(this)) return "Not connected";
        long t = EmailReader.checkedAt(this);
        String err = EmailReader.error(this);
        if (!err.isEmpty()) return err;
        return t == 0 ? "Saved, not tested yet" : "Connected  \u00B7  " + EmailReader.unread(this) + " unread  \u00B7  checked " + EmailReader.ago(t);
    }

    private void grab() {
        if (fAddr != null) addr = fAddr.getText().toString();
        if (fPass != null) pass = fPass.getText().toString();
        if (fHost != null) host = fHost.getText().toString();
    }

    private void saveAndTest() {
        grab();
        if (addr.trim().isEmpty() || pass.trim().isEmpty()) {
            Ui.toast(this, "Enter your email address and app password");
            return;
        }
        if (prov == EmailConfig.NAMES.length - 1 && host.trim().isEmpty()) {
            Ui.toast(this, "Enter the IMAP server");
            return;
        }
        EmailConfig.save(this, prov, addr, pass, host);
        testing = true;
        status.setText("Testing...");
        status.setTextColor(Theme.MUTED);
        EmailReader.refreshAsync(this, new Runnable() {
            @Override public void run() {
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (isFinishing() || isDestroyed()) return;
                        testing = false;
                        boolean ok = EmailReader.error(EmailSettingsActivity.this).isEmpty()
                            && EmailReader.checkedAt(EmailSettingsActivity.this) > 0;
                        status.setText(current());
                        status.setTextColor(ok ? Theme.GREEN : Theme.RED);
                        refreshLive();
                    }
                });
            }
        });
    }
}
