package app.capgo.privacyscreen;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import androidx.appcompat.content.res.AppCompatResources;

public class PrivacyScreen {

    public enum PrivacyMode {
        NONE,
        DIM,
        SPLASH
    }

    private final Activity activity;
    // Guards the requested state: enable() and disable() can be called from any thread, and each one publishes its options
    // together with a new request number.
    private final Object requestLock = new Object();
    private volatile boolean enabled;
    private volatile boolean dimBackground;
    private volatile PrivacyMode privacyModeOnActivityHidden = PrivacyMode.NONE;
    private PrivacyScreenDialog dialog;
    private View focusOverlay;
    // Main thread only. True while removeFocusOverlay() detaches the overlay on purpose.
    private boolean removingFocusOverlay;
    // Main thread only. True while addContentView() attaches the overlay, which runs host callbacks synchronously.
    private boolean attachingFocusOverlay;
    // The window-wide observer that holds the pre-draw guard, kept so the guard can be removed again.
    private ViewTreeObserver focusOverlayGuardObserver;
    // Registered on the decor view for as long as the overlay exists, so it keeps running while the host has
    // detached the overlay. Returning false cancels the frame and schedules another layout pass.
    private final ViewTreeObserver.OnPreDrawListener focusOverlayPreDrawListener = this::prepareFocusOverlayForDraw;
    // Re-attaches the overlay when the host detaches it, for example with setContentView() while unfocused:
    // no focus change follows that would restore it.
    private final View.OnAttachStateChangeListener focusOverlayAttachListener = new View.OnAttachStateChangeListener() {
        @Override
        public void onViewAttachedToWindow(final View view) {
            // A decor view that was not attached yet hands its listeners to a new observer, so track the live one.
            addFocusOverlayGuard();
        }

        @Override
        public void onViewDetachedFromWindow(final View view) {
            // A host that replaces its content on every attach would make each restore post the next one forever.
            // While the window must stay covered the pre-draw guard retries once per frame. Otherwise the overlay
            // stays detached until the next focus change, enable() or configuration change attaches it.
            if (removingFocusOverlay || attachingFocusOverlay || !enabled || !isActivityUsable()) {
                return;
            }
            // The view hierarchy must not be changed while it is dispatching the detach.
            new Handler(Looper.getMainLooper()).post(() -> restoreFocusOverlay(view));
        }
    };
    // Main thread only. Set once by destroy(), which is final: UI work queued before it or requested later is ignored.
    private boolean destroyed;
    // Number of the newest enable() or disable() call, written under requestLock when the call is made. UI work of an older
    // call is stale: it can still be queued when a newer main thread call has already run, and changing window flags or
    // views runs host callbacks synchronously, where a nested call must win over the one it interrupted.
    private volatile int latestRequest;
    // Main thread only. Set between handleOnPause() and handleOnResume().
    private boolean paused;
    // DIM or SPLASH dialog skipped on pause because the focus overlay was visible; shown if the
    // overlay hides while the activity is still paused (for example on entering multi-window mode).
    private PrivacyMode skippedPauseMode = PrivacyMode.NONE;

    public PrivacyScreen(final Activity activity) {
        this.activity = activity;
    }

    public void enable() {
        enable(false, PrivacyMode.NONE);
    }

    public void enable(final boolean dimBackground, final PrivacyMode privacyModeOnActivityHidden) {
        enable(dimBackground, privacyModeOnActivityHidden, false);
    }

    public void enable(final boolean dimBackground, final PrivacyMode privacyModeOnActivityHidden, final boolean hideContentOnFocusLoss) {
        final int request;
        synchronized (requestLock) {
            request = ++latestRequest;
            enabled = true;
            this.dimBackground = dimBackground;
            this.privacyModeOnActivityHidden = privacyModeOnActivityHidden;
        }
        runOnMainThread(() -> {
            if (request != latestRequest) {
                return;
            }

            // The mode can change while paused under the overlay: the dialog shown once the overlay hides must use
            // the new mode, and NONE clears it. Done first because removeFocusOverlay() below can show that dialog.
            // The host can have detached the overlay for a moment, so its attachment is not checked here.
            if (paused && (skippedPauseMode != PrivacyMode.NONE || isFocusOverlayRequired())) {
                skippedPauseMode = privacyModeOnActivityHidden;
            }

            // Set before the overlay is attached: that can run a host callback that calls disable(), which must win.
            final Window window = activity.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
            if (request != latestRequest) {
                return;
            }

            if (hideContentOnFocusLoss) {
                addFocusOverlay();
            } else {
                removeFocusOverlay();
            }
        });
    }

