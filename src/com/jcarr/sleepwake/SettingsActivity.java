package com.jcarr.sleepwake;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Picks which apps are force stopped before a Power Nap or a Full Reboot. */
public class SettingsActivity extends Activity {

    private static final int COLUMN_DP = 124;
    private static final int GREY = Color.rgb(160, 170, 192);
    private static final String QUIET_HELP =
            "Nothing shows on screen, and their recent apps cards are cleared too. "
                    + "Needs Network debugging turned on in Developer options.";

    private float d;
    private CheckBox quietBox;
    private TextView quietHelp;
    private boolean connecting;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;
        boolean canReboot = MainActivity.tvRebootAvailable(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 12, 24));
        boolean wide = getResources().getConfiguration().screenWidthDp >= 700;
        int side = dp(wide ? 72 : 16);
        root.setPadding(side, dp(24), side, 0);

        TextView title = text("Apps to close", 28, Color.WHITE);
        root.addView(title);
        TextView help = text("Checked apps are force stopped, so they stay closed until you open them.",
                16, GREY);
        root.addView(help);

        View quietRow = quietRow();
        LinearLayout.LayoutParams quietLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        quietLp.topMargin = dp(12);
        root.addView(quietRow, quietLp);

        LinearLayout header = new LinearLayout(this);
        header.setPadding(dp(12), dp(12), dp(12), dp(6));
        header.addView(text("App", 15, GREY), weight());
        header.addView(columnTitle("Power Nap"));
        if (canReboot) {
            header.addView(columnTitle("Full Reboot"));
        }
        root.addView(header);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, 0, 0, dp(24));
        List<String> pkgs = Apps.closable(this);
        Map<String, String> labels = new HashMap<>();
        for (String pkg : pkgs) {
            labels.put(pkg, Apps.label(this, pkg));
        }
        pkgs.sort((a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
        for (String pkg : pkgs) {
            rows.addView(appRow(pkg, labels.get(pkg), canReboot));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        quietRow.requestFocus();
    }

    private View quietRow() {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(8), dp(12), dp(8));
        row.setFocusable(true);
        row.setClickable(true);
        highlight(row, Color.rgb(20, 26, 42));

        quietBox = new CheckBox(this);
        quietBox.setFocusable(false);
        quietBox.setClickable(false);
        quietBox.setChecked(Apps.quiet(this));
        row.addView(quietBox);

        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(10), 0, 0, 0);
        words.addView(text("Close apps quietly in the background", 19, Color.WHITE));
        quietHelp = text(QUIET_HELP, 15, GREY);
        words.addView(quietHelp);
        row.addView(words, weight());
        row.setOnClickListener(v -> toggleQuiet());
        return row;
    }

    /** Turning it on connects right away, so the one-time approval happens here. */
    private void toggleQuiet() {
        if (connecting) {
            return;
        }
        if (quietBox.isChecked()) {
            quietBox.setChecked(false);
            Apps.setQuiet(this, false);
            quietHelp.setText(QUIET_HELP);
            return;
        }
        connecting = true;
        quietHelp.setText("Connecting... If asked, check \"Always allow from this computer\", then choose Allow.");
        new Thread(() -> {
            boolean ok;
            try (AdbClient adb = AdbClient.connect(getApplicationContext(), true)) {
                ok = adb.shell("echo ready").trim().equals("ready");
            } catch (Exception e) {
                Log.w("PowerNap", "Network debugging: " + e);
                ok = false;
            }
            boolean connected = ok;
            if (connected) {
                Apps.setQuiet(getApplicationContext(), true);
            }
            runOnUiThread(() -> {
                connecting = false;
                quietBox.setChecked(connected);
                quietHelp.setText(connected
                        ? "Connected. Apps will close without anything showing on screen."
                        : "Couldn't connect. Turn on Network debugging in Developer options, then try again.");
            });
        }).start();
    }

    private View appRow(String pkg, String label, boolean canReboot) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(1), dp(12), dp(1));

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        row.addView(icon, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView name = text(label, 18, Color.WHITE);
        name.setPadding(dp(12), 0, dp(8), 0);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        row.addView(name, weight());

        row.addView(cell(pkg, label + ", Power Nap", Apps.NAP));
        if (canReboot) {
            row.addView(cell(pkg, label + ", Full Reboot", Apps.REBOOT));
        }
        return row;
    }

    private View cell(String pkg, String description, String list) {
        FrameLayout cell = new FrameLayout(this);
        cell.setLayoutParams(new LinearLayout.LayoutParams(dp(COLUMN_DP), dp(42)));
        cell.setFocusable(true);
        cell.setClickable(true);
        highlight(cell, Color.TRANSPARENT);

        CheckBox box = new CheckBox(this);
        box.setFocusable(false);
        box.setClickable(false);
        box.setChecked(Apps.isPicked(this, list, pkg));
        box.setContentDescription(description);
        cell.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        cell.setOnClickListener(v -> {
            box.setChecked(!box.isChecked());
            Apps.setPicked(this, list, pkg, box.isChecked());
        });
        return cell;
    }

    /** Same amber outline as the main buttons while a row or box holds focus. */
    private void highlight(View view, int normal) {
        view.setBackground(background(normal, false));
        view.setOnFocusChangeListener((v, focused) -> v.setBackground(background(normal, focused)));
    }

    private GradientDrawable background(int normal, boolean focused) {
        GradientDrawable shape = new GradientDrawable();
        shape.setCornerRadius(dp(8));
        shape.setColor(focused ? Color.rgb(52, 60, 82) : normal);
        if (focused) {
            shape.setStroke(dp(3), Color.rgb(255, 196, 0));
        }
        return shape;
    }

    private TextView columnTitle(String title) {
        TextView view = text(title, 15, GREY);
        view.setGravity(Gravity.CENTER);
        view.setLayoutParams(new LinearLayout.LayoutParams(
                dp(COLUMN_DP), ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private TextView text(String value, int sp, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(sp);
        view.setTextColor(color);
        return view;
    }

    private static LinearLayout.LayoutParams weight() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
    }

    private int dp(int value) {
        return (int) (value * d);
    }
}
