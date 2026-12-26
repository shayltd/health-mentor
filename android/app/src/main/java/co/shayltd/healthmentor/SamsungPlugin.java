package co.shayltd.healthmentor;

import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;

/**
 * What the phone can tell us about the Samsung Health route before any of it
 * is wired up: whether the SDK was bundled into this build, whether Samsung
 * Health is installed at all, and at which version. The SDK needs 6.30.2 or
 * later, so an older app is a different problem from a missing one and the
 * two should not look alike on the diagnostics screen.
 */
@CapacitorPlugin(name = "Samsung")
public class SamsungPlugin extends Plugin {

    private static final String PKG = "com.sec.android.app.shealth";

    @PluginMethod
    public void status(PluginCall call) {
        JSObject r = new JSObject();
        r.put("bundled", BuildConfig.SAMSUNG_SDK);

        String version = null;
        long code = -1;
        boolean installed = false;
        try {
            PackageManager pm = getContext().getPackageManager();
            PackageInfo pi = pm.getPackageInfo(PKG, 0);
            installed = true;
            version = pi.versionName;
            code = android.os.Build.VERSION.SDK_INT >= 28 ? pi.getLongVersionCode() : pi.versionCode;
        } catch (PackageManager.NameNotFoundException e) {
            installed = false;
        } catch (Exception e) {
            r.put("error", String.valueOf(e.getMessage()));
        }
        r.put("installed", installed);
        if (version != null) r.put("version", version);
        if (code >= 0) r.put("versionCode", code);

        // 6.30.2 is the floor the SDK documents
        if (version != null) {
            r.put("versionOk", compare(version, "6.30.2") >= 0);
        }
        call.resolve(r);
    }

    private static int compare(String a, String b) {
        String[] x = a.split("[^0-9]+"), y = b.split("[^0-9]+");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = i < x.length && x[i].length() > 0 ? Integer.parseInt(x[i]) : 0;
            int yi = i < y.length && y[i].length() > 0 ? Integer.parseInt(y[i]) : 0;
            if (xi != yi) return xi < yi ? -1 : 1;
        }
        return 0;
    }
}
