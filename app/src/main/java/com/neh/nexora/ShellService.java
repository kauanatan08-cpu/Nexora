package com.neh.nexora;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** Roda dentro do processo do Shizuku, com permissão de shell (ADB). */
public class ShellService extends IShell.Stub {
    @Override
    public void destroy() {
        System.exit(0);
    }

    /** Devolve "código de saída\nsaída". */
    @Override
    public String run(String command) {
        StringBuilder out = new StringBuilder();
        try {
            Process p = new ProcessBuilder("sh", "-c", command).redirectErrorStream(true).start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = r.readLine()) != null) out.append(line).append('\n');
            }
            return p.waitFor() + "\n" + out.toString().trim();
        } catch (Exception e) {
            return "-1\n" + e;
        }
    }
}
