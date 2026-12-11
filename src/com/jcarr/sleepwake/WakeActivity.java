package com.jcarr.sleepwake;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Brief "awake again" splash after the scheduled wake-up, then closes itself. */
public class WakeActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
                | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        setTurnScreenOn(true);
        setShowWhenLocked(true);

        LinearLayout root = new LinearLayout(this);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(Color.rgb(8, 12, 24));

        TextView text = new TextView(this);
        text.setText("Awake again");
        text.setTextColor(Color.WHITE);
        text.setTextSize(34);
        root.addView(text);

        setContentView(root);

        new Handler(Looper.getMainLooper()).postDelayed(this::finish, 3_500L);
    }
}
