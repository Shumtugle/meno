package io.github.shumtugle.meno;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.SharedPreferences;
import android.location.Location;
import android.location.LocationManager;

import org.json.JSONObject;

import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * The weather over the place the phone last knew, or over a fixed point
 * of its own when it knows none. Asked at most once in
 * nine minutes; a tap on the card may ask sooner, but not twice in twenty
 * seconds. What comes back is kept, and the cards are painted from it;
 * and, when the owner wants it, handed on to the watch.
 */
final class Sky {

    private static final String PLACE = "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s";
    private static final String SOURCE = PLACE + "&current=temperature_2m,weather_code";
    private static final double HOME_LATITUDE = 60.17;
    private static final double HOME_LONGITUDE = 24.94;

    private static final long SPACING = 9 * 60 * 1000L;
    private static final long NUDGE = 20 * 1000L;
    private static final int PATIENCE = 8000;

    private Sky() {
    }

    /** The weather looked at in the background; the receiver kept alive until it is done. */
    static void look(Context context, final BroadcastReceiver.PendingResult pending, final boolean asked) {
        final Context app = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    fetch(app, asked);
                } finally {
                    if (pending != null) {
                        pending.finish();
                    }
                }
            }
        }).start();
    }

    private static void fetch(Context context, boolean asked) {
        SharedPreferences keep = Keep.of(context);
        long since = System.currentTimeMillis() - keep.getLong(Keep.SKY_TIME, 0L);
        boolean kindKnown = keep.contains(Keep.SKY_KIND);
        if (since < (asked ? NUDGE : SPACING) && kindKnown) {
            return;
        }
        boolean watch = Wrist.on(context);
        double[] here = here(context);
        HttpURLConnection line = null;
        try {
            line = (HttpURLConnection) new URL(address(here, watch)).openConnection();
            line.setConnectTimeout(PATIENCE);
            line.setReadTimeout(PATIENCE);
            String said;
            try (InputStream in = line.getInputStream()) {
                said = Words.text(in);
            }
            JSONObject whole = new JSONObject(said);
            JSONObject now = whole.getJSONObject("current");
            long warmth = Math.round(now.getDouble("temperature_2m"));
            keep.edit()
                .putString(Keep.SKY_TEXT, warmth + "\u00B0")
                .putInt(Keep.SKY_KIND, kind(now.getInt("weather_code")))
                .putLong(Keep.SKY_TIME, System.currentTimeMillis())
                .remove(Keep.SKY_OLD)
                .apply();
            Card.paintAll(context);
            if (watch) {
                Wrist.tell(context, whole, here[0], here[1], asked);
            }
        } catch (Exception quiet) {
            // No weather this time; the card keeps what it last said.
        } finally {
            if (line != null) {
                line.disconnect();
            }
        }
    }

    /** The place the phone last knew, from whichever source knows it, to two decimal places. */
    private static double[] here(Context context) {
        Location here = null;
        LocationManager places = (LocationManager) context.getSystemService(Context.LOCATION_SERVICE);
        if (places != null) {
            for (String source : new String[] {
                LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER}) {
                try {
                    here = places.getLastKnownLocation(source);
                } catch (SecurityException | IllegalArgumentException refused) {
                    here = null;
                }
                if (here != null) {
                    break;
                }
            }
        }
        double latitude = here == null ? HOME_LATITUDE : here.getLatitude();
        double longitude = here == null ? HOME_LONGITUDE : here.getLongitude();
        return new double[] {round(latitude), round(longitude)};
    }

    /** Where to ask; with more questions when the watch is fed too. */
    private static String address(double[] here, boolean watch) {
        String latitude = String.format(Locale.ROOT, "%.2f", here[0]);
        String longitude = String.format(Locale.ROOT, "%.2f", here[1]);
        return watch
            ? String.format(Locale.ROOT, PLACE, latitude, longitude) + Wrist.MORE
            : String.format(Locale.ROOT, SOURCE, latitude, longitude);
    }

    /** A coordinate to two places: the weather needs no more, and says no more of the owner. */
    private static double round(double coordinate) {
        return Math.round(coordinate * 100.0) / 100.0;
    }

    /** The weather's number for the sky, turned into one of the card's seven kinds. */
    static int kind(int code) {
        if (code == 0) {
            return 0;
        }
        if (code <= 2) {
            return 1;
        }
        if (code == 3) {
            return 2;
        }
        if (code <= 48) {
            return 3;
        }
        if (code <= 67) {
            return 4;
        }
        if (code <= 77) {
            return 5;
        }
        if (code <= 82) {
            return 4;
        }
        if (code <= 86) {
            return 5;
        }
        return 6;
    }
}
