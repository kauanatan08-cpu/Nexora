package com.neh.nexora;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ImageDecoder;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.net.Uri;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;

/** Papel de parede: a imagem nítida (fundo) e a desfocada (atrás do vidro). */
final class Wall {
    static Bitmap sharp, soft;
    private static String key = "";

    private static File file(Context c) {
        return new File(c.getFilesDir(), "wall.jpg");
    }

    static boolean custom(Context c) {
        return file(c).exists();
    }

    /** Copia a foto escolhida, já girada e reduzida. Rode fora da thread da interface. */
    static boolean save(Context c, Uri uri) {
        try {
            Bitmap b = ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(), uri),
                    (decoder, info, source) -> {
                        decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                        int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                        float scale = Math.min(1f, 2200f / Math.max(w, h));
                        decoder.setTargetSize(Math.max(1, Math.round(w * scale)), Math.max(1, Math.round(h * scale)));
                    });
            File temp = new File(c.getFilesDir(), "wall.tmp");
            try (FileOutputStream out = new FileOutputStream(temp)) {
                b.compress(Bitmap.CompressFormat.JPEG, 92, out);
            }
            boolean ok = temp.renameTo(file(c));
            key = "";
            return ok;
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    static void remove(Context c) {
        file(c).delete();
        key = "";
    }

    /** Monta as duas imagens no tamanho da tela. frost = quão fosco é o vidro (0 a 2). */
    static void load(Context c, int w, int h, int themeChoice, int frost) {
        String now = w + "x" + h + ":" + themeChoice + ":" + frost + ":" + file(c).lastModified();
        if (now.equals(key) && sharp != null) return;
        key = now;
        Bitmap photo = custom(c) ? BitmapFactory.decodeFile(file(c).getPath()) : null;
        Theme.apply(themeChoice, photo);

        sharp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(sharp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        if (photo != null) {
            float scale = Math.max(w / (float) photo.getWidth(), h / (float) photo.getHeight());
            canvas.translate((w - photo.getWidth() * scale) / 2, (h - photo.getHeight() * scale) / 2);
            canvas.scale(scale, scale);
            canvas.drawBitmap(photo, 0, 0, paint);
            canvas.setMatrix(null);
            canvas.drawColor(0x66000000);
        } else {
            // Sem foto: manchas de luz na cor do tema.
            canvas.drawColor(0xFF05030A);
            blob(canvas, paint, w * .2f, h * .16f, w * .85f, Theme.color(.9f, .55f));
            blob(canvas, paint, w * .95f, h * .45f, w * .7f, Theme.color(.75f, .40f));
            blob(canvas, paint, w * .1f, h * .82f, w * .75f, Theme.color(.85f, .32f));
        }
        int divide = new int[]{5, 9, 16}[Math.max(0, Math.min(2, frost))];
        soft = Bitmap.createScaledBitmap(sharp, Math.max(1, w / divide), Math.max(1, h / divide), true)
                .copy(Bitmap.Config.ARGB_8888, true);
        blur(soft, 2);
        blur(soft, 2);
    }

    private static void blob(Canvas canvas, Paint paint, float x, float y, float r, int color) {
        paint.setShader(new RadialGradient(x, y, r, color, color & 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawCircle(x, y, r, paint);
        paint.setShader(null);
    }

    /** Desfoque simples em duas passadas (horizontal e vertical). */
    private static void blur(Bitmap b, int radius) {
        int w = b.getWidth(), h = b.getHeight();
        int[] in = new int[w * h], out = new int[w * h];
        b.getPixels(in, 0, w, 0, 0, w, h);
        pass(in, out, w, h, radius, 1, w);
        pass(out, in, h, w, radius, w, 1);
        b.setPixels(in, 0, w, 0, 0, w, h);
    }

    private static void pass(int[] in, int[] out, int length, int lines, int radius, int step, int lineStep) {
        for (int line = 0; line < lines; line++) {
            for (int i = 0; i < length; i++) {
                int r = 0, g = 0, bl = 0, n = 0;
                for (int k = -radius; k <= radius; k++) {
                    int j = Math.max(0, Math.min(length - 1, i + k));
                    int p = in[line * lineStep + j * step];
                    r += (p >> 16) & 255;
                    g += (p >> 8) & 255;
                    bl += p & 255;
                    n++;
                }
                out[line * lineStep + i * step] = 0xFF000000 | (r / n) << 16 | (g / n) << 8 | (bl / n);
            }
        }
    }

    static Drawable background() {
        final Bitmap image = sharp;
        return new Drawable() {
            @Override
            public void draw(Canvas canvas) {
                canvas.drawBitmap(image, null, getBounds(), new Paint(Paint.FILTER_BITMAP_FLAG));
            }

            @Override
            public void setAlpha(int alpha) {
            }

            @Override
            public void setColorFilter(ColorFilter filter) {
            }

            @Override
            public int getOpacity() {
                return PixelFormat.OPAQUE;
            }
        };
    }
}
