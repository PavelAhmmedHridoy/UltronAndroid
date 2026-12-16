# ULTRON FEATURE TRACKER

Compared with the "make my own Jarvis" list. Last update: 2026-11-23 (step 15, email Auto-reply, basics checkpoint).
This file says WHAT IS NEEDED (see "Next order"). CHECKPOINT.md says WHAT WAS LAST DONE.

Legend: ✅ done and working | ⚠️ built or partly there (needs your test, or has a gap) | ❌ missing

## Jarvis list

| ID | Feature | Status | Notes |
|----|---------|--------|-------|
| BRAIN | Brain on my own device | ⚠️ | Ollama via Termux works. No built-in offline model, no RAM-based model picker. |
| VOICE-OUT | Human voice (ElevenLabs / Hugging Face) | ❌ | Only Android's own voice. Male/Female/Child is faked with pitch. |
| VOICE-IN | Talk to it | ✅ | Android speech recognition and the "Hey Ultron" wake word. |
| CAL | Read my calendar | ✅ | Step 11, confirmed by you. Phone calendar, read only. Dashboard card + morning briefing + all agents. |
| EMAIL | Read my email | ⚠️ | Step 12: IMAP, read only (Gmail / Yahoo / iCloud / other with an app password). Settings > Email, Dashboard card, briefing, all agents. Needs your test. Outlook/Hotmail not supported (needs OAuth). |
| EMAIL-SEND | Write, reply and send email | ⚠️ | Step 13, built, needs your test. Agent chat: `email inbox`, `email read N`, `email reply N <say>`, `email write to a@b.com <say>`, `email drafts`, `email send N`, `email discard N`. Sending is OFF until you switch it on in Settings > Email. Every send needs YOU to type `email send N`. 10 sends a day. One recipient, plain text. No CC/BCC, no attachments, no delete. |
| EMAIL-BIZ | Personal / Business mode, repeated questions with templates | ⚠️ | Step 14, built, needs your test. Personal (default): you review every mail. Business: Ultron picks one of your saved templates (one fixed answer with holes like {topic} {place}), fills the holes from the question, then makes a DRAFT (review) or, only if you switch it on, sends it by itself. Safety: each mail handled once, one answer per sender per day, never to no-reply / newsletters / yourself, max 20 auto per day, log with `email log`. Runs when the app checks the inbox (Dashboard open, briefing, `email business run`), NOT 24/7 yet. Business mode lets the AI read the text of unread mails it checks. Commands: `email mode personal`, `email mode business`, `email mode business auto`, `email template add name | when | text`, `email templates`, `email log`, `email auto off`. |
| EMAIL-AUTO | Read, write the reply and send by itself (no permission) | ⚠️ | CHECKPOINT: basics done (step 15, updates 1-6), owner testing. ONE switch: Settings > Email > Privacy > "Auto-reply" or Agent chat `email auto on` / `off`. Own background service (checks every minute, alarm every 5 min, restarts after reboot). The AI thinks first, then writes a creative reply and SENDS it at once; mail that needs no answer is only read. Only mail that arrived AFTER you switched it on. No daily limit, no per-sender limit. `email style friendly, funny, short` sets the tone. `email auto status` and `email log` show what happens. Needs: battery set to Unrestricted. Not yet: "needs me" review rule, attachments, CC, more than 5 newest unread per check. | **Step 17: it follows Background power: power ON = Ultron reads and replies by itself, power OFF = it does nothing.**
| EMAIL-MEMORY | Remembers received / replied / pending / topics, graph, clear, block, delete | ⚠️ | Step 16, built, needs your test. Settings > Email > "Email memory and graph" (graph paper, topics, people) or Agent chat: `email stats`, `email graph`, `email history`. Clear: `email clear data`, `email clear topic X`, `email clear person X` (never makes Ultron re-answer old mail). Block: `email block name@site.com` (or @site.com), `email unblock`, `email blocked` (blocked senders are only read). Delete a mail: `email delete 2` (your typed text only, goes to Trash). | **Step 18: new look. Live status banner, number tiles, breakdown bar, graph with 7/14/30 days and touch-a-day, recent mail list.**
| NOTION | Notion | ❌ | Nothing built. |
| SPOTIFY | Spotify | ❌ | Nothing built. |
| TG | Chat with Ultron from Telegram | ❌ | No Telegram bot. |
| WA | WhatsApp | ⚠️ | Notification reading and Phone Control only. No real connection. |
| MORNING | Morning update | ⚠️ | Briefing has tasks, held-back notifications, memory, calendar and email. Needs your test with email. |
| NAME | Name and personality | ⚠️ | Personality editable, your name is on the Dashboard. The assistant name "Ultron" cannot be changed. |
| MEMORY | Remembers me | ✅ | Remember and forget tools. |
| SKILLS | Skills menu (browse and install) | ⚠️ | Skills exist (trading, market, soul, tasks, coding agent). No menu. |
| BOOT | Starts by itself after reboot | ⚠️ | Tasks, reminders, worker restart. The wake word does not. |
| ASK-FIRST | Always asks before send / delete / buy / post | ⚠️ | Email: DONE in code (EXCEPT Auto-reply, which the owner switches on to send without asking) (drafts only, send = exact typed command + switch, AI never sends). Trading: approve card or typed command. Assistant: approval cards. Phone Control: only a rule in the prompt (still open). |
| KEYS | Keys kept safe | ⚠️ | Plain app-private storage, no Keystore (API keys AND the email app password, also used for sending). Backup is off. |
| LANG | English, Hindi, Hinglish | ⚠️ | Language settings and "reply in my language". Hinglish is not a named option. |
| HONEST | Says "I don't know", never invents | ✅ | In the persona and the briefing prompt. Email block says it only knows sender and subject. |
| HELP | Help sheet / help page | ❌ | Only docs/ASSISTANT.md. `email` with nothing else shows the email command list in chat. |
| FINAL | "Good morning, what is my day like?" with real calendar and email | ⚠️ | Both parts are built. Needs your test with the email connected. |

## Built in earlier sessions

| ID | Feature | Status | Notes |
|----|---------|--------|-------|
| PROFILE | Dashboard profile card + Ultron knows your name | ✅ | Name goes into every agent's prompt. |
| THEME | Settings > Theme, head GIF state colors | ⚠️ | Built, not confirmed by you. |
| PHONEWX | Weather read from the phone's own weather screen | ⚠️ | Built, needs Accessibility on and your test. |
| GPS | Locator (exact live GPS, in location/) | ⚠️ | Built, no screen uses it right now. |
| FLOAT | Floating Icon option removed from Manage Apps | ✅ | Service kept, Phone Control still uses it. |

## Next order

1. EMAIL-BIZ: test. `email template add Price | someone asks the price of a tour | Hello {name}, the price for {topic} in {place} is $50. Regards {owner}`, then `email mode business`, mail yourself a question about the price, then `email business run` and `email drafts`. Next idea: run it in the background (24/7) tied to Background power.
2. EMAIL + EMAIL-SEND: test. Settings > Email > Save and test, switch ON "Let Ultron send mail", then in Agent chat: `email inbox`, `email reply 1 <say>`, `email send N`. Also test `email write to <your other address> say hello`.
3. VOICE-OUT
4. TG
5. KEYS and ASK-FIRST (Phone Control part)
6. NAME, HELP, SKILLS
