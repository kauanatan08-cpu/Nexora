package com.neh.nexora;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

import java.util.List;

/** Gráfico do FPS ao longo da partida. */
final class FpsGraph extends View {
    private final List<Integer> values;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    FpsGraph(Context c, List<Integer> values) {
        super(c);
        this.values = values;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (values.size() < 2) return;
        float w = getWidth(), h = getHeight(), top = Ui.dp(getContext(), 18);
        int max = 30;
        for (int v : values) max = Math.max(max, v);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Ui.MUTED);
        paint.setTextSize(Ui.dp(getContext(), 10));
        canvas.drawText("máx. " + max + " FPS", 0, Ui.dp(getContext(), 11), paint);
        // Um ponto por pixel no máximo; cada ponto é a menor leitura do trecho, para as quedas não sumirem.
        int points = Math.min(values.size(), Math.max(2, (int) w));
        Path path = new Path();
        for (int i = 0; i < points; i++) {
            int from = i * values.size() / points, to = Math.max(from + 1, (i + 1) * values.size() / points);
            int low = Integer.MAX_VALUE;
            for (int k = from; k < to; k++) low = Math.min(low, values.get(k));
            float x = w * i / (points - 1), y = h - (h - top) * low / max;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Ui.dp(getContext(), 1.5f));
        paint.setColor(Ui.LIGHT);
        canvas.drawPath(path, paint);
    }
}
