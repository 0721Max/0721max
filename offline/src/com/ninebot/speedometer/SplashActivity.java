package com.ninebot.speedometer;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;

/** 启动页：显示 1 秒后再进入主界面 */
public class SplashActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(R.style.Theme_Splash);
        super.onCreate(savedInstanceState);
        UiFullscreen.enter(this);
        setContentView(R.layout.activity_splash);

        View root = findViewById(R.id.splash_root);
        if (root != null) {
            root.setAlpha(0f);
            root.animate().alpha(1f).setDuration(300).start();
        }

        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                startActivity(new Intent(SplashActivity.this, MainActivity.class));
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            }
        }, 1000);
    }
}
