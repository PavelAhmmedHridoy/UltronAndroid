# CHECKPOINT: Ultron (Android, built in Termux)

> **For Claude, read this first.** Do not rescan the whole project. This file says what exists, where it is and
> what to do next. Open only the files named here. After each work session, update the "Status" and "Change log"
> sections and tell the owner to keep this file in the project root.
> Last updated: 2026-11-22 (STEP 15: Email Auto-reply. See section 7 and ULTRON_FEATURE_TRACKER.md)

## 0. The owner and how to work with them
- The owner builds on a phone with Termux. No Android SDK or Gradle in Claude's sandbox, so Claude **cannot compile**.
- The owner wants **copy-paste Termux commands** (not "edit this file by hand"), because manual page edits cause mistakes.
  Best delivery: ONE .sh file (never a zip: zips make errors for the owner) that writes new files and patches old ones, run with `bash file.sh`, plus `bash build.sh`.
- Keep answers short and plain. Mobile screen. Give code only when asked or needed.
- Syntax-check without the SDK (only real syntax errors matter, "cannot find symbol" is expected):
  `java -m jdk.compiler/com.sun.tools.javac.Main -proc:none -d /tmp/o <files> 2>&1 | grep "error:" | grep -v "cannot find symbol\|does not exist\|does not override"`
  Then re-check every helper signature by `grep` (Ui, Theme, Store, Api) before using it.

## 1. Build and run
- `cd ~/p && bash build.sh` -> `build/apk/ultron.apk` (aapt2 + javac + d8, debug-signed).
- Install: `cp build/apk/ultron.apk ~/storage/shared/ && termux-open ~/storage/shared/ultron.apk`
- Java 8 only, framework APIs only, **no lambdas** (anonymous classes), no libraries.
- **Every class is in the single package `com.ultron.app`.** Folders under `src/com/ultron/app/` are only for
  organising files. Manifest names look like `.AgentChatActivity`. Moving a file between folders changes nothing in code.
- Layouts in `res/layout/`. Theme colours and helpers: `core/Theme.java`, `ui/Ui.java` (`Ui.lp`, `Ui.text`,
  `Ui.title`, `Ui.label`, `Ui.button`, `Ui.card`, `Ui.stylePill`, `Ui.toast`, `Ui.enter`).

## 2. The product idea (owner's vision)
Three AIs, picked from the **+** button in Chat:
1. **Ask AI**: quick answers, short work (the normal chat).
2. **Task AI**: alarms, reminders, to-dos (`tasks/TaskAI.java`, `TaskStore`, `Reminders`).
3. **Agent**: the long-term personal assistant, 24/7. It is the **manager** of a company and controls Ask AI and Task AI.

### The company model (owner, manager, HR, team leaders, workers)
Owner (the user) -> **Ultron** (manager) -> **HR** (head of a department) -> **Team leaders** -> **Workers**.
Example the owner gave: dairy-milk chocolate company, goal "create dark chocolate this month".
Ultron splits it into departments (supply, production, delivery). Production HR splits into 14 steps (cleaning,
roasting, ..., conching, ..., final inspection). Each step's team leader splits it into 6 sections (definition,
main purposes, process, equipment, parameters, final result). Each section is written by one worker and
**tested**. Confirmation goes upward: worker -> leader -> HR -> Ultron -> final report to the owner. Testing happens at every level.

## 3. Status
**Done (written, NOT compiled or run on a device yet):**
- Agent screen is now a chat with the same look as the normal chat: `agent/AgentChatActivity.java` +
  `res/layout/activity_agent_chat.xml`. Opened from Chat > + > Agent. Pinned progress card (tap to expand departments, tap a department for steps).
  Local commands: `pause` / `stop`, `resume` / `continue`, `status` / `report` / `progress`.
- Manager routing: `agent/AgentControl.java`. One AI call picks `ask` / `task` / `project`. Ask uses `Api.generate` with
  `Persona.system`; Task uses `TaskAI.parserPrompt` + `TaskAI.parse` + `TaskStore.add`; project creates a company run.
- Company engine in `worker/`: `OrgNode` (tree node), `OrgStore` (saves `company.json` and `agent_chat.json` in
  app files dir, pause flag in prefs `ultron_company`, exports `UltronAgent/company_report.md`), `OrgEngine`
  (plans, works, tests, reviews), `OrgService` (foreground service, wake lock, notification).
- All old worker files were moved from `worker/` to `agent/` (`Worker*.java`). `worker/` is now only the company.
- `OrgService.ensure()` is called from `HomeActivity.onResume` and `WorkerBoot` so an unfinished project resumes
  after app open or reboot. Notifications open `AgentChatActivity`.

**Limits of the first version:**
- Workers write text (procedure documents, plans). They do not build code or physical things yet.
- A full 3 x 14 x 6 project is about 500 AI calls. Free keys are slow. `OrgEngine.ask` backs off on 429/5xx/offline
  (8s, 20s, 45s, 90s, 180s, then every 30 min) and keeps going.
- One project at a time. The tree is only visible as the pinned card. There is no screen to read a section inside the app (use the exported .md).
- `WorkerPanel`, `WorkerCodeToggle`, `WorkerIdeas` and the 24/7 *watcher jobs* (`WorkerService`, `WorkerStore`,
  `WorkerJob`, `WorkerBrain`, `WorkerRunner`, `WorkerWeb`) still exist in `agent/` but **no screen opens the watcher panel now**.
  `CodeAgentActivity` (the coding agent) no longer shows it. Decide later: delete, or give watchers a screen.
- Agent settings already live in Settings > **Assistant** (`assistant/AssistantActivity`, `AssistantService`). Do **not**
  add settings controls to the agent chat. See `ASSISTANT.md`.

