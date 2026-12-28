package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.2.2";

    static final String[] NOTES = {
            "Esta janela de novidades. Para rever, toque em Ajustes > Ver novidades.",
            "Toque no monitor flutuante para abrir o mini menu: números da partida, memória, recomendações e atalhos.",
            "Jogo sem modo performance agora recebe os seus ajustes de resolução e FPS.",
            "O relatório também aparece no perfil de cada jogo.",
            "Na aba Jogos, o Shizuku já libera o monitor sobre o jogo."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
