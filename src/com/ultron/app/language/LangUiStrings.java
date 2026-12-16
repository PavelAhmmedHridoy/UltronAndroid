package com.ultron.app;

/**
 * Every fixed English text that gets translated when the app language changes.
 * To translate another screen: wrap its text in Lang.t(context, "text") and add "text" here.
 */
final class LangUiStrings {
    static final String[] ALL = {
        // tab bar
        "Home", "Chat", "Dashboard", "Settings",
        // settings screen
        "Control center", "API & Connection", "Models", "Behavior", "Voice", "Data", "Manage Apps",
        "Assistant", "Language",
        "Your personal AI, powered by Gemini",
        "Ultron 2.0  \u00B7  Powered by Google Gemini",
        "\u25CF  Not connected", "\u25CF  Connected", "\u25CF  Key saved \u00B7 not tested",
        "Not connected", "Connected \u00B7 key saved", "Key saved \u00B7 not tested",
        "Active", "Custom personality", "Ultron personality", "creativity",
        "Spoken replies on", "Spoken replies off", "depth",
        "Chat history & saved model tests", "Permissions and installed apps",
        "On duty \u00B7 routines, memory, briefings", "Off duty \u00B7 tap to set up",
        "Follow phone, or pick any language",
        // language screen
        "App and AI language",
        "App language", "AI language",
        "The language of menus and buttons", "The language Ultron replies and speaks in",
        "Follow phone", "Match what I write", "Same as app",
        "Reply in whatever language I write", "Use the app language",
        "Choose app language", "Choose AI language", "Search languages",
        "No language found", "Translate app again",
        "Translating\u2026", "Translated", "Done. The app now speaks your language.",
        "Connect your API key first so Ultron can translate the app.",
        "Translation stopped. Showing English for the rest.",
        "Translated texts are made by AI and saved on this phone.",
        "The AI will now reply in",
        "Cancel", "Close",
    };
}
