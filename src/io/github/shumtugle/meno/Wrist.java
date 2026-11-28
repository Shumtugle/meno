package io.github.shumtugle.meno;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.content.SharedPreferences;
import android.location.Address;
import android.location.Geocoder;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.DateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * The weather handed on to the watch. Turned on in the settings, every
 * fresh weather the card receives is also told, in a broadcast, to the
 * companion app on this phone that carries weather to a watch. The
 * receiver sits in that app's manifest, and the system hands such a
 * receiver only a broadcast addressed to it by name: so every app that
 * answers to the action is found first and told on its own. That app
 * counts warmth in whole kelvins and takes off 273 before the watch sees
 * it, so the warmth is rounded to whole degrees first and 273 added after:
 * minus six stays minus six on the wrist, and minus 5.6 becomes minus six,
 * not minus five.
 *
 * The same weather is not told twice in half an hour, unless the owner
 * asked for it or it has changed.
 */
final class Wrist {

    static final String ACTION = "nodomain.freeyourgadget.gadgetbridge.ACTION_GENERIC_WEATHER";
    static final String EXTRA = "WeatherJson";

    /** The kelvin offset the receiving side subtracts: whole, not 273.15. */
    private static final int ZERO = 273;
    private static final long QUIET = 30 * 60 * 1000L;
    private static final int HOURS = 24;

    /** Extra things asked of the weather service when the watch is fed. */
    static final String MORE = "&current=temperature_2m,weather_code,relative_humidity_2m,apparent_temperature,"
        + "wind_speed_10m,wind_direction_10m,pressure_msl,cloud_cover"
        + "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset,"
        + "precipitation_probability_max,uv_index_max,wind_speed_10m_max,wind_direction_10m_dominant"
        + "&hourly=temperature_2m,weather_code,relative_humidity_2m,precipitation_probability,"
        + "wind_speed_10m,wind_direction_10m"
        + "&forecast_days=7&forecast_hours=" + HOURS + "&timeformat=unixtime&timezone=auto";

    private Wrist() {
    }

    static boolean on(Context context) {
        return Keep.of(context).getBoolean(Keep.WATCH, false);
    }

    /** The weather told to the watch, unless the watch was just told the same. */
    static void tell(Context context, JSONObject said, double latitude, double longitude, boolean asked) {
        SharedPreferences keep = Keep.of(context);
        try {
            JSONObject now = said.getJSONObject("current");
            long warmth = Math.round(now.getDouble("temperature_2m"));
            int code = now.optInt("weather_code", -1);
            String mark = warmth + "|" + code;
            long since = System.currentTimeMillis() - keep.getLong(Keep.WATCH_TIME, 0L);
            if (!asked && since < QUIET && mark.equals(keep.getString(Keep.WATCH_MARK, ""))) {
                return;
            }

            JSONObject out = build(said, latitude, longitude, place(context, latitude, longitude),
                System.currentTimeMillis() / 1000L);

            int told = send(context, out.toString());

            String clock = DateFormat.getTimeInstance(DateFormat.SHORT, Words.locale(context)).format(new Date());
            keep.edit()
                .putLong(Keep.WATCH_TIME, System.currentTimeMillis())
                .putString(Keep.WATCH_MARK, mark)
                .putString(Keep.WATCH_SAID, clock + " · " + signed(warmth) + "° · "
                    + out.getInt("currentTemp") + " K")
                .apply();
        } catch (Exception quiet) {
            // Nothing sent this time; the next weather will try again.
        }
    }

