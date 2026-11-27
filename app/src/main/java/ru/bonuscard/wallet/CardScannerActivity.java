package ru.bonuscard.wallet;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import com.journeyapps.barcodescanner.CaptureActivity;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;
import com.journeyapps.barcodescanner.Size;
import com.journeyapps.barcodescanner.camera.CameraSettings;

/** A portrait scanner, independent of the library's landscape CaptureActivity. */
public final class CardScannerActivity extends CaptureActivity {
    private DecoratedBarcodeView scanner;
    private boolean torch;

    @Override protected DecoratedBarcodeView initializeContent() {
        FrameLayout root = new FrameLayout(this);
        scanner = new DecoratedBarcodeView(this);
        root.addView(scanner, new FrameLayout.LayoutParams(-1, -1));

        Button light = new Button(this);
        light.setText("Включить фонарик");
        light.setAllCaps(false);
        light.setOnClickListener(v -> {
            torch = !torch;
            if (torch) scanner.setTorchOn(); else scanner.setTorchOff();
            light.setText(torch ? "Выключить фонарик" : "Включить фонарик");
        });
        FrameLayout.LayoutParams controls = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        // Leave room for gesture/navigation bars on phones enforcing edge-to-edge.
        controls.bottomMargin = dp(64);
        root.addView(light, controls);
        setContentView(root);
        return scanner;
    }

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // Apply after CaptureManager.initializeFromIntent(), before the camera resumes.
        CameraSettings settings = scanner.getBarcodeView().getCameraSettings();
        settings.setAutoFocusEnabled(true);
        settings.setContinuousFocusEnabled(true);
        scanner.setCameraSettings(settings);
        int width = Math.max(dp(160), getResources().getDisplayMetrics().widthPixels - dp(32));
        scanner.getBarcodeView().setFramingRectSize(new Size(width, dp(300)));
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
