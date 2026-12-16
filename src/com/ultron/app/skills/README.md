# skills/
Special abilities of Ultron. Each skill is one folder. Every class stays in package `com.ultron.app`
(folders only organise files). A skill has its own screen, config and background work, and hooks into
the app in as few places as possible.

- `trading/`  broker orders, paper simulator, risk limits, AI proposals, owner approval
- `market/`   market watch service, outlook, alerts, guarded auto-trade
- `strategy/` owner capital plan (50/50, 20/35/45, 3 layers, BTC $161k hold rule, decision engine, honest ledger). Advises only; places no orders.
