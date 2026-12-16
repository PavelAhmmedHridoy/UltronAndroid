package com.ultron.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public abstract class PageActivity extends Activity {
    protected LinearLayout content;

    protected abstract String pageTitle();

    protected abstract String pageSubtitle();

    protected abstract void build(LinearLayout content);

    protected int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout bar = new LinearLayout(this);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), dp(12), dp(16), dp(12));

        IconView back = new IconView(this);
        back.setType(IconView.BACK);
        back.setColor(Theme.TEXT);
        back.setBackgroundResource(R.drawable.icon_btn);
        back.setPadding(dp(11), dp(11), dp(11), dp(11));
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        bar.addView(back, Ui.lp(dp(44), dp(44)));

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.addView(Ui.title(this, pageTitle(), 20, Theme.TEXT));
        TextView sub = Ui.text(this, pageSubtitle(), 12.5f, Theme.MUTED);
        col.addView(sub, Ui.lp(-2, -2, 0, dp(1), 0, 0));
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, -2, 1f);
        cp.setMargins(dp(12), 0, 0, 0);
        bar.addView(col, cp);
        root.addView(bar, new LinearLayout.LayoutParams(-1, -2));

        View div = new View(this);
        div.setBackgroundColor(0xFF1A1F36);
        root.addView(div, Ui.lp(-1, dp(1)));

        ScrollView sv = new ScrollView(this);
        sv.setOverScrollMode(View.OVER_SCROLL_NEVER);
        sv.setVerticalScrollBarEnabled(false);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(16), dp(16), dp(16), dp(28));
        sv.addView(content, new FrameLayout.LayoutParams(-1, -2));
        root.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
        build(content);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.hold_back, R.anim.slide_out_right);
    }

    protected void openPage(Class<?> target) {
        startActivity(new android.content.Intent(this, target));
        overridePendingTransition(R.anim.slide_in_right, R.anim.hold_left);
    }
}
