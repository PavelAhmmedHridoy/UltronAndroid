package com.ultron.app;

import java.util.Calendar;

final class Mood {
    static String greeting() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 5) return "Still up?";
        if (h < 12) return "Good morning";
        if (h < 17) return "Good afternoon";
        if (h < 22) return "Good evening";
        return "Hey, night owl";
    }

    static String idle() {
        return "I'm here. Tap the mic when you're ready.";
    }

    static String listening() {
        return "I'm listening…";
    }

    static String thinking() {
        return "Let me think…";
    }

    static String speaking() {
        return "Tap anytime to stop me";
    }

    static String[] suggestions() {
        int h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (h < 12) {
            return new String[]{"Help me plan my day", "Set a reminder", "Tell me something interesting"};
        }
        if (h < 19) {
            return new String[]{"Help me focus", "Set a reminder", "What can you do?"};
        }
        return new String[]{"Help me wind down", "Set an alarm for tomorrow", "What can you do?"};
    }
}
