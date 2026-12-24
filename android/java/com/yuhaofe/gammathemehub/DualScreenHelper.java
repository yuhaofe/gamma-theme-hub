package com.yuhaofe.gammathemehub;

import android.app.Activity;
import android.app.ActivityOptions;
import android.app.Application;
import android.app.Presentation;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Point;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.Log;
import android.util.TypedValue;
import android.view.Display;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import java.io.File;
import java.lang.ref.WeakReference;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Dual-screen helper for GammaOS handhelds (both DualStack single tall display
 * and true multi-display devices such as Retroid Pocket Duo / Duo Lite, AYN Thor,
 * and Anbernic RG DS with DualStack disabled).
 *
 * Zero external dependencies: compiles directly against Android platform android.jar.
 */
public final class DualScreenHelper {
    private static final String TAG = "GammaThemeHubDS";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService IMAGE_LOADER = Executors.newSingleThreadExecutor();
    private static final AtomicInteger IMAGE_GEN = new AtomicInteger(0);

    private static volatile boolean installed = false;
    private static volatile WeakReference<Activity> currentActivityRef = new WeakReference<>(null);
    private static volatile ThemePreviewPresentation activePresentation = null;
    private static volatile int presentationDisplayId = -1;
    private static volatile PreviewPayload lastPayload = null;
    private static volatile boolean secondaryEnabled = false;
    private static DisplayManager.DisplayListener displayListener = null;

    private static final class PreviewPayload {
        final String title;
        final String subtitle;
        final String regionTag;
        final String badges;
        final String statusText;
        final int progressPercent;
        final String imagePath;

        PreviewPayload(
                String title,
                String subtitle,
                String regionTag,
                String badges,
                String statusText,
                int progressPercent,
                String imagePath
        ) {
            this.title = title == null ? "" : title;
            this.subtitle = subtitle == null ? "" : subtitle;
            this.regionTag = regionTag == null ? "" : regionTag;
            this.badges = badges == null ? "" : badges;
            this.statusText = statusText == null ? "" : statusText;
            this.progressPercent = progressPercent;
            this.imagePath = imagePath == null ? "" : imagePath;
        }
    }

    private DualScreenHelper() {}

    public static synchronized void install(Context context) {
        if (installed || context == null) {
            return;
        }
        Context appCtx = context.getApplicationContext();
        if (!(appCtx instanceof Application)) {
            return;
        }
        Application app = (Application) appCtx;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                currentActivityRef = new WeakReference<>(activity);
            }

            @Override
            public void onActivityStarted(Activity activity) {
                currentActivityRef = new WeakReference<>(activity);
            }

            @Override
            public void onActivityResumed(Activity activity) {
                currentActivityRef = new WeakReference<>(activity);
                MAIN.post(() -> refreshPresentationOnMain(activity));
            }

            @Override
            public void onActivityPaused(Activity activity) {
                if (currentActivityRef.get() == activity) {
                    MAIN.post(DualScreenHelper::dismissPresentationOnMain);
                }
            }

            @Override
            public void onActivityStopped(Activity activity) {}

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {}

