package com.ultron.app;

// Same package as Home, Chat, Dashboard, Settings, Splash -> no import lines needed for them.

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.TextView;

public class MainActivity extends Activity {
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_main);

        try {
            ((TextView) findViewById(R.id.ver)).setText(
                "V " + getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
        } catch (Exception e) { }

        View orb = findViewById(R.id.orb);
        orb.setScaleX(0.6f);
        orb.setScaleY(0.6f);
        orb.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(800)
            .setInterpolator(new OvershootInterpolator(1.1f)).start();

        View word = findViewById(R.id.word);
        word.setTranslationY(Ui.dp(this, 14));
        word.animate().alpha(1f).translationY(0f).setStartDelay(450).setDuration(600)
            .setInterpolator(new DecelerateInterpolator()).start();

        findViewById(R.id.tag).animate().alpha(1f).setStartDelay(850).setDuration(600).start();

        // Loading screen only: after a short delay go to Ultron's room (Home).
        handler.postDelayed(new Runnable() {
            @Override public void run() {
                startActivity(new Intent(MainActivity.this, HomeActivity.class));
                overridePendingTransition(R.anim.fade_in, R.anim.fade_out);
                finish();
            }
        }, 2200);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
