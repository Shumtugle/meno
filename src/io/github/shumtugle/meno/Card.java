package io.github.shumtugle.meno;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.AlarmClock;
import android.provider.Settings;
import android.util.ArrayMap;
import android.util.SizeF;
import android.util.TypedValue;
import android.view.View;
import android.widget.RemoteViews;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.Map;

/**
 * The card as the home screen shows it. Time is not ours to move: the
 * system turns the hands and the figures itself, so the card is painted
 * only when something it says has changed — the date, the charge, the
 * sky, a setting — and on a slow beat besides, every ten minutes.
 *
 * Headphones near get a circle of their own beside the charge's, and
 * lose it when they go.
 *
 * Seven dials stand in one place, alike but for the colour of the second
 * hand; the one chosen is shown, the rest are gone. Every tap on the card
 * leads somewhere usual unless the owner gave that zone an app of their
 * own. While no place is known the weather is a dash, and a tap on it asks
 * for the place.
 */
final class Card {

    /** The seven dials, in the order of the second hands' colours. */
    private static final int[] DIALS = {
        R.id.analog, R.id.clock_1, R.id.clock_2, R.id.clock_3, R.id.clock_4, R.id.clock_5, R.id.clock_6
    };

    /** The kinds of sky, in the order the weather gives them numbers. */
    static final int[] SKIES = {
        R.drawable.ic_wx_sun, R.drawable.ic_wx_pcloud, R.drawable.ic_wx_cloud, R.drawable.ic_wx_fog,
        R.drawable.ic_wx_rain, R.drawable.ic_wx_snow, R.drawable.ic_wx_storm
    };

    /** The grounds by the number kept for them. */
    private static final int[] GROUND_KEYS = {10, 20, 40, 60, 80, 90, 100, 101, 102, 103, 104};
    private static final int[] GROUNDS = {
        R.drawable.bg_10, R.drawable.bg_20, R.drawable.bg_40, R.drawable.bg_60, R.drawable.bg_80,
        R.drawable.bg_90, R.drawable.bg_gt, R.drawable.bg_gb, R.drawable.bg_gl, R.drawable.bg_gr,
        R.drawable.bg_gd
    };

    static final long BEAT = 10 * 60 * 1000L;
    static final long SOON = 30 * 1000L;

    /** The card's own canvas, in dp, and the bounds of the one multiplier that brings it to a box. */
    static final float CANVAS_W = 360f;
    static final float CANVAS_H = 160f;
    private static final float LEAST = 0.5f;
    private static final float MOST = 1.6f;
    /** The least the row under the hour is drawn at against the card, before the sky's drawing steps out. */
    private static final float ROW_LEAST = 0.6f;

    private static final int CALL_ALARMS = 0;
    private static final int CALL_CALENDAR = 1;
    private static final int CALL_BATTERY = 2;
    private static final int CALL_WEATHER = 3;
    private static final int CALL_BEAT = 7;
    private static final int CALL_SOON = 8;
    private static final int CALL_EARS = 4;
    private static final int CALL_ZONE = 16;
    private static final int CALL_REFRESH = 99;
    private static final int CALL_PLACE = 98;

    /** Said in place of the warmth while no place is known. */
    private static final String NOWHERE = "\u2014";

    private Card() {
    }

    /** The cards now standing on any home screen. */
    static int[] standing(Context context) {
        return AppWidgetManager.getInstance(context)
            .getAppWidgetIds(new ComponentName(context, MenoWidget.class));
    }

    /** Every card painted afresh. */
    static void paintAll(Context context) {
        int[] ids = standing(context);
        if (ids.length > 0) {
            paint(context, AppWidgetManager.getInstance(context), ids);
        }
    }

    /** The cards given painted from what is kept, each to its own size, and the next beat set. */
    static void paint(Context context, AppWidgetManager manager, int[] ids) {
        Words.read(context);
        int ears = Ears.level(context);
        for (int id : ids) {
            manager.updateAppWidget(id, dressed(context, manager.getAppWidgetOptions(id), ears));
        }
        beat(context);
    }

