package io.github.shumtugle.meno;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/**
 * The card's door to the home screen. It keeps its old name and address,
 * so the cards already standing on a home screen outlive the change of
 * body. It paints on the system's calls, on its own slow beat, on a
 * change of power, on headphones coming or going, and on a setting
 * changed; and, but for the headphones, each time it may look at the sky.
 */
public final class MenoWidget extends AppWidgetProvider {

    static final String TICK = "io.github.shumtugle.meno.TICK";
    static final String REFRESH = "io.github.shumtugle.meno.REFRESH";
    private static final String EARS_CAME = "android.bluetooth.device.action.ACL_CONNECTED";
    private static final String EARS_WENT = "android.bluetooth.device.action.ACL_DISCONNECTED";

    @Override
    public void onReceive(Context context, Intent intent) {
        super.onReceive(context, intent);
        String action = intent.getAction();
        if (action == null) {
            return;
        }
        boolean ours = TICK.equals(action)
            || REFRESH.equals(action)
            || Intent.ACTION_POWER_CONNECTED.equals(action)
            || Intent.ACTION_POWER_DISCONNECTED.equals(action)
            || Intent.ACTION_BATTERY_LOW.equals(action)
            || Intent.ACTION_BATTERY_OKAY.equals(action);
        if (EARS_CAME.equals(action) || EARS_WENT.equals(action)) {
            Card.paintAll(context);
            Card.soon(context);
            return;
        }
        if (ours) {
            Card.paintAll(context);
        }
        if ((ours || AppWidgetManager.ACTION_APPWIDGET_UPDATE.equals(action))
            && Card.standing(context).length > 0) {
            Sky.look(context, goAsync(), REFRESH.equals(action));
        }
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        Card.paint(context, manager, ids);
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context, AppWidgetManager manager, int id, Bundle options) {
        Card.paint(context, manager, new int[] {id});
    }

    @Override
    public void onDisabled(Context context) {
        Card.still(context);
    }

    /** Every card painted again, from anywhere in the app. */
    static void nudge(Context context) {
        context.sendBroadcast(new Intent(TICK).setClass(context, MenoWidget.class));
    }
}