## 4. Where to look (file map)
| Need | File |
|---|---|
| Agent chat screen | `agent/AgentChatActivity.java`, `res/layout/activity_agent_chat.xml` |
| Manager routing (ask/task/project) | `agent/AgentControl.java` |
| Company engine (prompts, limits, retries) | `worker/OrgEngine.java` (caps: `MAX_DEPTS=5`, `MAX_STEPS=14`, `MAX_SECTIONS=6`, pace `PACE_MS`) |
| Company data and export | `worker/OrgStore.java`, `worker/OrgNode.java` |
| Background run | `worker/OrgService.java` |
| Normal chat and the + menu | `screens/ChatActivity.java` (`openMore()`; the Agent row opens `AgentChatActivity`) |
| Task AI | `tasks/TaskAI.java`, `tasks/TaskStore.java`, `tasks/Reminders.java` |
| Coding agent (builds web projects) | `agent/CodeAgent.java`, `CodeAgentService.java`, `CodeAgentActivity.java`; files in `UltronAgent/` (see `CodeAgent.base`) |
| Phone-control agent and voice | `screens/AgentService.java`, `agent/AgentLoop.java` |
| AI calls and providers | `core/Api.java` (`Api.generate(key, model, contents, system, temp)`, `Api.single`), `core/Store.java`, `core/Providers.java` |
| Always-on assistant (settings, routines, memory) | `assistant/*`, notes in `ASSISTANT.md` |
| Theme, widgets | `core/Theme.java`, `ui/*` |
| Device and app control | see section 6b |
| Manifest | `AndroidManifest.xml` (has `.AgentChatActivity`, `.OrgService`) |

## 5. How the company engine works (`OrgEngine`)
- Levels: `OrgNode.MANAGER` (root) -> `HR` (department) -> `LEAD` (step) -> `WORKER` (section, the leaf).
- `run(node)`: finished nodes are skipped; plan if not planned (JSON `{"items":[{"title","brief"}]}`, 3 tries, then a fallback);
  run kids; `review(node)`. Worker: write, then tester returns `PASS`/`FAIL`, one fix retry, else status `FAILED`.
- Leader review is JSON `{"ok","report","redo":[...]}` and may redo failed sections **once**. HR and Ultron only confirm and report.
- The whole tree is saved after each step, so a stop, kill or reboot resumes where it was (`OrgService.ensure`).
- Chat posts go through `OrgStore.post`. The UI polls every 1.2 s (`AgentChatActivity.tick`) and renders new messages and the card.

## 6. Next steps (suggested order)
1. Owner runs `bash build.sh`; fix compile errors (none were checked beyond syntax).
2. Test on device: ask a question, set a reminder, give a small goal, watch the card, pause and resume, close and reopen the app.
3. Add a screen to read a section/department result inside the app, plus "export report" button.
4. Let workers do real work (call the coding agent for code goals; tools for web research).
5. Allow more than one project, and let the owner edit the plan before it runs.
6. Decide what to do with the old watcher jobs (give them a screen under Settings > Assistant, or remove them).

## 6b. Device and app control (phone control)
Ultron can operate the phone through Android Accessibility. It reads the screen as text (no screenshots) and does ONE action
at a time: open app, tap, type, scroll, back, home.
- **Switch:** Phone Control, in Settings > Manage Apps (`Store.phoneControl`). Needs Accessibility ON for Ultron and
  "Display over other apps". `AgentService.ensure(ctx)` restores the session after a kill or reboot.
- **Hands and eyes:** `core/UltronAccessibilityService.java`. Refuses every action unless `actionsAllowed` is true. Stop blocks it at once.
- **Job runner:** `screens/AgentService.java` (foreground service, queue, 40-step cap, red Stop pill, notification
  "Stop task" / "Turn off"). Send a job with `AgentService.submit(goal, toChat)`. Result goes to `AgentService.resultListener`.
- **One job loop:** `agent/AgentLoop.java` (read screen -> ask AI for one action -> do it -> repeat) with `TaskPlan`,
  `AgentPrompts`, `AiClient`, `ActionParser`, `LoopGuard` (stuck recovery), `ScreenSettle`.
- **Safety:** `screens/PageGuard.java` stops before any AI call on: app not installed or switched OFF in Browse Apps,
  password / one-time code / card pages (never typed), unreadable screens. App allow-list: `settings/BrowseAppsActivity`,
  `ManageAppsActivity` (`Store` blocked_apps).
- **Where it is triggered from:**
  - Normal chat and voice: AI calls the `control_phone` tool while Phone Control is ON (`AgentService.phoneRules/phoneDecl`).
  - Agent chat: manager route `device` in `agent/AgentControl.runOnPhone` (added 2026-11-10). Before this, "open app and
    create a project" went to the text-only company and nothing happened on the phone.
  - Floating launcher over other apps: `screens/floating/FloatingControls.java` (+P1). One draggable orb; tap it and a circle opens
    around it with Home, Interact, Analyze, Voice on the ring and a red cross in the middle that closes it (2026-11-20).
    Long-press the orb = hide it (returns on next app switch). Position saved as orb_cx/orb_cy in prefs ultron_float.
    Interact = `screens/AppInteraction.java`, a panel that sends one job and shows a touch-through status strip.
- **Read-only screen help:** `screens/ScreenAnalysis*.java` takes ONE screenshot after Android's capture prompt and explains it. Never taps.
- **Calling:** `screens/EmergencyCall*.java` (tool `call_contact`, emergency contact picked in Manage Apps).
- **Notifications:** `core/UltronNotificationListener.java` logs only package names.
- **Agent chat live status:** while a phone job runs, the status line shows `Phone - step N - note` (`AgentChatActivity.stateWord`).
- **Workers on the phone:** a leader may start a section brief with `PHONE:`; `OrgEngine.phoneWork` sends it to
  `AgentService.submit`, waits up to 6 min, and marks the worker PASS/FAILED from `AgentService.lastResult`. Fails clearly if Phone Control is off.

