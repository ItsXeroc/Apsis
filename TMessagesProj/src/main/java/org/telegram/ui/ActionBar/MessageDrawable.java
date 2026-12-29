package org.telegram.ui.ActionBar;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LightingColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.NinePatchDrawable;

import androidx.core.graphics.ColorUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.SharedConfig;
import org.telegram.utils.wallpaper.drawable.MotionBackgroundDrawable;
import org.telegram.ui.Components.blur3.utils.NinePatchBuilder;

import java.nio.ByteBuffer;
import java.util.Arrays;

public class MessageDrawable extends Drawable {

    private Shader gradientShader;
    private int currentBackgroundHeight;
    public Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Paint selectedPaint;
    private int currentColor;
    private int currentGradientColor1;
    private int currentGradientColor2;
    private int currentGradientColor3;
    private boolean currentAnimateGradient;

    private RectF rect = new RectF();
    private Matrix matrix = new Matrix();
    private int currentType;
    public boolean isSelected;
    private Path path;

    public Path getPath() {
        return path;
    }

    private Rect backupRect = new Rect();

    private Theme.ResourcesProvider resourcesProvider;
    private final boolean isOut;

    private int topY;
    private boolean isTopNear;
    private boolean isBottomNear;
    private boolean botButtonsBottom;
    public boolean themePreview;

    public static MotionBackgroundDrawable[] motionBackground = new MotionBackgroundDrawable[3];

    public Integer overrideColor = null;
    public boolean shadow = true;
    private int[] currentShadowDrawableRadius = new int[]{-1, -1, -1, -1};
    private Bitmap[] shadowDrawableBitmap = new Bitmap[4];
    private Drawable[] shadowDrawable = new Drawable[4];
    private int[] shadowDrawableColor = new int[]{0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff};

    private int[][] currentBackgroundDrawableRadius = new int[][]{
            {-1, -1, -1, -1},
            {-1, -1, -1, -1},
            {-1, -1, -1, -1},
            {-1, -1, -1, -1}
    };
    private Drawable[][] backgroundDrawable = new Drawable[4][4];
    private int[][] backgroundDrawableColor = new int[][]{
            {0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff},
            {0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff},
            {0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff},
            {0xffffffff, 0xffffffff, 0xffffffff, 0xffffffff}
    };
    private boolean[][] backgroundDrawableNoTail = new boolean[4][4];
    private boolean[][] backgroundDrawableIosTail = new boolean[4][4];
    private boolean[][] backgroundDrawableBubbleStroke = new boolean[4][4];
    private int[][] backgroundDrawableOutset = new int[4][4];
    private int[] shadowDrawableOutset = new int[]{-1, -1, -1, -1};
    private boolean[] shadowDrawableIosTail = new boolean[4];
    private boolean[] shadowDrawableNoTail = new boolean[4];
    private int transitionDrawableOutset = -1;
    private boolean transitionDrawableIosTail;
    private boolean transitionDrawableNoTail;

    private Paint bubbleStrokePaint;
    private static final ColorFilter STROKE_DARKEN = new LightingColorFilter(0xD1D1D1, 0);
    private static final ColorFilter STROKE_LIGHTEN = new LightingColorFilter(0xCCCCCC, 0x333333);
    private boolean iosTailStarted;
    private final float[] iosTailParams = new float[14];

    public static final int TYPE_TEXT = 0;
    public static final int TYPE_MEDIA = 1;
    public static final int TYPE_PREVIEW = 2;

    Drawable transitionDrawable;
    int transitionDrawableColor;
    private int alpha;
    private boolean drawFullBubble;

    public MessageDrawable crossfadeFromDrawable;
    public float crossfadeProgress;
    public boolean isCrossfadeBackground;
    public boolean lastDrawWithShadow;
    private Bitmap crosfadeFromBitmap;
    private Shader crosfadeFromBitmapShader;

    PathDrawParams pathDrawCacheParams;
    private int overrideRoundRadius;
    private float overrideRounding;
    public boolean forceInvalidatePath;

    public MessageDrawable(int type, boolean out, boolean selected) {
        this(type, out, selected, null);
    }

    /** TYPE_MEDIA bubbles have no tail inset: the body spans the bounds minus the padding on both sides */
    public boolean isMediaType() {
        return currentType == TYPE_MEDIA;
    }

    public MessageDrawable(int type, boolean out, boolean selected, Theme.ResourcesProvider resourcesProvider) {
        super();
        this.resourcesProvider = resourcesProvider;
        isOut = out;
        currentType = type;
        isSelected = selected;
        path = new Path();
        selectedPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        alpha = 255;
    }

    // compact mode: incoming bubbles are not drawn, outgoing ones are a solid tint without gradient or shadow
    // the cached bubble bitmap is rendered through draw(), and must not be left empty by compact mode
    private boolean renderingBackgroundCache;

    private boolean isCompact() {
        return Theme.isCompactMode(resourcesProvider) && currentType != TYPE_PREVIEW && overrideColor == null;
    }

    private int getCompactOutColor() {
        int color = getColor(Theme.key_chat_compact_outBackground);
        if (isSelected) {
            color = ColorUtils.setAlphaComponent(color, Math.min(0xFF, Color.alpha(color) * 2));
        }
        return ColorUtils.compositeColors(color, getColor(Theme.key_chat_compact_background));
    }

    public boolean hasGradient() {
        return gradientShader != null && Theme.shouldDrawGradientIcons;
    }

    public void applyMatrixScale() {
        if (gradientShader instanceof BitmapShader) {
            if (isCrossfadeBackground && crosfadeFromBitmap != null) {
                int num = currentType == TYPE_PREVIEW ? 1 : 0;
                float scaleW = (crosfadeFromBitmap.getWidth() / (float) motionBackground[num].getBounds().width());
                float scaleH = (crosfadeFromBitmap.getHeight() / (float) motionBackground[num].getBounds().height());
                float scale = 1.0f / Math.min(scaleW, scaleH);
                matrix.postScale(scale, scale);
            } else {
                int num;
                if (themePreview) {
                    num = 2;
                } else {
                    num = currentType == TYPE_PREVIEW ? 1 : 0;
                }
                Bitmap bitmap = motionBackground[num].getBitmap();
                float scaleW = (bitmap.getWidth() / (float) motionBackground[num].getBounds().width());
                float scaleH = (bitmap.getHeight() / (float) motionBackground[num].getBounds().height());
                float scale = 1.0f / Math.min(scaleW, scaleH);
                matrix.postScale(scale, scale);
            }
        }
    }

