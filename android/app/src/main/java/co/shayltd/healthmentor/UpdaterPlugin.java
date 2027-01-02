package co.shayltd.healthmentor;

import android.content.Intent;
import android.net.Uri;
import androidx.core.content.FileProvider;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Downloads the published APK and opens Android's installer on it, so an update
 * needs no browser, no Downloads folder and no picking the right file. Android
 * still shows one confirmation screen; that cannot be skipped outside the Play
 * Store, and it is the only step left.
 */
@CapacitorPlugin(name = "Updater")
public class UpdaterPlugin extends Plugin {

    @PluginMethod
    public void installFrom(PluginCall call) {
        final String url = call.getString("url");
        if (url == null || url.isEmpty()) { call.reject("missing url"); return; }
        call.setKeepAlive(true);
        new Thread(() -> {
            HttpURLConnection c = null;
            try {
                File out = new File(getContext().getCacheDir(), "update.apk");
                if (out.exists() && !out.delete()) throw new Exception("cannot clear the previous download");
                String at = url;
                for (int hop = 0; hop < 5; hop++) {
                    c = (HttpURLConnection) new URL(at).openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setConnectTimeout(20000);
                    c.setReadTimeout(60000);
                    c.connect();
                    int code = c.getResponseCode();
                    if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                        String next = c.getHeaderField("Location");
                        c.disconnect();
                        if (next == null) throw new Exception("redirect without a target");
                        at = new URL(new URL(at), next).toString();
                        continue;
                    }
                    if (code != 200) throw new Exception("server answered " + code);
                    break;
                }
                /* The app is about 50 MB and is usually fetched over mobile data.
                   When the connection drops mid-transfer the stream simply ends:
                   no exception is thrown, read returns -1, and the loop exits
                   happily holding a truncated file. The only check here was that
                   the file exceeded 100 KB, which half an app passes without
                   difficulty, so the cut-off file went straight to the installer
                   and Android answered "there was a problem parsing the package".
                   The fault looked like a broken build and was a broken download.

                   So: ask how many bytes were promised, and refuse anything else. */
                long expected = c.getContentLengthLong();
                long total = 0;
                try (InputStream in = c.getInputStream(); FileOutputStream fo = new FileOutputStream(out)) {
                    byte[] buf = new byte[65536];
                    int n;
                    /* >= 0, not > 0: a stream is allowed to hand back an empty
                       read without being finished, and -1 is the only end. */
                    while ((n = in.read(buf)) >= 0) { if (n > 0) { fo.write(buf, 0, n); total += n; } }
                    fo.getFD().sync();
                }
                if (total < 100000) { out.delete(); throw new Exception("the download is too small to be an app"); }
                if (expected > 0 && total != expected) {
                    /* Delete it. A truncated apk left on disk is one the user can
                       still tap from their downloads and be told the app is
                       corrupt, long after the cause is forgotten. */
                    out.delete();
                    throw new Exception("ההורדה נקטעה: התקבלו " + (total / 1048576)
                        + " מתוך " + (expected / 1048576) + " מגה. נסה שוב, עדיף ברשת אלחוטית");
                }

                Uri uri = FileProvider.getUriForFile(
                    getContext(), getContext().getPackageName() + ".fileprovider", out);
                Intent i = new Intent(Intent.ACTION_VIEW);
                i.setDataAndType(uri, "application/vnd.android.package-archive");
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                getContext().startActivity(i);

                JSObject r = new JSObject();
                r.put("bytes", total);
                call.resolve(r);
            } catch (Exception e) {
                call.reject(e.getMessage() == null ? e.toString() : e.getMessage());
            } finally {
                if (c != null) c.disconnect();
            }
        }).start();
    }
}
