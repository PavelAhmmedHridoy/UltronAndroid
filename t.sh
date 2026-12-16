cd src/com/ultron/app/skills/strategy
sed -i '/Exception last = new Exception("No data");/a\        try { return BybitApi.klines(sym, iv, limit); } catch (Exception e) { last = e; }' PlanData.java
sed -i 's|for (String s : PlanConfig.coins(c)) {|PlanScan.refresh(c);\n        for (String s : PlanScan.all(c)) {|' PlanWatch.java
sed -i '/PlanConfig.put(c, "last_err", err);/i\        try { PlanAuto.step(c); } catch (Throwable t) { PlanLedger.log(c, "ERROR", "", "Auto: " + t.getMessage()); }' PlanWatch.java
sed -i '/l.addAll(extra(c));/a\        JSONArray op = PlanLedger.open(c); for (int i = 0; i < op.length(); i++) { JSONObject q = op.optJSONObject(i); if (q != null \&\& q.optBoolean("crypto") \&\& !l.contains(q.optString("sym"))) l.add(q.optString("sym")); }' PlanScan.java
sed -i '/^        capitalCard();/i\        PlanAutoCard.attach(this, host, new Runnable() { @Override public void run() { draw(); } });' PlanActivity.java
sed -i '/for (String s : PlanConfig.stocks(this)) symbolCard(s, false);/i\        for (String s : PlanScan.interesting(this)) symbolCard(s, true);' PlanActivity.java
cd - >/dev/null
grep -c BybitApi src/com/ultron/app/skills/strategy/PlanData.java; grep -c "PlanScan\|PlanAuto" src/com/ultron/app/skills/strategy/PlanWatch.java src/com/ultron/app/skills/strategy/PlanActivity.java
bash build.sh