    /**
     * A card for the sizes the home screen says it may show it at. Newer
     * systems name every size and pick the card that fits themselves; older
     * ones give a narrowest width and a tallest height, the upright screen's
     * box. With nothing said, the card is drawn at its own canvas.
     */
    private static RemoteViews dressed(Context context, Bundle options, int ears) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && options != null) {
            ArrayList<SizeF> sizes = options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES);
            if (sizes != null && !sizes.isEmpty()) {
                Map<SizeF, RemoteViews> cards = new ArrayMap<>();
                for (SizeF size : sizes) {
                    if (size != null && cards.size() < 16 && !cards.containsKey(size)) {
                        cards.put(size, card(context, size.getWidth(), size.getHeight(), ears));
                    }
                }
                if (!cards.isEmpty()) {
                    return new RemoteViews(cards);
                }
            }
        }
        float wide = options == null ? 0f : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH);
        float tall = options == null ? 0f : options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
        if (wide <= 0f || tall <= 0f) {
            wide = CANVAS_W;
            tall = CANVAS_H;
        }
        return card(context, wide, tall, ears);
    }

    /** One card, drawn for a box of the size given, in dp; the headphones' charge, -1 when none are near. */
    private static RemoteViews card(Context context, float wide, float tall, int ears) {
        SharedPreferences keep = Keep.of(context);
        RemoteViews card = new RemoteViews(context.getPackageName(), R.layout.widget_main);

        card.setTextViewText(R.id.date,
            new SimpleDateFormat("EEE, d MMMM", Words.locale(context)).format(new Date()));
        card.setInt(R.id.root, "setBackgroundResource", ground(keep.getInt(Keep.GROUND, -1)));
        format(card, keep.getString(Keep.FORMAT, "auto"));

        int second = keep.getInt(Keep.SECOND, 0);
        if (second < 0 || second >= DIALS.length) {
            second = 0;
        }
        for (int i = 0; i < DIALS.length; i++) {
            card.setViewVisibility(DIALS[i], i == second ? View.VISIBLE : View.GONE);
        }

        PendingIntent alarms = open(context, CALL_ALARMS, new Intent(AlarmClock.ACTION_SHOW_ALARMS));
        for (int dial : DIALS) {
            card.setOnClickPendingIntent(dial, alarms);
        }
        card.setOnClickPendingIntent(R.id.time, alarms);
        card.setOnClickPendingIntent(R.id.date, open(context, CALL_CALENDAR,
            Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR)));
        card.setOnClickPendingIntent(R.id.battery, open(context, CALL_BATTERY,
            new Intent(Intent.ACTION_POWER_USAGE_SUMMARY)));
        card.setOnClickPendingIntent(R.id.weather_pill, open(context, CALL_WEATHER,
            new Intent(Intent.ACTION_WEB_SEARCH).putExtra("query", "weather")));

        int charge = charge(context);
        if (charge >= 0) {
            card.setTextViewText(R.id.battery, charge + "%");
        }
        if (ears >= 0) {
            card.setTextViewText(R.id.ears, ears + "%");
            card.setViewVisibility(R.id.ears, View.VISIBLE);
            card.setOnClickPendingIntent(R.id.ears, open(context, CALL_EARS,
                new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
        } else {
            card.setViewVisibility(R.id.ears, View.GONE);
        }

        zone(context, card, keep, 0, DIALS);
        zone(context, card, keep, 1, R.id.time);
        zone(context, card, keep, 2, R.id.date);
        zone(context, card, keep, 3, R.id.battery);
        zone(context, card, keep, 4, R.id.weather_pill);

        boolean placed = Place.known(context);
        String sky = placed ? keep.getString(Keep.SKY_TEXT, null) : NOWHERE;
        if (sky != null) {
            card.setTextViewText(R.id.weather, sky);
        }
        scale(context, card, wide, tall, sky, ears);
        if (!placed) {
            PendingIntent ask = open(context, CALL_PLACE,
                new Intent(context, AboutActivity.class).putExtra(AboutActivity.ASK_PLACE, true)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            card.setViewVisibility(R.id.weather_icon, View.GONE);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                card.setViewLayoutMargin(R.id.weather, RemoteViews.MARGIN_LEFT, 0f, TypedValue.COMPLEX_UNIT_DIP);
            }
            card.setOnClickPendingIntent(R.id.weather_pill, ask);
            card.setOnClickPendingIntent(R.id.refresh, ask);
            return card;
        }
        int kind = keep.getInt(Keep.SKY_KIND, -1);
        if (kind >= 0 && kind < SKIES.length) {
            card.setImageViewResource(R.id.weather_icon, SKIES[kind]);
        }

        card.setOnClickPendingIntent(R.id.refresh, PendingIntent.getBroadcast(context, CALL_REFRESH,
            new Intent(MenoWidget.REFRESH).setClass(context, MenoWidget.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        return card;
    }

    /**
     * The card's measures brought to its box. The card has a canvas of its
     * own, 360 by 160 dp, and every measure in it — the words, the margins,
     * the windows — is multiplied by one number, the box's size over the
     * canvas's by the tighter side, so the card keeps its proportions in any
     * box. Words are sized in dp, so the system's font size does not swell
     * them past their windows.
     *
     * The dial is never made smaller for the others' sake. The row under the
     * hour lives in what the dial leaves: its width is known from the box,
     * the words in it are measured, and when the pill and the circles would
     * not fit side by side the whole row is drawn smaller together — the
     * circles, the pill, the sky's drawing and the words alike. Only where
     * even the smallest row would not fit does the sky's drawing step out,
     * and the warmth stays.
     *
     * The margins and the windows' sizes can be set from outside only on
     * newer systems; older ones keep them as laid out and scale the words
     * and the paddings alone.
     */
    private static void scale(Context context, RemoteViews card, float wide, float tall, String sky, int ears) {
        float k = Math.max(LEAST, Math.min(MOST, Math.min(wide / CANVAS_W, tall / CANVAS_H)));
        float px = context.getResources().getDisplayMetrics().density * k;
        int pad = Math.round(10f * px);
        card.setViewPadding(R.id.body, pad, pad, pad, pad);
        card.setViewPadding(R.id.window, Math.round(14f * px), Math.round(6f * px),
            Math.round(14f * px), Math.round(6f * px));
        card.setTextViewTextSize(R.id.time, TypedValue.COMPLEX_UNIT_DIP, 38f * k);
        card.setTextViewTextSize(R.id.date, TypedValue.COMPLEX_UNIT_DIP, 16f * k);

        /* The row, in dp: what it wants at the card's own size, and what it has. */
        float ring = 46f * k;
        float gap = 8f * k;
        float icon = 26f * k;
        float iconGap = 7f * k;
        float skyFont = 16f * k;
        float ringFont = 15f * k;
        int rings = ears >= 0 ? 2 : 1;
        float column = (wide - 28f * k) * 1.1f / 2.1f;
        float words = measure(sky == null ? "\u2026" : sky, skyFont) * 1.08f;
        float ends = ring * 0.6f;
        float want = ends + icon + iconGap + words + rings * (gap + ring);
        float row = want > column ? Math.max(ROW_LEAST, column / want) : 1f;
        boolean iconFits = want * row <= column;
        ring *= row;
        gap *= row;
        icon *= row;
        iconGap *= row;
        skyFont *= row;
        ringFont = fit("100%", ring * 0.74f, ringFont * row);

        card.setTextViewTextSize(R.id.weather, TypedValue.COMPLEX_UNIT_DIP, skyFont);
        card.setTextViewTextSize(R.id.battery, TypedValue.COMPLEX_UNIT_DIP, ringFont);
        card.setTextViewTextSize(R.id.ears, TypedValue.COMPLEX_UNIT_DIP, ringFont);
        card.setViewVisibility(R.id.weather_icon, iconFits ? View.VISIBLE : View.GONE);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            return;
        }
        int dp = TypedValue.COMPLEX_UNIT_DIP;
        card.setViewLayoutMargin(R.id.column, RemoteViews.MARGIN_LEFT, 8f * k, dp);
        card.setViewLayoutMargin(R.id.row, RemoteViews.MARGIN_TOP, 10f * k, dp);
        card.setViewLayoutHeight(R.id.weather_pill, ring, dp);
        for (int circle : new int[] {R.id.ears, R.id.battery}) {
            card.setViewLayoutWidth(circle, ring, dp);
            card.setViewLayoutHeight(circle, ring, dp);
            card.setViewLayoutMargin(circle, RemoteViews.MARGIN_LEFT, gap, dp);
        }
        card.setViewLayoutWidth(R.id.refresh, 24f * k * row, dp);
        card.setViewLayoutWidth(R.id.weather_icon, icon, dp);
        card.setViewLayoutHeight(R.id.weather_icon, icon, dp);
        card.setViewLayoutMargin(R.id.weather, RemoteViews.MARGIN_LEFT, iconFits ? iconGap : 0f, dp);
    }

    /** How wide a text is in the card's plain face, in the units of its size. */
    private static float measure(String text, float size) {
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setTypeface(Typeface.DEFAULT);
        paint.setTextSize(size);
        return paint.measureText(text);
    }

    /** A size for the text no larger than asked, and small enough to fit the width. */
    private static float fit(String text, float width, float size) {
        float measured = measure(text, size);
        return measured > width && measured > 0f ? size * width / measured : size;
    }

    /** The next slow beat, ten minutes on; it wakes the phone gently, even when idle. */
    private static void beat(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm != null) {
            alarm.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + BEAT, beatCall(context));
        }
    }

    /**
     * One more look in a little while, beside the slow beat: headphones
     * that have just come tell their charge only after a few moments.
     */
    static void soon(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm != null) {
            alarm.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + SOON,
                PendingIntent.getBroadcast(context, CALL_SOON,
                    new Intent(MenoWidget.TICK).setClass(context, MenoWidget.class),
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        }
    }

    /** The beat taken back: no card is left to paint. */
    static void still(Context context) {
        AlarmManager alarm = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarm != null) {
            alarm.cancel(beatCall(context));
        }
    }

    private static PendingIntent beatCall(Context context) {
        return PendingIntent.getBroadcast(context, CALL_BEAT,
            new Intent(MenoWidget.TICK).setClass(context, MenoWidget.class),
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static int ground(int kept) {
        for (int i = 0; i < GROUND_KEYS.length; i++) {
            if (GROUND_KEYS[i] == kept) {
                return GROUNDS[i];
            }
        }
        return R.drawable.card_bg;
    }

    /** The figures in 24 hours, in 12, or as the phone says when left to "auto". */
    private static void format(RemoteViews card, String kept) {
        String form = "24".equals(kept) ? "HH:mm" : "12".equals(kept) ? "h:mm a" : null;
        if (form != null) {
            card.setCharSequence(R.id.time, "setFormat12Hour", form);
            card.setCharSequence(R.id.time, "setFormat24Hour", form);
        }
    }

    /** The charge in hundredths, read from the phone without asking anything of it; -1 when it will not say. */
    private static int charge(Context context) {
        BatteryManager battery = (BatteryManager) context.getSystemService(Context.BATTERY_SERVICE);
        int level = battery == null ? -1 : battery.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        return level >= 0 && level <= 100 ? level : -1;
    }

    /** An app the owner gave a zone, laid over the usual tap on each of the zone's views. */
    private static void zone(Context context, RemoteViews card, SharedPreferences keep, int number, int... views) {
        String kept = keep.getString(Keep.ZONE + number, null);
        ComponentName app = kept == null ? null : ComponentName.unflattenFromString(kept);
        if (app == null) {
            return;
        }
        PendingIntent call = open(context, CALL_ZONE + number,
            new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setComponent(app));
        for (int view : views) {
            card.setOnClickPendingIntent(view, call);
        }
    }

    private static PendingIntent open(Context context, int call, Intent intent) {
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return PendingIntent.getActivity(context, call, intent,
            PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }
}
