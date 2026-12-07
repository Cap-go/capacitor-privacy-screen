package app.capgo.privacyscreen;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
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
    private boolean enabled;
    private volatile boolean dimBackground;
    private volatile PrivacyMode privacyModeOnActivityHidden = PrivacyMode.NONE;
    private PrivacyScreenDialog dialog;
    private View focusOverlay;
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
        enabled = true;
        this.dimBackground = dimBackground;
        this.privacyModeOnActivityHidden = privacyModeOnActivityHidden;
        runOnMainThread(() -> {
            if (hideContentOnFocusLoss) {
                addFocusOverlay();
            } else {
                removeFocusOverlay();
            }

            final Window window = activity.getWindow();
            if (window != null) {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
        });
    }

    public void disable() {
        enabled = false;
        privacyModeOnActivityHidden = PrivacyMode.NONE;
        runOnMainThread(() -> {
            skippedPauseMode = PrivacyMode.NONE;
            removeFocusOverlay();

            final Window window = activity.getWindow();
            if (window != null) {
                window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            }
            dismissPrivacyDialog();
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

        if (!enabled) {
            return;
        }

        showPauseDialog(privacyModeOnActivityHidden);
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
        if (focusOverlay != null) {
            // Repeated enable() calls reuse the overlay, but the content may have been replaced
            // (setContentView() detaches it), so reconcile its attachment and visibility.
            updateFocusOverlay(!activity.hasWindowFocus() && !activity.isInMultiWindowMode());
            return;
        }

        focusOverlay = new View(activity);
        focusOverlay.setBackground(createFocusOverlayBackground());
        // The overlay stays attached and only its alpha is toggled, so it is drawn in the very next frame on focus loss.
        focusOverlay.setAlpha((activity.hasWindowFocus() || activity.isInMultiWindowMode()) ? 0f : 1f);
        focusOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // The overlay is raised with Z only for draw order, so it must not cast a shadow.
        focusOverlay.setOutlineProvider(null);
        attachFocusOverlayOnTop();
    }

    private void updateFocusOverlay(final boolean visible) {
        if (focusOverlay == null) {
            return;
        }

        if (visible || !isFocusOverlayAttached()) {
            // Views added to the content after enable() would otherwise be drawn above the overlay,
            // and a replaced content view detaches it, so it is re-attached even while hidden.
            attachFocusOverlayOnTop();
        }
        focusOverlay.setAlpha(visible ? 1f : 0f);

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
        final ViewParent parent = focusOverlay.getParent();
        if (!(parent instanceof ViewGroup)) {
            activity.addContentView(
                focusOverlay,
                new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
            );
            focusOverlay.bringToFront();
        }

        final ViewParent attachedParent = focusOverlay.getParent();
        if (!(attachedParent instanceof ViewGroup)) {
            return;
        }

        final ViewGroup group = (ViewGroup) attachedParent;
        if (group.getChildAt(group.getChildCount() - 1) != focusOverlay) {
            focusOverlay.bringToFront();
        }

        // Child order only applies among equal Z, so an elevated sibling would still draw above the overlay.
        float maxSiblingZ = 0f;
        for (int i = 0; i < group.getChildCount(); i++) {
            final View child = group.getChildAt(i);
            if (child != focusOverlay) {
                maxSiblingZ = Math.max(maxSiblingZ, child.getZ());
            }
        }
        focusOverlay.setZ(maxSiblingZ + 1f);
    }

    private boolean isFocusOverlayAttached() {
        return focusOverlay != null && focusOverlay.getParent() instanceof ViewGroup;
    }

    private void removeFocusOverlay() {
        if (focusOverlay == null) {
            return;
        }

        final ViewParent parent = focusOverlay.getParent();
        if (parent instanceof ViewGroup) {
            ((ViewGroup) parent).removeView(focusOverlay);
        }
        focusOverlay = null;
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
        return !activity.isFinishing() && (Build.VERSION.SDK_INT < Build.VERSION_CODES.JELLY_BEAN_MR1 || !activity.isDestroyed());
    }

    private void runOnMainThread(final Runnable action) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            action.run();
        } else {
            activity.runOnUiThread(action);
        }
    }
}
