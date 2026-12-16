package com.ultron.app;

import android.content.Context;

/**
 * Typed chat commands. Turning auto-trade ON is never done from chat, only by you on the Market screen.
 * Returns null when the text is not a market command.
 */
final class MarketCommands {
    private MarketCommands() {
    }

    static String handle(Context c, String t) {
        if (t.matches("^market (report|outlook)\\s*$")) {
            MarketCycle.run(c, false);
            return MarketReport.text(c);
        }
        if (t.matches("^market status\\s*$")) return MarketReport.status(c);
        if (t.matches("^market watch on\\s*$")) {
            MarketService.start(c);
            return "Market watch is ON. I check every " + MarketConfig.everyMin(c) + " minutes and alert you on big moves.";
        }
        if (t.matches("^market watch off\\s*$")) {
            MarketService.halt(c);
            return "Market watch is off.";
        }
        if (t.matches("^market auto off\\s*$")) {
            MarketConfig.setAuto(c, false);
            return "Auto-trade is OFF. Open positions it bought stay as they are.";
        }
        if (t.matches("^market auto on\\s*$")) {
            return "Auto-trade can only be turned on by you, in Trading > Market watch.";
        }
        return null;
    }
}
