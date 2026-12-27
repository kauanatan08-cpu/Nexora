package com.neh.nexora;

import android.graphics.Bitmap;
import android.graphics.Color;

/** Temas de cor. Cada tema é só um tom (0–360); as outras cores saem dele. */
final class Theme {
    /** "Auto" tira o tom do papel de parede. */
    static final String[] NAMES = {"Auto", "Roxo", "Azul", "Verde", "Vermelho", "Rosa", "Dourado"};
    private static final float[] HUES = {-1, 265, 215, 140, 355, 325, 42};

    static float hue = 265, saturation = 1;

    static void apply(int choice, Bitmap wallpaper) {
        saturation = 1;
        if (choice > 0 && choice < HUES.length) {
            hue = HUES[choice];
        } else if (wallpaper != null) {
            fromImage(wallpaper);
        } else {
            hue = 265;
        }
        // Tons claros (amarelo, verde, ciano) escurecem um pouco para o texto branco continuar legível.
        float dim = hue > 35 && hue < 200 ? .80f : 1f;
        Ui.LIGHT = color(.55f, dim);
        Ui.MAIN = color(.80f, .98f * dim);
        Ui.DEEP = color(.90f, .66f * dim);
    }

    static int color(float s, float v) {
        return Color.HSVToColor(new float[]{hue, s * saturation, v});
    }

    static int swatch(int choice) {
        return choice == 0 ? 0 : Color.HSVToColor(new float[]{HUES[choice], .75f, .9f});
    }

    /** Escolhe o tom colorido que mais aparece na imagem. */
    private static void fromImage(Bitmap image) {
        Bitmap small = Bitmap.createScaledBitmap(image, 64, 64, true);
        float[] weight = new float[36], hsv = new float[3];
        float total = 0;
        for (int y = 0; y < 64; y++) {
            for (int x = 0; x < 64; x++) {
                Color.colorToHSV(small.getPixel(x, y), hsv);
                if (hsv[1] < .2f || hsv[2] < .2f) continue;
                float w = hsv[1] * hsv[2];
                weight[(int) (hsv[0] / 10) % 36] += w;
                total += w;
            }
        }
        if (total < 40) { // imagem quase sem cor: tema prateado
            hue = 220;
            saturation = .15f;
            return;
        }
        int best = 0;
        float bestSum = 0;
        for (int i = 0; i < 36; i++) {
            float sum = weight[(i + 35) % 36] + 2 * weight[i] + weight[(i + 1) % 36];
            if (sum > bestSum) {
                bestSum = sum;
                best = i;
            }
        }
        hue = best * 10 + 5;
    }
}