            @Override
            public void onActivityDestroyed(Activity activity) {
                if (currentActivityRef.get() == activity) {
                    currentActivityRef = new WeakReference<>(null);
                    MAIN.post(DualScreenHelper::dismissPresentationOnMain);
                }
            }
        });

        DisplayManager dm = (DisplayManager) appCtx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            displayListener = new DisplayManager.DisplayListener() {
                @Override
                public void onDisplayAdded(int displayId) {
                    MAIN.post(() -> {
                        Activity act = currentActivityRef.get();
                        if (act != null && !act.isFinishing()) {
                            refreshPresentationOnMain(act);
                        }
                    });
                }

                @Override
                public void onDisplayRemoved(int displayId) {
                    if (displayId == presentationDisplayId) {
                        MAIN.post(DualScreenHelper::dismissPresentationOnMain);
                    }
                }

                @Override
                public void onDisplayChanged(int displayId) {
                    MAIN.post(() -> {
                        Activity act = currentActivityRef.get();
                        if (act != null && !act.isFinishing()) {
                            refreshPresentationOnMain(act);
                        }
                    });
                }
            };
            dm.registerDisplayListener(displayListener, MAIN);
        }

        installed = true;
        Log.i(TAG, "DualScreenHelper installed");
    }

    /**
     * Returns JSON describing current Android display topology (callable from any thread via JNI).
     */
    public static String getDisplayInfoJson(Context ctx) {
        install(ctx);
        int displayCount = 1;
        int currentDisplayId = Display.DEFAULT_DISPLAY;
        int currentW = 0;
        int currentH = 0;
        boolean hasSecondary = false;
        int secondaryDisplayId = -1;
        int secondaryW = 0;
        int secondaryH = 0;
        String secondaryName = "";

        try {
            Activity act = currentActivityRef.get();
            Display currentDisplay = getActivityDisplay(act, ctx);
            if (currentDisplay != null) {
                currentDisplayId = currentDisplay.getDisplayId();
                Point p = getRealDisplaySize(currentDisplay);
                currentW = p.x;
                currentH = p.y;
            }

            DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
            if (dm != null) {
                Display[] all = dm.getDisplays();
                displayCount = Math.max(1, all.length);
                Display other = findSecondaryDisplay(dm, currentDisplayId);
                if (other != null) {
                    hasSecondary = true;
                    secondaryDisplayId = other.getDisplayId();
                    Point sp = getRealDisplaySize(other);
                    secondaryW = sp.x;
                    secondaryH = sp.y;
                    secondaryName = other.getName() == null ? "" : other.getName();
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "getDisplayInfoJson error: " + t.getMessage());
        }

        boolean isDualStack = false;
        if (!hasSecondary && currentW > 0 && currentH > 0) {
            float ratio = (float) currentH / (float) currentW;
            // GammaOS DualStack combines two panels vertically:
            // e.g. 640x960 (1.50), 1024x1536 (1.50), 1280x1440 (1.125), 1280x2040 (1.59)
            isDualStack = ratio >= 1.05f && ratio <= 1.78f;
        }

        boolean presActive = activePresentation != null && activePresentation.isShowing();
        String model = (Build.MANUFACTURER == null ? "" : Build.MANUFACTURER + " ")
                + (Build.MODEL == null ? "" : Build.MODEL);

        return "{"
                + "\"displayCount\":" + displayCount + ","
                + "\"hasSecondaryDisplay\":" + hasSecondary + ","
                + "\"isDualStackWindow\":" + isDualStack + ","
                + "\"currentDisplayId\":" + currentDisplayId + ","
                + "\"currentWidth\":" + currentW + ","
                + "\"currentHeight\":" + currentH + ","
                + "\"secondaryDisplayId\":" + secondaryDisplayId + ","
                + "\"secondaryWidth\":" + secondaryW + ","
                + "\"secondaryHeight\":" + secondaryH + ","
                + "\"secondaryName\":\"" + escapeJson(secondaryName) + "\","
                + "\"presentationActive\":" + presActive + ","
                + "\"deviceModel\":\"" + escapeJson(model.trim()) + "\""
                + "}";
    }

    /**
     * Updates or dismisses the native Presentation shown on the secondary Android display.
     */
    public static boolean updateSecondaryDisplay(
            Context ctx,
            boolean enabled,
            String title,
            String subtitle,
            String regionTag,
            String badges,
            String statusText,
            int progressPercent,
            String imagePath
    ) {
        install(ctx);
        secondaryEnabled = enabled;
        lastPayload = new PreviewPayload(
                title, subtitle, regionTag, badges, statusText, progressPercent, imagePath
        );
        MAIN.post(() -> {
            if (!secondaryEnabled) {
                dismissPresentationOnMain();
                return;
            }
            Activity act = currentActivityRef.get();
            if (act != null && !act.isFinishing()) {
                refreshPresentationOnMain(act);
            }
        });
        return true;
    }

    /**
     * Moves the main interactive Activity to the other physical display on 2-display devices
     * and re-attaches the preview Presentation to the opposite display.
     */
    public static boolean swapHardwareDisplays(Context ctx) {
        install(ctx);
        Activity act = currentActivityRef.get();
        if (act == null || act.isFinishing()) {
            return false;
        }
        DisplayManager dm = (DisplayManager) ctx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) {
            return false;
        }
        Display current = getActivityDisplay(act, ctx);
        int currentId = current != null ? current.getDisplayId() : Display.DEFAULT_DISPLAY;
        Display target = findSecondaryDisplay(dm, currentId);
        if (target == null) {
            return false;
        }
        final int targetId = target.getDisplayId();
        MAIN.post(() -> {
            try {
                dismissPresentationOnMain();
                Intent intent = new Intent(act, act.getClass());
                intent.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                                | Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                );
                if (Build.VERSION.SDK_INT >= 26) {
                    ActivityOptions opts = ActivityOptions.makeBasic();
                    opts.setLaunchDisplayId(targetId);
                    act.startActivity(intent, opts.toBundle());
                } else {
                    act.startActivity(intent);
                }
                // Re-attach presentation onto the opposite display once the move settles.
                MAIN.postDelayed(() -> {
                    Activity latest = currentActivityRef.get();
                    if (latest != null && !latest.isFinishing() && secondaryEnabled) {
                        refreshPresentationOnMain(latest);
                    }
                }, 320);
                MAIN.postDelayed(() -> {
                    Activity latest = currentActivityRef.get();
                    if (latest != null && !latest.isFinishing() && secondaryEnabled) {
                        refreshPresentationOnMain(latest);
                    }
                }, 800);
            } catch (Throwable t) {
                Log.w(TAG, "swapHardwareDisplays failed: " + t.getMessage());
            }
        });
        return true;
    }

    private static void refreshPresentationOnMain(Activity act) {
        if (!secondaryEnabled || act == null || act.isFinishing() || act.isDestroyed()) {
            dismissPresentationOnMain();
            return;
        }
        DisplayManager dm = (DisplayManager) act.getSystemService(Context.DISPLAY_SERVICE);
        if (dm == null) {
            dismissPresentationOnMain();
            return;
        }
        Display current = getActivityDisplay(act, act);
        int currentId = current != null ? current.getDisplayId() : Display.DEFAULT_DISPLAY;
        Display other = findSecondaryDisplay(dm, currentId);
        if (other == null) {
            dismissPresentationOnMain();
            return;
        }

        if (activePresentation == null
                || !activePresentation.isShowing()
                || presentationDisplayId != other.getDisplayId()) {
            dismissPresentationOnMain();
            try {
                ThemePreviewPresentation pres = new ThemePreviewPresentation(act, other);
                pres.show();
                activePresentation = pres;
                presentationDisplayId = other.getDisplayId();
            } catch (Throwable t) {
                Log.w(TAG, "Failed to show ThemePreviewPresentation: " + t.getMessage());
                activePresentation = null;
                presentationDisplayId = -1;
                return;
            }
        }

        if (activePresentation != null && lastPayload != null) {
            activePresentation.applyPayload(lastPayload, other);
        }
    }

    private static void dismissPresentationOnMain() {
        ThemePreviewPresentation pres = activePresentation;
        activePresentation = null;
        presentationDisplayId = -1;
        if (pres != null) {
            try {
                if (pres.isShowing()) {
                    pres.dismiss();
                }
            } catch (Throwable ignored) {
            }
        }
    }

    @SuppressWarnings("deprecation")
    private static Display getActivityDisplay(Activity act, Context fallbackCtx) {
        if (act != null) {
            if (Build.VERSION.SDK_INT >= 30) {
                Display d = act.getDisplay();
                if (d != null) return d;
            }
            WindowManager wm = act.getWindowManager();
            if (wm != null) {
                return wm.getDefaultDisplay();
            }
        }
        DisplayManager dm = (DisplayManager) fallbackCtx.getSystemService(Context.DISPLAY_SERVICE);
        if (dm != null) {
            Display[] all = dm.getDisplays();
            if (all.length > 0) return all[0];
        }
        return null;
    }

    @SuppressWarnings("deprecation")
    private static Point getRealDisplaySize(Display display) {
        Point p = new Point();
        if (display != null) {
            display.getRealSize(p);
        }
        return p;
    }

    private static Display findSecondaryDisplay(DisplayManager dm, int currentDisplayId) {
        Display[] displays = dm.getDisplays();
        Display best = null;
        int bestScore = -1;
        for (Display d : displays) {
            if (d.getDisplayId() == currentDisplayId) {
                continue;
            }
            Point p = getRealDisplaySize(d);
            if (p.x < 240 || p.y < 240) {
                continue;
            }
            int score = 0;
            if ((d.getFlags() & Display.FLAG_PRESENTATION) != 0) score += 2;
            if (d.getState() == Display.STATE_ON) score += 4;
            if (score > bestScore) {
                bestScore = score;
                best = d;
            }
        }
        return best;
    }

    private static String escapeJson(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '\\': sb.append("\\\\"); break;
                case '"': sb.append("\\\""); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default:
                    if (c < 0x20) {
                        sb.append(' ');
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }

    /**
     * Native Android Presentation rendered on the secondary screen of dual-display
     * GammaOS handhelds (never steals gamepad/touch focus from the main NSH Activity).
     */
    private static final class ThemePreviewPresentation extends Presentation {
        private ImageView previewImage;
        private TextView emptyHint;
        private TextView headerMeta;
        private TextView titleView;
        private TextView regionBadge;
        private TextView subtitleView;
        private TextView badgesView;
        private LinearLayout progressBox;
        private TextView statusView;
        private ProgressBar progressBar;
        private String loadedPath = "";

        ThemePreviewPresentation(Context outerContext, Display display) {
            super(outerContext, display);
        }

        @Override
        protected void onCreate(Bundle savedInstanceState) {
            super.onCreate(savedInstanceState);
            Window w = getWindow();
            if (w != null) {
                w.addFlags(
                        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                                | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                );
            }

            Context ctx = getContext();
            int pad = dp(ctx, 14);

            LinearLayout root = new LinearLayout(ctx);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(Color.parseColor("#09090B"));
            root.setPadding(pad, dp(ctx, 10), pad, dp(ctx, 12));

            // Top HUD bar
            LinearLayout topBar = new LinearLayout(ctx);
            topBar.setOrientation(LinearLayout.HORIZONTAL);
            topBar.setGravity(Gravity.CENTER_VERTICAL);

            TextView brand = new TextView(ctx);
            brand.setText("Gamma Theme Hub · 双屏预览");
            brand.setTextColor(Color.parseColor("#34D399"));
            brand.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            brand.setTypeface(Typeface.DEFAULT_BOLD);
            LinearLayout.LayoutParams brandLp = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            );
            topBar.addView(brand, brandLp);

            headerMeta = new TextView(ctx);
            headerMeta.setTextColor(Color.parseColor("#A1A1AA"));
            headerMeta.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            topBar.addView(headerMeta);
            root.addView(topBar, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ));

            // Center 3DS Theme Preview container
            FrameLayout previewFrame = new FrameLayout(ctx);
            GradientDrawable frameBg = new GradientDrawable();
            frameBg.setColor(Color.parseColor("#18181B"));
            frameBg.setCornerRadius(dp(ctx, 14));
            frameBg.setStroke(dp(ctx, 1), Color.parseColor("#27272A"));
            previewFrame.setBackground(frameBg);
            previewFrame.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8));

            previewImage = new ImageView(ctx);
            previewImage.setScaleType(ImageView.ScaleType.FIT_CENTER);
            previewFrame.addView(previewImage, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ));

            emptyHint = new TextView(ctx);
            emptyHint.setText("请在另一块屏幕选择 3DS 主题以实时预览");
            emptyHint.setTextColor(Color.parseColor("#71717A"));
            emptyHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            emptyHint.setGravity(Gravity.CENTER);
            previewFrame.addView(emptyHint, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            ));

            LinearLayout.LayoutParams frameLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
            );
            frameLp.topMargin = dp(ctx, 8);
            frameLp.bottomMargin = dp(ctx, 10);
            root.addView(previewFrame, frameLp);

            // Bottom theme info card
            LinearLayout infoCard = new LinearLayout(ctx);
            infoCard.setOrientation(LinearLayout.VERTICAL);
            GradientDrawable cardBg = new GradientDrawable();
            cardBg.setColor(Color.parseColor("#18181B"));
            cardBg.setCornerRadius(dp(ctx, 12));
            cardBg.setStroke(dp(ctx, 1), Color.parseColor("#27272A"));
            infoCard.setBackground(cardBg);
            infoCard.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10));

            LinearLayout titleRow = new LinearLayout(ctx);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            titleView = new TextView(ctx);
            titleView.setTextColor(Color.parseColor("#F4F4F5"));
            titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            titleView.setTypeface(Typeface.DEFAULT_BOLD);
            titleView.setMaxLines(1);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            titleRow.addView(titleView, new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ));

            regionBadge = new TextView(ctx);
            regionBadge.setTextColor(Color.parseColor("#6EE7B7"));
            regionBadge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            regionBadge.setTypeface(Typeface.DEFAULT_BOLD);
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setColor(Color.parseColor("#064E3B"));
            badgeBg.setCornerRadius(dp(ctx, 6));
            regionBadge.setBackground(badgeBg);
            regionBadge.setPadding(dp(ctx, 7), dp(ctx, 2), dp(ctx, 7), dp(ctx, 2));
            LinearLayout.LayoutParams badgeLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            badgeLp.leftMargin = dp(ctx, 8);
            titleRow.addView(regionBadge, badgeLp);
            infoCard.addView(titleRow);

            subtitleView = new TextView(ctx);
            subtitleView.setTextColor(Color.parseColor("#A1A1AA"));
            subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            subtitleView.setMaxLines(1);
            subtitleView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            subLp.topMargin = dp(ctx, 3);
            infoCard.addView(subtitleView, subLp);

            badgesView = new TextView(ctx);
            badgesView.setTextColor(Color.parseColor("#34D399"));
            badgesView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            badgesView.setMaxLines(1);
            badgesView.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            bLp.topMargin = dp(ctx, 2);
            infoCard.addView(badgesView, bLp);

            progressBox = new LinearLayout(ctx);
            progressBox.setOrientation(LinearLayout.VERTICAL);
            progressBox.setVisibility(View.GONE);
            LinearLayout.LayoutParams pBoxLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            );
            pBoxLp.topMargin = dp(ctx, 8);

            statusView = new TextView(ctx);
            statusView.setTextColor(Color.parseColor("#34D399"));
            statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            statusView.setMaxLines(1);
            statusView.setEllipsize(TextUtils.TruncateAt.END);
            progressBox.addView(statusView);

            progressBar = new ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal);
            progressBar.setMax(100);
            LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 6)
            );
            pbLp.topMargin = dp(ctx, 4);
            progressBox.addView(progressBar, pbLp);
            infoCard.addView(progressBox, pBoxLp);

            root.addView(infoCard, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ));

            setContentView(root);
            hideSystemBars();
        }

        void applyPayload(PreviewPayload p, Display display) {
            Point sz = getRealDisplaySize(display);
            headerMeta.setText("Display #" + display.getDisplayId() + " · " + sz.x + "×" + sz.y);

            titleView.setText(p.title.isEmpty() ? "Gamma Theme Hub" : p.title);
            if (p.regionTag.isEmpty()) {
                regionBadge.setVisibility(View.GONE);
            } else {
                regionBadge.setVisibility(View.VISIBLE);
                regionBadge.setText(p.regionTag);
            }

            if (p.subtitle.isEmpty()) {
                subtitleView.setVisibility(View.GONE);
            } else {
                subtitleView.setVisibility(View.VISIBLE);
                subtitleView.setText(p.subtitle);
            }

            if (p.badges.isEmpty()) {
                badgesView.setVisibility(View.GONE);
            } else {
                badgesView.setVisibility(View.VISIBLE);
                badgesView.setText(p.badges);
            }

            if (p.statusText.isEmpty()) {
                progressBox.setVisibility(View.GONE);
            } else {
                progressBox.setVisibility(View.VISIBLE);
                statusView.setText(p.statusText);
                if (p.progressPercent >= 0) {
                    progressBar.setVisibility(View.VISIBLE);
                    progressBar.setProgress(Math.max(5, Math.min(100, p.progressPercent)));
                } else {
                    progressBar.setVisibility(View.GONE);
                }
            }

            if (p.imagePath.isEmpty()) {
                loadedPath = "";
                previewImage.setImageBitmap(null);
                emptyHint.setVisibility(View.VISIBLE);
            } else if (!p.imagePath.equals(loadedPath)) {
                loadedPath = p.imagePath;
                final String targetPath = p.imagePath;
                final int gen = IMAGE_GEN.incrementAndGet();
                final int maxW = Math.max(640, sz.x);
                final int maxH = Math.max(480, sz.y);
                IMAGE_LOADER.execute(() -> {
                    Bitmap bmp = decodeSampledBitmap(targetPath, maxW, maxH);
                    MAIN.post(() -> {
                        if (gen != IMAGE_GEN.get() || !isShowing()) return;
                        if (bmp != null) {
                            previewImage.setImageBitmap(bmp);
                            emptyHint.setVisibility(View.GONE);
                        } else {
                            previewImage.setImageBitmap(null);
                            emptyHint.setVisibility(View.VISIBLE);
                        }
                    });
                });
            }
        }

        private static Bitmap decodeSampledBitmap(String path, int reqW, int reqH) {
            try {
                File f = new File(path);
                if (!f.exists() || f.length() == 0) return null;
                BitmapFactory.Options opts = new BitmapFactory.Options();
                opts.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(path, opts);
                int sample = 1;
                while (opts.outWidth / sample > reqW * 2 || opts.outHeight / sample > reqH * 2) {
                    sample *= 2;
                }
                BitmapFactory.Options decodeOpts = new BitmapFactory.Options();
                decodeOpts.inSampleSize = sample;
                return BitmapFactory.decodeFile(path, decodeOpts);
            } catch (Throwable t) {
                return null;
            }
        }

        @SuppressWarnings("deprecation")
        private void hideSystemBars() {
            Window w = getWindow();
            if (w == null) return;
            if (Build.VERSION.SDK_INT >= 30) {
                w.setDecorFitsSystemWindows(false);
                WindowInsetsController c = w.getInsetsController();
                if (c != null) {
                    c.hide(WindowInsets.Type.systemBars());
                    c.setSystemBarsBehavior(
                            WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    );
                }
            } else {
                w.getDecorView().setSystemUiVisibility(
                        View.SYSTEM_UI_FLAG_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                );
            }
        }

        private static int dp(Context ctx, int value) {
            return Math.round(value * ctx.getResources().getDisplayMetrics().density);
        }
    }
}
