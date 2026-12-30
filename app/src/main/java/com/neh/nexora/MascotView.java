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

/** O mascote no lugar do contador: flutua, pisca, esquenta em etapas e fica com sono quando o FPS cai. */
final class MascotView extends View {
    /** Medidas do desenho (drawable/mascote), usadas como coordenadas. */
    private static final float W = 1046, H = 1041, FLOAT = 36;

    private final Bitmap art;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint tinted = new Paint(Paint.FILTER_BITMAP_FLAG);
    /** 0 tranquilo, 1 preocupado, 2 sofrendo, 3 bravo. */
    private static final int[] TINT = {0, 0x45FF9F1C, 0x70FF7A00, 0x85FF2D20};
    private final Path drop = new Path();
    private int size;
    private boolean still;
    /** Quanto menor o mascote, maiores os números em relação a ele, para continuar legível. */
    private float boost;
    private String fps, temp, ping;
    boolean animated = true;
    private int stress;
    private boolean tired;

    MascotView(Context c, int size) {
        super(c);
        resize(size);
        art = BitmapFactory.decodeResource(c.getResources(), R.drawable.mascote);
        setContentDescription("Luli, a mascote do Nexora. Toque para abrir o menu");
    }

    /** Largura em pixels. */
    void resize(int width) {
        size = width;
        boost = Math.max(1, Math.min(1.45f, 84 * getResources().getDisplayMetrics().density / width));
        requestLayout();
        invalidate();
    }

    /** Uma pose parada, para desenhar em imagens. mood vai de 0 (tranquila) a 3 (brava). */
    static MascotView still(Context c, int width, int mood) {
        MascotView m = new MascotView(c, width);
        m.still = true;
        m.set(null, null, new float[]{30, 39, 41, 43}[mood], false);
        return m;
    }

    /** null esconde o ping. */
    void ping(String value) {
        ping = value;
        invalidate();
    }

    /** null esconde o número. */
    void set(String fps, String temp, float battery, boolean tired) {
        this.fps = fps;
        this.temp = temp;
        int now = battery >= 42 ? 3 : battery >= 40 ? 2 : battery >= 38 ? 1 : 0;
        if (now != stress && now > 0) {
            tinted.setColorFilter(new PorterDuffColorFilter(TINT[now], PorterDuff.Mode.SRC_ATOP));
        }
        stress = now;
        this.tired = tired;
        invalidate();
    }

    @Override
    protected void onMeasure(int w, int h) {
        setMeasuredDimension(size, Math.round(size * (H + FLOAT) / W));
    }

    @Override
    protected void onDraw(Canvas c) {
        long t = still || !animated ? 1000 : SystemClock.uptimeMillis();
        float scale = size / W;
        c.scale(scale, scale);
        // Treme quando está muito quente.
        float shake = stress < 2 ? 0 : (t / 80 % 2 == 0 ? 1 : -1) * (stress == 2 ? 6 : 14);
        c.translate(shake, FLOAT / 2 + (float) Math.sin(t / 450.0) * FLOAT / 2);
        c.drawBitmap(art, null, new RectF(0, 0, W, H), stress > 0 ? tinted : paint);

        boolean blink = t % 4200 < 160;
        if (blink || tired && stress == 0) {
            eyelid(c, 351, blink);
            eyelid(c, 667, blink);
        }
        if (stress > 0) brows(c);
        if (stress >= 2) sweat(c, t, 850, 300);
        if (stress == 3) sweat(c, t + 600, 165, 330);
        if (fps != null) number(c, fps, 506, 300, 150 * boost);
        if (temp != null) {
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xE60D0618);
            float half = 65 * boost;
            c.drawRoundRect(506 - 2 * half, 753 - half, 506 + 2 * half, 753 + half, half, half, paint);
            number(c, temp, 506, 753 + 36 * boost, 104 * boost);
        }
        if (ping != null) {
            float half = 50 * boost;
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(0xE60D0618);
            c.drawRoundRect(506 - 2.6f * half, 935 - half, 506 + 2.6f * half, 935 + half, half, half, paint);
            number(c, ping, 506, 935 + 27 * boost, 76 * boost);
        }
        if (!still && animated) postInvalidateDelayed(80);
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

    /** Sobrancelhas: levantadas no meio quando preocupado, caídas para o meio quando bravo. */
    private void brows(Canvas c) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(24);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(0xFFF1E4FF);
        float inner = stress == 3 ? 392 : 345, outer = stress == 3 ? 345 : 384;
        c.drawLine(285, outer, 405, inner, paint);
        c.drawLine(727, outer, 607, inner, paint);
    }

    private void sweat(Canvas c, long t, float x, float top) {
        float y = top + (t % 1200) / 1200f * 130;
        drop.rewind();
        drop.moveTo(x, y - 70);
        drop.quadTo(x + 50, y, x + 40, y + 15);
        drop.cubicTo(x + 30, y + 55, x - 30, y + 55, x - 40, y + 15);
        drop.quadTo(x - 50, y, x, y - 70);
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
        paint.setColor(stress == 3 ? 0xFFFFD0CC : 0xFFFFFFFF);
        c.drawText(text, x, y, paint);
        paint.clearShadowLayer();
    }
}
