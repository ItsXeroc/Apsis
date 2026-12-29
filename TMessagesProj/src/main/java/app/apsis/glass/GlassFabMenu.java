package app.apsis.glass;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.SharedConfig;
import org.telegram.messenger.Utilities;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.CubicBezierInterpolator;
import org.telegram.ui.Components.LayoutHelper;

import java.util.List;

public class GlassFabMenu extends FrameLayout {

    public static final class Item {
        public final int iconRes;
        public final CharSequence title;
        public final Runnable action;
        public final boolean dividerBefore;

        public Item(int iconRes, CharSequence title, Runnable action, boolean dividerBefore) {
            this.iconRes = iconRes;
            this.title = title;
            this.action = action;
            this.dividerBefore = dividerBefore;
        }
    }

    private static final String GLASS_SHADER = ""
            + "uniform float2 iResolution;\n"
            + "uniform float iRadius;\n"
            + "uniform half4 iBaseColor;\n"
            + "uniform half4 iAccentColor;\n"
            + "uniform float iDark;\n"
            + "half4 main(float2 fragCoord) {\n"
            + "    float2 halfSize = iResolution * 0.5;\n"
            + "    float2 p = fragCoord - halfSize;\n"
            + "    float r = min(iRadius, min(halfSize.x, halfSize.y));\n"
            + "    float2 q = abs(p) - halfSize + r;\n"
            + "    float dist = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;\n"
            + "    float mask = 1.0 - smoothstep(-1.0, 1.0, dist);\n"
            + "    if (mask <= 0.001) {\n"
            + "        return half4(0.0);\n"
            + "    }\n"
            + "    float2 uv = fragCoord / max(iResolution, float2(1.0));\n"
            + "    float rim = smoothstep(-2.4, -0.4, dist) * (1.0 - smoothstep(-0.4, 0.8, dist));\n"
            + "    float topLeft = clamp(1.0 - (uv.x * 0.55 + uv.y * 0.85), 0.0, 1.0);\n"
            + "    float innerGlow = exp(min(dist * 0.09, 0.0)) * (0.05 + 0.08 * topLeft);\n"
            + "    half3 glareRgb = mix(half3(1.0), iAccentColor.rgb, 0.48);\n"
            + "    half3 rgb = iBaseColor.rgb + glareRgb * half(innerGlow * (0.6 + 0.4 * iDark));\n"
            + "    rgb = mix(rgb, glareRgb, half(rim * (0.28 + 0.36 * topLeft)));\n"
            + "    half alpha = clamp(iBaseColor.a + half(rim * 0.16), 0.0, 1.0) * half(mask);\n"
            + "    return half4(rgb * alpha, alpha);\n"
            + "}\n";

    private static final float CARD_RADIUS_DP = 20f;
    private static final float SNAPSHOT_SCALE = 0.14f;

    private final ViewGroup host;
    private final View anchor;
    private final Runnable onDismissed;
    private final ImageView backdropView;
    private final View scrimView;
    private final GlassCardView cardView;
    private Bitmap backdropBitmap;
    private ValueAnimator animator;
    private boolean dismissing;
    private float progress;

