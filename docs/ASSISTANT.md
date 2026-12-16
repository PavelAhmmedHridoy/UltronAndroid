# Ultron 2.1: the always-on assistant layer

Ultron used to act only when you opened it and typed or spoke a command. 2.1 adds an assistant that stays
on duty in the background, remembers you, works on a schedule, and tells you what matters.

## Turn it on
Settings -> **Assistant** -> **On duty, 24/7**. Then, optionally:

| Feature | What it does |
|---|---|
| On duty | Foreground service (`AssistantService`), restarted after a kill or reboot (`BootReceiver`). |
| Morning briefing | Your tasks for today plus whatever was held back overnight, as one short note. |
| Routines | "Every weekday at 8 give me 3 priorities" (answer you) or a Phone Control job at a set time. Create them by chatting or from the screen. |
| Memory | "Remember that my sister is Sara." Facts stay on the phone and are added to prompts. Editable and deletable. |
| Notification triage | Reads only the apps you pick, batches them into one AI call, and alerts you only for what matters. |
| Quiet hours | 23:00-07:00 by default: only *critical* items interrupt; the rest waits for the briefing. |
| Activity log | Everything the assistant did while you were away. |

## Safety model (enforced in code, not by the prompt)
- Everything is **off by default**; only you switch things on.
- The assistant **never sends, calls, or pays on its own**. If triage thinks the phone should do something
  (for example reply to a message), it posts a card with **Approve / Dismiss**. Only your tap runs it.
  `Approvals.allowed()` refuses anything involving money, deleting, calls, passwords or codes.
- Text that looks like a one-time code, password or card number is dropped on the phone before anything is
  sent to the AI or written to the log (`Triage.looksSecret`). Memory refuses such text too.
- Only the apps you choose are read, and only a short title and text.
- Hourly AI-call cap (40), one wake lock at a time that always times out, no permanent wake lock.
- A Phone Control routine waits while the phone is locked (retries every 10 minutes, six times, then logs a skip).

## What changed in the code
New (`src/com/ultron/app/assistant/`): `AssistantService`, `AssistantActivity`, `AssistantPrefs`, `Routines`,
`RoutineReceiver`, `Briefing`, `Triage`, `Digest`, `Approvals`, `ApprovalReceiver`, `Memory`, `ActivityLog`,
`AssistantTools`.

Edited: `AgentService` (assistant jobs and result callback, memory/routine tools for voice), `TaskAI.chat`
(same tools for chat), `Persona` (memory in the prompt), `UltronNotificationListener` (forwards to triage when
enabled), `BootReceiver`, `HomeActivity` (restore on open), `SettingsActivity` (new row), `AndroidManifest.xml`
(service, activity, two receivers; version 2.1).

## Known limits
- Some phone makers kill background apps aggressively. Use "Allow unrestricted battery" on the Assistant
  screen; on a few brands you must also lock the app in Recents.
- Phone Control needs an awake, unlocked phone, so it cannot act at 3 a.m. on a locked device.
- There is no always-listening wake word (it would drain the battery and Android restricts background
  microphone use). Use the floating icon or open the app.
- Notification text goes to your configured AI provider. Keep the watched list short.
- Built without Gradle like the rest of the project (Java 8, framework APIs only); this update was written
  but **not compiled or run on a device** in the environment where it was authored. Run `bash build.sh`
  and expect to fix a small compile error or two.
