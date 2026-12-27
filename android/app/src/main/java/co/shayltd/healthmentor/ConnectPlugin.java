package co.shayltd.healthmentor;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * Opens the exact Android screen a connection step needs, so a step reads
 * "press this" instead of "go to settings, then look for...". Telling someone
 * where a screen is and taking them to it are not the same thing, and the
 * difference is where people give up.
 *
 * Health Connect moved in Android 14 from a Play Store app to a part of the
 * system, and the action names moved with it, so each one is chosen by the
 * version actually running.
 */
@CapacitorPlugin(name = "Connect")
public class ConnectPlugin extends Plugin {

    private static final String SHEALTH = "com.sec.android.app.shealth";
    private static final String HC_APK  = "com.google.android.apps.healthdata";

    @PluginMethod
    public void info(PluginCall call) {
        JSObject r = new JSObject();
        r.put("sdkInt", Build.VERSION.SDK_INT);
        r.put("builtIn", Build.VERSION.SDK_INT >= 34);   // Health Connect is part of the system
        r.put("samsungHealth", installed(SHEALTH));
        r.put("healthConnectApp", installed(HC_APK));
        call.resolve(r);
    }

    /** The permission screen for this app alone, not the whole list. */
    @PluginMethod
    public void openPermissions(PluginCall call) {
        Intent i = Build.VERSION.SDK_INT >= 34
            ? new Intent("android.health.connect.action.MANAGE_HEALTH_PERMISSIONS")
            : new Intent("androidx.health.connect.action.MANAGE_HEALTH_PERMISSIONS");
        i.putExtra(Intent.EXTRA_PACKAGE_NAME, getContext().getPackageName());
        start(i, call, "permissions");
    }

    /** Health Connect itself, where its own app connections live. */
    @PluginMethod
    public void openHealthConnect(PluginCall call) {
        Intent i = Build.VERSION.SDK_INT >= 34
            ? new Intent("android.health.connect.action.HEALTH_HOME_SETTINGS")
            : new Intent("androidx.health.connect.action.HEALTH_CONNECT_SETTINGS");
        start(i, call, "health connect");
    }

    @PluginMethod
    public void openSamsungHealth(PluginCall call) {
        Intent i = getContext().getPackageManager().getLaunchIntentForPackage(SHEALTH);
        if (i == null) { call.reject("samsung health is not installed"); return; }
        start(i, call, "samsung health");
    }

    /** Only needed below Android 14, where Health Connect is an ordinary app. */
    @PluginMethod
    public void installHealthConnect(PluginCall call) {
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=" + HC_APK));
        if (i.resolveActivity(getContext().getPackageManager()) == null) {
            i = new Intent(Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=" + HC_APK));
        }
        start(i, call, "play store");
    }

    private boolean installed(String pkg) {
        try { getContext().getPackageManager().getPackageInfo(pkg, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
        catch (Exception e) { return false; }
    }

    /** A screen that is not there must say so, rather than fail silently. */
    private void start(Intent i, PluginCall call, String what) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            getContext().startActivity(i);
            JSObject r = new JSObject(); r.put("opened", true); call.resolve(r);
        } catch (Exception e) {
            JSObject r = new JSObject();
            r.put("opened", false);
            r.put("reason", "could not open " + what + ": " + e.getMessage());
            call.resolve(r);
        }
    }
}