## 7. Change log
- 2026-11-16: `skills/soul/` (simulated feelings + front-camera eye). Not compiled.
- 2026-11-16: `skills/` folder (trading moved to `skills/trading/`), new `skills/market/` (watch service, outlook, alerts, guarded auto-trade). Not compiled.
- 2026-11-15: Trading module (`trading/`, 16 files). Ultron proposes, owner approves. Paper simulator + Alpaca. Not compiled.
- 2026-11-11 (5): Task AI live tasks (repeat every N seconds, fetch real data, one updating notification, Stop button). Not compiled.
- 2026-11-11 (3): auto-switch now goes models, then next AI provider, then its models (`ModelSwitch.recover`). Not compiled.
- 2026-11-11 (2): auto-switch model on limit (`core/ModelSwitch.java`, wrappers in `core/Api.java`, toggle in Settings > API). Not compiled.
- 2026-11-11: version 2.1 milestone (best version so far). Added Background power master switch, loader shows real version, documented the faster phone agent. Not compiled.
- 2026-11-10 (later 2): live phone step in Agent chat status line; `PHONE:` worker sections (`OrgEngine.phoneWork`). Not compiled.
- 2026-11-10 (later): Agent chat route `device` -> `AgentService.submit`; `AgentChatActivity` receives phone results via `AgentService.resultListener`; added section 6b. Not compiled.
- 2026-11-10: Agent chat UI (same look as chat), manager routing to Ask/Task/company, company engine
  (Ultron/HR/leaders/workers with tests), worker files moved to `agent/`, this checkpoint file.

## 8. Background power switch (added 2026-11-11)
Problem: Ultron started itself in the background after boot, app update or alarm and drained the battery.
- **Master switch:** `core/BgPower.java`, pref `bg_power` in `Store.p`, default **OFF**. Button: `assistant/BgPowerCard.java`, first card in Settings > Assistant.
- **OFF:** these never start by themselves: `AssistantService.ensure`, `WorkerService.ensure` (gated inside), `AgentService.ensure` and `OrgService.ensure` from `HomeActivity.onResume`,
  `AgentService.ensure` from `UltronAccessibilityService.onServiceConnected`, `WorkerBoot` (reboot/update/alarm). Switching OFF stops Assistant, Org, Worker and Agent services.
- **ON:** services restore as before, and Android's "ignore battery optimisation" prompt is shown once (`REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`).
- **Still works when OFF:** reminders and alarms (`BootReceiver` still reschedules them), anything the owner starts by hand (phone job, project via Agent chat, opening the Agent chat resumes a paused project).
- Turning "On duty, 24/7" ON also turns Background power ON.
- Loader (`SplashActivity`) now reads `versionName` from the manifest (was a fixed "V 1.0").

## 9. Faster phone agent (already in the code, was missing from this file)
- `agent/ScreenSettle.java`: after each action it polls the screen every 250 ms and returns as soon as the screen changed and stopped changing. No fixed sleeps.
- `AgentLoop.settle()` picks the wait per action: open app/url min 800 max 6500 ms, tap/other min 350 max 4000, scroll 250/1500, type 200/1200, wait 500/3000.
- `LoopGuard` recovers when the agent is stuck, `TaskPlan` splits the goal into sub-goals, `PageGuard` stops before any AI call on unsafe pages.
- Company engine pace is separate: `OrgEngine.PACE_MS = 2500` between AI calls (lower it to go faster, free keys may rate-limit).

## 10. Auto-switch model on limit (added 2026-11-11)
- `core/Api.java`: `call(...)` and `generate(...5 args)` are now wrappers around `callRaw` / `generateRaw`. On HTTP 429, 503 or 402 they call `ModelSwitch.recover`.
- `core/ModelSwitch.java`: marks the limited model BUSY (Models page shows "Busy"), then tries the next model of the **same provider** whose test state is GOOD
  (or BUSY for more than 30 min), in list order, retries the same request, keeps the new model selected (`Providers.setModel`) and shows a toast.
  If none works it restores the old model and throws the original error. 404 marks a model BAD.
- Models must be tested first (Settings > Models) so they are GOOD. Toggle: pref `auto_switch` (default ON), `settings/ModelSwitchCard.java` in Settings > API & Connection.
- Not covered: switching to another provider, `Api.generateGemini` direct calls (used by the key/model test screens on purpose), streaming if any.

### 10b. Provider fallback (added 2026-11-11)
- Order: other GOOD models of the active provider, then `Providers.step` to the next configured provider (`Providers.activate`), then that provider's GOOD models, round all providers once.
- A 401/403 skips the whole provider. The provider and model that answers stay selected; if all fail, the original provider and model are restored.
- A provider with no tested models is skipped, so test models for each provider in Settings > Models (switch provider there first).
- Retries use `Providers.activeKey()` so the right key is used after a provider change.

## 11. Live tasks (added 2026-11-11)
Problem: "tell me the bitcoin price every 2 seconds" became one alarm. Task AI only knew one-time alarms.
- `Task` has live fields: `every` (seconds, 0 = normal), `untilAt`, `url`, `path`, `format`, `ai`. Saved by `TaskStore`.
- The AI fills them: `TaskAI.SCHEMA` (+ `LiveTasks.SCHEMA_EXTRA`), the `create_task` function (`LiveTasks.addProps`), `LiveTasks.chatHint`. `TaskAI.parse` calls `LiveTasks.read`.
  All three creation paths (chat function call, chat TASK line, Tasks page) use `parse`, and `TaskStore.add` starts the service.
- `tasks/LiveService.java`: foreground service with a wake lock, one loop thread. Each run: GET `url`, take `path` from the JSON (or page text), show `format` with `{v}`;
  if `ai` it asks the AI with the data (min 30 s). Updates ONE ongoing silent notification per task (channel `ultron_live_v1`) with a Stop button. Min interval 2 s.
- Stops when: Stop pressed, task marked done or deleted in Tasks, `untilAt` reached. `LiveService.ensure` runs on app open; on boot only if Background power is ON.
- Default data source for bitcoin: Binance public ticker (no key). Other sources are chosen by the AI at creation time. Failures show "Couldn't update: ..." in the notification.
- Not done yet: a live-task row with a Stop button inside the Tasks page, alerts when a value crosses a limit, several URLs as fallback.

