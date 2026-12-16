package com.ultron.app;

import android.content.Context;
import android.content.Intent;

/** Master "Background power" switch. OFF (default): nothing starts by itself while the app is closed. */
final class BgPower {
    private BgPower() {
    }

    static boolean on(Context c) {
        return Store.p(c).getBoolean("bg_power", false);
    }

    static void set(Context c, boolean v) {
        Store.p(c).edit().putBoolean("bg_power", v).apply();
        if (v) {
            AgentService.ensure(c);
            AssistantService.ensure(c);
            WorkerService.ensure(c);
            OrgService.ensure(c);
            MarketService.ensure(c);
            if (EmailConfig.configured(c)) EmailAutoOn.set(c, true); // Ultron ON = reads and replies to new mail
        } else {
            Class<?>[] all = {AssistantService.class, OrgService.class, WorkerService.class, AgentService.class, MarketService.class};
            for (Class<?> k : all) {
                try {
                    c.stopService(new Intent(c, k));
                } catch (Throwable t) {
                    // already stopped
                }
            }
            EmailAutoService.stop(c); // Ultron OFF = no email reading or replying by itself
        }
    }
}
