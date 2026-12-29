package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.5.0";

    static final String[] NOTES = {
            "Chegou o mascote do Nexora no monitor: FPS na testa e temperatura no peito.",
            "Toque nele e a boca abre com o menu. Para fechar, toque na cabeça ou no ✕.",
            "Ele pisca, fica com sono quando o FPS cai e, a partir de 38° de bateria, vai ficando laranja, vermelho e estressado.",
            "Prefere o contador de antes? Desligue em Ajustes > Mascote."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
