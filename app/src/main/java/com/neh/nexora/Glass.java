package com.neh.nexora;

import android.content.Context;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.Build;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

/**
 * Cartão de vidro líquido: mostra o fundo desfocado, entorta a imagem perto das bordas
 * (como uma lente) e acende um brilho no contorno. A lente precisa do Android 13 ou mais novo.
 */
class Glass extends LinearLayout {
    private static final String LENS = ""
            + "uniform shader bg;"
            + "uniform float2 origin;"
            + "uniform float2 size;"
            + "uniform float radius;"
            + "uniform float bend;"
            + "float sd(float2 p) {"
            + "  float2 q = abs(p) - size * 0.5 + radius;"
            + "  return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - radius;"
            + "}"
            + "half4 main(float2 p) {"
            + "  float2 c = p - size * 0.5;"
            + "  float d = sd(c);"
            + "  float2 n = float2(sd(c + float2(1.0, 0.0)) - sd(c - float2(1.0, 0.0)),"
            + "                    sd(c + float2(0.0, 1.0)) - sd(c - float2(0.0, 1.0)));"
            + "  n = n / max(length(n), 0.001);"
            + "  float edge = clamp(1.0 + d / bend, 0.0, 1.0);"
            + "  float2 push = -n * edge * edge * bend;"
            + "  float2 at = p + origin;"
            + "  half3 col = half3(bg.eval(at + push * 1.12).r, bg.eval(at + push).g, bg.eval(at + push * 0.88).b);"
            + "  col = col * 0.92 + half3(0.055);"
            + "  float rim = smoothstep(-3.0, 0.0, d);"
            + "  float lit = pow(abs(dot(n, float2(-0.6, -0.8))), 3.0);"
            + "  col += half3(rim * (0.10 + 0.45 * lit) + edge * edge * edge * 0.07);"
            + "  return half4(col, 1.0) * clamp(0.5 - d, 0.0, 1.0);"
            + "}";

    private static boolean broken;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float corner;
    private final int[] place = new int[2];
    private final ViewTreeObserver.OnScrollChangedListener scrolled = this::invalidate;
    private BitmapShader source;
    private RuntimeShader lens;

    Glass(Context c, float cornerDp) {
        super(c);
        corner = Ui.dp(c, cornerDp);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        getViewTreeObserver().addOnScrollChangedListener(scrolled);
    }

    @Override
    protected void onDetachedFromWindow() {
        getViewTreeObserver().removeOnScrollChangedListener(scrolled);
        super.onDetachedFromWindow();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (Wall.soft == null || getWidth() == 0) return;
        if (source == null) {
            source = new BitmapShader(Wall.soft, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setScale(Wall.sharp.getWidth() / (float) Wall.soft.getWidth(),
                    Wall.sharp.getHeight() / (float) Wall.soft.getHeight());
            source.setLocalMatrix(m);
        }
        getLocationInWindow(place);
        float w = getWidth(), h = getHeight(), r = Math.min(corner, Math.min(w, h) / 2);
        if (Build.VERSION.SDK_INT >= 33 && canvas.isHardwareAccelerated() && !broken) {
            if (lens == null) {
                try {
                    lens = new RuntimeShader(LENS);
                } catch (RuntimeException e) {
                    // Se a placa não aceitar o efeito, o cartão fica liso em vez de o app fechar.
                    broken = true;
                    invalidate();
                    return;
                }
            }
            lens.setInputShader("bg", source);
            lens.setFloatUniform("origin", place[0], place[1]);
            lens.setFloatUniform("size", w, h);
            lens.setFloatUniform("radius", r);
            lens.setFloatUniform("bend", Ui.dp(getContext(), 18));
            paint.setShader(lens);
            canvas.drawRect(0, 0, w, h, paint);
        } else {
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(null);
            paint.setColor(0xCC120C1E);
            canvas.drawRoundRect(0, 0, w, h, r, r, paint);
        }
    }
}