    public void disable() {
        final int request;
        synchronized (requestLock) {
            request = ++latestRequest;
            enabled = false;
            privacyModeOnActivityHidden = PrivacyMode.NONE;
        }
        runOnMainThread(() -> {
            if (request != latestRequest) {
                return;
            }

            skippedPauseMode = PrivacyMode.NONE;
            dismissPrivacyDialog();
            removeFocusOverlay();
            if (request != latestRequest) {
                return;
            }

            // Last, so a host callback that calls enable() keeps everything it set up.
            final Window window = activity.getWindow();
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
        });
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void handleOnPause() {
        runOnMainThread(() -> {
            paused = true;
            skippedPauseMode = PrivacyMode.NONE;
        });

        final PrivacyMode mode;
        synchronized (requestLock) {
            mode = enabled ? privacyModeOnActivityHidden : PrivacyMode.NONE;
        }
        showPauseDialog(mode);
    }

    public void handleOnResume() {
        runOnMainThread(() -> {
            paused = false;
            skippedPauseMode = PrivacyMode.NONE;
        });
        onRecentAppsTriggered(false);
    }

    // Some launchers (e.g. Pixel) animate the live window surface during the Recents gesture,
    // which FLAG_SECURE does not hide. Focus loss is the earliest signal available, before onPause.
    public void handleWindowFocusChanged(final boolean hasFocus) {
        if (focusOverlay == null) {
            return;
        }

        // Hide right away when focus returns: the app is already in front, so a delayed hide
        // would only keep the opaque overlay over live content for a visible moment.
        updateFocusOverlay(!hasFocus && !activity.isInMultiWindowMode());
    }

    public void handleConfigurationChanged() {
        if (focusOverlay != null) {
            focusOverlay.setBackground(createFocusOverlayBackground());
            updateFocusOverlay(!activity.hasWindowFocus() && !activity.isInMultiWindowMode());
        }
    }

    public void onRecentAppsTriggered(final boolean isRecentAppsOpen) {
        if (enabled && isRecentAppsOpen) {
            showPrivacyDialog(dimBackground);
        } else {
            runOnMainThread(this::dismissPrivacyDialog);
        }
    }

    public void destroy() {
        runOnMainThread(() -> {
            destroyed = true;
            // Recreation destroys the plugin while the activity still counts as usable, so removing the overlay
            // would show the skipped pause dialog only to dismiss it right away.
            skippedPauseMode = PrivacyMode.NONE;
            removeFocusOverlay();
            dismissPrivacyDialog();
        });
    }

    private void showPauseDialog(final PrivacyMode mode) {
        switch (mode) {
            case DIM:
                showPrivacyDialog(true, mode);
                break;
            case SPLASH:
                showPrivacyDialog(false, mode);
                break;
            case NONE:
            default:
                break;
        }
    }

    private void showPrivacyDialog(final boolean dim) {
        showPrivacyDialog(dim, PrivacyMode.NONE);
    }

    // pauseMode is the DIM or SPLASH mode when called from handleOnPause(), NONE otherwise.
    private void showPrivacyDialog(final boolean dim, final PrivacyMode pauseMode) {
        runOnMainThread(() -> {
            if (!isActivityUsable()) {
                return;
            }

            // The focus overlay already hides the live window, so skip the DIM/SPLASH dialog
            // while it is visible. privacyModeOnActivityHidden stays in effect once the overlay is hidden:
            // a skipped pause dialog is shown if the overlay hides before the activity resumes.
            if (isFocusOverlayVisible()) {
                if (pauseMode != PrivacyMode.NONE && paused) {
                    skippedPauseMode = pauseMode;
                }
                return;
            }

            if (dialog != null && (dialog.isShowing() || isDialogViewAttachedToWindowManager())) {
                return;
            }

            dismissPrivacyDialog();
            dialog = new PrivacyScreenDialog(activity, dim);

            try {
                dialog.show();
            } catch (final RuntimeException ignored) {
                dialog = null;
            }
        });
    }

    private void dismissPrivacyDialog() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
    }

