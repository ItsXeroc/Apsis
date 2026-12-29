package org.telegram.ui.Components;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.text.Layout;
import android.text.SpannableStringBuilder;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.animation.OvershootInterpolator;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.Theme;

public class CounterView extends View {

    public CounterDrawable counterDrawable;
    private final Theme.ResourcesProvider resourcesProvider;

    public CounterView(Context context, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        this.resourcesProvider = resourcesProvider;
        setVisibility(View.GONE);
        counterDrawable = new CounterDrawable(this, true, resourcesProvider);
        counterDrawable.updateVisibility = true;
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        counterDrawable.setSize(getMeasuredHeight(), getMeasuredWidth());
    }


    @Override
    protected void onDraw(Canvas canvas) {
        counterDrawable.draw(canvas);
    }


    public void setColors(int textKey, int circleKey) {
        counterDrawable.textColorKey = textKey;
        counterDrawable.circleColorKey = circleKey;
    }

    public void setGravity(int gravity) {
        counterDrawable.gravity = gravity;
    }

    public void setReverse(boolean b) {
        counterDrawable.reverseAnimation = b;
    }

    public void setCount(int count, boolean animated) {
        counterDrawable.setCount(count, animated);
    }

    private int getThemedColor(int key) {
        return Theme.getColor(key, resourcesProvider);
    }

    public static class CounterDrawable {

        private final static int ANIMATION_TYPE_IN = 0;
        private final static int ANIMATION_TYPE_OUT = 1;
        private final static int ANIMATION_TYPE_REPLACE = 2;
        public boolean shortFormat;
        public float circleScale = 1f;

        int animationType = -1;

        public Paint circlePaint;
        public TextPaint textPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        public RectF rectF = new RectF();
        private final Rect digitBounds = new Rect();
        public boolean addServiceGradient;

        int currentCount;
        CharSequence currentText;
        private boolean countAnimationIncrement;
        private ValueAnimator countAnimator;
        public float countChangeProgress = 1f;
        private float countLayoutWidth;
        private StaticLayout countLayout;
        private StaticLayout countOldLayout;
        private StaticLayout countAnimationStableLayout;
        private StaticLayout countAnimationInLayout;

        private int countWidthOld;
        private int countWidth;

        private float getDigitOffsetY(Layout layout, float pillHeight) {
            textPaint.getTextBounds("0", 0, 1, digitBounds);
            return pillHeight / 2f - digitBounds.exactCenterY() - layout.getLineBaseline(0);
        }

        private int circleColor;
        private int textColor;
        private int textColorKey = Theme.key_chat_goDownButtonCounter;
        private int circleColorKey = Theme.key_chat_goDownButtonCounterBackground;

        int lastH;
        int width;
        public int gravity = Gravity.CENTER;
        float countLeft;
        float x;
        public float radius = 11.5f;

        private boolean reverseAnimation;
        public float horizontalPadding;
        private boolean drawBackground = true;

        public boolean updateVisibility;

        private View parent;

        public final static int TYPE_DEFAULT = 0;
        public final static int TYPE_CHAT_PULLING_DOWN = 1;
        public final static int TYPE_CHAT_REACTIONS = 2;

        int type = TYPE_DEFAULT;
        private final Theme.ResourcesProvider resourcesProvider;

        public CounterDrawable(View parent, boolean drawBackground, Theme.ResourcesProvider resourcesProvider) {
            this.parent = parent;
            this.resourcesProvider = resourcesProvider;
            this.drawBackground = drawBackground;
            if (drawBackground) {
                circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                circlePaint.setColor(Color.BLACK);
            }
            textPaint.setTypeface(AndroidUtilities.bold());
            textPaint.setTextSize(AndroidUtilities.dp(13));
        }

        public void setSize(int h, int w) {
            if (h != lastH) {
                int count = currentCount;
                currentCount = -1;
                setCount(count, animationType == ANIMATION_TYPE_IN);
                lastH = h;
            }
            width = w;
        }


        private void drawInternal(Canvas canvas) {
            float size = radius * 2;
            float countTop = (lastH - AndroidUtilities.dp(size)) / 2f;
            updateX(countWidth);
            rectF.set(x, countTop, x + countWidth + AndroidUtilities.dp(radius - 0.5f), countTop + AndroidUtilities.dp(size));
            if (circlePaint != null && drawBackground) {
                boolean needRestore = false;
                if (circleScale != 1f) {
                    canvas.save();
                    canvas.scale(circleScale, circleScale, rectF.centerX(), rectF.centerY());
                    needRestore = true;
                }
                canvas.drawRoundRect(rectF, radius * AndroidUtilities.density, radius * AndroidUtilities.density, circlePaint);
                if (addServiceGradient && Theme.hasGradientService()) {
                    canvas.drawRoundRect(rectF, radius * AndroidUtilities.density, radius * AndroidUtilities.density, Theme.chat_actionBackgroundGradientDarkenPaint);
                }
                if (needRestore) {
                    canvas.restore();
                }
            }
            if (countLayout != null) {
                canvas.save();
                canvas.translate(countLeft, countTop + getDigitOffsetY(countLayout, AndroidUtilities.dp(size)));
                countLayout.draw(canvas);
                canvas.restore();
            }
        }