    /**
     * The weather as it came, in the form the companion app reads. Anything
     * missing from the answer is left out rather than guessed; the
     * receiving side has its own quiet defaults.
     */
    static JSONObject build(JSONObject said, double latitude, double longitude, String place, long nowSeconds)
        throws Exception {
        JSONObject now = said.getJSONObject("current");
        int code = now.optInt("weather_code", -1);
        JSONObject out = new JSONObject();
        out.put("timestamp", (int) nowSeconds);
        out.put("location", place);
        out.put("latitude", latitude);
        out.put("longitude", longitude);
        out.put("isCurrentLocation", 1);
        out.put("currentTemp", kelvin(now.getDouble("temperature_2m")));
        if (now.has("apparent_temperature")) {
            out.put("feelsLikeTemp", kelvin(now.getDouble("apparent_temperature")));
        }
        out.put("currentConditionCode", condition(code));
        out.put("currentCondition", words(code));
        putInt(out, "currentHumidity", now, "relative_humidity_2m");
        putInt(out, "windDirection", now, "wind_direction_10m");
        putInt(out, "cloudCover", now, "cloud_cover");
        putNumber(out, "windSpeed", now, "wind_speed_10m");
        putNumber(out, "pressure", now, "pressure_msl");

        JSONObject daily = said.optJSONObject("daily");
        if (daily != null) {
            JSONArray high = daily.optJSONArray("temperature_2m_max");
            JSONArray low = daily.optJSONArray("temperature_2m_min");
            if (high != null && low != null && high.length() > 0 && low.length() > 0) {
                out.put("todayMaxTemp", kelvin(high.getDouble(0)));
                out.put("todayMinTemp", kelvin(low.getDouble(0)));
            }
            putIntAt(out, "sunRise", daily, "sunrise", 0);
            putIntAt(out, "sunSet", daily, "sunset", 0);
            putIntAt(out, "precipProbability", daily, "precipitation_probability_max", 0);
            putNumberAt(out, "uvIndex", daily, "uv_index_max", 0);
            out.put("forecasts", days(daily));
        }
        JSONObject hourly = said.optJSONObject("hourly");
        if (hourly != null) {
            out.put("hourly", hours(hourly, nowSeconds));
        }

        return out;
    }

    /**
     * The weather sent by name to every app that takes it; how many were
     * found is returned. When none is found, it goes out unaddressed once,
     * for a receiver registered while its app runs.
     */
    private static int send(Context context, String json) {
        List<ResolveInfo> takers = context.getPackageManager().queryBroadcastReceivers(new Intent(ACTION), 0);
        int told = 0;
        if (takers != null) {
            for (ResolveInfo one : takers) {
                if (one.activityInfo == null) {
                    continue;
                }
                context.sendBroadcast(new Intent(ACTION)
                    .setComponent(new ComponentName(one.activityInfo.packageName, one.activityInfo.name))
                    .addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                    .putExtra(EXTRA, json));
                told++;
            }
        }
        if (told == 0) {
            context.sendBroadcast(new Intent(ACTION).putExtra(EXTRA, json));
        }
        return told;
    }

    /** Degrees, rounded to whole ones, as the whole kelvins the receiving side expects. */
    static int kelvin(double celsius) {
        return (int) Math.round(celsius) + ZERO;
    }

    /** A warmth written with a true minus sign, so it cannot be mistaken for a dash. */
    static String signed(long warmth) {
        return warmth < 0 ? "−" + (-warmth) : String.valueOf(warmth);
    }

    /** The days after today, one entry each, as the receiving side wants them. */
    private static JSONArray days(JSONObject daily) throws Exception {
        JSONArray list = new JSONArray();
        JSONArray high = daily.optJSONArray("temperature_2m_max");
        JSONArray low = daily.optJSONArray("temperature_2m_min");
        JSONArray codes = daily.optJSONArray("weather_code");
        if (high == null || low == null) {
            return list;
        }
        for (int i = 1; i < high.length() && i < low.length(); i++) {
            if (high.isNull(i) || low.isNull(i)) {
                break;
            }
            JSONObject day = new JSONObject();
            day.put("maxTemp", kelvin(high.getDouble(i)));
            day.put("minTemp", kelvin(low.getDouble(i)));
            day.put("conditionCode", condition(codes == null ? -1 : codes.optInt(i, -1)));
            putIntAt(day, "sunRise", daily, "sunrise", i);
            putIntAt(day, "sunSet", daily, "sunset", i);
            putIntAt(day, "precipProbability", daily, "precipitation_probability_max", i);
            putIntAt(day, "windDirection", daily, "wind_direction_10m_dominant", i);
            putNumberAt(day, "windSpeed", daily, "wind_speed_10m_max", i);
            putNumberAt(day, "uvIndex", daily, "uv_index_max", i);
            list.put(day);
        }
        return list;
    }

