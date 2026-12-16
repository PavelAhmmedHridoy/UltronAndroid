# Checkpoint: Language feature (Ultron app)

Date: 2026-11-11
Project: `~/p` (package `com.ultron.app`, built with `bash build.sh`)

## Goal

1. In Settings, let the user change the **app language** and the **AI language**, with every world language available.
2. Keep every file under 250 lines, split into many files.
3. Put the new code in its own `language/` folder, matching the project structure.
4. Deliver everything as terminal copy-paste commands (no zip).

## Status

| Part | State |
|---|---|
| New `language/` folder (9 files) | Done, pasted by user |
| Settings row "Language", tab bar, voice, persona hooks | Done, patch applied |
| AI language rule moved to end of chat prompts | Done, patch applied ("Fixed 4 files") |
| Build | **Pending**: `android.jar` missing, run `bash setup.sh` then `bash build.sh` |
| Test on device | **Pending** |

Not compiled by me (no `android.jar` in my environment). Patches were tested against a copy of the zip and all matched; the new files had no parse errors.

## Files created: `src/com/ultron/app/language/`

| File | Lines | Purpose |
|---|---|---|
| `LangData.java` | 89 | Language list, part 1 (`code\|English\|Native`) |
| `LangDataP1.java` | 57 | Language list, part 2 (110 languages total) |
| `LangUiStrings.java` | 38 | Fixed English UI texts that get translated |
| `Lang.java` | 142 | Settings, lookup, locale matching, AI rule text, speech locale |
| `LangStrings.java` | 70 | Saved translations per language (`ultron_lang` prefs) |
| `LangTranslator.java` | 101 | Translates the UI texts with the user's own AI key, in batches |
| `LanguagePicker.java` | 126 | Bottom sheet with search box and full language list |
| `LanguagePanel.java` | 97 | The two cards: App language, AI language |
| `LanguageSettingsActivity.java` | 20 | The Settings page itself |

## Existing files patched

| File | Change |
|---|---|
| `AndroidManifest.xml` | Registered `LanguageSettingsActivity` |
| `core/Persona.java` | `Lang.aiRule(c)` appended last in `system()` and `voiceSystem()` |
| `core/VoiceP1.java` | TTS uses `Lang.speechLocale(act)`, fallback phone language then English |
| `core/VoiceP2.java` | Speech recognition uses `Lang.speechLocale(act)` |
| `ui/TabBar.java` | Tab labels go through `Lang.t` |
| `settings/SettingsActivity.java` | New "Language" row (8th), translated labels, rebuilds when language changes, new `refresh()` |
| `tasks/TaskAIP2.java` | `Lang.aiRule(a)` added at the end of the chat prompt |
| `screens/ChatActivityP4.java` | Rule added to the Ask Now prompt |
| `screens/HomeActivity.java` | Rule added after `chatRules()` |
| `screens/VoiceHub.java` | Rule added after `chatRules()` |

Backups of the first patch: `~/p_backups/language_*`.

## How it works

- **AI language** (`lang_ai`): `auto` (match what the user writes, the old behaviour), `ui` (same as app language), or any language code. When set, a `LANGUAGE (overrides any earlier instruction...)` block is added as the last part of the system prompt.
- **Why a second fix was needed:** the chat prompts append long task and phone-control rules after the persona, which buried the first version of the rule. Models follow the end of the prompt most, so the rule now goes last.
- **App language** (`lang_ui`): `system` (follow phone) or any code. Fixed texts go through `Lang.t(context, "English text")`. For a new language, the app asks the AI to translate `LangUiStrings.ALL`, saves the result on the phone, then reloads the page.
- **Voice:** speaking and listening use the AI language (or the app language if AI is on auto).

## Not changed on purpose

- Code agent, task parser and other worker prompts: their replies are parsed by the app, so a language rule could break them.

## Known limits

- Only Settings, Language page and tab bar are translated. Home, Chat, Dashboard and other pages are still hard-coded English. To add one: wrap its text in `Lang.t(context, "text")` and add "text" to `LangUiStrings.java`.
- Right-to-left layout (Arabic, Hebrew, Urdu) is not mirrored yet.
- UI translation needs an API key and is made by AI.
- Voice output needs the phone to have a text-to-speech voice for that language.

## Next steps

1. `cd ~/p && bash setup.sh && bash build.sh`
2. Install the build. Open **Settings > Language > AI language** and pick a specific language (not "Match what I write").
3. Start a **new chat** (old history in another language can pull replies back). Test Chat, Home voice and a task alarm.
4. If a build error appears, send the error line.
5. Optional: wrap more screens in `Lang.t`, add RTL support.

## Rollback

Restore the files from `~/p_backups/language_*`, delete `src/com/ultron/app/language/`, and remove the `LanguageSettingsActivity` entry from `AndroidManifest.xml`. The second patch (4 files in tasks/ and screens/) has no backup folder; remove the `+ Lang.aiRule(...)` additions by hand, or use `git diff` to review them.
