# Shield Retro 0.1.0 — protótipo técnico

Projeto Android TV ARM64 para NVIDIA Shield 2017. Não é firmware e não substitui o launcher. A versão é um protótipo de código-fonte, sem APK compilado nem validação em Android real.

## Compilar

Windows / VS Code ou Android Studio: instalar JDK 17, Android SDK 35, NDK (por exemplo 27.0.12077973), CMake 3.22.1, Gradle 8.9 e ADB (Platform Tools). Abrir esta pasta no Android Studio ou executar `gradle :app:assembleDebug` na raiz. O Gradle Wrapper não está incluído; pode ser criado localmente com `gradle wrapper --gradle-version 8.9`. APK esperado em `app/build/outputs/apk/debug/app-debug.apk`.

Na Shield, ativar Developer Options e Network debugging, aceitar a autorização ADB e instalar com `powershell -ExecutionPolicy Bypass -File .\installer\Install.ps1 -ShieldIP 192.168.1.100 -CoreDirectory C:\RetroCores`. Substituir IP e pasta pelos reais. O parâmetro de cores é opcional. O instalador usa `run-as`, portanto é para a build debug. Não usar em equipamento de produção. Desativar network debugging depois.

## Núcleos e jogos

Obter cores Android arm64-v8a de fonte confiável, como https://buildbot.libretro.com/nightly/android/latest/arm64-v8a/ (extrair os .so). Candidatos iniciais: PUAE, Fuse, VICE, Snes9x, Genesis Plus GX. Não estão incluídos nem testados. Não utilizar núcleos que exigem OpenGL/Vulkan nesta versão. O código implementa uma parte da ABI Libretro, não o frontend completo. Alguns cores necessitam de opções/callbacks ainda ausentes e podem não iniciar ou ter controlos errados. Não há deteção automática de cores por jogo.

Abrir Shield Retro na TV. A aplicação apresenta o IP e token. Abrir `http://IP:8080` no PC ou telemóvel e introduzir o token. Importar os próprios jogos/BIOS no backoffice (até 256 MiB cada), selecionar um jogo e core, lançar. Não são distribuídos ROMs comerciais nem Kickstart. Cores são código nativo com privilégios da aplicação: instalar apenas fontes confiáveis via ADB.

## Implementado no código

- Activity Android TV, serviço foreground, biblioteca de ficheiros, importação, lançamento manual.
- JNI / Libretro: dlopen, callbacks básicos, framebuffer RGB565/XRGB8888/0RGB1555, áudio PCM local, quatro máscaras joypad, subconjunto teclado físico.
- Backoffice HTTP com token, volume local, qualidade JPEG, ativar/desativar comando/stream, configuração persistente.
- Comando tátil e teclado do PC mapeado a joypad; gamepad via browser quando disponível; quatro slots manuais (não exclusivos). Input remoto expira após 750 ms.
- Remote Play experimental: pedidos HTTP JPEG até 10 fps, sem som remoto. Não WebRTC/H.264. O serviço pode manter emulação com UI fechada, mas coexistência com Netflix e suspensão da Shield não foram testadas.

## Segurança e limitações

HTTP sem TLS: rede privada confiável ou VPN exclusivamente. Não abrir portas na Internet. Token único administrativo exibido na TV; sem perfis, QR ou permissões granulares. Endpoint de input usa polling, não WebSocket; pode perder toques curtos. Navegadores podem bloquear Gamepad API em contexto HTTP. O protótipo não implementa rato, teclado remoto nativo, overlays, save states, SRAM persistente, disco múltiplo, configuração por jogo, NAS/USB importação direta, capas, atualizações de cores, H.264/WebRTC/Opus, backups nem interface bilingue completa. Não é uma versão pronta a jogar.

## Teste inicial

1. Instalar build debug; verificar que Android TV permanece intacto.
2. Abrir backoffice na LAN e verificar token errado/correto.
3. Importar um jogo legal simples e core de software; confirmar imagem, som e saída por Back.
4. Testar dois comandos físicos e depois comando remoto no slot 2; verificar libertação dos botões ao perder ligação.
5. Alterar volume/qualidade; reiniciar aplicação e confirmar persistência.
6. Testar remote play, sair para Home, verificar comportamento e temperatura. Não assumir compatibilidade com outros apps em simultâneo.

Referência ABI: https://github.com/libretro/libretro-common/blob/master/include/libretro.h

## GitHub Actions (cloud build)

Upload the **contents** of this project to the root of a GitHub repository, including `.github/workflows/build-apk.yml`. Push to `main` or `master`, or start the workflow manually from Actions > Build Shield Retro APK > Run workflow.

On success, download the `ShieldRetro-APK` artifact from the workflow run and extract `ShieldRetro-debug.apk`. The artifact includes a SHA-256 checksum. Install using `adb install -r ShieldRetro-debug.apk` after connecting to your Shield, or pass `-Apk` to `installer/Install.ps1`.

The workflow pins Java 17, Gradle 8.9, Android SDK 35, NDK 27.0.12077973 and CMake 3.22.1. It compiles Java and the native ARM64 library and runs Android lint. It does not build or bundle third-party emulator cores or ROMs.

This is a debug build. GitHub-hosted runners may generate different debug signing keys between runs. Updating a previous install can therefore fail with INSTALL_FAILED_UPDATE_INCOMPATIBLE. Do not uninstall without backing up data. A persistent signing key stored securely in GitHub Secrets is required for reliable updates; do not commit a keystore or password. The workflow has not yet been executed on GitHub.

## v0.2.0 (experimental)
The GitHub workflow fetches ARM64 Fuse and PUAE from Libretro's nightly buildbot before building and packages them as native libraries. Builds are not reproducible until upstream versions are pinned. The automatic selector supports Spectrum TAP/TZX/SNA/Z80/SZX and Amiga ADF/ADZ/LHA/HDF/IPF/DMS; ambiguous or unknown formats require manual selection. Actual core compatibility and BIOS requirements need device testing. Amiga Kickstart ROMs are not included. Before distributing APKs publicly, review upstream core licenses and provide corresponding source as required. Existing app-private data and manual cores are retained by a same-signature update.