    /** The coming hours, from the present one on. */
    private static JSONArray hours(JSONObject hourly, long nowSeconds) throws Exception {
        JSONArray list = new JSONArray();
        JSONArray times = hourly.optJSONArray("time");
        JSONArray warmth = hourly.optJSONArray("temperature_2m");
        JSONArray codes = hourly.optJSONArray("weather_code");
        if (times == null || warmth == null) {
            return list;
        }
        long hourAgo = nowSeconds - 3600L;
        for (int i = 0; i < times.length() && i < warmth.length() && list.length() < HOURS; i++) {
            long at = times.getLong(i);
            if (at <= hourAgo || warmth.isNull(i)) {
                continue;
            }
            JSONObject hour = new JSONObject();
            hour.put("timestamp", (int) at);
            hour.put("temp", kelvin(warmth.getDouble(i)));
            hour.put("conditionCode", condition(codes == null ? -1 : codes.optInt(i, -1)));
            putIntAt(hour, "humidity", hourly, "relative_humidity_2m", i);
            putIntAt(hour, "precipProbability", hourly, "precipitation_probability", i);
            putIntAt(hour, "windDirection", hourly, "wind_direction_10m", i);
            putNumberAt(hour, "windSpeed", hourly, "wind_speed_10m", i);
            list.put(hour);
        }
        return list;
    }

    /**
     * The weather service's sky number (the international one) as the
     * number the receiving side expects (an older scheme of three digits).
     */
    static int condition(int code) {
        switch (code) {
            case 0: return 800;
            case 1: return 801;
            case 2: return 802;
            case 3: return 804;
            case 45: case 48: return 741;
            case 51: return 300;
            case 53: return 301;
            case 55: return 302;
            case 56: case 57: case 66: case 67: return 511;
            case 61: return 500;
            case 63: return 501;
            case 65: return 502;
            case 71: case 77: return 600;
            case 73: return 601;
            case 75: return 602;
            case 80: return 520;
            case 81: return 521;
            case 82: return 522;
            case 85: return 620;
            case 86: return 622;
            case 95: return 211;
            case 96: case 99: return 202;
            default: return 3200;
        }
    }

    /** A few words for the sky, in English, for watches that show text rather than a picture. */
    static String words(int code) {
        if (code == 0) {
            return "Clear";
        }
        if (code <= 2) {
            return "Partly cloudy";
        }
        if (code == 3) {
            return "Overcast";
        }
        if (code <= 48) {
            return "Fog";
        }
        if (code <= 57) {
            return "Drizzle";
        }
        if (code <= 67) {
            return "Rain";
        }
        if (code <= 77) {
            return "Snow";
        }
        if (code <= 82) {
            return "Showers";
        }
        if (code <= 86) {
            return "Snow showers";
        }
        if (code <= 99) {
            return "Thunderstorm";
        }
        return "";
    }

    /** The name of the place, as the phone's own geocoder knows it; empty when it does not. */
    private static String place(Context context, double latitude, double longitude) {
        try {
            if (!Geocoder.isPresent()) {
                return "";
            }
            @SuppressWarnings("deprecation")
            List<Address> found = new Geocoder(context, Words.locale(context))
                .getFromLocation(latitude, longitude, 1);
            if (found == null || found.isEmpty()) {
                return "";
            }
            Address one = found.get(0);
            String name = one.getLocality();
            if (name == null || name.isEmpty()) {
                name = one.getSubAdminArea();
            }
            return name == null ? "" : name;
        } catch (Exception none) {
            return "";
        }
    }

    private static void putInt(JSONObject out, String key, JSONObject from, String name) throws Exception {
        if (from.has(name) && !from.isNull(name)) {
            out.put(key, (int) Math.round(from.getDouble(name)));
        }
    }

    private static void putNumber(JSONObject out, String key, JSONObject from, String name) throws Exception {
        if (from.has(name) && !from.isNull(name)) {
            out.put(key, from.getDouble(name));
        }
    }

    private static void putIntAt(JSONObject out, String key, JSONObject from, String name, int i) throws Exception {
        JSONArray list = from.optJSONArray(name);
        if (list != null && i < list.length() && !list.isNull(i)) {
            out.put(key, (int) Math.round(list.getDouble(i)));
        }
    }

    private static void putNumberAt(JSONObject out, String key, JSONObject from, String name, int i) throws Exception {
        JSONArray list = from.optJSONArray(name);
        if (list != null && i < list.length() && !list.isNull(i)) {
            out.put(key, list.getDouble(i));
        }
    }
}
