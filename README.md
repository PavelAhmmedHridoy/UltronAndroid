ULTRON — Android AI Assistant

ULTRON is a personal AI assistant for Android, built with Java and Android framework APIs.

Features

- Multi-provider AI chat: Gemini, OpenAI, Kimi, Ollama, Groq, OpenRouter, DeepSeek, and custom OpenAI-compatible endpoints.
- Voice assistant: Speech input, spoken replies, voice settings, and optional wake-word mode.
- Phone control: Accessibility-based app interaction, floating controls, and screen analysis.
- Background assistant: Scheduled routines, reminders, personal memory, morning briefings, activity logs, and notification triage.
- Productivity tools: Tasks, calendar information, weather card, and email tools.
- Developer tools: AI coding agent and background task workers.
- Trading tools: Paper simulator and configurable market integrations.
- Customisation: Model selection, provider profiles, assistant behaviour, voice, language, and themes.

Download

"Download Latest ULTRON APK" (https://github.com/PavelAhmmedHridoy/UltronAndroid/releases/latest)

Direct APK Download

"Download UltronAndroid.apk" (https://github.com/PavelAhmmedHridoy/UltronAndroid/releases/latest/download/UltronAndroid.apk)

If the direct download does not work, visit the "Releases Page" (https://github.com/PavelAhmmedHridoy/UltronAndroid/releases) and download "UltronAndroid.apk" from the latest release assets.

The direct download link requires a published release containing the exact asset filename "UltronAndroid.apk".

Quick Start

1. Download the latest APK.
2. Install ULTRON on your Android device.
3. Open the application.
4. Navigate to Settings → API & Connection.
5. Select your preferred AI provider.
6. Enter your API key.
7. Navigate to Settings → Models and select a supported model.
8. Configure voice and other features as needed.
9. Grant Android permissions only when required.

Help & Troubleshooting

1. AI is not responding

- Check your internet connection.
- Verify your API key.
- Confirm that the selected model is supported by your provider.
- Check provider quota and API availability.
- For Ollama, ensure your server is running and reachable from your Android device.

2. Voice assistant is not working

- Allow microphone permission.
- Check your Android speech recognition service.
- Check text-to-speech settings.
- Open Settings → Voice and review your configuration.

3. Phone Control is not working

1. Open Settings → Manage Apps.
2. Enable ULTRON's Accessibility service.
3. Grant overlay permission if you need floating controls.
4. Follow the in-app instructions.
5. Keep the device awake while a control task is running.

Security: Accessibility permission can allow ULTRON to interact with other applications. Enable it only if you trust the application and need this feature.

4. Background assistant is not working

- Open Settings → Assistant.
- Enable On duty.
- Review scheduled routines and quiet hours.
- Check notification-access permissions if using notification features.
- Review Android battery restrictions.

5. APK installation problems

- Download the APK again.
- Allow installation from your browser or file manager.
- Ensure the APK is compatible with your Android version.
- Existing installations can only be updated when the signing certificate matches.

6. Report a bug

When reporting a problem, include:

- ULTRON version.
- Android version.
- Device model.
- Feature where the problem occurred.
- Error message.
- Steps to reproduce the problem.

Never share API keys, passwords, access tokens, or private information in bug reports.

"Report an Issue" (https://github.com/PavelAhmmedHridoy/UltronAndroid/issues)

Phone Control Setup

1. Open Settings → Manage Apps.
2. Enable Accessibility access when prompted.
3. Grant overlay permission if required.
4. Start Phone Control.
5. Follow the instructions displayed in the application.

Stop any task that behaves unexpectedly.

Background Assistant Setup

1. Open Settings → Assistant.
2. Enable On duty.
3. Configure your preferred routines.
4. Configure notification access if needed.
5. Adjust quiet hours and background settings.

Android battery optimisation may affect background execution.

Trading Safety

ULTRON includes a paper trading simulator.

Review Settings → Trading and its risk controls before connecting any external trading integration.

Live trading can result in financial losses. Never enable live trading without understanding the risks.

Privacy & Permissions

- AI requests are sent to the provider you configure.
- Some features may process screen, notification, or other app information.
- Grant sensitive permissions only when necessary.
- Never share API credentials with anyone.
- Review privacy information before enabling sensitive features.

Build from Source

ULTRON uses a custom Android build script.

Build environment: Termux.

pkg install -y openjdk-21
bash setup.sh
bash build.sh

Generated APK:

build/apk/ultron.apk

Android Compatibility

- Minimum SDK: 21 (Android 5.0)
- Target SDK: 33
- Version: 2.1

Repository

"GitHub — UltronAndroid" (https://github.com/PavelAhmmedHridoy/UltronAndroid)

"Latest Releases" (https://github.com/PavelAhmmedHridoy/UltronAndroid/releases)

---

Made with ❤️ by Pavel Ahmmed Hridoy.
