package io.github.shumtugle.meno;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Looper;

/**
 * Where the weather is asked for. The phone tells the place only while
 * the app is on screen; a card painted in the background is told nothing.
 * So the place is learned when the app is open, kept on the phone to two
 * decimal places, and the card asks over the place kept. With none kept
 * there is no weather, and the card says so instead of guessing.
 */
final class Place implements LocationListener {

    /** A place the phone learned this lately is taken as it is; an older one is asked for again. */
    private static final long FRESH = 10 * 60 * 1000L;

    private final Context app;
    private final LocationManager places;

    Place(Context context) {
        app = context.getApplicationContext();
        places = (LocationManager) app.getSystemService(Context.LOCATION_SERVICE);
    }

    static boolean allowed(Context context) {
        return context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
            == PackageManager.PERMISSION_GRANTED;
    }

    /** Whether any place is kept. */
    static boolean known(Context context) {
        return kept(context) != null;
    }

    /** The place to ask the weather for: what the phone will say now, or else the place kept; null with neither. */
    static double[] here(Context context) {
        Location newest = new Place(context).newest();
        if (newest != null) {
            keep(context, newest);
        }
        return kept(context);
    }

    /** The place looked for while the app is on screen: the last one at once, and a fresh one if that is old. */
    void look() {
        rest();
        if (places == null || !allowed(app)) {
            return;
        }
        Location newest = newest();
        if (newest != null) {
            learn(newest);
            if (Math.abs(System.currentTimeMillis() - newest.getTime()) < FRESH) {
                return;
            }
        }
        for (String source : sources()) {
            try {
                if (places.isProviderEnabled(source)) {
                    places.requestLocationUpdates(source, 0L, 0f, this, Looper.getMainLooper());
                }
            } catch (SecurityException | IllegalArgumentException refused) {
                // This source will not say; another may.
            }
        }
    }

    /** No more looking. */
    void rest() {
        if (places != null) {
            places.removeUpdates(this);
        }
    }

    @Override
    public void onLocationChanged(Location now) {
        rest();
        learn(now);
    }

    /* The three below are spelled out for older systems, which call them and have no answer of their own. */

    @Override
    public void onStatusChanged(String source, int status, Bundle extras) {
    }

    @Override
    public void onProviderEnabled(String source) {
    }

    @Override
    public void onProviderDisabled(String source) {
    }

    /** A place kept; when it is a new one, fresh weather is asked for over it. */
    private void learn(Location now) {
        if (keep(app, now)) {
            app.sendBroadcast(new Intent(MenoWidget.REFRESH).setClass(app, MenoWidget.class));
        }
    }

    /** The latest place any source remembers; null when none does or none will say. */
    private Location newest() {
        Location newest = null;
        if (places == null) {
            return null;
        }
        for (String source : sources()) {
            try {
                Location said = places.getLastKnownLocation(source);
                if (said != null && (newest == null || said.getTime() > newest.getTime())) {
                    newest = said;
                }
            } catch (SecurityException | IllegalArgumentException refused) {
                // This source will not say; another may.
            }
        }
        return newest;
    }

    private static String[] sources() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            ? new String[] {LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
                LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER}
            : new String[] {LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER,
                LocationManager.GPS_PROVIDER};
    }

    /** Writes the place down; true when it is not the one already kept. The old weather then counts as stale. */
    private static boolean keep(Context context, Location now) {
        double[] place = {round(now.getLatitude()), round(now.getLongitude())};
        double[] was = kept(context);
        if (was != null && was[0] == place[0] && was[1] == place[1]) {
            return false;
        }
        Keep.of(context).edit()
            .putString(Keep.LATITUDE, Double.toString(place[0]))
            .putString(Keep.LONGITUDE, Double.toString(place[1]))
            .putLong(Keep.SKY_TIME, 0L)
            .apply();
        return true;
    }

    private static double[] kept(Context context) {
        SharedPreferences keep = Keep.of(context);
        String latitude = keep.getString(Keep.LATITUDE, null);
        String longitude = keep.getString(Keep.LONGITUDE, null);
        if (latitude == null || longitude == null) {
            return null;
        }
        try {
            return new double[] {Double.parseDouble(latitude), Double.parseDouble(longitude)};
        } catch (NumberFormatException spoiled) {
            return null;
        }
    }

    /** A coordinate to two places: the weather needs no more, and says no more of the owner. */
    static double round(double coordinate) {
        return Math.round(coordinate * 100.0) / 100.0;
    }
}
