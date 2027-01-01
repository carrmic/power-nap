package com.jcarr.sleepwake;

import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Picks which apps are force stopped before a Power Nap or a Full Reboot.
 * The highlight moves over names and checkboxes separately, and OK does nothing
 * on a name, so a checkbox can't be changed by a stray press.
 */
public class SettingsActivity extends Activity {

    private static final int GREY = Color.rgb(160, 170, 192);
    private static final String QUIET_HELP =
            "Nothing shows on screen, and their recent apps cards are cleared too. "
                    + "Needs Network debugging turned on in Developer options.";

    private float d;
    private int columnDp;
    private CheckBox quietBox;
    private TextView quietHelp;
    private boolean connecting;
    private final List<View> protectedRows = new ArrayList<>();
    private final List<View> protectedNames = new ArrayList<>();
    private final List<View> protectedCells = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        d = getResources().getDisplayMetrics().density;

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(8, 12, 24));
        boolean wide = getResources().getConfiguration().screenWidthDp >= 700;
        int side = dp(wide ? 72 : 16);
        columnDp = wide ? 124 : 72; // Leaves room for app names on a phone.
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
        header.addView(columnTitle("Full Reboot"));
        root.addView(header);

        LinearLayout rows = new LinearLayout(this);
        rows.setOrientation(LinearLayout.VERTICAL);
        rows.setPadding(0, 0, 0, dp(24));
        List<String> pkgs = Apps.closable(this);
        Map<String, String> reasons = Apps.protectedApps(this);
        Map<String, String> labels = new HashMap<>();
        for (String pkg : pkgs) {
            labels.put(pkg, Apps.label(this, pkg));
        }
        for (String pkg : reasons.keySet()) {
            labels.put(pkg, Apps.label(this, pkg));
        }
        pkgs.sort((a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
        View above = quietRow;
        for (String pkg : pkgs) {
            rows.addView(appRow(pkg, labels.get(pkg), null));
        }
        if (!pkgs.isEmpty()) {
            joinSections(above, rows.getChildAt(0));
            above = rows.getChildAt(rows.getChildCount() - 1);
        }
        if (!reasons.isEmpty()) {
            TextView protectedTitle = text("Protected apps", 22, Color.WHITE);
            protectedTitle.setPadding(dp(12), dp(24), dp(12), 0);
            rows.addView(protectedTitle);
            TextView why = text("Force stopping these can turn off their accessibility helper, "
                    + "VPN or keyboard until you turn it back on.", 15, GREY);
            why.setPadding(dp(12), dp(2), dp(12), dp(8));
            rows.addView(why);
            View overrideRow = overrideRow();
            rows.addView(overrideRow);
            joinSections(above, overrideRow);
            List<String> guarded = new ArrayList<>(reasons.keySet());
            guarded.sort((a, b) -> labels.get(a).compareToIgnoreCase(labels.get(b)));
            for (String pkg : guarded) {
                View row = appRow(pkg, labels.get(pkg), reasons.get(pkg));
                protectedRows.add(row);
                rows.addView(row);
            }
            joinSections(overrideRow, protectedRows.get(0));
            enableProtected(Apps.override(this));
        }
        ScrollView scroll = new ScrollView(this);
        scroll.addView(rows);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));

        setContentView(root);
        ((ViewGroup) quietRow).getChildAt(0).requestFocus();
    }

    private View quietRow() {
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        words.setPadding(dp(12), dp(8), dp(12), dp(8));
        words.addView(text("Close apps quietly in the background", 19, Color.WHITE));
        quietHelp = text(QUIET_HELP, 15, GREY);
        words.addView(quietHelp);

        quietBox = checkBox("Close apps quietly in the background", Apps.quiet(this));
        return optionRow(words, quietBox, this::toggleQuiet);
    }

    private View overrideRow() {
        TextView words = text("Allow closing these apps (not recommended)", 18, Color.WHITE);
        words.setPadding(dp(12), dp(9), dp(12), dp(9));
        CheckBox box = checkBox("Allow closing these apps", Apps.override(this));
        return optionRow(words, box, () -> {
            box.setChecked(!box.isChecked());
            Apps.setOverride(this, box.isChecked());
            for (View cell : protectedCells) {
                ((CheckBox) ((FrameLayout) cell).getChildAt(0)).setChecked(false);
            }
            enableProtected(box.isChecked());
        });
    }

    private View optionRow(View words, CheckBox box, Runnable onPress) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, dp(12), 0);
        row.setBackground(background(Color.rgb(20, 26, 42), false));
        words.setFocusable(true);
        words.setId(View.generateViewId());
        highlight(words, Color.TRANSPARENT);
        row.addView(words, weight());
        row.addView(cell(box, onPress));
        return row;
    }

    /** Moving up or down into another section always lands on its name, never on a checkbox. */
    private static void joinSections(View upperRow, View lowerRow) {
        ViewGroup upper = (ViewGroup) upperRow;
        ViewGroup lower = (ViewGroup) lowerRow;
        for (int i = 0; i < upper.getChildCount(); i++) {
            upper.getChildAt(i).setNextFocusDownId(lower.getChildAt(0).getId());
        }
        for (int i = 0; i < lower.getChildCount(); i++) {
            lower.getChildAt(i).setNextFocusUpId(upper.getChildAt(0).getId());
        }
    }

    /** Dim and locked unless the override is on. The names can still be scrolled through. */
    private void enableProtected(boolean on) {
        for (View row : protectedRows) {
            row.setAlpha(on ? 1f : 0.4f);
        }
        for (View name : protectedNames) {
            // Otherwise RIGHT would jump to an unlocked checkbox in another row.
            name.setNextFocusRightId(on ? View.NO_ID : name.getId());
        }
        for (View cell : protectedCells) {
            cell.setFocusable(on);
            cell.setClickable(on);
            cell.setEnabled(on);
        }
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

    /** The reason is given only for protected apps. */
    private View appRow(String pkg, String label, String reason) {
        LinearLayout row = new LinearLayout(this);
        row.setPadding(0, dp(1), dp(12), dp(1));

        LinearLayout app = new LinearLayout(this);
        app.setGravity(Gravity.CENTER_VERTICAL);
        app.setPadding(dp(12), 0, dp(8), 0);
        app.setFocusable(true);
        app.setId(View.generateViewId());
        highlight(app, Color.TRANSPARENT);
        row.addView(app, new LinearLayout.LayoutParams(0, dp(42), 1));

        ImageView icon = new ImageView(this);
        try {
            icon.setImageDrawable(getPackageManager().getApplicationIcon(pkg));
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        app.addView(icon, new LinearLayout.LayoutParams(dp(30), dp(30)));

        TextView name = text(label, 18, Color.WHITE);
        if (reason != null) {
            SpannableString words = new SpannableString(label + "  \u00b7  " + reason);
            words.setSpan(new ForegroundColorSpan(GREY), label.length(), words.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            name.setText(words);
        }
        name.setPadding(dp(12), 0, 0, 0);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        app.addView(name, weight());

        View nap = appCell(pkg, label + ", Power Nap", Apps.NAP, reason != null);
        View reboot = appCell(pkg, label + ", Full Reboot", Apps.REBOOT, reason != null);
        row.addView(nap);
        row.addView(reboot);
        if (reason != null) {
            protectedNames.add(app);
            protectedCells.add(nap);
            protectedCells.add(reboot);
        }
        return row;
    }

    private View appCell(String pkg, String description, String list, boolean guarded) {
        CheckBox box = checkBox(description,
                Apps.isPicked(this, list, pkg) && (!guarded || Apps.override(this)));
        return cell(box, () -> {
            box.setChecked(!box.isChecked());
            if (guarded) {
                Apps.setProtectedPicked(this, list, pkg, box.isChecked());
            } else {
                Apps.setPicked(this, list, pkg, box.isChecked());
            }
        });
    }

    private CheckBox checkBox(String description, boolean checked) {
        CheckBox box = new CheckBox(this);
        box.setFocusable(false);
        box.setClickable(false);
        box.setChecked(checked);
        box.setContentDescription(description);
        return box;
    }

    /** One checkbox, with room around it for the highlight. */
    private View cell(CheckBox box, Runnable onPress) {
        FrameLayout cell = new FrameLayout(this);
        cell.setLayoutParams(new LinearLayout.LayoutParams(dp(columnDp), dp(42)));
        cell.setFocusable(true);
        cell.setClickable(true);
        highlight(cell, Color.TRANSPARENT);
        cell.addView(box, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
        cell.setOnClickListener(v -> onPress.run());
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
                dp(columnDp), ViewGroup.LayoutParams.WRAP_CONTENT));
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