## 10. Trading (added 2026-11-15)
Folder `src/com/ultron/app/trading/`. Same package. Entry: Settings > Trading (`TradeActivity`) or Agent chat route `trade` (`TradeCommands`).
- **Rule:** the AI only PROPOSES (`TradeAnalyst`). An order is sent only by `TradeEngine.approve`, from the Approve button or the exact typed command `trade approve N`. Approve/reject/stop/resume are never parsed by the AI.
- **Limits in code:** `RiskGuard` (kill switch, max order value, max orders/day, live lock). Default mode is the paper simulator.
- **Brokers:** `PaperBroker` (fake $100k), `AlpacaBroker` (US stocks, paper or live). Add another broker by extending `TradeBroker`.
- **Data:** `MarketData` (Yahoo chart endpoint, delayed, unofficial), `Indicators` (SMA, RSI).
- **Storage:** prefs `ultron_trade` (settings, keys, orders, paper account).
- Not built yet: background auto-watch, stop-loss orders, India brokers (Zerodha/Upstox), company-engine workers for trading.

## 11. Skills folder and Market watch (added 2026-11-16)
`src/com/ultron/app/skills/` holds special abilities, one folder each (package is still `com.ultron.app`). See `skills/README.md`.
Trading (section 10) now lives in `skills/trading/`. New: `skills/market/`.
- **Screen:** Trading > Market watch (`MarketActivity`, `MarketControls`, `MarketView`). Chat: `market report`, `market status`, `market watch on/off`, `market auto off`.
- **Background:** `MarketService` (foreground, every N min, default 15) runs `MarketCycle`: reads prices (`MarketData`, now 1y of closes), builds `Forecast.Outlook`, sends alerts (`WorkerNotify`), then `AutoTrader.step`. Follows `BgPower` (listed in `BgPower.set`, `WorkerBoot`).
- **Forecast:** trend score from SMA20/50, RSI, momentum; 5-day volatility range; backtested hit rate on the last year. NOT a real prediction.
- **Auto-trade (OFF by default):** manages only positions it bought (`AutoBook`). Buys only if outlook UP + HIGH confidence + hit rate 55%+ over 20+ calls. Sells on stop-loss, take-profit, outlook DOWN, daily loss cap (then pauses until tomorrow). Orders go through `AutoExec` (kill switch, live lock, max order, daily order cap; exits skip the last two).
- **Safety:** auto-trade is turned ON only by the owner on the screen (dialog). Live money needs `liveOk` AND `m_auto_live`. Chat can only turn auto OFF.
- **Limits:** checks run on a timer, so a fast drop between checks is not caught. No server-side stop orders yet. Doze can delay checks, so use "Allow unrestricted battery".

## 12. Soul: feelings and eye (added 2026-11-16)
Folder `skills/soul/`. Screen: Settings > Soul (`SoulActivity`, `SoulCards`). Package is still `com.ultron.app`. Note `ui/Mood.java` is only greetings; do not reuse that name.
- **Feelings:** `SoulState` (joy, calm, curiosity, concern, focus; 0-100; drift to a baseline, half-life 3 h). Moved by `SoulEvents` (what the eye sees, trade results). `SoulVoice.block` is appended inside `Persona.system`, so every reply (chat, voice, tasks) carries the mood. They are simulated and the prompt says so.
- **Eye:** `EyeCapture` (camera2, one front-camera frame in memory, 8 frames skipped for exposure), `EyeReader` (on-phone `FaceDetector` first, then one Gemini-format inline_data call, keeps only mood + confidence), `EyeService` (foreground, `foregroundServiceType=camera`, every N min, only when the screen is on, notification with Turn off). Moods: happy calm neutral sad tired stressed angry surprised.
- **Privacy rules:** OFF by default; needs a consent dialog and the CAMERA permission; no picture is saved; no face = nothing sent; Android's camera dot cannot and must not be hidden; `Delete readings` and `Withdraw consent` buttons.
- **Limits:** Android only lets an app use the camera in the background if its foreground service was started while the app was visible. After a reboot or a kill, open Soul once to resume (`SoulActivity.onResume` restarts it). Not tied to `BgPower`. Mood reading from a face is a guess.
- **Check-ins:** `SoulEvents.checkIn` posts at most one gentle notification per 3 h, after 2 reads in a row of tired/sad/stressed/angry at 60%+ confidence.
- Calling on a chosen SIM: "call Ammu by SIM 1" (SimPick); a contact saved as Ammu(S1)/Ammu(S2) is called on that SIM by itself.
  Needs the Phone permission (READ_PHONE_STATE); without it the default SIM is used.
- Calling code shortened: CallTarget (names, numbers, SIM, contact search) + EmergencyCall (AI text, place) + EmergencyCallActivity (one class).
  Removed EmergencyCallActivityP1, ContactMatch, ContactLookup, SimPick. Same behaviour.
- YouTube: AdSkipper taps the "Skip" button; armed for 30 min by a request that says "skip the ads", disarmed by Stop.
  Needs the accessibility service switched off and on once (new event type). Singing: Sing (note-sign lines, tuned voice).
- Music: Music.java makes the backing music in code (no audio files), key and speed from SoulState joy/calm/concern or a
  (happy)/(sad)/(calm)/(fierce) word in the song. Sing.java: melody on a scale, mood-based speed. Voice plays and stops it.
- Removed the singing and music system (Music, Sing and their hooks in Voice, VoiceP2, Persona). The YouTube ad skipper stays.
- Wake word "Hey Ultron": WakeWord gates Voice Hub (it answers only with its name in it, or within 10 s of a reply).
  Switch: Settings > Voice > Wake word. Needs the mic and the speech service (network). Not started automatically after a reboot.
- Wake word with the phone locked: Voice Hub holds a partial wake lock while the wake word is on, asks to be exempt from
  battery saving, and shows the last thing it heard or the last problem in its notification (visible on the lock screen).
- Voice Hub notification shows each step (heard, thinking, reply or the exact failure, voice engine state) so a silent reply
  can be traced, and the reply text is readable there even when it cannot be spoken.