    public static GlassFabMenu show(
            @NonNull ViewGroup host,
            @NonNull View anchor,
            @NonNull List<Item> items,
            Theme.ResourcesProvider resourcesProvider,
            Runnable onDismissed
    ) {
        GlassFabMenu menu = new GlassFabMenu(host.getContext(), host, anchor, items, resourcesProvider, onDismissed);
        host.addView(menu, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));
        anchor.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        menu.animateIn();
        return menu;
    }

    private GlassFabMenu(
            Context context,
            ViewGroup host,
            View anchor,
            List<Item> items,
            Theme.ResourcesProvider resourcesProvider,
            Runnable onDismissed
    ) {
        super(context);
        this.host = host;
        this.anchor = anchor;
        this.onDismissed = onDismissed;

        setFocusable(true);
        setFocusableInTouchMode(true);
        setClickable(true);

        backdropView = new ImageView(context);
        backdropView.setScaleType(ImageView.ScaleType.FIT_XY);
        backdropView.setAlpha(0f);
        captureBackdrop();
        addView(backdropView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        scrimView = new View(context);
        scrimView.setBackgroundColor(Theme.isCurrentThemeDark() ? 0x66000000 : 0x40000000);
        scrimView.setAlpha(0f);
        scrimView.setOnClickListener(v -> dismiss(true));
        addView(scrimView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        boolean isDark = Theme.isCurrentThemeDark();
        int accentColor = resolveColor(Theme.key_chats_actionBackground, resourcesProvider, 0xFFF5B82E);
        int baseColor = isDark
                ? ColorUtils.setAlphaComponent(0xFF141418, 218)
                : ColorUtils.setAlphaComponent(0xFFFFFFFF, 230);
        int textColor = isDark ? 0xFFF5F3ED : 0xFF141418;
        int dividerColor = isDark ? 0x1AFFFFFF : 0x14000000;
        int selectorColor = ColorUtils.setAlphaComponent(accentColor, isDark ? 42 : 30);

        cardView = new GlassCardView(context, baseColor, accentColor, isDark);
        cardView.setOrientation(LinearLayout.VERTICAL);
        cardView.setPadding(0, AndroidUtilities.dp(6), 0, AndroidUtilities.dp(6));
        cardView.setElevation(AndroidUtilities.dp(12));
        cardView.setClickable(true);

        for (Item item : items) {
            if (item.dividerBefore) {
                View divider = new View(context);
                divider.setBackgroundColor(dividerColor);
                LinearLayout.LayoutParams dlp = LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 4, 16, 4);
                dlp.height = Math.max(1, AndroidUtilities.dp(0.6f));
                cardView.addView(divider, dlp);
            }
            cardView.addView(createRow(context, item, accentColor, textColor, selectorColor),
                    LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 46));
        }

        int cardWidth = Math.min(AndroidUtilities.dp(236), Math.max(AndroidUtilities.dp(180), host.getWidth() - AndroidUtilities.dp(32)));
        FrameLayout.LayoutParams clp = new FrameLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT);
        clp.gravity = Gravity.TOP | Gravity.LEFT;
        addView(cardView, clp);

        cardView.setAlpha(0f);
        cardView.setScaleX(0.84f);
        cardView.setScaleY(0.84f);
        positionCard(cardWidth);
    }

    private View createRow(Context context, Item item, int accentColor, int textColor, int selectorColor) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(AndroidUtilities.dp(16), 0, AndroidUtilities.dp(16), 0);
        row.setBackground(Theme.createSelectorDrawable(selectorColor, Theme.RIPPLE_MASK_ALL));
        row.setOnClickListener(v -> {
            Runnable action = item.action;
            dismiss(false);
            if (action != null) {
                action.run();
            }
        });

        ImageView icon = new ImageView(context);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        Drawable drawable = ContextCompat.getDrawable(context, item.iconRes);
        if (drawable != null) {
            drawable = drawable.mutate();
            drawable.setTint(accentColor);
            icon.setImageDrawable(drawable);
        }

        TextView label = new TextView(context);
        label.setText(item.title);
        label.setTextColor(textColor);
        label.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        label.setTypeface(AndroidUtilities.getTypeface(AndroidUtilities.TYPEFACE_ROBOTO_MEDIUM));
        label.setSingleLine(true);

        if (LocaleController.isRTL) {
            label.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
            row.addView(label, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
            row.addView(icon, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL));
        } else {
            label.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
            row.addView(icon, LayoutHelper.createLinear(22, 22, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));
            row.addView(label, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        }
        return row;
    }

    private void positionCard(int cardWidth) {
        int hostW = host.getWidth();
        int hostH = host.getHeight();
        if (hostW <= 0 || hostH <= 0) {
            return;
        }
        int[] hostLoc = new int[2];
        int[] anchorLoc = new int[2];
        host.getLocationInWindow(hostLoc);
        anchor.getLocationInWindow(anchorLoc);

        int anchorLeft = anchorLoc[0] - hostLoc[0];
        int anchorTop = anchorLoc[1] - hostLoc[1];
        int anchorRight = anchorLeft + anchor.getWidth();
        int margin = AndroidUtilities.dp(12);

        cardView.measure(
                MeasureSpec.makeMeasureSpec(cardWidth, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(Math.max(0, hostH - margin * 2), MeasureSpec.AT_MOST)
        );
        int cardH = cardView.getMeasuredHeight();

        int left = LocaleController.isRTL ? anchorLeft : anchorRight - cardWidth;
        left = Math.max(margin, Math.min(left, hostW - cardWidth - margin));

        int top = anchorTop - cardH - AndroidUtilities.dp(12);
        top = Math.max(margin + AndroidUtilities.statusBarHeight, Math.min(top, hostH - cardH - margin));

        FrameLayout.LayoutParams lp = (FrameLayout.LayoutParams) cardView.getLayoutParams();
        lp.leftMargin = left;
        lp.topMargin = top;
        cardView.setLayoutParams(lp);
        cardView.setPivotX(LocaleController.isRTL ? 0f : cardWidth);
        cardView.setPivotY(cardH);
    }

    private void captureBackdrop() {
        if (SharedConfig.getDevicePerformanceClass() == SharedConfig.PERFORMANCE_CLASS_LOW) {
            return;
        }
        int w = host.getWidth();
        int h = host.getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        int bw = Math.max(16, Math.round(w * SNAPSHOT_SCALE));
        int bh = Math.max(16, Math.round(h * SNAPSHOT_SCALE));
        try {
            Bitmap bmp = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bmp);
            canvas.scale(SNAPSHOT_SCALE, SNAPSHOT_SCALE);
            host.draw(canvas);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                backdropView.setImageBitmap(bmp);
                backdropView.setRenderEffect(RenderEffect.createBlurEffect(10f, 10f, Shader.TileMode.CLAMP));
            } else {
                Utilities.stackBlurBitmap(bmp, 6);
                backdropView.setImageBitmap(bmp);
            }
            backdropBitmap = bmp;
        } catch (Throwable ignored) {
            backdropBitmap = null;
        }
    }

    private void animateIn() {
        requestFocus();
        startAnimationTo(1f, false);
    }

    public void dismiss(boolean animated) {
        if (dismissing) {
            return;
        }
        dismissing = true;
        if (!animated) {
            cleanup();
            return;
        }
        startAnimationTo(0f, true);
    }

    private void startAnimationTo(float target, boolean removeAtEnd) {
        if (animator != null) {
            animator.cancel();
        }
        final float from = progress;
        ValueAnimator anim = ValueAnimator.ofFloat(from, target);
        animator = anim;
        anim.setDuration(removeAtEnd ? 150 : 200);
        anim.setInterpolator(CubicBezierInterpolator.EASE_OUT_QUINT);
        anim.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            applyProgress(progress);
        });
        anim.addListener(new AnimatorListenerAdapter() {
            private boolean canceled;

            @Override
            public void onAnimationCancel(Animator animation) {
                canceled = true;
            }

            @Override
            public void onAnimationEnd(Animator animation) {
                if (canceled) {
                    return;
                }
                if (removeAtEnd) {
                    cleanup();
                }
            }
        });
        anim.start();
    }

    private void applyProgress(float p) {
        scrimView.setAlpha(p);
        backdropView.setAlpha(backdropBitmap != null ? p : 0f);
        cardView.setAlpha(p);
        float s = 0.84f + 0.16f * p;
        cardView.setScaleX(s);
        cardView.setScaleY(s);
        cardView.setTranslationY(AndroidUtilities.dp(10) * (1f - p));
    }

    private void cleanup() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            backdropView.setRenderEffect(null);
        }
        backdropView.setImageDrawable(null);
        if (backdropBitmap != null) {
            if (!backdropBitmap.isRecycled()) {
                backdropBitmap.recycle();
            }
            backdropBitmap = null;
        }
        if (getParent() instanceof ViewGroup) {
            ((ViewGroup) getParent()).removeView(this);
        }
        if (onDismissed != null) {
            onDismissed.run();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
        if (backdropBitmap != null && !backdropBitmap.isRecycled()) {
            backdropBitmap.recycle();
            backdropBitmap = null;
        }
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP) {
            dismiss(true);
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private static int resolveColor(int key, Theme.ResourcesProvider provider, int fallback) {
        int c = Theme.getColor(key, provider);
        return c == 0 ? fallback : c;
    }

    private static final class GlassCardView extends LinearLayout {
        private final float radiusPx = AndroidUtilities.dp(CARD_RADIUS_DP);
        private final int baseColor;
        private final int accentColor;
        private final boolean isDark;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private RuntimeShader runtimeShader;

        GlassCardView(Context context, int baseColor, int accentColor, boolean isDark) {
            super(context);
            this.baseColor = baseColor;
            this.accentColor = accentColor;
            this.isDark = isDark;
            setWillNotDraw(false);
            borderPaint.setStyle(Paint.Style.STROKE);
            borderPaint.setStrokeWidth(AndroidUtilities.dpf2(1f));
            borderPaint.setColor(ColorUtils.setAlphaComponent(accentColor, isDark ? 92 : 68));

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    && SharedConfig.getDevicePerformanceClass() != SharedConfig.PERFORMANCE_CLASS_LOW) {
                try {
                    runtimeShader = new RuntimeShader(GLASS_SHADER);
                    runtimeShader.setFloatUniform(
                            "iBaseColor",
                            Color.red(baseColor) / 255f,
                            Color.green(baseColor) / 255f,
                            Color.blue(baseColor) / 255f,
                            Color.alpha(baseColor) / 255f
                    );
                    runtimeShader.setFloatUniform(
                            "iAccentColor",
                            Color.red(accentColor) / 255f,
                            Color.green(accentColor) / 255f,
                            Color.blue(accentColor) / 255f,
                            1f
                    );
                    runtimeShader.setFloatUniform("iDark", isDark ? 1f : 0f);
                    paint.setShader(runtimeShader);
                } catch (Throwable ignored) {
                    runtimeShader = null;
                    paint.setColor(baseColor);
                }
            } else {
                paint.setColor(baseColor);
            }

            setOutlineProvider(new ViewOutlineProvider() {
                @Override
                public void getOutline(View view, android.graphics.Outline outline) {
                    outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radiusPx);
                }
            });
            setClipToOutline(true);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) {
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && runtimeShader != null) {
                runtimeShader.setFloatUniform("iResolution", w, h);
                runtimeShader.setFloatUniform("iRadius", radiusPx);
                canvas.drawRect(0, 0, w, h, paint);
            } else {
                rect.set(0, 0, w, h);
                canvas.drawRoundRect(rect, radiusPx, radiusPx, paint);
                float inset = borderPaint.getStrokeWidth() / 2f;
                rect.inset(inset, inset);
                canvas.drawRoundRect(rect, radiusPx - inset, radiusPx - inset, borderPaint);
            }
            super.onDraw(canvas);
        }
    }
}