        public void setCount(int count, boolean animated) {
            setText(getStringOfCCount(count), animated, count, false);
        }

        public void setText(CharSequence text, boolean animated) {
            setText(text, animated, 1, true);
        }

        public void setText(CharSequence text, boolean animated, int count, boolean isText) {
            if (TextUtils.equals(text, currentText)) {
                return;
            }
            if (countAnimator != null) {
                countAnimator.cancel();
                countAnimator = null;
            }
            if (count > 0 && updateVisibility && parent != null) {
                parent.setVisibility(View.VISIBLE);
            }
            if (Math.abs(count - currentCount) > 99) {
                animated = false;
            }
            if (!animated) {
                currentCount = count;
                currentText = text;
                countOldLayout = null;
                countAnimationStableLayout = null;
                countAnimationInLayout = null;
                countChangeProgress = 1f;
                animationType = -1;
                if (count == 0) {
                    if (updateVisibility && parent != null) {
                        parent.setVisibility(View.GONE);
                    }
                    return;
                }
                CharSequence newStr = text;
                countWidth = Math.max(AndroidUtilities.dp(12), (int) Math.ceil(textPaint.measureText(newStr.toString())));
                countLayout = new StaticLayout(newStr, textPaint, countWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
                countLayoutWidth = countLayout.getLineCount() >= 1 ? countLayout.getLineWidth(0) : 0;
                if (parent != null) {
                    parent.invalidate();
                }
                return;
            }
            CharSequence newStr = text;
            int newWidth = count > 0 ? Math.max(AndroidUtilities.dp(12), (int) Math.ceil(textPaint.measureText(newStr.toString()))) : countWidth;

            countChangeProgress = 0f;
            final ValueAnimator animator = ValueAnimator.ofFloat(0, 1f);
            countAnimator = animator;
            animator.addUpdateListener(valueAnimator -> {
                if (valueAnimator != countAnimator) {
                    return;
                }
                countChangeProgress = (float) valueAnimator.getAnimatedValue();
                if (parent != null) {
                    parent.invalidate();
                }
            });
            animator.addListener(new AnimatorListenerAdapter() {
                private boolean canceled;

                @Override
                public void onAnimationCancel(Animator animation) {
                    canceled = true;
                }

                @Override
                public void onAnimationEnd(Animator animation) {
                    if (canceled || animation != countAnimator) {
                        return;
                    }
                    countAnimator = null;
                    countChangeProgress = 1f;
                    countOldLayout = null;
                    countAnimationStableLayout = null;
                    countAnimationInLayout = null;
                    if (parent != null) {
                        if (currentCount == 0 && updateVisibility) {
                            parent.setVisibility(View.GONE);
                        }
                        parent.invalidate();
                    }
                    animationType = -1;
                }
            });
            if (currentCount <= 0) {
                animationType = ANIMATION_TYPE_IN;
                animator.setDuration(220);
                animator.setInterpolator(new OvershootInterpolator());
            } else if (count == 0) {
                animationType = ANIMATION_TYPE_OUT;
                animator.setDuration(150);
                animator.setInterpolator(CubicBezierInterpolator.DEFAULT);
            } else {
                animationType = ANIMATION_TYPE_REPLACE;
                animator.setDuration(200);
                animator.setInterpolator(CubicBezierInterpolator.EASE_OUT);
            }
            countOldLayout = null;
            countAnimationStableLayout = null;
            countAnimationInLayout = null;
            if (countLayout != null) {
                CharSequence oldStr = currentText;

                if (oldStr != null && oldStr.length() == newStr.length() && !isText) {
                    SpannableStringBuilder oldSpannableStr = new SpannableStringBuilder(oldStr);
                    SpannableStringBuilder newSpannableStr = new SpannableStringBuilder(newStr);
                    SpannableStringBuilder stableStr = new SpannableStringBuilder(newStr);
                    for (int i = 0; i < oldStr.length(); i++) {
                        if (oldStr.charAt(i) == newStr.charAt(i)) {
                            oldSpannableStr.setSpan(new EmptyStubSpan(), i, i + 1, 0);
                            newSpannableStr.setSpan(new EmptyStubSpan(), i, i + 1, 0);
                        } else {
                            stableStr.setSpan(new EmptyStubSpan(), i, i + 1, 0);
                        }
                    }

                    int oldWidth = Math.max(AndroidUtilities.dp(12), (int) Math.ceil(textPaint.measureText(oldStr.toString())));
                    int spanWidth = Math.max(oldWidth, newWidth);
                    countOldLayout = new StaticLayout(oldSpannableStr, textPaint, spanWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
                    countAnimationStableLayout = new StaticLayout(stableStr, textPaint, spanWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
                    countAnimationInLayout = new StaticLayout(newSpannableStr, textPaint, spanWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
                } else {
                    countOldLayout = countLayout;
                }
            }
            countWidthOld = countWidth;
            countAnimationIncrement = count > currentCount;
            if (count > 0) {
                countWidth = newWidth;
                countLayout = new StaticLayout(newStr, textPaint, countWidth, Layout.Alignment.ALIGN_CENTER, 1.0f, 0.0f, false);
                countLayoutWidth = countLayout.getLineCount() >= 1 ? countLayout.getLineWidth(0) : 0;
            }

            currentCount = count;
            currentText = newStr;
            animator.start();
            if (parent != null) {
                parent.invalidate();
            }
        }

        public int getCurrentWidth() {
            return (int) Math.ceil(countLayoutWidth);
        }

        private String getStringOfCCount(int count) {
            if (shortFormat) {
                return AndroidUtilities.formatWholeNumber(count, 0);
            }
            return String.valueOf(count);
        }

        public void draw(Canvas canvas) {
            if (type != TYPE_CHAT_PULLING_DOWN && type != TYPE_CHAT_REACTIONS) {
                int textColor = getThemedColor(textColorKey);
                int circleColor = getThemedColor(circleColorKey);
                if (this.textColor != textColor) {
                    this.textColor = textColor;
                    textPaint.setColor(textColor);
                }
                if (circlePaint != null && this.circleColor != circleColor) {
                    this.circleColor = circleColor;
                    circlePaint.setColor(circleColor);
                }
            }
            if (countChangeProgress != 1f) {
                if (animationType == ANIMATION_TYPE_IN || animationType == ANIMATION_TYPE_OUT) {
                    updateX(countWidth);
                    float cx = countLeft + countWidth / 2f;
                    float cy = lastH / 2f;
                    canvas.save();
                    float progress = animationType == ANIMATION_TYPE_IN ? countChangeProgress : (1f - countChangeProgress);
                    canvas.scale(progress, progress, cx, cy);
                    drawInternal(canvas);
                    canvas.restore();
                } else {
                    float progress = countChangeProgress;
                    float pillHeight = AndroidUtilities.dp(radius * 2);
                    float countTop = (lastH - pillHeight) / 2f;
                    float countWidth;
                    if (this.countWidth == this.countWidthOld) {
                        countWidth = this.countWidth;
                    } else {
                        countWidth = this.countWidth * progress + this.countWidthOld * (1f - progress);
                    }
                    updateX(countWidth);

                    float scale = 1f;
                    if (countAnimationIncrement) {
                        if (countChangeProgress <= 0.5f) {
                            scale += 0.1f * CubicBezierInterpolator.EASE_OUT.getInterpolation(countChangeProgress * 2);
                        } else {
                            scale += 0.1f * CubicBezierInterpolator.EASE_IN.getInterpolation((1f - (countChangeProgress - 0.5f) * 2));
                        }
                    }

                    rectF.set(x, countTop, x + countWidth + AndroidUtilities.dp(radius - 0.5f), countTop + pillHeight);
                    canvas.save();
                    canvas.scale(scale, scale, rectF.centerX(), rectF.centerY());
                    boolean needRestore = false;
                    if (circleScale != 1f) {
                        needRestore = true;
                        canvas.save();
                        canvas.scale(circleScale, circleScale, rectF.centerX(), rectF.centerY());
                    }
                    if (drawBackground && circlePaint != null) {
                        canvas.drawRoundRect(rectF, radius * AndroidUtilities.density, radius * AndroidUtilities.density, circlePaint);
                        if (addServiceGradient && Theme.hasGradientService()) {
                            canvas.drawRoundRect(rectF, radius * AndroidUtilities.density, radius * AndroidUtilities.density, Theme.chat_actionBackgroundGradientDarkenPaint);
                        }
                    }
                    if (needRestore) {
                        canvas.restore();
                    }
                    canvas.clipRect(rectF);

                    boolean increment = reverseAnimation != countAnimationIncrement;
                    float rollDistance = AndroidUtilities.dp(13);
                    if (countAnimationInLayout != null) {
                        float dx = (countWidth - countAnimationInLayout.getWidth()) / 2f;
                        canvas.save();
                        canvas.translate(countLeft + dx, countTop + getDigitOffsetY(countAnimationInLayout, pillHeight) + (increment ? rollDistance : -rollDistance) * (1f - progress));
                        textPaint.setAlpha((int) (255 * progress));
                        countAnimationInLayout.draw(canvas);
                        canvas.restore();
                    } else if (countLayout != null) {
                        canvas.save();
                        canvas.translate(countLeft, countTop + getDigitOffsetY(countLayout, pillHeight) + (increment ? rollDistance : -rollDistance) * (1f - progress));
                        textPaint.setAlpha((int) (255 * progress));
                        countLayout.draw(canvas);
                        canvas.restore();
                    }

                    if (countOldLayout != null) {
                        float dx = (countWidth - countOldLayout.getWidth()) / 2f;
                        canvas.save();
                        canvas.translate(countLeft + dx, countTop + getDigitOffsetY(countOldLayout, pillHeight) + (increment ? -rollDistance : rollDistance) * progress);
                        textPaint.setAlpha((int) (255 * (1f - progress)));
                        countOldLayout.draw(canvas);
                        canvas.restore();
                    }

                    if (countAnimationStableLayout != null) {
                        float dx = (countWidth - countAnimationStableLayout.getWidth()) / 2f;
                        canvas.save();
                        canvas.translate(countLeft + dx, countTop + getDigitOffsetY(countAnimationStableLayout, pillHeight));
                        textPaint.setAlpha(255);
                        countAnimationStableLayout.draw(canvas);
                        canvas.restore();
                    }
                    textPaint.setAlpha(255);
                    canvas.restore();
                }
            } else {
                drawInternal(canvas);
            }
        }

        public void updateBackgroundRect() {
            float pillHeight = AndroidUtilities.dp(radius * 2);
            float padWidth = AndroidUtilities.dp(radius - 0.5f);
            float countTop = (lastH - pillHeight) / 2f;
            if (countChangeProgress != 1f) {
                if (animationType == ANIMATION_TYPE_IN || animationType == ANIMATION_TYPE_OUT) {
                    updateX(countWidth);
                    rectF.set(x, countTop, x + countWidth + padWidth, countTop + pillHeight);
                } else {
                    float progress = countChangeProgress;
                    float countWidth;
                    if (this.countWidth == this.countWidthOld) {
                        countWidth = this.countWidth;
                    } else {
                        countWidth = this.countWidth * progress + this.countWidthOld * (1f - progress);
                    }
                    updateX(countWidth);
                    rectF.set(x, countTop, x + countWidth + padWidth, countTop + pillHeight);
                }
            } else {
                updateX(countWidth);
                rectF.set(x, countTop, x + countWidth + padWidth, countTop + pillHeight);
            }
        }

        private void updateX(float countWidth) {
            float padding = drawBackground ? AndroidUtilities.dp(5.5f) : 0f;
            if (gravity == Gravity.RIGHT) {
                countLeft = width - padding;
                if (horizontalPadding != 0) {
                    countLeft -= Math.max(horizontalPadding + countWidth / 2f, countWidth);
                } else {
                    countLeft -= countWidth;
                }
            } else if (gravity == Gravity.LEFT) {
                countLeft = padding;
            } else {
                countLeft = (int) ((width - countWidth) / 2f);
            }
            x = countLeft - padding;
        }

        public float getCenterX() {
            updateX(countWidth);
            return countLeft + countWidth / 2f;
        }

        public void setType(int type) {
            this.type = type;
        }

        public void setParent(View parent) {
            this.parent = parent;
        }

        protected int getThemedColor(int key) {
            return Theme.getColor(key, resourcesProvider);
        }

        public int getWidth() {
            return currentCount == 0 ? 0 : (countWidth + AndroidUtilities.dp(radius - 0.5f));
        }
    }

    public float getEnterProgress() {
        if (counterDrawable.countChangeProgress != 1f && (counterDrawable.animationType == CounterDrawable.ANIMATION_TYPE_IN || counterDrawable.animationType == CounterDrawable.ANIMATION_TYPE_OUT)) {
            if (counterDrawable.animationType == CounterDrawable.ANIMATION_TYPE_IN) {
                return counterDrawable.countChangeProgress;
            } else {
                return 1f - counterDrawable.countChangeProgress;
            }
        } else {
            return counterDrawable.currentCount == 0 ? 0 : 1f;
        }
    }

    public boolean isInOutAnimation() {
        return counterDrawable.animationType == CounterDrawable.ANIMATION_TYPE_IN || counterDrawable.animationType == CounterDrawable.ANIMATION_TYPE_OUT;
    }

}
