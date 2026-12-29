package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION e NOTES (junto com o versionName do app/build.gradle).
 */
final class Changelog {
    static final String VERSION = "2.3.0";

    static final String[] NOTES = {
            "Ao aplicar e abrir o Fortnite, o Nexora desliga a depuração USB e por Wi-Fi.",
            "Com a depuração desligada, o Shizuku para: o monitor não mostra FPS e não dá para restaurar. "
                    + "Depois de jogar, ligue a depuração e inicie o Shizuku de novo.",
            "Quer ver o FPS durante a partida? Desligue a opção em Fortnite > Depois de aplicar."};

    static String text() {
        return "• " + String.join("\n\n• ", NOTES);
    }
}
