package co.shayltd.healthmentor;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

/**
 * Reads the text off a photographed or screenshotted laboratory report, so the
 * numbers do not have to be typed. The recogniser and its model ship inside the
 * app: no network, nothing leaves the phone. That matters here, because the
 * picture is a medical record.
 *
 * The Latin recogniser is the right one even for a Hebrew report: the marker
 * names Israeli laboratories print are Latin (LDL, HbA1c, ALT) and the values
 * are digits. The Hebrew column is not needed to read a value.
 *
 * Lines are returned in the order they were printed, each on its own line, so
 * a value stays beside the name it belongs to and the parser in the page can
 * tell a result from the reference range next to it.
 */
@CapacitorPlugin(name = "Ocr")
public class OcrPlugin extends Plugin {

    @PluginMethod
    public void recognize(PluginCall call) {
        final String data = call.getString("data");
        if (data == null || data.isEmpty()) { call.reject("missing data"); return; }

        byte[] bytes;
        try { bytes = Base64.decode(data, Base64.DEFAULT); }
        catch (IllegalArgumentException e) { call.reject("bad base64"); return; }

        // A phone camera produces far more pixels than text recognition needs,
        // and the whole bitmap has to fit in memory: sample it down first.
        BitmapFactory.Options probe = new BitmapFactory.Options();
        probe.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, probe);
        int sample = 1;
        int longest = Math.max(probe.outWidth, probe.outHeight);
        while (longest / sample > 2600) sample *= 2;

        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = sample;
        Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, opts);
        if (bmp == null) { call.reject("not an image"); return; }

        call.setKeepAlive(true);
        TextRecognizer rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        rec.process(InputImage.fromBitmap(bmp, 0))
            .addOnSuccessListener(result -> {
                StringBuilder sb = new StringBuilder();
                for (Text.TextBlock block : result.getTextBlocks()) {
                    for (Text.Line line : block.getLines()) {
                        sb.append(line.getText()).append('\n');
                    }
                }
                JSObject ret = new JSObject();
                ret.put("text", sb.toString());
                ret.put("lines", result.getTextBlocks().size());
                call.resolve(ret);
                bmp.recycle();
                rec.close();
            })
            .addOnFailureListener(e -> {
                call.reject(e.getMessage() == null ? "recognition failed" : e.getMessage());
                bmp.recycle();
                rec.close();
            });
    }
}
