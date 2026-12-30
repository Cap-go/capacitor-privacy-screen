package app.capgo.privacyscreen;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PrivacyScreenFocusOverlayTest {

    private Activity activity;
    private PrivacyScreen privacyScreen;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(Activity.class).setup().get();
        activity.setContentView(new View(activity));
        privacyScreen = new PrivacyScreen(activity);
        privacyScreen.enable(false, PrivacyScreen.PrivacyMode.NONE, true);
        idle();
        assertFalse(activity.hasWindowFocus());
    }

    @Test
    public void reattachesOverlayOnTopWhenContentIsReplacedWhileUnfocused() {
        final View overlay = topContentChild();

        final View replacement = new View(activity);
        activity.setContentView(replacement);
        assertNull(overlay.getParent());
        idle();

        assertEquals(2, content().getChildCount());
        assertSame(overlay, topContentChild());
        assertTrue(overlay.isAttachedToWindow());
        assertEquals(1f, overlay.getAlpha(), 0f);
    }

    @Test
    public void doesNotReattachOverlayAfterDisable() {
        final View overlay = topContentChild();

        privacyScreen.disable();
        idle();

        assertNull(overlay.getParent());
        assertEquals(1, content().getChildCount());
    }

    @Test
    public void doesNotReattachOverlayWhenDisabledBeforeThePostedReattach() {
        final View overlay = topContentChild();

        activity.setContentView(new View(activity));
        privacyScreen.disable();
        idle();

        assertNull(overlay.getParent());
        assertEquals(1, content().getChildCount());
    }

    private ViewGroup content() {
        return activity.findViewById(android.R.id.content);
    }

    private View topContentChild() {
        final View child = content().getChildAt(content().getChildCount() - 1);
        assertNotNull(child);
        return child;
    }

    private void idle() {
        shadowOf(Looper.getMainLooper()).idle();
    }
}