    public Shader getGradientShader() {
        return gradientShader;
    }

    public Matrix getMatrix() {
        return matrix;
    }

    protected int getColor(int key) {
        if (currentType == TYPE_PREVIEW) {
            return Theme.getColor(key);
        }
        if (resourcesProvider != null) {
            return resourcesProvider.getColor(key);
        }
        return Theme.getColor(key);
    }

    protected int getCurrentColor(int key) {
        if (currentType == TYPE_PREVIEW) {
            return Theme.getColor(key);
        }
        return resourcesProvider != null ? resourcesProvider.getCurrentColor(key) : Theme.getCurrentColor(key);
    }

    public void setBotButtonsBottom(boolean botButtonsBottom) {
        this.botButtonsBottom = botButtonsBottom;
    }

    public void setTop(int top, int backgroundWidth, int backgroundHeight, boolean topNear, boolean bottomNear) {
        setTop(top, backgroundWidth, backgroundHeight, backgroundHeight, 0, 0, topNear, bottomNear);
    }

    public void setTop(int top, int backgroundWidth, int backgroundHeight, int heightOffset, int blurredViewTopOffset, int blurredViewBottomOffset, boolean topNear, boolean bottomNear) {
        if (crossfadeFromDrawable != null) {
            crossfadeFromDrawable.setTop(top, backgroundWidth, backgroundHeight, heightOffset, blurredViewTopOffset, blurredViewBottomOffset, topNear, bottomNear);
        }
        int color;
        int gradientColor1;
        int gradientColor2;
        int gradientColor3;
        boolean animatedGradient;
        if (overrideColor != null) {
            color = overrideColor;
            gradientColor1 = 0;
            gradientColor2 = 0;
            gradientColor3 = 0;
            animatedGradient = false;
        } else if (isOut && isCompact()) {
            color = getCompactOutColor();
            gradientColor1 = 0;
            gradientColor2 = 0;
            gradientColor3 = 0;
            animatedGradient = false;
        } else if (isOut) {
            color = getColor(isSelected ? Theme.key_chat_outBubbleSelected : Theme.key_chat_outBubble);
            gradientColor1 = getCurrentColor(Theme.key_chat_outBubbleGradient1);
            gradientColor2 = getCurrentColor(Theme.key_chat_outBubbleGradient2);
            gradientColor3 = getCurrentColor(Theme.key_chat_outBubbleGradient3);
            animatedGradient = getCurrentColor(Theme.key_chat_outBubbleGradientAnimated) != 0;
        } else {
            color = getColor(isSelected ? Theme.key_chat_inBubbleSelected : Theme.key_chat_inBubble);
            gradientColor1 = 0;
            gradientColor2 = 0;
            gradientColor3 = 0;
            animatedGradient = false;
        }
        if (gradientColor1 != 0) {
            color = getColor(Theme.key_chat_outBubble);
        }
        int num = 0;
        if (themePreview) {
            num = 2;
        } else {
            num = currentType == TYPE_PREVIEW ? 1 : 0;
        }
        if (!isCrossfadeBackground && gradientColor2 != 0 && animatedGradient && motionBackground[num] != null) {
            int[] colors = motionBackground[num].getColors();
            currentColor = colors[0];
            currentGradientColor1 = colors[1];
            currentGradientColor2 = colors[2];
            currentGradientColor3 = colors[3];
        }
        if (isCrossfadeBackground && gradientColor2 != 0 && animatedGradient) {
            if (backgroundHeight != currentBackgroundHeight || crosfadeFromBitmapShader == null || currentColor != color || currentGradientColor1 != gradientColor1 || currentGradientColor2 != gradientColor2 || currentGradientColor3 != gradientColor3 || currentAnimateGradient != animatedGradient) {
                if (crosfadeFromBitmap == null) {
                    crosfadeFromBitmap = Bitmap.createBitmap(60, 80, Bitmap.Config.ARGB_8888);
                    crosfadeFromBitmap.setHasAlpha(false);
                    crosfadeFromBitmapShader = new BitmapShader(crosfadeFromBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                }
                if (motionBackground[num] == null) {
                    motionBackground[num] = new MotionBackgroundDrawable();
                    if (currentType != TYPE_PREVIEW) {
                        motionBackground[num].setPostInvalidateParent(true);
                    }
                }
                motionBackground[num].setColors(color, gradientColor1, gradientColor2, gradientColor3, crosfadeFromBitmap);
                crosfadeFromBitmapShader.setLocalMatrix(matrix);
            }
            gradientShader = crosfadeFromBitmapShader;
            paint.setShader(gradientShader);
            paint.setColor(0xffffffff);
            currentColor = color;
            currentAnimateGradient = animatedGradient;
            currentGradientColor1 = gradientColor1;
            currentGradientColor2 = gradientColor2;
            currentGradientColor3 = gradientColor3;
        } else if (gradientColor1 != 0 && (gradientShader == null || backgroundHeight != currentBackgroundHeight || currentColor != color || currentGradientColor1 != gradientColor1 || currentGradientColor2 != gradientColor2 || currentGradientColor3 != gradientColor3 || currentAnimateGradient != animatedGradient)) {
            if (gradientColor2 != 0 && animatedGradient) {
                if (motionBackground[num] == null) {
                    motionBackground[num] = new MotionBackgroundDrawable();
                    if (currentType != TYPE_PREVIEW) {
                        motionBackground[num].setPostInvalidateParent(true);
                    }
                }
                motionBackground[num].setColors(color, gradientColor1, gradientColor2, gradientColor3);
                gradientShader = motionBackground[num].getBitmapShader();
            } else {
                if (gradientColor2 != 0) {
                    if (gradientColor3 != 0) {
                        int[] colors = new int[]{gradientColor3, gradientColor2, gradientColor1, color};
                        gradientShader = new LinearGradient(0, blurredViewTopOffset, 0, backgroundHeight, colors, null, Shader.TileMode.CLAMP);
                    } else {
                        int[] colors = new int[]{gradientColor2, gradientColor1, color};
                        gradientShader = new LinearGradient(0, blurredViewTopOffset, 0, backgroundHeight, colors, null, Shader.TileMode.CLAMP);
                    }
                } else {
                    int[] colors = new int[]{gradientColor1, color};
                    gradientShader = new LinearGradient(0, blurredViewTopOffset, 0, backgroundHeight, colors, null, Shader.TileMode.CLAMP);
                }
            }
            paint.setShader(gradientShader);
            currentColor = color;
            currentAnimateGradient = animatedGradient;
            currentGradientColor1 = gradientColor1;
            currentGradientColor2 = gradientColor2;
            currentGradientColor3 = gradientColor3;
            paint.setColor(0xffffffff);
        } else if (gradientColor1 == 0) {
            if (gradientShader != null) {
                gradientShader = null;
                paint.setShader(null);
            }
            paint.setColor(color);
        }
        if (gradientShader instanceof BitmapShader) {
            motionBackground[num].setBounds(0, blurredViewTopOffset, backgroundWidth, backgroundHeight - heightOffset);
        }
        currentBackgroundHeight = backgroundHeight;

        topY = top - (gradientShader instanceof BitmapShader ? heightOffset : 0);
        isTopNear = topNear;
        isBottomNear = bottomNear;
    }

    public void setTopBottomNear(boolean topNear, boolean bottomNear) {
        isTopNear = topNear;
        isBottomNear = bottomNear;
    }

    public int getTopY() {
        return topY;
    }

    private int dp(float value) {
        if (currentType == TYPE_PREVIEW) {
            return (int) Math.ceil(3 * value);
        } else {
            return AndroidUtilities.dp(value);
        }
    }

    public Paint getPaint() {
        return paint;
    }

    public Drawable[] getShadowDrawables() {
        return shadowDrawable;
    }

    public Drawable getBackgroundDrawable() {
        int newRad;
        if (overrideRoundRadius != 0) {
            newRad = overrideRoundRadius;
        } else if (overrideRounding > 0) {
            newRad = 0;
        } else {
            newRad = dp(SharedConfig.bubbleRadius);
        }
        int idx;
        if (isTopNear && isBottomNear) {
            idx = 3;
        } else if (isTopNear) {
            idx = 2;
        } else if (isBottomNear) {
            idx = 1;
        } else {
            idx = 0;
        }
        int idx2;
        if (isSelected && botButtonsBottom) {
            idx2 = 3;
        } else if (isSelected) {
            idx2 = 1;
        } else if (botButtonsBottom) {
            idx2 = 2;
        } else {
            idx2 = 0;
        }
        int color;
        if (overrideColor != null) {
            color = overrideColor;
        } else if (isOut && isCompact()) {
            color = getCompactOutColor();
        } else if (isSelected) {
            color = getColor(isOut ? Theme.key_chat_outBubbleSelected : Theme.key_chat_inBubbleSelected);
        } else {
            color = getColor(isOut ? Theme.key_chat_outBubble : Theme.key_chat_inBubble);
        }

        boolean drawWithShadow = shadow && gradientShader == null && !isSelected && !isCrossfadeBackground && !isCompact();
        int shadowColor = getColor(isOut ? Theme.key_chat_outBubbleShadow : Theme.key_chat_inBubbleShadow);
        boolean iosTail = useIosTail();
        boolean noTail = !iosTail && oeRemoveMessageTail();
        boolean stroke = hasBubbleStroke();
        int outset = getTailOutset(iosTail);
        if (lastDrawWithShadow != drawWithShadow || currentBackgroundDrawableRadius[idx2][idx] != newRad || (drawWithShadow && shadowDrawableColor[idx] != shadowColor) || backgroundDrawableColor[idx2][idx] != color || backgroundDrawableNoTail[idx2][idx] != noTail || backgroundDrawableIosTail[idx2][idx] != iosTail || backgroundDrawableBubbleStroke[idx2][idx] != stroke || backgroundDrawableOutset[idx2][idx] != outset) {
            backupRect.set(getBounds());
            renderingBackgroundCache = true;
            try {
                Bitmap bitmap = Bitmap.createBitmap(dp(50) + outset, dp(40), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                int bodyWidth = prepareTailBitmap(canvas, bitmap, outset);

                if (drawWithShadow) {
                    Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

                    LinearGradient gradientShader = new LinearGradient(0, 0, 0, dp(40), new int[]{0x155F6569, 0x295F6569}, null, Shader.TileMode.CLAMP);
                    shadowPaint.setShader(gradientShader);
                    shadowPaint.setColorFilter(new PorterDuffColorFilter(shadowColor, PorterDuff.Mode.MULTIPLY));

                    shadowPaint.setShadowLayer(2, 0, 1, 0xffffffff);
                    if (AndroidUtilities.density > 1) {
                        setBounds(-1, -1, bodyWidth + 1, bitmap.getHeight() + 1);
                    } else {
                        setBounds(0, 0, bodyWidth, bitmap.getHeight());
                    }
                    draw(canvas, shadowPaint);

                    if (AndroidUtilities.density > 1) {
                        shadowPaint.setColor(0);
                        shadowPaint.setShadowLayer(0, 0, 0, 0);
                        shadowPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                        setBounds(0, 0, bodyWidth, bitmap.getHeight());
                        draw(canvas, shadowPaint);
                    }
                }

                Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                shadowPaint.setColor(color);
                setBounds(0, 0, bodyWidth, bitmap.getHeight());
                draw(canvas, shadowPaint);
                if (stroke) {
                    draw(canvas, getBubbleStrokePaint(color, 255));
                }

                backgroundDrawable[idx2][idx] = new NinePatchDrawable(bitmap, getByteBuffer(bitmap.getWidth() / 2 - 1, bitmap.getWidth() / 2 + 1, bitmap.getHeight() / 2 - 1, bitmap.getHeight() / 2 + 1, color).array(), new Rect(), null);
                currentBackgroundDrawableRadius[idx2][idx] = newRad;
                if (drawWithShadow) {
                    shadowDrawableColor[idx] = shadowColor;
                }
                backgroundDrawableColor[idx2][idx] = color;
                backgroundDrawableNoTail[idx2][idx] = noTail;
                backgroundDrawableIosTail[idx2][idx] = iosTail;
                backgroundDrawableBubbleStroke[idx2][idx] = stroke;
                backgroundDrawableOutset[idx2][idx] = outset;
            } catch (Throwable ignore) {

            } finally {
                setBounds(backupRect);
            }
            renderingBackgroundCache = false;
        }
        lastDrawWithShadow = drawWithShadow;
        return backgroundDrawable[idx2][idx];
    }

    public Drawable getTransitionDrawable(int color) {
        boolean iosTail = useIosTail();
        boolean noTail = !iosTail && oeRemoveMessageTail();
        int outset = getTailOutset(iosTail);
        if (transitionDrawable == null || transitionDrawableOutset != outset || transitionDrawableIosTail != iosTail || transitionDrawableNoTail != noTail) {
            Bitmap bitmap = Bitmap.createBitmap(dp(50) + outset, dp(40), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            int bodyWidth = prepareTailBitmap(canvas, bitmap, outset);

            backupRect.set(getBounds());

            Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            shadowPaint.setColor(0xffffffff);
            setBounds(0, 0, bodyWidth, bitmap.getHeight());
            draw(canvas, shadowPaint);

            Drawable ninePatch = new NinePatchDrawable(bitmap, getByteBuffer(bitmap.getWidth() / 2 - 1, bitmap.getWidth() / 2 + 1, bitmap.getHeight() / 2 - 1, bitmap.getHeight() / 2 + 1, Color.WHITE).array(), new Rect(), null);
            transitionDrawable = wrapTailOutset(ninePatch, outset);
            transitionDrawableOutset = outset;
            transitionDrawableIosTail = iosTail;
            transitionDrawableNoTail = noTail;
            transitionDrawableColor = 0;
            setBounds(backupRect);
        }
        if (transitionDrawableColor != color) {
            transitionDrawableColor = color;
            transitionDrawable.setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
        }

        return transitionDrawable;
    }

    public MotionBackgroundDrawable getMotionBackgroundDrawable() {
        if (themePreview) {
            return motionBackground[2];
        }
        return motionBackground[currentType == TYPE_PREVIEW ? 1 : 0];
    }

    public Drawable getShadowDrawable() {
        if (isCrossfadeBackground || isCompact()) {
            return null;
        }
        if (gradientShader == null && !isSelected && crossfadeFromDrawable == null) {
            return null;
        }
        int newRad = dp(SharedConfig.bubbleRadius);
        int idx;
        if (isTopNear && isBottomNear) {
            idx = 3;
        } else if (isTopNear) {
            idx = 2;
        } else if (isBottomNear) {
            idx = 1;
        } else {
            idx = 0;
        }
        boolean iosTail = useIosTail();
        boolean noTail = !iosTail && oeRemoveMessageTail();
        int outset = getTailOutset(iosTail);
        boolean forceSetColor = false;
        if (currentShadowDrawableRadius[idx] != newRad || shadowDrawableOutset[idx] != outset || shadowDrawableIosTail[idx] != iosTail || shadowDrawableNoTail[idx] != noTail) {
            backupRect.set(getBounds());
            try {
                Bitmap bitmap = Bitmap.createBitmap(dp(50) + outset, dp(40), Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bitmap);
                int bodyWidth = prepareTailBitmap(canvas, bitmap, outset);

                Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

                LinearGradient gradientShader = new LinearGradient(0, 0, 0, dp(40), new int[]{0x155F6569, 0x295F6569}, null, Shader.TileMode.CLAMP);
                shadowPaint.setShader(gradientShader);

                shadowPaint.setShadowLayer(2, 0, 1, 0xffffffff);
                if (AndroidUtilities.density > 1) {
                    setBounds(-1, -1, bodyWidth + 1, bitmap.getHeight() + 1);
                } else {
                    setBounds(0, 0, bodyWidth, bitmap.getHeight());
                }
                draw(canvas, shadowPaint);

                int centralColorHint = NinePatchBuilder.NO_COLOR;
                if (AndroidUtilities.density > 1) {
                    centralColorHint = NinePatchBuilder.TRANSPARENT_COLOR;
                    shadowPaint.setColor(0);
                    shadowPaint.setShadowLayer(0, 0, 0, 0);
                    shadowPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
                    setBounds(0, 0, bodyWidth, bitmap.getHeight());
                    draw(canvas, shadowPaint);
                }

                Bitmap previousBitmap = shadowDrawableBitmap[idx];
                shadowDrawableBitmap[idx] = bitmap;
                Drawable ninePatch = new NinePatchDrawable(bitmap, getByteBuffer(bitmap.getWidth() / 2 - 1, bitmap.getWidth() / 2 + 1, bitmap.getHeight() / 2 - 1, bitmap.getHeight() / 2 + 1, centralColorHint).array(), new Rect(), null);
                shadowDrawable[idx] = wrapTailOutset(ninePatch, outset);
                currentShadowDrawableRadius[idx] = newRad;
                shadowDrawableOutset[idx] = outset;
                shadowDrawableIosTail[idx] = iosTail;
                shadowDrawableNoTail[idx] = noTail;
                forceSetColor = true;
                if (previousBitmap != null) {
                    previousBitmap.recycle();
                }
            } catch (Throwable ignore) {

            } finally {
                setBounds(backupRect);
            }
        }
        int color = getColor(isOut ? Theme.key_chat_outBubbleShadow : Theme.key_chat_inBubbleShadow);
        if (shadowDrawable[idx] != null && (shadowDrawableColor[idx] != color || forceSetColor)) {
            shadowDrawable[idx].setColorFilter(new PorterDuffColorFilter(color, PorterDuff.Mode.MULTIPLY));
            shadowDrawableColor[idx] = color;
        }
        return shadowDrawable[idx];
    }

    @Override
    protected void finalize() throws Throwable {
        super.finalize();

        for (Bitmap bitmap : shadowDrawableBitmap) {
            if (bitmap != null) {
                bitmap.recycle();
            }
        }
        Arrays.fill(shadowDrawableBitmap, null);
        Arrays.fill(shadowDrawable, null);
        Arrays.fill(currentShadowDrawableRadius, -1);
        Arrays.fill(shadowDrawableOutset, -1);
    }

    private static ByteBuffer getByteBuffer(int x1, int x2, int y1, int y2, int centralColorHint) {
        return NinePatchBuilder.createNinePatchChunk(x1, x2, y1, y2, 0, 0, 0, 0, centralColorHint);
    }

    public void drawCached(Canvas canvas, PathDrawParams patchDrawCacheParams, Paint paintToUse) {
        this.pathDrawCacheParams = patchDrawCacheParams;
        if (crossfadeFromDrawable != null) {
            crossfadeFromDrawable.pathDrawCacheParams = patchDrawCacheParams;
        }
        draw(canvas, paintToUse);
        this.pathDrawCacheParams = null;
        if (crossfadeFromDrawable != null) {
            crossfadeFromDrawable.pathDrawCacheParams = null;
        }
    }

    public void drawCached(Canvas canvas, PathDrawParams patchDrawCacheParams) {
        drawCached(canvas, patchDrawCacheParams, null);
    }

    @Override
    public void draw(Canvas canvas) {
        if (crossfadeFromDrawable != null) {
            crossfadeFromDrawable.draw(canvas);
            setAlpha((int) (255 * crossfadeProgress));
            draw(canvas, null);
            setAlpha(255);
        } else {
            draw(canvas, null);
        }
    }

    public void draw(Canvas canvas, Paint paintToUse) {
        if (!isOut && isCompact() && !renderingBackgroundCache) {
            return;
        }
        Rect bounds = getBounds();
        if (paintToUse == null && paint.getStyle() == Paint.Style.FILL && gradientShader == null && overrideRoundRadius == 0 && overrideRounding <= 0) {
            Drawable background = getBackgroundDrawable();
            if (background != null) {
                setBackgroundBounds(background, bounds);
                background.draw(canvas);
                return;
            }
        }

        int padding = dp(2);
        int rad;
        int nearRad;
        if (overrideRoundRadius != 0) {
            rad = overrideRoundRadius;
            nearRad = overrideRoundRadius;
        } else if (overrideRounding > 0) {
            rad = AndroidUtilities.lerp(dp(SharedConfig.bubbleRadius), Math.min(bounds.width(), bounds.height()) / 2, overrideRounding);
            nearRad = AndroidUtilities.lerp(dp(Math.min(6, SharedConfig.bubbleRadius)), Math.min(bounds.width(), bounds.height()) / 2, overrideRounding);
        } else if (currentType == TYPE_PREVIEW) {
            rad = dp(6);
            nearRad = dp(6);
        } else {
            rad = dp(SharedConfig.bubbleRadius);
            nearRad = dp(Math.min(6, SharedConfig.bubbleRadius));
        }
        int smallRad = dp(6);

        Paint p = paintToUse == null ? paint : paintToUse;

        if (paintToUse == null && gradientShader != null) {
            matrix.reset();
            applyMatrixScale();
            matrix.postTranslate(0, -topY);
            gradientShader.setLocalMatrix(matrix);
        }

        int top = Math.max(bounds.top, 0);
        boolean drawFullBottom, drawFullTop;
        if (pathDrawCacheParams != null && bounds.height() < currentBackgroundHeight) {
            drawFullBottom = true;
            drawFullTop = true;
        } else {
            drawFullBottom = true; //currentType == TYPE_MEDIA ? topY + bounds.bottom - smallRad * 2 < currentBackgroundHeight : topY + bounds.bottom - rad < currentBackgroundHeight;
            drawFullTop = true; // topY + rad * 2 >= 0;
        }
        Path path;
        boolean invalidatePath;
        if (pathDrawCacheParams != null) {
            path = pathDrawCacheParams.path;
            invalidatePath = pathDrawCacheParams.invalidatePath(bounds, drawFullBottom, drawFullTop);
        } else {
            path = this.path;
            invalidatePath = true;
        }
        if (invalidatePath || overrideRoundRadius != 0) {
            generatePath(path, bounds, padding, rad, smallRad, nearRad, top, drawFullBottom, drawFullTop, paintToUse != null);
        }

        canvas.drawPath(path, p);
        if (gradientShader != null && isSelected && paintToUse == null) {
            int color = getColor(Theme.key_chat_outBubbleGradientSelectedOverlay);
            selectedPaint.setColor(ColorUtils.setAlphaComponent(color, (int) (Color.alpha(color) * alpha / 255f)));
            canvas.drawPath(path, selectedPaint);
        }
        if (paintToUse == null && hasBubbleStroke()) {
            int bubbleColor = getColor(isOut
                    ? (isSelected ? Theme.key_chat_outBubbleSelected : Theme.key_chat_outBubble)
                    : (isSelected ? Theme.key_chat_inBubbleSelected : Theme.key_chat_inBubble));
            canvas.drawPath(path, getBubbleStrokePaint(bubbleColor, alpha));
        }
    }

    public Path makePath() {
        return makePath(pathDrawCacheParams);
    }

    public Path makePath(PathDrawParams pathDrawCacheParams) {
        Rect bounds = getBounds();
        int padding = dp(2);
        int rad;
        int nearRad;
        if (overrideRoundRadius != 0) {
            rad = overrideRoundRadius;
            nearRad = overrideRoundRadius;
        } else if (overrideRounding > 0) {
            rad = AndroidUtilities.lerp(dp(SharedConfig.bubbleRadius), Math.min(bounds.width(), bounds.height()) / 2, overrideRounding);
            nearRad = AndroidUtilities.lerp(dp(Math.min(6, SharedConfig.bubbleRadius)), Math.min(bounds.width(), bounds.height()) / 2, overrideRounding);
        } else if (currentType == TYPE_PREVIEW) {
            rad = dp(6);
            nearRad = dp(6);
        } else {
            rad = dp(SharedConfig.bubbleRadius);
            nearRad = dp(Math.min(6, SharedConfig.bubbleRadius));
        }
        int smallRad = dp(6);
        int top = Math.max(bounds.top, 0);
        boolean drawFullBottom, drawFullTop;
        if (pathDrawCacheParams != null && bounds.height() < currentBackgroundHeight) {
            drawFullBottom = true;
            drawFullTop = true;
        } else {
            drawFullBottom = currentType == TYPE_MEDIA ? topY + bounds.bottom - smallRad * 2 < currentBackgroundHeight : topY + bounds.bottom - rad < currentBackgroundHeight;
            drawFullTop = topY + rad * 2 >= 0;
        }
        Path path;
        boolean invalidatePath;
        if (pathDrawCacheParams != null) {
            path = pathDrawCacheParams.path;
            invalidatePath = pathDrawCacheParams.invalidatePath(bounds, drawFullBottom, drawFullTop);
        } else {
            path = this.path;
            invalidatePath = true;
        }
        if (invalidatePath || overrideRoundRadius != 0) {
            generatePath(path, bounds, padding, rad, smallRad, nearRad, top, drawFullBottom, drawFullTop, true);
        }
        return path;
    }

    private void generatePath(Path path, Rect bounds, int padding, int rad, int smallRad, int nearRad, int top, boolean drawFullBottom, boolean drawFullTop, boolean customPaint) {
        path.rewind();
        int heightHalf = (bounds.height() - padding) >> 1;
        if (rad > heightHalf) {
            rad = heightHalf;
        }
        iosTailStarted = false;
        final boolean iosTail = useIosTail();
        final boolean oeNoTail = !iosTail && oeRemoveMessageTail();
        if (isOut) {
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                int radToUse = botButtonsBottom ? nearRad : rad;
                if (moveToIosTail(path, bounds, padding, rad, nearRad, heightHalf, iosTail, customPaint || drawFullBottom)) {
                } else if (currentType == TYPE_MEDIA || oeNoTail) {
                    path.moveTo(bounds.right - dp(8) - radToUse, bounds.bottom - padding);
                } else {
                    path.moveTo(bounds.right - dp(2.6f), bounds.bottom - padding);
                }
                path.lineTo(bounds.left + padding + radToUse, bounds.bottom - padding);
                rect.set(bounds.left + padding, bounds.bottom - padding - radToUse * 2, bounds.left + padding + radToUse * 2, bounds.bottom - padding);
                path.arcTo(rect, 90, 90, false);
            } else {
                path.moveTo(bounds.right - dp(8), top - topY + currentBackgroundHeight);
                path.lineTo(bounds.left + padding, top - topY + currentBackgroundHeight);
            }
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullTop) {
                path.lineTo(bounds.left + padding, bounds.top + padding + rad);
                rect.set(bounds.left + padding, bounds.top + padding, bounds.left + padding + rad * 2, bounds.top + padding + rad * 2);
                path.arcTo(rect, 180, 90, false);

                int radToUse = isTopNear ? nearRad : rad;
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.right - padding - radToUse, bounds.top + padding);
                    rect.set(bounds.right - padding - radToUse * 2, bounds.top + padding, bounds.right - padding, bounds.top + padding + radToUse * 2);
                } else {
                    path.lineTo(bounds.right - dp(8) - radToUse, bounds.top + padding);
                    rect.set(bounds.right - dp(8) - radToUse * 2, bounds.top + padding, bounds.right - dp(8), bounds.top + padding + radToUse * 2);
                }
                path.arcTo(rect, 270, 90, false);
            } else {
                path.lineTo(bounds.left + padding, top - topY - dp(2));

                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.right - padding, top - topY - dp(2));
                } else {
                    path.lineTo(bounds.right - dp(8), top - topY - dp(2));
                }
            }
            if (currentType == TYPE_MEDIA) {
                if (lineToIosTail(path, bounds, padding, rad, nearRad)) {
                } else if (customPaint || drawFullBottom) {
                    int radToUse = isBottomNear ? nearRad : rad;

                    path.lineTo(bounds.right - padding, bounds.bottom - padding - radToUse);
                    rect.set(bounds.right - padding - radToUse * 2, bounds.bottom - padding - radToUse * 2, bounds.right - padding, bounds.bottom - padding);
                    path.arcTo(rect, 0, 90, false);
                } else {
                    path.lineTo(bounds.right - padding, top - topY + currentBackgroundHeight);
                }
            } else {
                if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                    if (lineToIosTail(path, bounds, padding, rad, nearRad)) {
                    } else if (oeNoTail) {
                        int radToUse = isBottomNear || botButtonsBottom ? nearRad : rad;
                        path.lineTo(bounds.right - dp(8), bounds.bottom - padding - radToUse);
                        rect.set(bounds.right - dp(8) - radToUse * 2, bounds.bottom - padding - radToUse * 2, bounds.right - dp(8), bounds.bottom - padding);
                        path.arcTo(rect, 0, 90, false);
                    } else {
                        path.lineTo(bounds.right - dp(8), bounds.bottom - padding - smallRad - dp(3));
                        rect.set(bounds.right - dp(8), bounds.bottom - padding - smallRad * 2 - dp(9), bounds.right - dp(7) + smallRad * 2, bounds.bottom - padding - dp(1));
                        path.arcTo(rect, 180, -83, false);
                    }
                } else {
                    path.lineTo(bounds.right - dp(8), top - topY + currentBackgroundHeight);
                }
            }
        } else {
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                int radToUse = botButtonsBottom ? nearRad : rad;

                if (moveToIosTail(path, bounds, padding, rad, nearRad, heightHalf, iosTail, customPaint || drawFullBottom)) {
                } else if (currentType == TYPE_MEDIA || oeNoTail) {
                    path.moveTo(bounds.left + dp(8) + radToUse, bounds.bottom - padding);
                } else {
                    path.moveTo(bounds.left + dp(2.6f), bounds.bottom - padding);
                }
                path.lineTo(bounds.right - padding - radToUse, bounds.bottom - padding);
                rect.set(bounds.right - padding - radToUse * 2, bounds.bottom - padding - radToUse * 2, bounds.right - padding, bounds.bottom - padding);
                path.arcTo(rect, 90, -90, false);
            } else {
                path.moveTo(bounds.left + dp(8), top - topY + currentBackgroundHeight);
                path.lineTo(bounds.right - padding, top - topY + currentBackgroundHeight);
            }
            if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullTop) {
                path.lineTo(bounds.right - padding, bounds.top + padding + rad);
                rect.set(bounds.right - padding - rad * 2, bounds.top + padding, bounds.right - padding, bounds.top + padding + rad * 2);
                path.arcTo(rect, 0, -90, false);

                int radToUse = isTopNear ? nearRad : rad;
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.left + padding + radToUse, bounds.top + padding);
                    rect.set(bounds.left + padding, bounds.top + padding, bounds.left + padding + radToUse * 2, bounds.top + padding + radToUse * 2);
                } else {
                    path.lineTo(bounds.left + dp(8) + radToUse, bounds.top + padding);
                    rect.set(bounds.left + dp(8), bounds.top + padding, bounds.left + dp(8) + radToUse * 2, bounds.top + padding + radToUse * 2);
                }
                path.arcTo(rect, 270, -90, false);
            } else {
                path.lineTo(bounds.right - padding, top - topY - dp(2));
                if (currentType == TYPE_MEDIA) {
                    path.lineTo(bounds.left + padding, top - topY - dp(2));
                } else {
                    path.lineTo(bounds.left + dp(8), top - topY - dp(2));
                }
            }
            if (currentType == TYPE_MEDIA) {
                if (lineToIosTail(path, bounds, padding, rad, nearRad)) {
                } else if (customPaint || drawFullBottom) {
                    int radToUse = isBottomNear || botButtonsBottom ? nearRad : rad;

                    path.lineTo(bounds.left + padding, bounds.bottom - padding - radToUse);
                    rect.set(bounds.left + padding, bounds.bottom - padding - radToUse * 2, bounds.left + padding + radToUse * 2, bounds.bottom - padding);
                    path.arcTo(rect, 180, -90, false);
                } else {
                    path.lineTo(bounds.left + padding, top - topY + currentBackgroundHeight);
                }
            } else {
                if (drawFullBubble || currentType == TYPE_PREVIEW || customPaint || drawFullBottom) {
                    if (lineToIosTail(path, bounds, padding, rad, nearRad)) {
                    } else if (oeNoTail) {
                        int radToUse = isBottomNear || botButtonsBottom ? nearRad : rad;
                        path.lineTo(bounds.left + dp(8), bounds.bottom - padding - radToUse);
                        rect.set(bounds.left + dp(8), bounds.bottom - padding - radToUse * 2, bounds.left + dp(8) + radToUse * 2, bounds.bottom - padding);
                        path.arcTo(rect, 180, -90, false);
                    } else {
                        path.lineTo(bounds.left + dp(8), bounds.bottom - padding - smallRad - dp(3));
                        rect.set(bounds.left + dp(7) - smallRad * 2, bounds.bottom - padding - smallRad * 2 - dp(9), bounds.left + dp(8), bounds.bottom - padding - dp(1));
                        path.arcTo(rect, 0, 83, false);
                    }
                } else {
                    path.lineTo(bounds.left + dp(8), top - topY + currentBackgroundHeight);
                }
            }
        }
        path.close();
    }

    public void setDrawFullBubble(boolean drawFullBuble) {
        this.drawFullBubble = drawFullBuble;
    }

    @Override
    public void setAlpha(int alpha) {
        if (this.alpha != alpha || this.paint.getAlpha() != alpha) {
            this.alpha = alpha;
            paint.setAlpha(alpha);
            if (isOut) {
                selectedPaint.setAlpha((int) (Color.alpha(getColor(Theme.key_chat_outBubbleGradientSelectedOverlay)) * (alpha / 255.0f)));
            }
        }
        if (gradientShader == null) {
            Drawable background = getBackgroundDrawable();
            if (background.getAlpha() != alpha) {
                background.setAlpha(alpha);
            }
        }
    }

    @Override
    public void setColorFilter(int color, PorterDuff.Mode mode) {

    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {

    }

    @Override
    public int getOpacity() {
        return PixelFormat.TRANSPARENT;
    }

    @Override
    public void setBounds(int left, int top, int right, int bottom) {
        super.setBounds(left, top, right, bottom);
        if (crossfadeFromDrawable != null) {
            crossfadeFromDrawable.setBounds(left, top, right, bottom);
        }
    }

    public void setRoundRadius(int radius) {
        this.overrideRoundRadius = radius;
    }

    public void setRoundingRadius(float rounding) {
        this.overrideRounding = rounding;
    }

    public void setResourceProvider(Theme.ResourcesProvider resourcesProvider) {
        this.resourcesProvider = resourcesProvider;
    }

    private static boolean oeRemoveMessageTail() {
        try {
            app.exteraless.chats.ChatsConfig.ensureLoaded();
            return app.exteraless.chats.ChatsConfig.removeMessageTail.Bool();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean oeIosMessageTails() {
        try {
            app.exteraless.chats.ChatsConfig.ensureLoaded();
            return app.exteraless.chats.ChatsConfig.iosMessageTails.Bool();
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean oeBubbleStroke() {
        try {
            app.exteraless.chats.ChatsConfig.ensureLoaded();
            return app.exteraless.chats.ChatsConfig.bubbleStroke.Bool();
        } catch (Exception e) {
            return false;
        }
    }

    private boolean useIosTail() {
        return oeIosMessageTails();
    }

    private boolean hasMediaTail() {
        return currentType == TYPE_MEDIA && !isBottomNear && overrideRoundRadius == 0 && overrideRounding <= 0;
    }

    private int getTailOutset(boolean iosTail) {
        return iosTail && hasMediaTail() ? dp(6) : 0;
    }

    private int prepareTailBitmap(Canvas canvas, Bitmap bitmap, int outset) {
        if (!isOut && outset > 0) {
            canvas.translate(outset, 0);
        }
        return bitmap.getWidth() - outset;
    }

    private Drawable wrapTailOutset(Drawable drawable, int outset) {
        return outset == 0 ? drawable : new InsetDrawable(drawable, isOut ? 0 : -outset, 0, isOut ? -outset : 0, 0);
    }

    private void setBackgroundBounds(Drawable background, Rect bounds) {
        int outset = getTailOutset(useIosTail());
        background.setBounds(bounds.left - (isOut ? 0 : outset), bounds.top, bounds.right + (isOut ? outset : 0), bounds.bottom);
    }

    private boolean hasBubbleStroke() {
        return oeBubbleStroke() && currentType != TYPE_PREVIEW && overrideColor == null && !isCompact();
    }

    private Paint getBubbleStrokePaint(int bubbleColor, int alpha) {
        if (bubbleStrokePaint == null) {
            bubbleStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            bubbleStrokePaint.setStyle(Paint.Style.STROKE);
            bubbleStrokePaint.setStrokeJoin(Paint.Join.ROUND);
        }
        final boolean gradient = gradientShader != null && !renderingBackgroundCache;
        int color;
        if (gradient) {
            color = 0xFFFFFFFF;
            bubbleStrokePaint.setShader(gradientShader);
            bubbleStrokePaint.setColorFilter(getGradientBrightness() > 0.5f ? STROKE_DARKEN : STROKE_LIGHTEN);
        } else {
            bubbleStrokePaint.setShader(null);
            bubbleStrokePaint.setColorFilter(null);
            int opaqueBubble = ColorUtils.setAlphaComponent(bubbleColor, 0xFF);
            color = ColorUtils.compositeColors(
                    AndroidUtilities.computePerceivedBrightness(opaqueBubble) > 0.5f ? 0x2E000000 : 0x33FFFFFF,
                    opaqueBubble
            );
        }
        bubbleStrokePaint.setStrokeWidth(AndroidUtilities.dpf2(1f));
        bubbleStrokePaint.setColor(color);
        bubbleStrokePaint.setAlpha((int) (Color.alpha(color) * alpha / 255f));
        return bubbleStrokePaint;
    }

    private float getGradientBrightness() {
        float sum = AndroidUtilities.computePerceivedBrightness(ColorUtils.setAlphaComponent(currentColor, 0xFF));
        int count = 1;
        if (currentGradientColor1 != 0) {
            sum += AndroidUtilities.computePerceivedBrightness(ColorUtils.setAlphaComponent(currentGradientColor1, 0xFF));
            count++;
        }
        if (currentGradientColor2 != 0) {
            sum += AndroidUtilities.computePerceivedBrightness(ColorUtils.setAlphaComponent(currentGradientColor2, 0xFF));
            count++;
        }
        if (currentGradientColor3 != 0) {
            sum += AndroidUtilities.computePerceivedBrightness(ColorUtils.setAlphaComponent(currentGradientColor3, 0xFF));
            count++;
        }
        return sum / count;
    }

    private float iosDpf(float value) {
        return currentType == TYPE_PREVIEW ? 3 * value : AndroidUtilities.dpf2(value);
    }

    private float iosTailX(float edgeX, float x) {
        return isOut ? edgeX + x : edgeX - x;
    }

    private float tailEdgeX(Rect bounds, int padding) {
        int inset = currentType == TYPE_MEDIA ? padding : dp(8);
        return isOut ? bounds.right - inset : bounds.left + inset;
    }

    private void fillIosTail(float[] p, int r) {
        float notch = Math.min(iosDpf(7.3f), r);
        float th = r > 0 ? (float) Math.toDegrees(Math.acos((r - notch) / r)) : 90;
        float ph = r - r * (float) Math.sin(Math.toRadians(th));
        p[0] = iosDpf(5.3f);
        p[1] = 0;
        p[2] = -iosDpf(4.4f);
        p[3] = 0;
        p[4] = iosDpf(0.94f);
        p[5] = -0.05f * ph;
        p[6] = th;
        p[7] = iosDpf(8.7f);
        p[8] = 0;
        p[9] = iosDpf(4.6f);
        p[10] = iosDpf(3.4f);
        p[11] = iosDpf(0.46f);
        p[12] = iosDpf(5.3f);
        p[13] = 0;
    }

    private boolean moveToIosTail(Path path, Rect bounds, int padding, int rad, int nearRad, int heightHalf, boolean iosTail, boolean drawMediaBottom) {
        iosTailStarted = iosTail && (currentType != TYPE_MEDIA || (hasMediaTail() && drawMediaBottom));
        if (!iosTailStarted) {
            return false;
        }
        int r = Math.min(isBottomNear || botButtonsBottom ? nearRad : rad, heightHalf);
        float[] p = iosTailParams;
        fillIosTail(p, r);
        float bottom = bounds.bottom - padding;
        float edgeX = tailEdgeX(bounds, padding);
        double th = Math.toRadians(p[6]);
        float px = -r + r * (float) Math.cos(th);
        float ph = r - r * (float) Math.sin(th);
        path.moveTo(iosTailX(edgeX, p[0]), bottom - p[1]);
        path.cubicTo(
                iosTailX(edgeX, p[2]), bottom - p[3],
                iosTailX(edgeX, px + p[4]), bottom - ph - p[5],
                iosTailX(edgeX, px), bottom - ph
        );
        if (p[6] < 90 && r > 0) {
            if (isOut) {
                rect.set(edgeX - r * 2, bottom - r * 2, edgeX, bottom);
                path.arcTo(rect, p[6], 90 - p[6], false);
            } else {
                rect.set(edgeX, bottom - r * 2, edgeX + r * 2, bottom);
                path.arcTo(rect, 180 - p[6], p[6] - 90, false);
            }
        }
        return true;
    }

    private boolean lineToIosTail(Path path, Rect bounds, int padding, int rad, int nearRad) {
        if (!iosTailStarted) {
            return false;
        }
        iosTailStarted = false;
        float[] p = iosTailParams;
        float bottom = bounds.bottom - padding;
        float edgeX = tailEdgeX(bounds, padding);
        path.lineTo(edgeX, bottom - Math.min(p[7], Math.max(0, bottom - bounds.top - padding - (isTopNear ? nearRad : rad))));
        path.cubicTo(
                iosTailX(edgeX, p[8]), bottom - p[9],
                iosTailX(edgeX, p[10]), bottom - p[11],
                iosTailX(edgeX, p[12]), bottom - p[13]
        );
        path.lineTo(iosTailX(edgeX, p[0]), bottom - p[1]);
        return true;
    }

    public static class PathDrawParams {
        Path path = new Path();
        Rect lastRect = new Rect();
        boolean lastDrawFullTop;
        boolean lastDrawFullBottom;
        boolean lastNoTail = oeRemoveMessageTail();
        boolean lastIosTail = oeIosMessageTails();
        boolean lastBubbleStroke = oeBubbleStroke();

        public boolean invalidatePath(Rect bounds, boolean drawFullBottom, boolean drawFullTop) {
            boolean oeNoTail = oeRemoveMessageTail();
            boolean iosTail = oeIosMessageTails();
            boolean bubbleStroke = oeBubbleStroke();
            boolean invalidate = lastNoTail != oeNoTail || lastIosTail != iosTail || lastBubbleStroke != bubbleStroke || lastRect.isEmpty() || lastRect.top != bounds.top || lastRect.bottom != bounds.bottom || lastRect.right != bounds.right || lastRect.left != bounds.left || lastDrawFullTop != drawFullTop || lastDrawFullBottom != drawFullBottom || !drawFullTop || !drawFullBottom;
            lastNoTail = oeNoTail;
            lastIosTail = iosTail;
            lastBubbleStroke = bubbleStroke;
            lastDrawFullTop = drawFullTop;
            lastDrawFullBottom = drawFullBottom;
            lastRect.set(bounds);
            return invalidate;
        }

        public Path getPath() {
            return path;
        }
    }
}
