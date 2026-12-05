package app.capgo.privacyscreen;

import static org.junit.Assert.assertEquals;

import android.os.Build;
import android.view.WindowManager;
import org.junit.Test;

public class PrivacyScreenDialogTest {

    @Test
    public void coversPunchHoleCamerasOnAndroid11AndNewer() {
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS,
            PrivacyScreenDialog.displayCutoutModeFor(Build.VERSION_CODES.R)
        );
        assertEquals(WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, PrivacyScreenDialog.displayCutoutModeFor(36));
    }

    @Test
    public void coversShortEdgeCutoutsOnAndroid9And10() {
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
            PrivacyScreenDialog.displayCutoutModeFor(Build.VERSION_CODES.P)
        );
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES,
            PrivacyScreenDialog.displayCutoutModeFor(Build.VERSION_CODES.Q)
        );
    }

    @Test
    public void keepsDefaultModeBeforeCutoutApis() {
        assertEquals(
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT,
            PrivacyScreenDialog.displayCutoutModeFor(Build.VERSION_CODES.O_MR1)
        );
    }
}
