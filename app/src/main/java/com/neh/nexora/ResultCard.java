package com.neh.nexora;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.net.Uri;
import android.provider.MediaStore;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.Locale;

/** Imagem com a nota da partida, para compartilhar. */
final class ResultCard {
    private static final int W = 1080, H = 1350;
    private static final Locale BR = new Locale("pt", "BR");

    /** Estabilidade do FPS menos um desconto pelo calor. null quando o FPS não foi medido. */
    static String grade(Session s) {
        if (s.fps <= 0 || s.frames == 0 && s.series.size() < 5) return null;
        double score = steady(s) - (s.maxTemp >= 42 ? 25 : s.maxTemp >= 40 ? 15 : s.maxTemp >= 38 ? 5 : 0);
        return score >= 90 ? "S" : score >= 80 ? "A" : score >= 65 ? "B" : score >= 50 ? "C" : "D";
    }

    /** Estabilidade em %; sem tempos de quadro, a parte dos segundos sem queda forte. */
    static double steady(Session s) {
        if (s.frames > 0) return s.stability;
        if (s.series.isEmpty()) return 0;
        int ok = 0;
        for (int v : s.series) if (v >= s.fps * .75) ok++;
        return 100.0 * ok / s.series.size();
    }

    static void show(Activity a, Session s) {
        Bitmap card = draw(a, s);
        ImageView image = new ImageView(a);
        image.setImageBitmap(card);
        image.setAdjustViewBounds(true);
        image.setContentDescription("Cartão de resultado");
        ScrollView scroll = new ScrollView(a);
        scroll.addView(image);
        new AlertDialog.Builder(a).setView(scroll)
                .setPositiveButton("Compartilhar", (d, w) -> share(a, s, card))
                .setNegativeButton("Fechar", null).show();
    }

    /** Salva na galeria (Imagens/Nexora) e abre a lista de apps para enviar. */
    private static void share(Activity a, Session s, Bitmap card) {
        try {
            ContentValues v = new ContentValues();
            v.put(MediaStore.Images.Media.DISPLAY_NAME, "Nexora " + s.start + ".png");
            v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
            v.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Nexora");
            Uri uri = a.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
            try (OutputStream out = a.getContentResolver().openOutputStream(uri)) {
                card.compress(Bitmap.CompressFormat.PNG, 100, out);
            }
            Intent send = new Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            send.setClipData(ClipData.newRawUri("Cartão", uri));
            a.startActivity(Intent.createChooser(send, "Enviar cartão"));
        } catch (Exception e) {
            Toast.makeText(a, "Não consegui salvar a imagem.", Toast.LENGTH_LONG).show();
        }
    }

    private static Bitmap draw(Context context, Session s) {
        Bitmap b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setShader(new LinearGradient(0, 0, W, H, 0xFF2A0B4F, 0xFF07040D, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, W, H, p);
        p.setShader(null);

        String grade = grade(s);
        text(c, p, "N E X O R A", W / 2f, 90, 44, 0xFFC9A6FF);
        text(c, p, Games.name(context, s.pkg), W / 2f, 165, 58, 0xFFFFFFFF);
        text(c, p, s.when() + " · " + s.duration(), W / 2f, 220, 34, 0xFFB7A9CC);

        // Luli reage à nota: tranquila em S e A, depois preocupada, suando e brava.
        int mood = grade == null || grade.equals("S") || grade.equals("A") ? 0
                : grade.equals("B") ? 1 : grade.equals("C") ? 2 : 3;
        c.save();
        c.translate(60, 270);
        MascotView.still(context, 500, mood).draw(c);
        c.restore();

        text(c, p, "NOTA", 790, 340, 40, 0xFFB7A9CC);
        p.setShadowLayer(50, 0, 0, 0xFFA855F7);
        text(c, p, grade == null ? "–" : grade, 790, 620, 300, 0xFFFFFFFF);
        p.clearShadowLayer();
        text(c, p, grade == null ? "FPS não medido" : "Luli deu nota " + grade, W / 2f, 830, 50, 0xFFE7D4FF);

        stat(c, p, 190, "FPS MÉDIO", s.fps > 0 ? String.valueOf(Math.round(s.fps)) : "–");
        stat(c, p, 540, "TEMP. MÁXIMA", String.format(BR, "%.0f°", s.maxTemp));
        stat(c, p, 890, "ESTABILIDADE", s.frames > 0 ? Math.round(s.stability) + "%" : "–");

        graph(c, p, s);
        String source = FpsEngine.REAL.equals(s.method) ? "FPS medido quadro a quadro"
                : FpsEngine.ESTIMATED.equals(s.method) ? "FPS estimado pelo sistema" : "FPS não disponível";
        text(c, p, source + (s.seconds < 180 ? " · partida curta" : "")
                + (s.batteryUsed() == null ? "" : " · bateria −" + (s.batteryStart - s.batteryEnd) + "%"), W / 2f, 1270, 30, 0xFFB7A9CC);
        text(c, p, "Nota do Nexora: estabilidade do FPS e temperatura da bateria", W / 2f, 1315, 28, 0xFF8D7FA6);
        return b;
    }

    private static void stat(Canvas c, Paint p, float x, String name, String value) {
        p.setColor(0x22FFFFFF);
        c.drawRoundRect(x - 160, 880, x + 160, 1040, 36, 36, p);
        text(c, p, value, x, 975, 76, 0xFFFFFFFF);
        text(c, p, name, x, 1018, 26, 0xFFB7A9CC);
    }

    private static void graph(Canvas c, Paint p, Session s) {
        if (s.series.size() < 2) return;
        int top = 1;
        for (int v : s.series) top = Math.max(top, v);
        Path path = new Path();
        for (int i = 0; i < s.series.size(); i++) {
            float x = 60 + 960f * i / (s.series.size() - 1), y = 1210 - 130f * s.series.get(i) / top;
            if (i == 0) path.moveTo(x, y);
            else path.lineTo(x, y);
        }
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(5);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(0xFFA855F7);
        c.drawPath(path, p);
        p.setStyle(Paint.Style.FILL);
    }

    private static void text(Canvas c, Paint p, String text, float x, float y, float size, int color) {
        p.setStyle(Paint.Style.FILL);
        p.setTypeface(Typeface.DEFAULT_BOLD);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(size);
        p.setColor(color);
        // Nomes de jogo compridos encolhem para caber.
        float width = p.measureText(text);
        if (width > W - 80) p.setTextSize(size * (W - 80) / width);
        c.drawText(text, x, y, p);
    }
}
