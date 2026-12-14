# DisplayTV — Android TV Digital Signage

Aplicação nativa para **Android TV** (Kotlin + Jetpack Compose + Media3 ExoPlayer + Room SQLite + Ktor CIO) para exibição local contínua de **imagens e vídeos**, gerenciada por **servidor web embutido** na própria TV sem depender de internet.

## Recursos Principais
- **100% Local e Offline:** Mídias salvas no armazenamento interno da TV e configurações/playlists persistidas em banco **SQLite (Room)**.
- **Servidor Web Embutido (Ktor CIO):** Painel administrativo responsivo (mobile-first, sem CDNs) acessível de qualquer celular ou PC na mesma rede via `http://<IP-DA-TV>:8080`.
- **Print da Tela ao Vivo:** Prévia real da tela da TV diretamente na aba **Ao Vivo** (`GET /api/screenshot` via `PixelCopy`), com atualização automática a cada 5s, captura manual e download da imagem.
- **Playlists / Campanhas Agendadas:** Data início/fim, janela de horário (com suporte a virada de meia-noite, ex: `22:00–06:00`), dias da semana, prioridade em conflitos, playlist padrão de fallback e modo de loop (`Loop Contínuo`, `Aleatório`, `Uma Vez`).
- **Rotação Real (0° / 90° / 180° / 270°) + Enquadramento:** Suporte completo para TVs horizontais ou montadas na vertical (totens/cardápios), usando `TextureView` no ExoPlayer e modos `Contain`, `Cover` e `Stretch` (global ou por item).
- **Modo Launcher & Inicialização ao Ligar a TV:** Pode ser definido como **Tela Inicial (Launcher)** da Android TV e/ou usar a permissão **Exibir sobre outros apps** (`SYSTEM_ALERT_WINDOW`) para boot automático no Android 10+.
- **Controle Remoto (D-Pad) & QR Code:** Pressione **OK / Menu** no controle remoto para abrir o overlay com IP, QR Code escaneável e atalhos rápidos (`Pausar`, `Anterior`, `Próxima`, `Rotação`, `Escala`, `Config. TV`).
- **Segurança & Operação 24/7:** PIN opcional (SHA-256 + salt) no painel web e tela sempre ligada (`FLAG_KEEP_SCREEN_ON`).

## Últimas Atualizações
- **Inicialização ao Ligar a TV na aba Sistema:** Adicionadas as duas opções configuráveis direto pelo painel web com status em tempo real (**Modo Launcher / Tela Inicial** e permissão **Exibir sobre outros apps** para Android 10+), com botões que abrem a tela de confirmação direto na TV.
- **Botão `Config. TV` no Overlay D-Pad:** Acesso rápido às configurações do Android (Wi-Fi, tela e troca de Launcher) mesmo quando o DisplayTV estiver operando como tela inicial padrão.
- **Print da Tela ao Vivo no Menu Ao Vivo:** Adicionado card com captura real via `PixelCopy` (captura imagens, vídeos em `TextureView`, rotação 0°–270°, standby e overlay), switch de atualização automática (5s), botão **Capturar Agora** e **Baixar**.
- **Suporte a Emulador Android TV no Windows:** Adicionado script `start-android-tv.bat` para iniciar o AVD `DisplayTV_AVD` e liberar `http://localhost:8080` automaticamente.

## Compilar e Testar (Windows PowerShell)
```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source)
$env:ANDROID_HOME = "D:\AndroidSdk"
.\gradlew.bat testDebugUnitTest assembleDebug
```
O APK gerado fica em:
`app/build/outputs/apk/debug/app-debug.apk`

## Testar no Emulador Android TV (Windows)
Execute o atalho na raiz do projeto:
```powershell
.\start-android-tv.bat
```
Em seguida, abra **http://localhost:8080** no navegador.

## Instalar na Android TV via ADB
### Via cabo USB
```powershell
& "C:\Android\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```
### Via Wi-Fi (Depuração de rede na TV)
```powershell
& "C:\Android\adb.exe" connect <IP-DA-TV>:5555
& "C:\Android\adb.exe" install -r app\build\outputs\apk\debug\app-debug.apk
```

## Atalhos do Controle Remoto
| Botão | Ação |
|---|---|
| `OK` / `Menu` / `Info` (ou toque na tela) | Abre/fecha o Overlay com QR Code, IP, `Config. TV` e controles rápidos |
| `Seta Direita` / `Next` | Avança para a próxima mídia |
| `Seta Esquerda` / `Previous` | Volta para a mídia anterior |
| `Play/Pause` / `Espaço` | Pausa ou retoma a apresentação |
| `Voltar` (1x no overlay / 2x no player) | Fecha o overlay ou sai do app com confirmação |

## Licença
Este projeto é distribuído sob a **Licença MIT** — software livre e de código aberto. Você é livre para usar, copiar, modificar, mesclar, publicar, distribuir, sublicenciar e/ou vender cópias deste software, mantendo o aviso de direitos autorais e esta permissão. Consulte o arquivo [LICENSE](LICENSE) para o texto completo.
