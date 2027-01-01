package com.neh.nexora;

/**
 * Novidades mostradas na primeira abertura depois de atualizar.
 * A cada versão nova: troque VERSION, ponha a lista nova no começo de HISTORY e mude o versionName
 * do app/build.gradle. Cada item é {título, explicação}.
 */
final class Changelog {
    static final String VERSION = "3.2.0";

    static final String[][] NOTES = {
            {"Teste de FPS", "O Laboratório compara 30, 45 e 60 e diz qual o seu celular sustenta."},
            {"Performance fixa", "Agora dá para medir se ligar ajuda ou só esquenta."},
            {"Aguenta 10 minutos?", "Compara o FPS do começo com o do fim da partida."}};

    /** Versões anteriores: {versão, resumo}. */
    static final String[][] HISTORY = {
            {"3.1", "Chat com a Luli, IA opcional no aparelho e Performance mais leve."},
            {"3.0", "Modos Competição e Extremo, Laboratório, check-up, ping e alerta de calor."},
            {"2.6", "Luli ganhou nome, tamanho livre e o cartão de resultado com nota."},
            {"2.5", "A mascote no monitor, que abre a boca e vira o menu e sente o calor."},
            {"2.4", "Botão para religar a depuração e iniciar o Shizuku."},
            {"2.3", "Desligar a depuração sozinho depois de aplicar no Fortnite."},
            {"2.2", "Menu flutuante no monitor e janela de novidades."},
            {"2.1", "Biblioteca de jogos, medidor de FPS e histórico de partidas."}};
}
