package com.neh.nexora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.view.View;

/** O mascote no lugar do contador: flutua, pisca, sua com calor e fica com sono quando o FPS cai. */
final class MascotView extends View {
    /** Medidas do desenho (drawable/mascote), usadas como coordenadas. */
    private static final float W = 1046, H = 1041, FLOAT = 36;

    private final Bitmap art;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tinted = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Path drop = new Path();
    private final int size;
    private String fps, temp;
    private boolean hot, tired;

    MascotView(Context c, int size) {
        super(c);
        this.size = size;
        art = BitmapFactory.decodeResource(c.getResources(), R.drawable.mascote);
        tinted.setColorFilter(new PorterDuffColorFilter(0x55FF3B30, PorterDuff.Mode.SRC_ATOP));
        setContentDescription("Mascote do Nexora. Toque para abrir o menu");
    }

    /** null esconde o número. */
    void set(String fps, String temp, boolean hot, boolean tired) {
        this.fps = fps;
        this.temp = temp;
        this.hot = hot;
        this.tired = tired;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(size, Math.round(size * (H + FLOAT) / W));
    }

    @Override
    protected void onDraw(Canvas c) {
        long t = SystemClock.uptimeMillis();
        float scale = size / W;
        c.scale(scale, scale);
        c.translate(0, FLOAT / 2 + (float) Math.sin(t / 450.0) * FLOAT / 2);
        c.drawBitmap(art, null, new RectF(0, 0, W, H), hot ? tinted : paint);

        boolean blink = t % 4200 < 160;
        if (blink || tired) {
            eyelid(c, 351, blink);
            eyelid(c, 667, blink);
        }
        if (hot) sweat(c, t);
        if (fps != null) number(c, fps, 506, 332, 150);
        if (temp != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xE60D0618);
            c.drawRoundRect(376, 688, 636, 818, 65, 65, paint);
            number(c, temp, 506, 788, 104);
        }
        postInvalidateDelayed(80);
    }

    /** Fechado (piscando) ou meio fechado (cansado). */
    private void eyelid(Canvas c, float x, boolean closed) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF120820);
        if (closed) {
            c.drawOval(x - 54, 374, x + 54, 578, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(18);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xFFE7D4FF);
            c.drawArc(x - 44, 440, x + 44, 510, 20, 140, false, paint);
        } else {
            c.drawRect(x - 56, 368, x + 56, 470, paint);
        }
    }

    private void sweat(Canvas c, long t) {
        float y = 300 + (t % 1200) / 1200f * 130;
        drop.rewind();
        drop.moveTo(850, y - 70);
        drop.quadTo(900, y, 890, y + 15);
        drop.cubicTo(880, y + 55, 820, y + 55, 810, y + 15);
        drop.quadTo(800, y, 850, y - 70);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF8FD8FF);
        c.drawPath(drop, paint);
    }

    private void number(Canvas c, String text, float x, float y, float height) {
        paint.setStyle(Paint.Style.FILL);
        paint.setTextSize(height);
        paint.setTypeface(Typeface.DEFAULT_BOLD);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setShadowLayer(18, 0, 0, 0xFFA855F7);
        paint.setColor(hot ? 0xFFFFB4AE : 0xFFFFFFFF);
        c.drawText(text, x, y, paint);
        paint.clearShadowLayer();
    }
}