- Wake word, steady mic: VoiceP3 keeps ONE SpeechRecognizer and reuses it (no destroy/recreate per sentence). Android 13+ with the
  wake word on: one long "segmented session" across many sentences (VoiceP3.SEGMENTED, set false to go back to one session per
  sentence). VoiceHub watchdog (15 s) restarts a silent mic. HubLocks = CPU + Wi-Fi lock while the screen is off.
  VoiceHub split: VoiceHubP1 (state, ask, notification) + VoiceHub (service life). HubNote builds the notification.
  Backups of the old files: ~/p/.bak_wake/
- Folders (all one package com.ultron.app; folders are only for order): core/{voice,ai,phone,app}, screens/{home,chat,voice,call,
  share,analysis,floating,control/{phone,interact}}, settings/{api,models,apps,voice,main}, agent/{loop,code,worker,chat},
  tasks/{data,ui,ai,live}, assistant/{ui,engine,data}, plus language, ui, worker, skills. No file over 250 lines:
  AppInteraction -> P1/P2, FloatingControls -> P1, EmergencyCallActivity -> P1, HomeActivityP1 -> P0 (each part calls only the
  parts above it). Old big files are kept in ~/p/.bak_wake/.

- MAIN_FOLDER (2026-11-20): `src/com/ultron/app/main/` holds MainActivity.java (launcher loading screen -> HomeActivity) and
  activity_main.xml. build.sh copies every `*/main/*.xml` into the layout staging folder; manifest launcher is .MainActivity.
  SplashActivity is kept but no longer launches. r.sh created this; it is already applied, do not run it again.

- STEP 1 (2026-11-21): removed the "Floating Icon" row from Settings > Manage Apps (ManageAppsActivity, ManageAppsActivityP1:
  FLOATING id, row, click, status). FloatingIconService/FloatingControls are KEPT (AgentService, AppInteraction, ScreenAnalysis use them).
  Deleted old backup folder ~/p/.bak_float. Already applied, do not run again.

- STEP 2 (2026-11-21): Settings > Theme. NEW: core/app/UltronApp.java (Application: Theme.load + paints every window),
  settings/theme/ThemeActivity.java (preset swatches + hex field + Reset). Theme.java: CYAN (accent), SURFACE (card), ACCENT_BG are now
  changeable; new BG, SLEEP/LISTEN/THINK/TALK, get/set/reset/load/card/window/paint. Saved in prefs "ultron_theme".
  Cards use Theme.card() instead of R.drawable.card (Ui.card, Tasks, ProviderModels, Settings, BrowseApps, ManageApps rows).
  Manifest: android:name=".UltronApp" + ThemeActivity. Text colors in the XML layouts are not themeable. Already applied, do not run again.

- STEP 3 (2026-11-21): head GIF state colors are customisable in Settings > Theme > "Ultron head (GIF)": Sleep (idle), Listening,
  Thinking, Talking. UltronHeadView no longer has COLOR_* constants; it reads Theme.SLEEP/LISTEN/THINK/TALK (it blends to the new
  color live). Already applied, do not run again.

- STEP 4 (2026-11-21): Dashboard profile card + the name reaches every agent. NEW: core/app/Profile.java (name in prefs "ultron_profile",
  block()/addTo() = "OWNER NAME: ..." prompt text), screens/home/ProfileCard.java (avatar initial, name, tap to edit, dialog).
  DashboardActivity shows the card first. Persona.system adds Profile.block (chat, voice, tasks, assistant, briefing, screen, agent control);
  AiClient (agent loop), AgentServiceP1 (phone control) and CodeAgentP3 (coding agent) use Profile.addTo. Already applied, do not run again.

- STEP 4b (2026-11-21): ProfileCard redesigned (replaces the plain version): accent-gradient card, animated avatar (pulsing glow + turning
  comet ring + initial), live greeting and clock (15 s tick, only while on screen), counting-up stats (Messages, Today, Active days from the
  7-day activity), connection pill, "Set name" state with hint. DashboardActivity passes total/today/week. Theme accent/card colors apply.
  Already applied, do not run again.

- STEP 5 (2026-11-21): Weather system (Open-Meteo, no API key, Celsius). NEW folder skills/weather/: Weather.java (saved city + lat/lon,
  30 min cache in prefs "ultron_weather", refresh(), findCity() geocoding, code->kind/label, block() = prompt text, valid for 6 h),
  WeatherIcon.java (drawn sun/moon/cloud/rain/snow/storm/fog), WeatherCard.java (Dashboard card under the profile card: now, humidity,
  wind, rain chance, 5-day forecast, Refresh, Change city dialog). Persona.system adds Weather.block (all agents know the city's weather);
  UltronApp refreshes it at start. Only the owner's saved city is known to the agents. Already applied, do not run again.

- STEP 6 (2026-11-21): Weather uses the phone's location. NEW skills/weather/WeatherLocation.java (coarse/fine permission, last known fix or
  one fresh fix (20 s limit), Geocoder names the city, falls back to "My location"). Weather.java: "auto" flag, setPlaceAuto. WeatherCard:
  asks once "Use your location?" when no city is set, "Use my location" pill and dialog button, follows the phone when auto and data is old.
  DashboardActivity.onRequestPermissionsResult passes the answer on. Manifest: ACCESS_COARSE_LOCATION + ACCESS_FINE_LOCATION.
  Typing a city still works (turns auto off). Already applied, do not run again.

