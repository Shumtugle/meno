package io.github.shumtugle.meno;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * The charge of headphones while they are near. A card has no life of its
 * own to listen with, so it asks: whenever it is painted, and a little
 * after headphones come or go, since they tell their charge a few moments
 * after they arrive. The system tells the charge only to those who ask by
 * a name it does not publish, so it is asked for carefully, and any
 * refusal simply means no circle.
 */
final class Ears {

    private Ears() {
    }

    /** Whether the owner let the card hear headphones; before the twelfth version no leave is needed. */
    static boolean allowed(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
            || context.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")
                == PackageManager.PERMISSION_GRANTED;
    }

    /** The charge of the first headphones near that will tell it, in hundredths; -1 for none. */
    @SuppressWarnings("deprecation")
    static int level(Context context) {
        if (!allowed(context)) {
            return -1;
        }
        try {
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                return -1;
            }
            for (BluetoothDevice device : adapter.getBondedDevices()) {
                Object near = device.getClass().getMethod("isConnected").invoke(device);
                if (!Boolean.TRUE.equals(near)) {
                    continue;
                }
                Object level = device.getClass().getMethod("getBatteryLevel").invoke(device);
                if (level instanceof Integer && (Integer) level >= 0 && (Integer) level <= 100) {
                    return (Integer) level;
                }
            }
        } catch (Exception refused) {
            return -1;
        }
        return -1;
    }
}
