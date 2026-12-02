package com.mstw.misterwind.ui;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

public final class DotGridDrawable extends Drawable {
    private final Paint paper = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float spacing;
    private final float radius;

    public DotGridDrawable(float density) {
        paper.setColor(UiKit.PAPER_LIGHT);
        dots.setColor(UiKit.LOG_MODE?0x554C6269:0x75D8D8D2);
        spacing = 20f * density;
        radius = 1.15f * density;
    }

    @Override
    public void draw(Canvas canvas) {
        canvas.drawRect(getBounds(), paper);
        for (float y = getBounds().top + spacing; y < getBounds().bottom; y += spacing) {
            for (float x = getBounds().left + spacing; x < getBounds().right; x += spacing) {
                canvas.drawCircle(x, y, radius, dots);
            }
        }
    }

    @Override
    public void setAlpha(int alpha) {
        paper.setAlpha(alpha);
        dots.setAlpha(Math.min(alpha, 117));
        invalidateSelf();
    }

    @Override
    public void setColorFilter(ColorFilter colorFilter) {
        paper.setColorFilter(colorFilter);
        dots.setColorFilter(colorFilter);
    }

    @Override
    public int getOpacity() {
        return PixelFormat.OPAQUE;
    }
}
