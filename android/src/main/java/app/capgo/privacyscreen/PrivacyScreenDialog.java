package app.capgo.privacyscreen;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;

@SuppressLint("DiscouragedApi")
public class PrivacyScreenDialog extends Dialog {

    // Color.argb(230, 0, 0, 0) as a compile-time constant, so the class can load in JVM unit tests.
    private static final int DIM_OVERLAY_COLOR = 0xE6000000;
    private boolean lostFocusOnce;

    public PrivacyScreenDialog(final Activity activity, final boolean dimBackground) {
        super(activity, android.R.style.Theme_Translucent_NoTitleBar_Fullscreen);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        setCanceledOnTouchOutside(true);

        final Window window = getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            // Always fill the whole display, including after a fold/unfold resizes the window.
            window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                // A fullscreen dialog is letterboxed away from punch-hole cameras by default, which leaves a
                // strip of app content visible next to the camera (e.g. on foldable inner screens).
                final WindowManager.LayoutParams attributes = window.getAttributes();
                attributes.layoutInDisplayCutoutMode = displayCutoutModeFor(Build.VERSION.SDK_INT);
                window.setAttributes(attributes);
            }
        }

        if (dimBackground || !setSplashContent(activity)) {
            setDimContent();
        }
    }

    @Override
    public boolean dispatchTouchEvent(final MotionEvent event) {
        dismiss();
        return super.dispatchTouchEvent(event);
    }

    @Override
    public void onWindowFocusChanged(final boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus) {
            lostFocusOnce = true;
            return;
        }

        if (lostFocusOnce) {
            lostFocusOnce = false;
            hide();
            new Handler(Looper.getMainLooper()).post(this::dismiss);
        }
    }

    private boolean setSplashContent(final Activity activity) {
        final int resourceId = activity.getResources().getIdentifier("splash", "drawable", activity.getPackageName());
        if (resourceId == 0) {
            return false;
        }

        final FrameLayout contentView = fullScreenContentView();
        contentView.setBackgroundColor(Color.WHITE);
        // Use center-crop so the splash keeps its aspect ratio on any window shape (tall cover screens,
        // near-square unfolded inner screens) instead of being stretched like a background drawable.
        final ImageView splashView = new ImageView(getContext());
        splashView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        splashView.setImageResource(resourceId);
        contentView.addView(
            splashView,
            new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        );
        setContentView(contentView);
        return true;
    }

    static int displayCutoutModeFor(final int sdkInt) {
        if (sdkInt >= Build.VERSION_CODES.R) {
            return WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
        }
        if (sdkInt >= Build.VERSION_CODES.P) {
            return WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        }
        return WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_DEFAULT;
    }

    private void setDimContent() {
        final View contentView = fullScreenContentView();
        contentView.setBackgroundColor(DIM_OVERLAY_COLOR);
        setContentView(contentView);
    }

    private FrameLayout fullScreenContentView() {
        final FrameLayout contentView = new FrameLayout(getContext());
        contentView.setLayoutParams(new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        return contentView;
    }
}
