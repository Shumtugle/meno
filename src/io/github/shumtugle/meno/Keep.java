package io.github.shumtugle.meno;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Where the card keeps what it was told. The keys are the ones the card
 * has always used, so a card set up under the earlier body comes up the
 * same under this one. One key is new: the kind of sky is kept as a
 * number of our own, where it used to be kept as a resource number that
 * a new build is free to shuffle.
 */
final class Keep {

    static final String FILE = "meno";

    /** 10 to 90 for a dimming, 100 to 104 for a gradient; anything else is bare glass. */
    static final String GROUND = "bg";
    /** Which of the seven second hands is worn, 0 to 6. */
    static final String SECOND = "second";
    /** "auto", "24" or "12". */
    static final String FORMAT = "fmt";
    /** "auto", "en", a module's code, or the word for a module brought from a file. */
    static final String LANGUAGE = "lang";
    /** Followed by the zone's number: the app a tap there opens instead of the usual one. */
    static final String ZONE = "zone_";

    static final String SKY_TEXT = "wxt";
    static final String SKY_KIND = "wxk";
    static final String SKY_TIME = "wxts";
    /** The earlier body's kind of sky, a resource number; read never, only swept away. */
    static final String SKY_OLD = "wxi";

    /** The last place the phone told, to two decimal places; without it no weather is asked for. */
    static final String LATITUDE = "latitude";
    static final String LONGITUDE = "longitude";

    /** Whether each fresh weather is handed on to the watch too; off unless turned on. */
    static final String WATCH = "watch";
    /** When the watch was last told, what it was told in short, and a mark to know a repeat by. */
    static final String WATCH_TIME = "watch_time";
    static final String WATCH_SAID = "watch_said";
    static final String WATCH_MARK = "watch_mark";
    /** How many apps took the last weather by name; none means nothing on the phone listens. */
    static final String WATCH_TOLD = "watch_told";

    /** Whether the owner has been asked to let the weather know the place. */
    static final String ASKED_PLACE = "asked_place";
    /** Whether the owner has been asked, once, to let the card hear headphones. */
    static final String ASKED_EARS = "asked_ears";

    private Keep() {
    }

    static SharedPreferences of(Context context) {
        return context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }
}
