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

    @Test
    public void staysAboveElevatedSiblingAddedWhileCovered() {
        final View overlay = topContentChild();

        final View sibling = addSibling(16f);
        drawFrame(overlay);

        assertCovers(overlay, sibling);
    }

    @Test
    public void staysAboveSiblingRaisedWhileCovered() {
        final View overlay = topContentChild();
        final View sibling = addSibling(0f);
        drawFrame(overlay);

        sibling.setElevation(16f);
        drawFrame(overlay);
        assertCovers(overlay, sibling);

        sibling.setTranslationZ(16f);
        drawFrame(overlay);
        assertCovers(overlay, sibling);
    }

    @Test
    public void stopsFollowingSiblingsAfterDisable() {
        final View overlay = topContentChild();
        final float z = overlay.getZ();

        privacyScreen.disable();
        idle();
        addSibling(16f);
        content().getViewTreeObserver().dispatchOnPreDraw();
        idle();

        assertNull(overlay.getParent());
        assertEquals(z, overlay.getZ(), 0f);
    }

    private View addSibling(final float elevation) {
        final View sibling = new View(activity);
        sibling.setElevation(elevation);
        activity.addContentView(
            sibling,
            new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        );
        return sibling;
    }

    private void drawFrame(final View overlay) {
        idle();
        overlay.getViewTreeObserver().dispatchOnPreDraw();
        idle();
    }

    private void assertCovers(final View overlay, final View sibling) {
        assertSame(overlay, topContentChild());
        assertTrue(overlay.getZ() > sibling.getZ());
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
