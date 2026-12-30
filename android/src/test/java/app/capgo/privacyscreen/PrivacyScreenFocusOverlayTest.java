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
import android.view.ViewTreeObserver;
import android.view.WindowManager;
import java.util.Collections;
import java.util.List;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class PrivacyScreenFocusOverlayTest {

    private HostActivity activity;
    private PrivacyScreen privacyScreen;

    @Before
    public void setUp() {
        activity = Robolectric.buildActivity(HostActivity.class).setup().get();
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

    @Test
    public void cancelsDrawOfReplacedContentUntilOverlayIsLaidOut() {
        final View overlay = topContentChild();

        activity.setContentView(new View(activity));
        assertFalse(overlay.isAttachedToWindow());

        // The traversal scheduled by setContentView() reaches pre-draw before the posted restore runs.
        assertTrue(isDrawCancelled());
        assertSame(overlay, topContentChild());
        assertFalse(overlay.isLaidOut());
        assertTrue(isDrawCancelled());

        idle();

        assertTrue(overlay.isLaidOut());
        assertEquals(1f, overlay.getAlpha(), 0f);
        assertFalse(isDrawCancelled());
        assertEquals(2, content().getChildCount());
    }

    @Test
    public void doesNotCancelDrawWhenFocusReturnsWhileDetached() {
        final View overlay = topContentChild();

        activity.setContentView(new View(activity));
        privacyScreen.handleWindowFocusChanged(true);

        assertEquals(0f, overlay.getAlpha(), 0f);
        assertFalse(isDrawCancelled());
    }

    @Test
    public void doesNotCancelDrawForeverWhenContentIsNotDrawn() {
        content().setVisibility(View.GONE);
        activity.setContentView(new View(activity));

        assertFalse(isDrawCancelled());
    }

    @Test
    public void removesDecorGuardOnDisable() {
        assertEquals(1, guardCount());

        activity.setContentView(new View(activity));
        privacyScreen.disable();

        assertEquals(0, guardCount());
        assertFalse(isDrawCancelled());
        idle();
        assertEquals(0, guardCount());
        assertEquals(1, content().getChildCount());
    }

    @Test
    public void removesDecorGuardOnDestroy() {
        activity.setContentView(new View(activity));
        privacyScreen.destroy();

        assertEquals(0, guardCount());
        assertFalse(isDrawCancelled());
        idle();
        assertEquals(0, guardCount());
        assertEquals(1, content().getChildCount());
    }

    @Test
    public void keepsOneDecorGuardWhenEnabledAgain() {
        privacyScreen.enable(false, PrivacyScreen.PrivacyMode.NONE, true);
        activity.setContentView(new View(activity));
        idle();

        assertEquals(1, guardCount());
    }

    @Test
    public void removesDecorGuardMergedWhenDecorIsAttachedAfterEnable() {
        // Capacitor plugins load in onCreate(), before the decor view is attached and its observer replaced.
        final ActivityController<HostActivity> controller = Robolectric.buildActivity(HostActivity.class).create();
        activity = controller.get();
        activity.setContentView(new View(activity));
        privacyScreen = new PrivacyScreen(activity);
        privacyScreen.enable(false, PrivacyScreen.PrivacyMode.NONE, true);
        final ViewTreeObserver beforeAttach = decorObserver();

        controller.start().resume().visible();
        idle();
        assertFalse(beforeAttach.isAlive());
        assertEquals(1, guardCount());

        privacyScreen.disable();
        assertEquals(0, guardCount());
    }

    @Test
    public void allowsHostToDisableWhileOverlayIsRestoredBeforeDraw() {
        assertRemovedByHostDuringRestore(privacyScreen::disable, this::isDrawCancelled);
        assertFalse(isWindowSecure());
    }

    @Test
    public void allowsHostToDestroyWhileOverlayIsRestoredBeforeDraw() {
        assertRemovedByHostDuringRestore(privacyScreen::destroy, this::isDrawCancelled);
    }

    @Test
    public void allowsHostToDisableDuringPostedRestore() {
        assertRemovedByHostDuringRestore(privacyScreen::disable, this::idle);
        assertFalse(isWindowSecure());
    }

    @Test
    public void allowsHostToDestroyDuringPostedRestore() {
        assertRemovedByHostDuringRestore(privacyScreen::destroy, this::idle);
    }

    @Test
    public void hostDisableWinsWhenOverlayIsRestoredByEnable() {
        assertRemovedByHostDuringRestore(privacyScreen::disable, () -> privacyScreen.enable(false, PrivacyScreen.PrivacyMode.NONE, true));
        assertFalse(privacyScreen.isEnabled());
        assertFalse(isWindowSecure());
    }

    @Test
    public void cancelsDrawWhenHostReplacesContentDuringRestore() {
        final View overlay = topContentChild();
        activity.setContentView(new View(activity));
        activity.onNextContentChanged = () -> activity.setContentView(new View(activity));

        // The restore runs the host callback, which detaches the overlay again.
        assertTrue(isDrawCancelled());
        assertNull(activity.onNextContentChanged);
        assertFalse(overlay.isAttachedToWindow());

        // The next frame restores it, and is cancelled until the overlay is laid out.
        assertTrue(isDrawCancelled());
        assertSame(overlay, topContentChild());
        idle();

        assertTrue(overlay.isLaidOut());
        assertEquals(1f, overlay.getAlpha(), 0f);
        assertFalse(isDrawCancelled());
        assertEquals(2, content().getChildCount());
    }

    @Test
    public void doesNotCancelDrawWhenHostReplacesHiddenContentDuringRestore() {
        content().setVisibility(View.GONE);
        activity.setContentView(new View(activity));
        activity.onNextContentChanged = () -> activity.setContentView(new View(activity));

        assertFalse(isDrawCancelled());
        assertNull(activity.onNextContentChanged);
    }

    @Test
    public void doesNotLoopWhenHostKeepsReplacingContentWithFocusRestored() {
        final View overlay = topContentChild();
        activity.windowFocused = true;
        privacyScreen.handleWindowFocusChanged(true);
        activity.setContentView(new View(activity));
        final int[] replacements = replaceContentOnEveryChange();

        idle();

        // Only the restore posted for the first replacement runs. The hidden overlay then stays detached.
        assertEquals(1, replacements[0]);
        assertNull(overlay.getParent());
        assertFalse(isDrawCancelled());
        idle();
        assertEquals(1, replacements[0]);

        // The next focus loss covers the window again.
        activity.onNextContentChanged = null;
        activity.windowFocused = false;
        privacyScreen.handleWindowFocusChanged(false);
        assertSame(overlay, topContentChild());
        assertEquals(1f, overlay.getAlpha(), 0f);
        idle();
        assertTrue(overlay.isLaidOut());
        assertFalse(isDrawCancelled());
    }

    @Test
    public void retriesOncePerFrameWhenHostKeepsReplacingContentWhileUnfocused() {
        final View overlay = topContentChild();
        activity.setContentView(new View(activity));
        final int[] replacements = replaceContentOnEveryChange();

        assertTrue(isDrawCancelled());
        assertEquals(1, replacements[0]);
        assertTrue(isDrawCancelled());
        assertEquals(2, replacements[0]);

        activity.onNextContentChanged = null;
        idle();
        assertSame(overlay, topContentChild());
        assertTrue(overlay.isLaidOut());
        assertFalse(isDrawCancelled());
    }

    // Replaces the content again on every overlay attach. Capped, so an unbounded restore loop fails instead of hanging.
    private int[] replaceContentOnEveryChange() {
        final int[] replacements = { 0 };
        activity.onNextContentChanged = new Runnable() {
            @Override
            public void run() {
                replacements[0]++;
                activity.setContentView(new View(activity));
                if (replacements[0] < 100) {
                    activity.onNextContentChanged = this;
                }
            }
        };
        return replacements;
    }

    private void assertRemovedByHostDuringRestore(final Runnable hostAction, final Runnable restore) {
        final View overlay = topContentChild();
        activity.setContentView(new View(activity));
        activity.onNextContentChanged = hostAction;

        restore.run();

        assertNull(activity.onNextContentChanged);
        assertNull(overlay.getParent());
        assertEquals(0, guardCount());
        assertFalse(isDrawCancelled());
        idle();
        assertNull(overlay.getParent());
        assertEquals(1, content().getChildCount());
    }

    private boolean isWindowSecure() {
        return (activity.getWindow().getAttributes().flags & WindowManager.LayoutParams.FLAG_SECURE) != 0;
    }

    // dispatchOnPreDraw() returns true when a listener cancelled the frame.
    private boolean isDrawCancelled() {
        return decorObserver().dispatchOnPreDraw();
    }

    private ViewTreeObserver decorObserver() {
        return activity.getWindow().getDecorView().getViewTreeObserver();
    }

    // ViewTreeObserver has no public accessor for its listeners.
    private int guardCount() {
        final Object guard = ReflectionHelpers.getField(privacyScreen, "focusOverlayPreDrawListener");
        final Object listeners = ReflectionHelpers.getField(decorObserver(), "mOnPreDrawListeners");
        if (listeners == null) {
            return 0;
        }
        final List<?> registered = ReflectionHelpers.callInstanceMethod(listeners, "getArray");
        return Collections.frequency(registered, guard);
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

    // Runs a one-shot action from onContentChanged(), which addContentView() and setContentView() call synchronously.
    public static class HostActivity extends Activity {

        Runnable onNextContentChanged;
        boolean windowFocused;

        @Override
        public boolean hasWindowFocus() {
            return windowFocused || super.hasWindowFocus();
        }

        @Override
        public void onContentChanged() {
            super.onContentChanged();
            final Runnable action = onNextContentChanged;
            onNextContentChanged = null;
            if (action != null) {
                action.run();
            }
        }
    }
}