- STEP 7 (2026-11-21): NEW folder location/. location/Locator.java = all phone-location code (permission, fresh fix from network+GPS,
  a saved fix is used only if under 10 min old or as last resort, place name via Geocoder: locality > subLocality > subAdminArea > adminArea).
  Weather moved: skills/weather/* -> location/weather/*. WeatherLocation now only connects Locator to Weather. Weather card shows the
  coordinates (2 decimals) when the place came from the phone. One-time reset (prefs ver=2) makes the card find the place again.
  Already applied, do not run again.

- STEP 8 (2026-11-21): exact, live location. Locator.java rewritten: GPS + network together (FINE permission asked first), keeps the most
  accurate fix, Fix{label, detail(street/area), lat, lon, acc}, find() one-shot (fix under 2 min, else fresh, 25 s limit),
  track() live updates (5 s / 3 m; place name re-looked-up only after 250 m). WeatherLocation: use/locate/track; live fixes are saved
  (Weather.setFix, full precision) and new weather loads after moving 2 km or when data is 30 min old. WeatherCard: green blinking "Live" row
  (street/area, accuracy in meters, 5-decimal coordinates); tracking runs only while the Dashboard is open (stopLive in onPause).
  Not background tracking (battery/privacy). Already applied, do not run again.

- STEP 9 (2026-11-22): ipapi IP location. NEW location/IpLocation.java (key, provider ipapi.co/ipapi.com, prefer flag, find() -> Fix with
  acc 5000 m, prefs "ultron_iploc") and location/IpLocationActivity.java (Settings > IP Location: provider chips, API key, "use instead of GPS"
  switch, Test now). WeatherLocation rewritten: GPS first, ipapi when chosen or when GPS is off/denied/fails; live tracking polls ipapi
  every 5 min in IP mode; track() returns a stop Runnable (WeatherCard.liveStop). Settings row "IP Location", manifest activity, network
  config allows cleartext only for api.ipapi.com (its free plan has no HTTPS). Already applied, do not run again.

- STEP 10 (2026-11-22): REMOVED Ultron's own weather and ipapi: Weather, WeatherCard, WeatherIcon, WeatherLocation, IpLocation,
  IpLocationActivity and their hooks (Persona, UltronApp, Dashboard, Settings IP Location row, manifest, network config).
  KEPT: location/Locator.java (GPS tracker) and the location permissions. NEW location/weather/PhoneWeather.java: when the Dashboard
  button "Read phone weather" is tapped, Ultron opens the phone's default weather (known weather apps, else the Google weather card),
  reads the temperature through the Accessibility service (snapshot(), 2 equal reads in a row), saves it (prefs "ultron_phoneweather"),
  returns to the Dashboard. PhoneWeather.block() tells every agent (via Persona.system). NEW PhoneWeatherCard (Dashboard card).
  Needs Accessibility on; a weather app switched OFF in Browse Apps is not read. Already applied, do not run again.

- STEP 11 (2026-11-22): Calendar (read only). NEW folder calendar/: CalendarReader.java (READ_CALENDAR, CalendarContract.Instances, today +
  3 days, all-day events fixed to local dates, block() prompt text), CalendarCard.java (Dashboard card under the profile card, "Allow
  calendar" pill, today's events). Persona.system adds CalendarReader.block (all agents), Briefing adds it to the briefing data.
  DashboardActivity.onRequestPermissionsResult hands the answer to CalendarCard. Manifest: READ_CALENDAR. Tracker file
  ULTRON_FEATURE_TRACKER.md created (✅ done / ⚠️ partly / ❌ missing). Already applied, do not run again.

- STEP 12 (2026-11-22): Email (read only, IMAP). Calendar (step 11) is confirmed by the owner = done. NEW folder email/:
  EmailConfig (login + switches, prefs "ultron_email", presets Gmail / Yahoo / iCloud / Other), EmailClient (tiny TLS IMAP client: LOGIN,
  EXAMINE, SEARCH UNSEEN, FETCH BODY.PEEK of From/Subject/Date, LOGOUT; checks the server name; never sends, deletes or marks read),
  EmailMime (header unfolding, =?UTF-8?B?..?= words, "Name <a@b>"), EmailReader (network only in refreshNow, saved copy in the same prefs,
  block() prompt text), EmailCard (Dashboard card under the calendar card, Refresh pill, auto check every 10 min while the Dashboard is
  open), EmailSettingsActivity (Settings > Email: provider chips, address, app password, Save and test, Disconnect, "Let the AI see
  sender and subject" switch, default ON). Persona.system adds EmailReader.block (all agents); Briefing refreshes the inbox then adds it.
  Only sender + subject of the 5 newest unread mails ever reach the AI, never the body; the prompt says sender/subject are untrusted data.
  Outlook/Hotmail is NOT offered (they no longer accept a password for IMAP; needs OAuth, not built). Password is plain app-private prefs (see KEYS).
  Backups of the patched files: .bak_email/. Not compiled. Already applied, do not run again.

- STEP 13 (2026-11-22): Email write, reply and send (ASK-FIRST). Reading (step 12) is unchanged. NEW in email/: EmailSend (switches
  in its OWN prefs "ultron_email_send", so "Save and test" never resets them: send_on default OFF, ai_text default OFF; SMTP host/port:
  Gmail smtp.gmail.com:465, Yahoo smtp.mail.yahoo.com:465, iCloud smtp.mail.me.com:587 STARTTLS, Other = IMAP host with imap. -> smtp.;
  address helpers; 10 sends a day), EmailSmtp (tiny TLS SMTP client, AUTH PLAIN with the same app password, checks the server name,
  ONE plain-text mail to ONE address, threading headers for replies), EmailFull (reads ONE unread mail in full with BODY.PEEK, so it stays
  unread; checks sender + subject still match the list), EmailBody (multipart, base64, quoted-printable, HTML to text), EmailDrafts
  (pending drafts in the same prefs, max 20), EmailWriter (the AI writes DRAFTS only; a reply goes to the address in the mail's own header,
  a new mail goes only to an address the owner typed, one address only), EmailCommands (Agent chat), EmailSendToggles (two switches in
  Settings > Email > Privacy).
  Agent chat route `email` in agent/loop/AgentControl.java (looksLikeEmail + router line). Commands: `email inbox`, `email read N`,
  `email reply N <what to say>`, `email write to a@b.com <what to say>`, `email drafts`, `email send N`, `email discard N`.
  RULE: `email send N` and `email discard N` are matched by exact typed text and never by the AI (same idea as `trade approve N`).
  Sending also needs the switch "Let Ultron send mail" ON. The AI sees the text of ONE mail only when the owner asks for a reply AND
  "Let the AI read message text" is ON; otherwise it still sees only sender + subject. EmailReader.block now tells every agent it can
  NEVER send. Patched: AgentControl, EmailReader (block text), EmailSettingsActivity (toggles, texts, Disconnect clears drafts),
  SettingsActivity (row subtitle). Not done: CC/BCC, attachments, delete or mark read, Outlook (needs OAuth), Sent-folder copy for
  providers that do not keep one by themselves (Gmail does). Backups of patched files: .bak_email13/. Not compiled. Already applied, do not run again.

- STEP 14 (2026-11-22): Email Personal / Business mode. Personal (default) = unchanged, the owner reviews every mail. Business = repeated
  questions answered from saved TEMPLATES (one fixed answer text with holes like {topic} {place}; {name} = sender, {owner} = owner are filled
  by the app). NEW in email/: EmailTemplates (max 15, prefs "ultron_email_send" key tpl; holes(), fill()), EmailBiz (kick() after every
  successful inbox check, runNow(); per new unread mail: EmailFull reads it, AI only PICKS the template id and fills holes with short plain
  words (max 60 chars, links/@ removed), the sentences are always the owner's; then DRAFT for review (default) or SEND if "Business: send
  without review" is ON AND "Let Ultron send mail" is ON). Safety: each mail handled once (biz_seen), one answer per sender per day, never to
  no-reply / list / Auto-Submitted / Precedence bulk / own address, missing hole = left for the owner, max 3 AI calls per run, max 20 auto
  sends a day (EmailSend.AUTO_MAX), log in prefs (biz_log, `email log`), notification via WorkerNotify (ids 7801 sent, 7802 draft waiting).
  Changed (overwritten, old copies in .bak_email14/): EmailSend (business(), auto(), autoToday()), EmailFull (Mail.bulk, extra headers),
  EmailCommands (mode / template / business run / log / auto off), EmailSendToggles (two new switches in Settings > Email > Privacy).
  Hook: EmailReader.refreshNow calls EmailBiz.kick(c) after a good check (sed). Commands: `email mode personal|business|business auto`,
  `email template add <name> | <when to use> | <text>`, `email templates`, `email template delete N`, `email business run`, `email log`,
  `email auto off`. Mode, templates and auto are changed ONLY by exact typed commands or the Settings switches, never by the AI.
  Limits: runs only while the app checks the inbox (Dashboard open every 10 min, briefing, manual run), NOT 24/7: a background service tied to
  BgPower is the next idea. Business mode lets the AI read the text of unread mails it checks. Not compiled. Already applied, do not run again.

## 13. Rules for Claude from now on (owner's order, 2026-11-22)
- **What is needed** = `ULTRON_FEATURE_TRACKER.md` (the "Next order" list). **What was last done** = this file (section 7, newest STEP at the bottom).
  Read both first, build only the next item, then update both.
- Deliver ONE `.sh` file (not a zip). It writes new files, patches old ones with guarded `sed`, updates the tracker and this checkpoint.
- The owner confirms a feature by saying so; until then the tracker shows it as built, needs test.

- STEP 15 (2026-11-22 to 11-23): Email AUTO-REPLY. CHECKPOINT: BASICS DONE, owner says "enough for basics". Status: built, owner testing on phone.
  What it does: ONE switch (Settings > Email > Privacy > "Auto-reply", or Agent chat `email auto on` / `email auto off`). The AI reads every NEW unread
  mail (arrived after the switch was turned on), thinks first (who, what they want, tone), and if an answer is needed it writes a creative, helpful reply
  and SENDS it at once: no permission, no `email send N`, no templates. Mail that needs no answer is only read and skipped. No daily limit, no per-sender limit.
  Commands: `email auto on|off`, `email auto status` (service running? heartbeat? last check? login error?), `email log`, `email style <how to write>`
  (e.g. friendly, funny, short; `email style clear`), `email business run` (check now).
  FILES (all in email/ unless noted): EmailAuto (process: AI JSON {think,reply,body}, reply=true -> EmailSmtp.send; tick()), EmailAutoOn (switch, ensure()),
  EmailAutoService (OWN foreground service: loop every 60 s + exact alarm every 5 min + restart after boot/app update; notification "Ultron email"),
  EmailSend (autoAi, setAutoAi, autoSince, style/styleRule, AUTO_MAX and DAILY_MAX = no limit), EmailBiz (kick/runNow use EmailAuto when on, runNow race fixed,
  seen/markSeen/log package-private), EmailSmtp (send(..., auto) adds header "Auto-Submitted: auto-replied" so other bots never answer our mails),
  EmailSendToggles (Auto-reply switch), EmailCommands (commands above), EmailCard (text). agent/worker/WorkerBoot (starts EmailAutoService on boot/update/alarm),
  WorkerService.ensure (calls EmailAutoOn.ensure), WorkerRunner (EmailAuto.tick), WorkerSchedule (5 min while on). AndroidManifest: service .EmailAutoService.
  Prefs "ultron_email_send": auto_ai, auto_since, style, tick_at, biz_seen, biz_log.
  WHY earlier versions did not reply: (1) Business auto-send needed 4 switches + a template and the AI could not write; (2) WorkerBoot only woke the worker when
  Background power was ON; (3) the check only ran when the owner tapped Test. Fixed by the own service (update 6).
  Kept safety: never to no-reply / newsletters / lists / automatic mail; a mail is answered once (key from|subject|date); a mail to yourself is answered only if
  the subject has no "Re:"; the AI never invents prices, dates, promises or links (it says the owner will confirm that point); failed send -> saved as draft.
  KNOWN LIMITS / NEXT: reads only the 5 newest unread per check; mail you open on the phone before the check is never answered; phone battery saver can still kill it
  (set Ultron to Unrestricted); IMAP login every minute; the app password is plain prefs (see KEYS); no "needs me" rule yet (clients / money / legal reviewed first
  as drafts), no attachments, no CC. Not compiled in the build chat (no javac): owner builds with `bash build.sh`.
  Update scripts used (run in order, each only once): update_ultron.sh .. update_ultron6.sh. Old copies: .bak_email15 .. .bak_email20. Already applied, do not run again.

- STEP 16 (2026-11-23): Email MEMORY + GRAPH + clear / block / delete. Built, needs the owner's test (not compiled here).
  Ultron now remembers every mail it reads: a record {time, sender, name, subject, topic, status}. Status = replied / skipped (read only) / auto (newsletter,
  no-reply) / draft / failed / blocked. The AI also returns a short "topic" for each mail (same single AI call). Counts, top topics, top people and the
  14-day graph are all worked out from these records (max 3000 kept, phone only). Pending = unsent drafts + new mail not handled yet.
  NEW: email/EmailStats (records, counts, topics, people, perDay, summary, history, BLOCK list), EmailStatsActivity (screen "Email memory": overview numbers,
  graph paper, topics with X to clear, people with X to clear and Block, blocked list, Clear all data), GraphPaperView (grid paper, 2 bars per day),
  EmailMemoryCommands (typed commands), EmailDelete (typed "email delete N"), EmailFull.deleteNth (IMAP: COPY to Trash, then \Deleted + EXPUNGE; Gmail without a
  Trash folder only leaves the inbox, other providers stop and delete nothing).
  CHANGED: EmailAuto (records stats, blocked senders are only read, topic in the JSON), EmailBiz (records template replies), EmailCommands (hook, help, routing for
  "clear email data", "delete email 2", "block email x"), EmailSettingsActivity (button "Email memory and graph"), AndroidManifest (activity .EmailStatsActivity).
  COMMANDS: email stats | graph | history | clear data | clear topic X | clear person X | block X | unblock X | blocked | delete N.
  RULES: clearing data NEVER clears the "already handled" list (biz_seen), so old mails are not answered twice. Blocked = address or whole domain (@site.com):
  Ultron reads the mail, logs it as "blocked", never answers it. Delete is ONLY the owner's exact typed text, the AI can never reach it, and it needs the
  unread list number (1-5) plus the sender and subject must still match.
  Prefs "ultron_email_send": stats, blocked. Update script: update_ultron8.sh (run once). Old copies: .bak_email22.
  NEXT: "needs me" review rule, delete by sender, pending that survives reading, attachments, CC.

- STEP 17 (2026-11-24): Email Auto-reply now OBEYS "Background power" (the Assistant master switch). Background power ON = Ultron reads and replies to new
  mail by itself (EmailAutoService runs). Background power OFF = Ultron does nothing by itself with email (service stopped, worker and alarms ignore it).
  New rule: EmailSend.autoOn(c) = autoAi(c) && BgPower.on(c). Used by EmailAutoService, EmailAuto.tick, EmailBiz.kick, EmailStats.pending, WorkerBoot,
  WorkerSchedule. Manual `email business run` still works with power OFF (the owner asks for it). BgPower.set(true) also turns Auto-reply ON when email is connected
  (sets a fresh start time, so mail that arrived while power was OFF is NOT answered); BgPower.set(false) stops EmailAutoService. The Auto-reply switch in
  Settings > Email still exists (to turn only the email part off). WorkerBoot / WorkerService.ensure are back to "BgPower only" (step 15 exception removed).
  `email auto status` shows Background power and ACTIVE / SLEEPING. Update script: update_ultron9.sh (run once). Old copies: .bak_email23.

- STEP 18 (2026-11-24): Email screens UI upgrade (settings, memory, graph). Built, needs the owner's test (not compiled here).
  ARCHITECTURE: model / widgets / screens are now separate. MODEL: email/EmailStatus (one answer to "what is email doing now": NOT_CONNECTED / ERROR / OFF /
  SLEEPING / ACTIVE + headline, detail, colour; reads EmailConfig, EmailReader, EmailSend.autoAi, BgPower, EmailAutoService) and EmailStats (records).
  WIDGETS: email/EmailUi (banner with a one-tap fix button, tile, tileRow, chip, statusColor/statusLabel, segments bar, dayNames, dot) and GraphPaperView.
  SCREENS: EmailSettingsActivity, EmailStatsActivity (both only compose these parts).
  SETTINGS now: live status banner (refreshes every 4 s without touching typed text) > Account > Auto-reply (switch + Writing style field, same as `email style`)
  > Email memory summary tiles + button > Sending and privacy > Business mode > How to connect (collapsed, tap to open).
  EmailSendToggles split into addSending / addAuto / addBusiness (add() still does all three).
  MEMORY now: live banner > 4 number tiles (received, replied + % answered, read only, pending) > "Where your mail went" one-bar breakdown > Activity graph with
  7 / 14 / 30 day chips and touch-a-day caption (GraphPaperView.OnPick, bar numbers, label step) > Topics with colour and % share (X clears) > People (Block / Blocked
  toggle, X clears) > Recent mail (last 8 with status chip, topic, time ago) > Blocked senders > Clear all (confirm). Empty state card when nothing is stored yet.
  Banner buttons: "Turn on Background power" (BgPower.set true) when SLEEPING, "Turn on Auto-reply" when OFF.
  No data model or behaviour change. Update script: update_ultron10.sh (run once). Old copies: .bak_email24.

- 2026-12-03: REMOVED unfinished code: Soul + Eye (skills/soul), Locator, WorkerPanel/WorkerPanelP1/WorkerIdeas, camera permissions, stale README. Backup in ~/p_backups.
- 2026-12-03: Permission center: consent dialog + Allow buttons (PermDisclosure), unused location permissions removed, docs/PRIVACY.md.

## Strategy skill (2026-12-08)
skills/strategy/: PlanEngine, PlanConfig, PlanData, PlanLedger, PlanWatch, PlanCard (Dashboard), PlanActivity. Hooks: DashboardActivity, AndroidManifest, MarketCycle. Not compiled.
