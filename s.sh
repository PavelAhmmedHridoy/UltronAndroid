cd src/com/ultron/app/skills/strategy
sed -i 's/private void sellDialog/void sellDialog/; s/private void chooseLayer/void chooseLayer/; s/private void draw()/void draw()/' PlanActivity.java
sed -i '/^        for (String s : PlanConfig.coins(this)) symbolCard(s, true);/d; /^        for (String s : PlanScan.interesting(this)) symbolCard(s, true);/d; /^        for (String s : PlanConfig.stocks(this)) symbolCard(s, false);/d; /^        positionsCard();/d' PlanActivity.java
sed -i '/PlanAutoCard.attach(this, host/i\        PlanHome.holdings(this, host);' PlanActivity.java
sed -i '/PlanAutoCard.attach(this, host/a\        PlanHome.watch(this, host);' PlanActivity.java
sed -i '/String line = s.replace/{N;s/.*/            String line = (PlanHome.held(a, s) ? "BOUGHT  " : "") + s.replace("USDT", "") + "   Short " + PlanHome.word(v.optJSONObject(0).optString("cls")) + "  |  Mid " + PlanHome.word(v.optJSONObject(1).optString("cls")) + "  |  Long " + PlanHome.word(v.optJSONObject(2).optString("cls"));/}' PlanCard.java
sed -i '/double target = PlanConfig.btcTarget(a);/i\        card.addView(Ui.text(a, PlanHome.summary(a), 12.5f, Theme.TEXT2), Ui.lp(-1, -2, 0, Ui.dp(a, 8), 0, 0));' PlanCard.java
cd - >/dev/null
grep -c PlanHome src/com/ultron/app/skills/strategy/PlanActivity.java src/com/ultron/app/skills/strategy/PlanCard.java
bash build.sh