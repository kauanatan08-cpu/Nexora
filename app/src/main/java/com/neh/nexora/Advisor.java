package com.neh.nexora;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Recomendações a partir do que foi medido de verdade na última partida. */
final class Advisor {
    /** Recomendações durante a partida, com o que foi medido até agora. */
    static List<String> live(Session s, boolean shell) {
        List<String> out = tips(s);
        out.removeIf(t -> t.startsWith("A partida foi curta") || t.startsWith("Não houve leitura")
                || t.startsWith("Nada fora"));
        if (s.fps <= 0) out.add(shell ? "Ainda sem leitura de FPS." : "Conecte o Shizuku para medir o FPS.");
        else if (s.seconds < 180) out.add("Início de partida: as recomendações ficam mais confiáveis depois de 3 minutos.");
        if (out.isEmpty()) out.add("Nada fora do normal até agora.");
        return out;
    }

    static List<String> tips(Session s) {
        List<String> out = new ArrayList<>();
        if (s == null) {
            out.add("Jogue uma partida gravada para receber recomendações com base nos seus números.");
            return out;
        }
        if (s.seconds < 180) out.add("A partida foi curta. Jogue pelo menos 3 minutos para um resultado mais confiável.");
        if (s.maxThermal >= 2 || s.maxTemp >= 42) {
            out.add(String.format(Locale.US, "Esquentou (%.0f °C na bateria). Baixe o limite de FPS ou a resolução e evite jogar carregando.", s.maxTemp));
        }
        if (s.minRamMb >= 0 && s.minRamMb < 700) {
            out.add("A RAM livre chegou a " + s.minRamMb + " MB. Ligue a limpeza de RAM antes de jogar.");
        }
        if (s.fps <= 0) {
            out.add("Não houve leitura de FPS. Para medir quadros, conecte o Shizuku.");
            return out;
        }
        if (s.frames > 0 && s.p99 > 2 * s.p50) {
            long steady = Math.max(30, Math.round(1000 / s.p90 / 5) * 5);
            out.add("Há engasgos (1% mais lento em " + Math.round(s.low1()) + " FPS). Teste um limite perto de "
                    + steady + " FPS para ficar mais constante.");
        }
        if (s.limit > 0 && s.fps < s.limit * 0.85) {
            out.add("A média (" + Math.round(s.fps) + ") ficou abaixo do limite de " + s.limit
                    + ". Teste uma resolução interna menor ou um limite menor.");
        } else if (s.frames > 0 && s.stability >= 90 && s.maxThermal < 2) {
            out.add("Partida estável e sem aquecimento forte. Dá para testar um limite de FPS ou uma resolução maior.");
        }
        if (out.isEmpty()) out.add("Nada fora do normal nesta partida.");
        return out;
    }

    /** Dicas gerais de gráficos; não vêm da medição. */
    static final String FORTNITE_GRAPHICS = "Dicas gerais (não medidas): qualidade no Baixo, sombras desligadas, "
            + "e um limite de FPS que o celular consiga manter. Mude uma coisa por vez e compare as partidas.";
}
