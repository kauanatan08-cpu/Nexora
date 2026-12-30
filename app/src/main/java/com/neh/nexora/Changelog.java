package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION, ponha a lista nova no começo de HISTORY e mude o versionName
 * do app/build.gradle. Cada item é {título, explicação}.
 */
final class Changelog {
    static final String VERSION = "3.1.0";

    static final String[][] NOTES = {
            {"Fale com a Luli", "Um chat na tela Início: travamento, calor, memória, resolução e ajustes, "
                    + "usando o que foi medido no seu aparelho."},
            {"Luli no jogo", "Toque nela e peça ajuda. Dá para baixar a resolução sem fechar o jogo."},
            {"IA no celular (opcional)", "Baixe o Gemma 3 1B e escolha em Ajustes para ela conversar."},
            {"Performance mais leve", "Agora é 30 FPS, resolução interna 30% e sem performance fixa."},
            {"Menos calor", "Os modos põem a tela em 60 Hz e a Luli fica parada durante o jogo."}};

    /** Versões anteriores: {versão, resumo}. */
    static final String[][] HISTORY = {
            {"3.0", "Modos Competição e Extremo, Laboratório, check-up, ping e alerta de calor."},
            {"2.6", "Luli ganhou nome, tamanho livre e o cartão de resultado com nota."},
            {"2.5", "A mascote no monitor, que abre a boca e vira o menu e sente o calor."},
            {"2.4", "Botão para religar a depuração e iniciar o Shizuku."},
            {"2.3", "Desligar a depuração sozinho depois de aplicar no Fortnite."},
            {"2.2", "Menu flutuante no monitor e janela de novidades."},
            {"2.1", "Biblioteca de jogos, medidor de FPS e histórico de partidas."}};
}
