package io.github.shumtugle.meno;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The app's one screen of its own: what the card is, the way to its
 * settings, and the languages — the ones that come inside, one brought
 * from a file, and the English template to make one from. On the first
 * visit it asks, once, whether the weather may know the place and
 * whether the card may hear headphones.
 */
public final class AboutActivity extends Activity {

    private static final int BRING = 1;
    private static final int GIVE = 2;
    private static final int PLACE = 3;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(R.layout.about);
        Words.read(this);
        Words.dress(findViewById(android.R.id.content));
        TextView version = (TextView) findViewById(R.id.ver);
        try {
            version.setText(getPackageManager().getPackageInfo(getPackageName(), 0).versionName);
        } catch (PackageManager.NameNotFoundException never) {
            version.setText("");
        }
        askPlace();
    }

    public void openSettings(View button) {
        startActivity(new Intent(this, ConfigActivity.class));
    }

    public void onLang(View button) {
        choose(String.valueOf(button.getTag()));
    }

    public void onFile(View button) {
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/*");
        startActivityForResult(open, BRING);
    }

    public void onTemplate(View button) {
        Intent save = new Intent(Intent.ACTION_CREATE_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TITLE, "meno-language.txt");
        startActivityForResult(save, GIVE);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        Uri where = result == RESULT_OK && data != null ? data.getData() : null;
        if (where == null) {
            return;
        }
        if (request == BRING && bring(where)) {
            Words.forget();
            choose(Words.BROUGHT);
        } else if (request == GIVE) {
            give(where);
        }
    }

    @Override
    public void onRequestPermissionsResult(int request, String[] asked, int[] answers) {
        super.onRequestPermissionsResult(request, asked, answers);
        boolean granted = false;
        for (int answer : answers) {
            granted |= answer == PackageManager.PERMISSION_GRANTED;
        }
        if (request == PLACE && granted) {
            sendBroadcast(new Intent(MenoWidget.REFRESH).setClass(this, MenoWidget.class));
        }
    }

    /** A language kept, the cards told, and this screen built again in it. */
    private void choose(String language) {
        Keep.of(this).edit().putString(Keep.LANGUAGE, language).apply();
        MenoWidget.nudge(this);
        startActivity(new Intent(this, AboutActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    /** A module brought in from a file; only a file with at least one phrase in it is taken. */
    private boolean bring(Uri where) {
        try (InputStream in = getContentResolver().openInputStream(where)) {
            if (in == null) {
                return false;
            }
            String text = Words.text(in);
            Map<String, String> phrases = new HashMap<>();
            Words.parse(text, phrases);
            if (phrases.isEmpty()) {
                return false;
            }
            try (OutputStream out = new FileOutputStream(new File(getFilesDir(), Words.BROUGHT_FILE))) {
                out.write(text.getBytes(StandardCharsets.UTF_8));
            }
            return true;
        } catch (IOException | SecurityException gone) {
            return false;
        }
    }

    /** The English template written where the owner chose. */
    private void give(Uri where) {
        try (InputStream in = getAssets().open(Words.TEMPLATE);
             OutputStream out = getContentResolver().openOutputStream(where)) {
            if (out != null) {
                out.write(Words.text(in).getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException | SecurityException gone) {
            // Nothing written; the owner may try again.
        }
    }

    /**
     * The card's questions, each asked once and never pressed: whether the
     * weather may know the place, and whether the card may hear headphones.
     */
    private void askPlace() {
        java.util.List<String> asks = new java.util.ArrayList<>();
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED
            && !Keep.of(this).getBoolean(Keep.ASKED_PLACE, false)) {
            Keep.of(this).edit().putBoolean(Keep.ASKED_PLACE, true).apply();
            asks.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!Ears.allowed(this) && !Keep.of(this).getBoolean(Keep.ASKED_EARS, false)) {
            Keep.of(this).edit().putBoolean(Keep.ASKED_EARS, true).apply();
            asks.add("android.permission.BLUETOOTH_CONNECT");
        }
        if (!asks.isEmpty()) {
            requestPermissions(asks.toArray(new String[0]), PLACE);
        }
    }
}