    private void addFocusOverlay() {
        // Adding FLAG_SECURE in enable() runs a host callback, which may have disabled or destroyed the plugin.
        if (destroyed || !enabled) {
            return;
        }

        if (focusOverlay != null) {
            // Repeated enable() calls reuse the overlay, but the content may have been replaced
            // (setContentView() detaches it), so reconcile its attachment and visibility.
            updateFocusOverlay(!activity.hasWindowFocus() && !activity.isInMultiWindowMode());
            return;
        }

        final boolean visible = !activity.hasWindowFocus() && !activity.isInMultiWindowMode();
        if (visible && paused) {
            // No pause dialog was skipped yet when the overlay is first created after the pause, so record the mode to
            // show once the overlay hides. Done before attaching: a host callback there can disable or hide the overlay.
            skippedPauseMode = privacyModeOnActivityHidden;
        }

        focusOverlay = new View(activity);
        focusOverlay.setBackground(createFocusOverlayBackground());
        // The overlay stays attached and only its alpha is toggled, so it is drawn in the very next frame on focus loss.
        focusOverlay.setAlpha(visible ? 1f : 0f);
        focusOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // The overlay is raised with Z only for draw order, so it must not cast a shadow.
        focusOverlay.setOutlineProvider(null);
        focusOverlay.addOnAttachStateChangeListener(focusOverlayAttachListener);
        addFocusOverlayGuard();
        attachFocusOverlayOnTop();
    }

    // Returns whether the frame may be drawn. While the window must stay covered, a frame is cancelled until the
    // overlay is attached and laid out: a traversal scheduled by setContentView() can run before the posted restore.
    private boolean prepareFocusOverlayForDraw() {
        if (!isFocusOverlayRequired()) {
            return true;
        }

        final View overlay = focusOverlay;

        if (overlay.isAttachedToWindow()) {
            // Siblings can be added, or raised with elevation, without any focus change, so the stacking is
            // reconciled before each frame. Nothing is mutated while the overlay is already on top.
            attachFocusOverlayOnTop();
        } else {
            restoreFocusOverlay(overlay);
        }

        // Attaching runs host callbacks, which may have removed or replaced the overlay, so read the state again.
        // Never cancel when no layout pass can complete the overlay, or the window would freeze: focus came back,
        // or the activity content itself is hidden or outside the window and so is not drawn either.
        if (!isFocusOverlayRequired() || !isContentShown()) {
            return true;
        }

        // A host callback can detach the overlay again (setContentView() in onContentChanged()). The restore is not
        // retried here, which could loop: cancelling schedules a new frame, and that frame restores the overlay.
        return focusOverlay.isAttachedToWindow() && (!focusOverlay.isShown() || focusOverlay.isLaidOut());
    }

    private boolean isFocusOverlayRequired() {
        return focusOverlay != null && focusOverlay.getAlpha() > 0f && enabled && isActivityUsable();
    }

    private boolean isContentShown() {
        final View content = activity.findViewById(android.R.id.content);
        return content != null && content.isAttachedToWindow() && content.isShown();
    }

    private void restoreFocusOverlay(final View detachedView) {
        if (destroyed || focusOverlay != detachedView || removingFocusOverlay || !enabled || !isActivityUsable()) {
            return;
        }

        // A detached ancestor leaves the overlay with a parent that is no longer in the window.
        final ViewParent parent = detachedView.getParent();
        if (!detachedView.isAttachedToWindow() && parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(detachedView);
        }
        updateFocusOverlay(!activity.hasWindowFocus() && !activity.isInMultiWindowMode());
    }

    private void updateFocusOverlay(final boolean visible) {
        final View overlay = focusOverlay;
        if (overlay == null) {
            return;
        }

        if (visible || !isFocusOverlayAttached()) {
            // Views added to the content after enable() would otherwise be drawn above the overlay,
            // and a replaced content view detaches it, so it is re-attached even while hidden.
            attachFocusOverlayOnTop();
            if (focusOverlay != overlay) {
                // A host callback disabled or destroyed the overlay while it was being attached.
                return;
            }
        }
        overlay.setAlpha(visible ? 1f : 0f);

        if (!visible) {
            showSkippedPauseDialog();
        }
    }

    // A paused activity can stay visible (multi-window), so it must not be left with neither protection
    // once the overlay hides or is removed before resume.
    private void showSkippedPauseDialog() {
        final PrivacyMode mode = skippedPauseMode;
        skippedPauseMode = PrivacyMode.NONE;
        if (paused && enabled && mode != PrivacyMode.NONE) {
            showPauseDialog(mode);
        }
    }

    private boolean isFocusOverlayVisible() {
        return isFocusOverlayAttached() && focusOverlay.getAlpha() > 0f;
    }

