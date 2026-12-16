package com.ultron.app;

/**
 * Child component: replaces fixed sleeps. After an action it polls the screen and returns as soon as the
 * screen has changed and then stopped changing, so fast pages cost almost nothing and slow pages still get
 * the time they need.
 */
final class ScreenSettle {
    private ScreenSettle() {
    }

    /**
     * @param before   the screen text taken just before the action
     * @param minMs    always wait at least this long
     * @param noChange give up early if the screen has not changed at all after this long
     * @param maxMs    never wait longer than this
     */
    static void after(UltronAccessibilityService svc, String before, long minMs, long noChange, long maxMs,
                      AgentLoop.Host host) throws InterruptedException {
        long start = System.currentTimeMillis();
        Thread.sleep(minMs);
        String prev = null;
        boolean changed = false;
        while (true) {
            if (host.halted()) throw new InterruptedException("stopped");
            long t = System.currentTimeMillis() - start;
            if (t >= maxMs) return;
            String now = svc.snapshot();
            if (!now.equals(before)) changed = true;
            if (changed && now.equals(prev)) return;
            if (!changed && t >= noChange) return;
            prev = now;
            Thread.sleep(250);
        }
    }
}
