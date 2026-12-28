# Nexora

Otimizador para Fortnite no Android, usando o Shizuku. Criado por neh (Kauan Natan).

## Baixar o APK
O APK oficial fica em **Releases** (na página do repositório) e é assinado com uma chave que não está no código.

## Fazer um app inspirado no Nexora
O código pode ser usado sob a licença MIT (veja `LICENSE`). O que você compilar é um **app separado**: tem outro identificador, outra assinatura e não atualiza nem substitui o Nexora oficial.

1. Faça um fork e troque `appId` e `appName` em `gradle.properties`.
2. Troque o nome, a logo e o ícone pelos seus. Eles não fazem parte da licença.
3. Envie para a branch `main`: o GitHub Actions gera o APK em Releases.

Sem chave própria, cada build do GitHub usa uma assinatura temporária, e para instalar a versão nova é preciso desinstalar a anterior. Para evitar isso, crie sua chave (`keytool -genkeypair -keystore chave.p12 -storetype PKCS12 -alias nexora -keyalg RSA -keysize 3072 -validity 10000`) e cadastre nos segredos do repositório `NEXORA_KEYSTORE` (o arquivo em base64) e `NEXORA_SENHA`.

## Onde mexer
| Quero mudar | Arquivo |
|---|---|
| Cores, botões, anel, barras | `app/src/main/java/com/neh/nexora/Ui.java` |
| Telas e textos | `app/src/main/java/com/neh/nexora/MainActivity.java` |
| Comandos (resolução, DPI, FPS, restaurar) | `app/src/main/java/com/neh/nexora/Tweaks.java` |
| Ícone e logo | `app/src/main/res/mipmap-xxxhdpi/` |
| Versão | `app/build.gradle` |
