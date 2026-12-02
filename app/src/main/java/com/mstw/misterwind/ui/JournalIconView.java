package com.mstw.misterwind.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Small dependency-free line icons shaped to match the Superdesign mobile prototype. */
public final class JournalIconView extends View {
    public enum Icon {
        HOME, TIMELINE, CALENDAR, CHECK, PLUS, SEARCH, MORE, INBOX,
        CHEVRON_LEFT, CHEVRON_RIGHT, STAR, GRIP
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private Icon icon;
    private int color = UiKit.SEPIA;

    public JournalIconView(Context context, Icon icon) {
        super(context);
        this.icon = icon;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeJoin(Paint.Join.ROUND);
        setContentDescription(icon.name());
    }

    public void setIcon(Icon icon) {
        this.icon = icon;
        invalidate();
    }

    public void setColor(int color) {
        this.color = color;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float left = (w - size) / 2f;
        float top = (h - size) / 2f;
        float u = size / 24f;
        paint.setColor(color);
        paint.setStrokeWidth(Math.max(UiKit.dp(getContext(), 1.6f), u * 1.7f));
        paint.setStyle(Paint.Style.STROKE);
        path.reset();

        switch (icon) {
            case HOME:
                path.moveTo(left + 4 * u, top + 11 * u);
                path.lineTo(left + 12 * u, top + 4 * u);
                path.lineTo(left + 20 * u, top + 11 * u);
                path.moveTo(left + 6 * u, top + 10 * u);
                path.lineTo(left + 6 * u, top + 20 * u);
                path.lineTo(left + 18 * u, top + 20 * u);
                path.lineTo(left + 18 * u, top + 10 * u);
                path.moveTo(left + 10 * u, top + 20 * u);
                path.lineTo(left + 10 * u, top + 14 * u);
                path.lineTo(left + 14 * u, top + 14 * u);
                path.lineTo(left + 14 * u, top + 20 * u);
                canvas.drawPath(path, paint);
                break;
            case TIMELINE:
                canvas.drawRoundRect(left + 4 * u, top + 5 * u, left + 20 * u, top + 20 * u,
                        3 * u, 3 * u, paint);
                canvas.drawLine(left + 8 * u, top + 3 * u, left + 8 * u, top + 7 * u, paint);
                canvas.drawLine(left + 16 * u, top + 3 * u, left + 16 * u, top + 7 * u, paint);
                canvas.drawLine(left + 4 * u, top + 9 * u, left + 20 * u, top + 9 * u, paint);
                canvas.drawCircle(left + 15.5f * u, top + 15 * u, 3 * u, paint);
                canvas.drawLine(left + 15.5f * u, top + 13.2f * u, left + 15.5f * u, top + 15.2f * u, paint);
                canvas.drawLine(left + 15.5f * u, top + 15.2f * u, left + 17 * u, top + 16 * u, paint);
                break;
            case CALENDAR:
                canvas.drawRoundRect(left + 4 * u, top + 5 * u, left + 20 * u, top + 20 * u,
                        2.5f * u, 2.5f * u, paint);
                canvas.drawLine(left + 8 * u, top + 3 * u, left + 8 * u, top + 7 * u, paint);
                canvas.drawLine(left + 16 * u, top + 3 * u, left + 16 * u, top + 7 * u, paint);
                canvas.drawLine(left + 4 * u, top + 9 * u, left + 20 * u, top + 9 * u, paint);
                for (int row = 0; row < 2; row++) {
                    for (int col = 0; col < 3; col++) {
                        canvas.drawCircle(left + (8 + col * 4) * u, top + (13 + row * 4) * u, .7f * u, paint);
                    }
                }
                break;
            case CHECK:
                canvas.drawCircle(left + 12 * u, top + 12 * u, 8 * u, paint);
                path.moveTo(left + 8 * u, top + 12 * u);
                path.lineTo(left + 11 * u, top + 15 * u);
                path.lineTo(left + 17 * u, top + 9 * u);
                canvas.drawPath(path, paint);
                break;
            case PLUS:
                canvas.drawLine(left + 6 * u, top + 12 * u, left + 18 * u, top + 12 * u, paint);
                canvas.drawLine(left + 12 * u, top + 6 * u, left + 12 * u, top + 18 * u, paint);
                break;
            case SEARCH:
                canvas.drawCircle(left + 10.5f * u, top + 10.5f * u, 6 * u, paint);
                canvas.drawLine(left + 15 * u, top + 15 * u, left + 20 * u, top + 20 * u, paint);
                break;
            case MORE:
                paint.setStyle(Paint.Style.FILL);
                canvas.drawCircle(left + 6 * u, top + 12 * u, 1.4f * u, paint);
                canvas.drawCircle(left + 12 * u, top + 12 * u, 1.4f * u, paint);
                canvas.drawCircle(left + 18 * u, top + 12 * u, 1.4f * u, paint);
                break;
            case INBOX:
                canvas.drawRoundRect(left + 4 * u, top + 6 * u, left + 20 * u, top + 19 * u,
                        2 * u, 2 * u, paint);
                path.moveTo(left + 4 * u, top + 14 * u);
                path.lineTo(left + 8.5f * u, top + 14 * u);
                path.quadTo(left + 9.5f * u, top + 17 * u, left + 12 * u, top + 17 * u);
                path.quadTo(left + 14.5f * u, top + 17 * u, left + 15.5f * u, top + 14 * u);
                path.lineTo(left + 20 * u, top + 14 * u);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON_LEFT:
                path.moveTo(left + 15 * u, top + 5 * u);
                path.lineTo(left + 8 * u, top + 12 * u);
                path.lineTo(left + 15 * u, top + 19 * u);
                canvas.drawPath(path, paint);
                break;
            case CHEVRON_RIGHT:
                path.moveTo(left + 9 * u, top + 5 * u);
                path.lineTo(left + 16 * u, top + 12 * u);
                path.lineTo(left + 9 * u, top + 19 * u);
                canvas.drawPath(path, paint);
                break;
            case STAR:
                for (int i = 0; i < 8; i++) {
                    double angle = -Math.PI / 2 + i * Math.PI / 4;
                    float radius = i % 2 == 0 ? 8 * u : 3.5f * u;
                    float x = left + 12 * u + (float) Math.cos(angle) * radius;
                    float y = top + 12 * u + (float) Math.sin(angle) * radius;
                    if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
                }
                path.close();
                canvas.drawPath(path, paint);
                break;
            case GRIP:
                paint.setStyle(Paint.Style.FILL);
                for (int row = 0; row < 3; row++) {
                    canvas.drawCircle(left + 9 * u, top + (7 + row * 5) * u, 1.1f * u, paint);
                    canvas.drawCircle(left + 15 * u, top + (7 + row * 5) * u, 1.1f * u, paint);
                }
                break;
        }
    }
}