    // Keeps the overlay as the last (topmost) child of its parent, and re-attaches it if the
    // content was replaced (for example by a later setContentView()).
    private void attachFocusOverlayOnTop() {
        final View overlay = focusOverlay;
        final ViewParent parent = overlay.getParent();
        if (!(parent instanceof ViewGroup)) {
            // The host callback can call enable() and nest another attach, so restore the previous value.
            final boolean wasAttachingFocusOverlay = attachingFocusOverlay;
            attachingFocusOverlay = true;
            try {
                activity.addContentView(
                    overlay,
                    new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                );
            } finally {
                attachingFocusOverlay = wasAttachingFocusOverlay;
            }
            // addContentView() calls Activity.onContentChanged() synchronously, and the host may call disable() there.
            if (focusOverlay != overlay || !enabled || !isActivityUsable()) {
                return;
            }
            overlay.bringToFront();
        }

        final ViewParent attachedParent = overlay.getParent();
        if (!(attachedParent instanceof ViewGroup)) {
            return;
        }

        final ViewGroup group = (ViewGroup) attachedParent;
        if (group.getChildAt(group.getChildCount() - 1) != overlay) {
            overlay.bringToFront();
        }

        // Child order only applies among equal Z, so an elevated sibling would still draw above the overlay.
        float maxSiblingZ = 0f;
        for (int i = 0; i < group.getChildCount(); i++) {
            final View child = group.getChildAt(i);
            if (child != overlay) {
                maxSiblingZ = Math.max(maxSiblingZ, child.getZ());
            }
        }
        if (overlay.getZ() != maxSiblingZ + 1f) {
            overlay.setZ(maxSiblingZ + 1f);
        }
    }

    private void addFocusOverlayGuard() {
        removeFocusOverlayGuard();
        final Window window = activity.getWindow();
        if (window != null) {
            focusOverlayGuardObserver = window.getDecorView().getViewTreeObserver();
            focusOverlayGuardObserver.addOnPreDrawListener(focusOverlayPreDrawListener);
        }
    }

    private void removeFocusOverlayGuard() {
        removeFocusOverlayGuard(focusOverlayGuardObserver);
        focusOverlayGuardObserver = null;
        // The stored observer is dead if its listeners were merged when the decor view was attached.
        final Window window = activity.getWindow();
        if (window != null) {
            removeFocusOverlayGuard(window.getDecorView().getViewTreeObserver());
        }
    }

    private void removeFocusOverlayGuard(final ViewTreeObserver observer) {
        if (observer != null && observer.isAlive()) {
            observer.removeOnPreDrawListener(focusOverlayPreDrawListener);
        }
    }

    private boolean isFocusOverlayAttached() {
        return focusOverlay != null && focusOverlay.getParent() instanceof ViewGroup;
    }

    private void removeFocusOverlay() {
        final View overlay = focusOverlay;
        if (overlay == null) {
            return;
        }

        removingFocusOverlay = true;
        overlay.removeOnAttachStateChangeListener(focusOverlayAttachListener);
        removeFocusOverlayGuard();
        // Cleared before the view is removed: a host callback there can call enable(), which must create a new overlay.
        focusOverlay = null;
        final ViewParent parent = overlay.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(overlay);
        }
        removingFocusOverlay = false;
        showSkippedPauseDialog();
    }

    private Drawable createFocusOverlayBackground() {
        final Drawable opaqueBackground = new ColorDrawable(Color.BLACK);
        final TypedValue value = new TypedValue();
        if (!activity.getTheme().resolveAttribute(android.R.attr.windowBackground, value, true)) {
            return opaqueBackground;
        }

        Drawable themeBackground = null;
        if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            themeBackground = new ColorDrawable(value.data);
        } else if (value.resourceId != 0) {
            themeBackground = AppCompatResources.getDrawable(activity, value.resourceId);
        }

        return themeBackground != null ? new LayerDrawable(new Drawable[] { opaqueBackground, themeBackground }) : opaqueBackground;
    }

    private boolean isDialogViewAttachedToWindowManager() {
        return dialog != null && dialog.getWindow() != null && dialog.getWindow().getDecorView().getParent() != null;
    }

    private boolean isActivityUsable() {
        return !activity.isFinishing() && !activity.isDestroyed();
    }

    // Capacitor calls plugin methods off the main thread, so the queued work can outlive destroy().
    private void runOnMainThread(final Runnable action) {
        final Runnable guardedAction = () -> {
            if (!destroyed) {
                action.run();
            }
        };
        if (Looper.myLooper() == Looper.getMainLooper()) {
            guardedAction.run();
        } else {
            activity.runOnUiThread(guardedAction);
        }
    }
}
