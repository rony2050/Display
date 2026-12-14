# DisplayTV — Android TV Digital Signage

Aplicação nativa para **Android TV** (Kotlin + Jetpack Compose + Media3 ExoPlayer + Room SQLite + Ktor CIO) para exibição local contínua de **imagens e vídeos**, gerenciada por **servidor web embutido** na própria TV sem depender de internet.

## Recursos Principais
- **100% Local e Offline:** Mídias salvas no armazenamento interno da TV e configurações/playlists persistidas em banco **SQLite (Room)**.
- **Servidor Web Embutido (Ktor CIO):** Painel administrativo responsivo (mobile-first, sem CDNs) acessível de qualquer celular ou PC na mesma rede via `http://<IP-DA-TV>:8080`.
- **Playlists / Campanhas Agendadas:** Data início/fim, janela de horário (com suporte a virada de meia-noite, ex: `22:00–06:00`), dias da semana, prioridade em conflitos, playlist padrão de fallback e modo de loop (`Loop Contínuo`, `Aleatório`, `Uma Vez`).
- **Rotação Real (0° / 90° / 180° / 270°) + Enquadramento:** Suporte completo para TVs horizontais ou montadas na vertical (totens/cardápios), usando `TextureView` no ExoPlayer e modos `Contain`, `Cover` e `Stretch` (global ou por item).
- **Controle Remoto (D-Pad) & QR Code:** Pressione **OK / Menu** no controle remoto para abrir o overlay com IP, QR Code escaneável e atalhos rápidos (`Pausar`, `Anterior`, `Próxima`, `Rotação`, `Escala`).
- **Segurança & Operação 24/7:** PIN opcional (SHA-256 + salt) no painel web, tela sempre ligada (`FLAG_KEEP_SCREEN_ON`) e inicialização automática opcional no boot.

## Compilar e Testar (Windows PowerShell)
```powershell
$env:JAVA_HOME = Split-Path (Split-Path (Get-Command java).Source)
$env:ANDROID_HOME = "$env:LOCALAPPDATA\Android\Sdk"
.\gradlew.bat testDebugUnitTest assembleDebug
```
O APK gerado fica em:
`app/build/outputs/apk/debug/app-debug.apk`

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
| `OK` / `Menu` / `Info` (ou toque na tela) | Abre/fecha o Overlay com QR Code, IP e controles rápidos |
| `Seta Direita` / `Next` | Avança para a próxima mídia |
| `Seta Esquerda` / `Previous` | Volta para a mídia anterior |
| `Play/Pause` / `Espaço` | Pausa ou retoma a apresentação |
| `Voltar` (1x no overlay / 2x no player) | Fecha o overlay ou sai do app com confirmação |
