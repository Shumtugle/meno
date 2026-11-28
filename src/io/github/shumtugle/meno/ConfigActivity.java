package io.github.shumtugle.meno;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

/**
 * The card's settings: the ground under the glass, the colour of the
 * second hand, the form of the figures, the app each zone opens, and
 * whether the weather goes on to the watch.
 * Every choice is kept at once and the cards painted, so the result is on
 * the home screen before the screen is left.
 */
public final class ConfigActivity extends Activity {

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.config);
        Words.read(this);
        setTitle(Words.t(String.valueOf(getTitle())));
        Words.dress(findViewById(android.R.id.content));
        showWatch();
    }

    @Override
    protected void onResume() {
        super.onResume();
        showWatch();
    }

    /** The watch turned on or off; turned on, the weather is asked for and sent at once. */
    public void onWatch(View button) {
        boolean now = !Wrist.on(this);
        Keep.of(this).edit().putBoolean(Keep.WATCH, now).apply();
        showWatch();
        if (now) {
            sendBroadcast(new Intent(MenoWidget.REFRESH).setClass(this, MenoWidget.class));
            button.postDelayed(new Runnable() {
                @Override
                public void run() {
                    showWatch();
                }
            }, 6000);
        }
    }

    /** The switch says where it stands; the line under it says what the watch was last told. */
    private void showWatch() {
        boolean on = Wrist.on(this);
        ((TextView) findViewById(R.id.watch)).setText(Words.t(getString(on ? R.string.cfg_on : R.string.cfg_off)));
        String said = Keep.of(this).getString(Keep.WATCH_SAID, null);
        TextView last = (TextView) findViewById(R.id.watch_said);
        if (!on) {
            last.setVisibility(View.GONE);
            return;
        }
        last.setVisibility(View.VISIBLE);
        String line = said == null
            ? Words.t(getString(R.string.cfg_watch_none))
            : Words.t(getString(R.string.cfg_watch_last)).replace("%s", said);
        if (said != null && Keep.of(this).getInt(Keep.WATCH_TOLD, 1) == 0) {
            line += "\n" + Words.t(getString(R.string.cfg_watch_nobody));
        }
        last.setText(line);
    }

    public void onBg(View button) {
        Keep.of(this).edit().putInt(Keep.GROUND, number(button)).apply();
        MenoWidget.nudge(this);
    }

    public void onSecond(View button) {
        Keep.of(this).edit().putInt(Keep.SECOND, number(button)).apply();
        MenoWidget.nudge(this);
    }

    public void onFmt(View button) {
        Keep.of(this).edit().putString(Keep.FORMAT, String.valueOf(button.getTag())).apply();
        MenoWidget.nudge(this);
    }

    /** The owner picks an app for a zone; the zone's number rides as the request. */
    public void onZone(View button) {
        Intent apps = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        Intent pick = new Intent(Intent.ACTION_PICK_ACTIVITY).putExtra(Intent.EXTRA_INTENT, apps);
        startActivityForResult(pick, number(button));
    }

    public void onZoneReset(View button) {
        Keep.of(this).edit().remove(Keep.ZONE + button.getTag()).apply();
        MenoWidget.nudge(this);
    }

    public void onDone(View button) {
        MenoWidget.nudge(this);
        finish();
    }

    @Override
    protected void onActivityResult(int zone, int result, Intent data) {
        super.onActivityResult(zone, result, data);
        ComponentName app = result == RESULT_OK && data != null ? data.getComponent() : null;
        if (app == null) {
            return;
        }
        Keep.of(this).edit().putString(Keep.ZONE + zone, app.flattenToString()).apply();
        MenoWidget.nudge(this);
    }

    private static int number(View button) {
        return Integer.parseInt(String.valueOf(button.getTag()));
    }
}
