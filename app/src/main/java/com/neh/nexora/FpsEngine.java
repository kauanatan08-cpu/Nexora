package com.neh.nexora;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Mede o FPS de um jogo pelo SurfaceFlinger (precisa do Shizuku). Use fora da thread da interface.
 * REAL = horário de cada quadro na tela. ESTIMADO = média que o próprio sistema calcula.
 */
final class FpsEngine {
    static final String REAL = "real", ESTIMATED = "estimado";

    final FrameStats stats = new FrameStats();
    private final String pkg;
    private String layer, method;
    private long lastFrame;
    private int silent;
    private boolean timestats;
    private long lastTimestats, lastSearch;

    /** Quadros e soma dos tempos desde a última leitura de take(). */
    private int frames;
    private double span;
    private double estimate;

    FpsEngine(String pkg) {
        this.pkg = pkg.matches("[A-Za-z0-9_.]+") ? pkg : "invalid";
    }

    String method() {
        return method;
    }

    void poll() {
        if (!Shell.allowed()) return;
        // Procurar a camada custa vários comandos: com a tela parada, no máximo a cada 2 s.
        if (layer == null && System.nanoTime() - lastSearch >= 2_000_000_000L) {
            lastSearch = System.nanoTime();
            layer = findLayer();
        }
        boolean got = layer != null && readLatency(layer);
        if (got) {
            silent = 0;
        } else if (++silent >= 4) {
            layer = null; // a tela do jogo pode ter sido recriada
            silent = 0;
            if (!REAL.equals(method)) readTimestats();
        }
    }

    /** FPS desde a última chamada, ou 0 se não houve leitura. */
    double take() {
        double fps = frames > 0 && span > 0 ? frames * 1000.0 / span : estimate;
        frames = 0;
        span = 0;
        estimate = 0;
        return fps;
    }

    private String findLayer() {
        Shell.Result list = Shell.run("dumpsys SurfaceFlinger --list | grep -F '" + pkg + "'");
        if (!list.ok()) return null;
        List<String> names = new ArrayList<>();
        for (String line : list.out.split("\n")) {
            String name = line.trim().replaceFirst("^RequestedLayerState\\{", "").replaceFirst(" parentId=.*$", "");
            if (name.isEmpty() || name.contains("'")) continue;
            if (name.contains("SurfaceView")) names.add(0, name);
            else names.add(name);
        }
        // Fica com a camada que mostrou um quadro mais recentemente (não a de maior FPS).
        String best = null;
        long newest = System.nanoTime() - 2_000_000_000L;
        for (int i = 0; i < Math.min(5, names.size()); i++) {
            Shell.Result r = Shell.run("dumpsys SurfaceFlinger --latency '" + names.get(i) + "'");
            if (!r.ok()) continue;
            List<Long> t = FrameStats.presentTimes(r.out);
            if (t.size() > 2 && t.get(t.size() - 1) > newest) {
                newest = t.get(t.size() - 1);
                best = names.get(i);
            }
        }
        return best;
    }

    private boolean readLatency(String name) {
        Shell.Result r = Shell.run("dumpsys SurfaceFlinger --latency '" + name + "'");
        if (!r.ok()) return false;
        List<Long> t = FrameStats.presentTimes(r.out);
        boolean any = false;
        for (int i = 1; i < t.size(); i++) {
            if (t.get(i) <= lastFrame) continue;
            double ms = (t.get(i) - t.get(i - 1)) / 1e6;
            if (ms <= 0 || ms >= 2000) continue;
            stats.add(ms);
            frames++;
            span += ms;
            any = true;
        }
        if (!t.isEmpty()) lastFrame = Math.max(lastFrame, t.get(t.size() - 1));
        if (any) method = REAL;
        return any;
    }

    private void readTimestats() {
        if (!timestats) {
            timestats = Shell.run("dumpsys SurfaceFlinger --timestats -enable -clear").ok();
            lastTimestats = System.nanoTime();
            return;
        }
        if (System.nanoTime() - lastTimestats < 2_000_000_000L) return;
        lastTimestats = System.nanoTime();
        Shell.Result r = Shell.run("dumpsys SurfaceFlinger --timestats -dump");
        Shell.run("dumpsys SurfaceFlinger --timestats -clear");
        if (!r.ok()) return;
        for (String block : r.out.split("layerName = ")) {
            if (!block.split("\n", 2)[0].contains(pkg)) continue;
            Matcher m = Pattern.compile("averageFPS = ([0-9.]+)").matcher(block);
            if (m.find()) estimate = Math.max(estimate, Double.parseDouble(m.group(1)));
        }
        if (estimate > 0) method = ESTIMATED;
    }

    void close() {
        if (timestats) Shell.run("dumpsys SurfaceFlinger --timestats -disable");
    }
}
