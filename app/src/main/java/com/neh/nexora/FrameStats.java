package com.neh.nexora;

import java.util.ArrayList;
import java.util.List;

/** Contas sobre os tempos de quadro. Não depende do Android, então dá para testar no computador. */
final class FrameStats {
    private static final double BIN = 0.25; // ms
    private final int[] bins = new int[8000]; // até 2000 ms
    private int count, stutters;
    private double total, typical;

    void add(double ms) {
        if (ms <= 0 || ms >= 2000) return; // mais que isso é tela parada ou carregamento
        bins[(int) (ms / BIN)]++;
        count++;
        total += ms;
        if (count % 60 == 0 || typical == 0) typical = percentile(50);
        // Engasgo: quadro que demorou o dobro do normal e pelo menos 50 ms.
        if (ms >= 50 && ms >= 2 * typical) stutters++;
    }

    int count() {
        return count;
    }

    int stutters() {
        return stutters;
    }

    double averageFps() {
        return total == 0 ? 0 : count * 1000.0 / total;
    }

    /** Tempo de quadro (ms) abaixo do qual ficam p% dos quadros. */
    double percentile(double p) {
        if (count == 0) return 0;
        long need = (long) Math.ceil(count * p / 100.0), seen = 0;
        for (int i = 0; i < bins.length; i++) {
            seen += bins[i];
            if (seen >= need) return (i + 0.5) * BIN;
        }
        return bins.length * BIN;
    }

    /** % dos quadros a no máximo 20% do tempo típico. */
    double stability() {
        if (count == 0) return 0;
        double mid = percentile(50);
        long near = 0;
        for (int i = 0; i < bins.length; i++) {
            if (Math.abs((i + 0.5) * BIN - mid) <= mid * 0.2) near += bins[i];
        }
        return near * 100.0 / count;
    }

    /** Lê a saída de "dumpsys SurfaceFlinger --latency": horários (ns) em que cada quadro apareceu. */
    static List<Long> presentTimes(String dump) {
        List<Long> times = new ArrayList<>();
        for (String line : dump.split("\n")) {
            String[] p = line.trim().split("\\s+");
            if (p.length != 3) continue;
            try {
                long shown = Long.parseLong(p[1]);
                if (shown > 0 && shown < Long.MAX_VALUE) times.add(shown);
            } catch (NumberFormatException ignored) {
            }
        }
        return times;
    }
}
