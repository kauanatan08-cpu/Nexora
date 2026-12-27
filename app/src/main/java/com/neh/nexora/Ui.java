package com.neh.nexora;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.SweepGradient;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.function.IntConsumer;

/** Cores, textos e os componentes visuais. Para mudar a cara do app, comece por aqui. */
final class Ui {
    static final int TEXT = 0xFFF4F0FA, MUTED = 0xFFC3BCD0, LINE = 0x1FFFFFFF;
    /** Mudam com o tema (veja Theme.java). */
    static int LIGHT = 0xFFC066FF, MAIN = 0xFF8A32FC, DEEP = 0xFF4512B0;

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static Typeface font(Context c, int weight) {
        return new Typeface.Builder(c.getAssets(), "Manrope.ttf")
                .setFontVariationSettings("'wght' " + weight).build();
    }

    static TextView text(Context c, CharSequence s, float sp, int color, int weight, float spacing) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setTypeface(font(c, weight));
        t.setLetterSpacing(spacing);
        return t;
    }

    static TextView label(Context c, CharSequence s) {
        TextView t = text(c, s, 11, MUTED, 600, .14f);
        t.setGravity(Gravity.CENTER);
        return t;
    }

    static View line(Context c) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        v.setLayoutParams(new LinearLayout.LayoutParams(-1, Math.max(1, dp(c, 1))));
        return v;
    }

    static TextView button(Context c, String s, View.OnClickListener click) {
        TextView t = text(c, s, 14, TEXT, 700, .3f);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{LIGHT, MAIN, DEEP});
        g.setCornerRadius(dp(c, 30));
        g.setStroke(dp(c, 1), 0x66FFFFFF);
        t.setBackground(g);
        t.setOnClickListener(click);
        t.setOnTouchListener((v, e) -> {
            boolean down = e.getAction() == MotionEvent.ACTION_DOWN;
            if (down || e.getAction() == MotionEvent.ACTION_UP || e.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(down ? .97f : 1).scaleY(down ? .97f : 1).setDuration(90).start();
            }
            return false;
        });
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, dp(c, 60));
        p.topMargin = dp(c, 30);
        t.setLayoutParams(p);
        return t;
    }

    /** Fileira de opções; só uma fica marcada. */
    static final class Chips extends LinearLayout {
        private int selected;

        Chips(Context c, String[] names, int start, IntConsumer change) {
            super(c);
            selected = start;
            for (int i = 0; i < names.length; i++) {
                final int index = i;
                TextView t = text(c, names[i], 11, TEXT, 600, 0);
                t.setGravity(Gravity.CENTER);
                t.setSingleLine(true);
                t.setOnClickListener(v -> {
                    select(index);
                    change.accept(index);
                });
                LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, dp(c, 40), 1);
                if (i > 0) p.leftMargin = dp(c, 6);
                addView(t, p);
            }
            select(start);
        }

        void select(int index) {
            selected = index;
            for (int i = 0; i < getChildCount(); i++) {
                GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                        i == selected ? new int[]{MAIN, DEEP} : new int[]{LINE, LINE});
                g.setCornerRadius(dp(getContext(), 20));
                getChildAt(i).setBackground(g);
            }
        }
    }

    /** Anel da tela inicial. */
    static final class Ring extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();
        private float value;

        Ring(Context c) {
            super(c);
        }

        void set(float target) {
            ValueAnimator a = ValueAnimator.ofFloat(value, target);
            a.setDuration(600);
            a.addUpdateListener(v -> {
                value = (float) v.getAnimatedValue();
                invalidate();
            });
            a.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float w = getWidth(), stroke = dp(getContext(), 6), pad = dp(getContext(), 14);
            box.set(pad, pad, w - pad, w - pad);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setShader(null);
            paint.setColor(0x26FFFFFF);
            canvas.drawArc(box, 0, 360, false, paint);
            canvas.save();
            canvas.rotate(120, w / 2, w / 2);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new SweepGradient(w / 2, w / 2, new int[]{DEEP, MAIN, LIGHT, DEEP},
                    new float[]{0f, .45f, .9f, 1f}));
            paint.setShadowLayer(dp(getContext(), 12), 0, 0, (MAIN & 0x00FFFFFF) | 0xAA000000);
            canvas.drawArc(box, 0, 360 * value, false, paint);
            paint.clearShadowLayer();
            canvas.restore();
        }

        @Override
        protected void onMeasure(int w, int h) {
            super.onMeasure(w, w);
        }
    }

    /** Barra fina de arrastar, com posições fixas. */
    static final class Slider extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int count;
        private final IntConsumer change;
        private int index;

        Slider(Context c, int count, int start, IntConsumer change) {
            super(c);
            this.count = count;
            this.index = Math.max(0, Math.min(count - 1, start));
            this.change = change;
        }

        @Override
        protected void onMeasure(int w, int h) {
            setMeasuredDimension(MeasureSpec.getSize(w), dp(getContext(), 32));
        }

        @Override
        protected void onDraw(Canvas canvas) {
            float pad = dp(getContext(), 8), y = getHeight() / 2f, w = getWidth() - 2 * pad;
            float x = pad + w * (count < 2 ? 0 : index / (float) (count - 1));
            paint.setShader(null);
            paint.setStrokeWidth(dp(getContext(), 2));
            paint.setColor(LINE);
            canvas.drawLine(pad, y, pad + w, y, paint);
            paint.setColor(0xFFFFFFFF);
            paint.setShader(new LinearGradient(pad, 0, pad + w, 0, DEEP, LIGHT, Shader.TileMode.CLAMP));
            canvas.drawLine(pad, y, x, y, paint);
            paint.setShader(null);
            paint.setShadowLayer(dp(getContext(), 8), 0, 0, LIGHT);
            canvas.drawCircle(x, y, dp(getContext(), 6), paint);
            paint.clearShadowLayer();
        }

        @Override
        public boolean onTouchEvent(MotionEvent e) {
            getParent().requestDisallowInterceptTouchEvent(true);
            float pad = dp(getContext(), 8);
            float f = (e.getX() - pad) / Math.max(1, getWidth() - 2 * pad);
            int i = Math.max(0, Math.min(count - 1, Math.round(f * (count - 1))));
            if (i != index) {
                index = i;
                invalidate();
                change.accept(i);
            }
            return true;
        }
    }
}
