package com.neh.nexora;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Ping até um servidor público de DNS (1.1.1.1). Mostra como está a sua internet; não é o ping do
 * servidor do jogo. É o único uso de rede do app.
 */
final class Ping {
    private static final Pattern TIME = Pattern.compile("time=([0-9.]+)");

    private final Thread thread = new Thread(this::loop, "ping");
    private volatile boolean alive = true;
    private volatile int last = -1;
    private long sum;
    private int count;

    Ping() {
        thread.start();
    }

    /** Último ping em ms, ou -1 sem resposta. */
    int last() {
        return last;
    }

    synchronized int average() {
        return count == 0 ? 0 : (int) (sum / count);
    }

    void stop() {
        alive = false;
        thread.interrupt();
    }

    private void loop() {
        while (alive) {
            int value = -1;
            try {
                Process p = new ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", "1.1.1.1")
                        .redirectErrorStream(true).start();
                try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                    String line;
                    while ((line = r.readLine()) != null) {
                        Matcher m = TIME.matcher(line);
                        if (m.find()) value = Math.max(1, Math.round(Float.parseFloat(m.group(1))));
                    }
                }
                p.waitFor();
            } catch (Exception ignored) {
            }
            last = value;
            if (value > 0) {
                synchronized (this) {
                    sum += value;
                    count++;
                }
            }
            try {
                Thread.sleep(3000);
            } catch (InterruptedException e) {
                return;
            }
        }
    }
}
