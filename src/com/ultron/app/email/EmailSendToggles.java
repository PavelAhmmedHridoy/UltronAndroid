package com.ultron.app;

import android.app.Activity;
import android.widget.LinearLayout;

/** The two sending switches, added to the Privacy card of Settings > Email. */
final class EmailSendToggles {
    private EmailSendToggles() {
    }

    /** Everything at once (old behaviour). */
    static void add(final Activity a, LinearLayout card) {
        addSending(a, card);
        addAuto(a, card);
        addBusiness(a, card);
    }

    static void addSending(final Activity a, LinearLayout card) {
        card.addView(Ui.toggleRow(a, "Let Ultron send mail",
            "Off by default. When on, Ultron can send a draft ONLY after you type \"email send N\" yourself in the Agent chat. No daily limit.",
            EmailSend.sendOn(a), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) { EmailSend.setSendOn(a, on); }
            }));
        card.addView(Ui.toggleRow(a, "Let the AI read message text for replies",
            "Off by default. When on, the text of the ONE mail you ask to reply to goes to your AI provider. Nothing else of the mail body does.",
            EmailSend.aiReadsText(a), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) { EmailSend.setAiReadsText(a, on); }
            }));
    }

    static void addAuto(final Activity a, LinearLayout card) {
        card.addView(Ui.toggleRow(a, "Auto-reply (reads, answers and sends by itself)",
            "On = Ultron reads every NEW mail, writes the answer and sends it with no permission needed. Mail that needs no answer is only read and skipped. "
                + "Old mail is never answered. Never to newsletters or no-reply, no limit per day and no limit per sender (it also answers people it already answered). It follows the Assistant: Background power ON = Ultron reads and replies by itself (checks every minute), Background power OFF = it does nothing.",
            EmailSend.autoAi(a), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) {
                    EmailAutoOn.set(a, on);
                    if (on && !BgPower.on(a)) Ui.toast(a, "Saved. It runs while Background power is ON.");
                }
            }));
    }

    static void addBusiness(final Activity a, LinearLayout card) {
        card.addView(Ui.toggleRow(a, "Business mode",
            "Off = Personal: you review every mail. On = Ultron answers repeated questions with your saved templates (Agent chat: email templates). "
                + "Turning it on lets the AI read the TEXT of unread mails it checks. Works while the app checks your inbox, not 24/7.",
            EmailSend.business(a), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) { EmailSend.setBusiness(a, on); }
            }));
        card.addView(Ui.toggleRow(a, "Business: send without review",
            "Off = Ultron only writes drafts for you to send. On = it sends the template answer by itself (needs Business mode and \"Let Ultron send mail\"). No daily limit, never to newsletters or no-reply.",
            EmailSend.auto(a), new ToggleView.OnChange() {
                @Override public void onChange(boolean on) { EmailSend.setAuto(a, on); }
            }));
    }
}
