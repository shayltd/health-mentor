package co.shayltd.healthmentor;

import android.os.Bundle;
import com.getcapacitor.BridgeActivity;

public class MainActivity extends BridgeActivity {
    @Override
    public void onCreate(Bundle savedInstanceState) {
        registerPlugin(UpdaterPlugin.class);
    registerPlugin(SamsungPlugin.class);
        registerPlugin(OcrPlugin.class);
        registerPlugin(ConnectPlugin.class);
        registerPlugin(HcPlugin.class);
        super.onCreate(savedInstanceState);
    }
}
