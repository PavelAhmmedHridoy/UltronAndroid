package com.ultron.app;

import android.content.Context;

import org.json.JSONObject;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Chat commands for the Agent chat. approve / reject / stop / resume are read ONLY by exact typed text,
 * never by the AI, so the AI can never place an order. The AI may only propose.
 */
final class TradeCommands {
    private static final String SYM = "([a-z0-9.^=\\-]{1,15})";
    private static final Pattern APPROVE = Pattern.compile("^trad(?:e|ing) approve #?(\\d+)\\s*$");
    private static final Pattern REJECT = Pattern.compile("^trad(?:e|ing) reject #?(\\d+)\\s*$");
    private static final Pattern MANUAL = Pattern.compile("^trad(?:e|ing) (buy|sell) (\\d{1,6}) " + SYM + "\\s*$");
    private static final Pattern ANALYZE = Pattern.compile("^trad(?:e|ing) (?:analy[sz]e |check )?" + SYM + "\\s*$");

    private static final String PARSER =
        "Extract a stock command from the user's message. Reply with ONLY JSON, no markdown: "
            + "{\"cmd\":\"analyze|buy|sell|status|scan|none\",\"symbol\":\"TICKER\",\"qty\":0}. "
            + "Turn company names into ticker symbols (add .NS for NSE India, .BO for BSE). "
            + "Use none if it is not about analysing, buying, selling or checking stocks.";

    private TradeCommands() {
    }

    static boolean looksLikeTrade(String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        return t.matches("^(trade|trading|portfolio|market (report|outlook|status|watch|auto))\\b.*") || t.matches("^(analy[sz]e|check) (the )?(stock|share)s?\\b.*")
            || t.matches(".*\\b(stock price|share price|ticker)\\b.*");
    }

    static String handle(Context c, String text) {
        String t = text.toLowerCase(Locale.ROOT).trim();
        try {
            String mk = MarketCommands.handle(c, t);
            if (mk != null) return mk;
            Matcher m = APPROVE.matcher(t);
            if (m.matches()) return TradeEngine.approve(c, Long.parseLong(m.group(1)));
            m = REJECT.matcher(t);
            if (m.matches()) return TradeEngine.reject(c, Long.parseLong(m.group(1)));
            if (t.matches("^trad(e|ing) (stop|kill|pause)\\s*$")) return TradeEngine.setKill(c, true);
            if (t.matches("^trad(e|ing) resume\\s*$")) return TradeEngine.setKill(c, false);
            if (t.matches("^(trad(e|ing) )?(status|portfolio)\\s*$") || t.equals("portfolio")) return TradeEngine.status(c);
            if (t.matches("^trad(e|ing) scan\\s*$")) return TradeEngine.scan(c);
            m = MANUAL.matcher(t);
            if (m.matches()) return TradeEngine.manual(c, m.group(1), Integer.parseInt(m.group(2)), m.group(3));
            m = ANALYZE.matcher(t);
            if (m.matches()) return TradeEngine.analyze(c, m.group(1));
            return viaAi(c, text);
        } catch (Exception e) {
            return "\u26A0\uFE0F " + (e.getMessage() == null ? "Trading error." : e.getMessage());
        }
    }

    private static String viaAi(Context c, String text) throws Exception {
        String raw = Api.generate(Store.key(c), Store.model(c), Api.single(text), PARSER, 0.1f);
        int i = raw.indexOf('{');
        int j = raw.lastIndexOf('}');
        if (i < 0 || j <= i) return help();
        JSONObject r = new JSONObject(raw.substring(i, j + 1));
        String cmd = r.optString("cmd", "none");
        String sym = r.optString("symbol", "").trim();
        if ("status".equals(cmd)) return TradeEngine.status(c);
        if ("scan".equals(cmd)) return TradeEngine.scan(c);
        if ("analyze".equals(cmd) && MarketData.validSymbol(sym)) return TradeEngine.analyze(c, sym);
        if (("buy".equals(cmd) || "sell".equals(cmd)) && MarketData.validSymbol(sym) && r.optInt("qty") > 0) {
            return TradeEngine.manual(c, cmd, r.optInt("qty"), sym);
        }
        return help();
    }

    private static String help() {
        return "Trading commands:\ntrade AAPL - AI analysis\ntrade buy 3 AAPL - propose an order\ntrade scan - watchlist\n"
            + "trade status\ntrade approve 4 / trade reject 4\ntrade stop (kill switch) / trade resume\n"
            + "I only propose. Nothing is traded until you approve.";
    }
}
