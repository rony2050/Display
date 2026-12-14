# Android TV Digital Signage — Plano de Arquitetura e Implementação

## Overview
Aplicação nativa de **Digital Signage (Sinalização Digital)** para **Android TV** (e TV Boxes / tablets Android) para exibição contínua de **imagens e vídeos** salvos 100% localmente, controlada remotamente na rede Wi-Fi/LAN por meio de um **servidor web HTTP embutido** na própria TV. Suporta **playlists/campanhas agendadas** (data início/fim, janela de horário com suporte a virada de meia-noite, dias da semana, prioridade e modo de loop), **rotação completa de viewport (0°/90°/180°/270°)** para TVs horizontais ou totens verticais, modos de enquadramento (`contain`, `cover`, `stretch`), **overlay com QR Code/IP** acionável pelo controle remoto (D-Pad), **PIN opcional** no painel web e **tela sempre ligada** (`FLAG_KEEP_SCREEN_ON`).

## Project Type
**MOBILE** — Android TV Nativo (`minSdk 24` / `compileSdk 35` / `targetSdk 35`)
- **Primary Agent:** `@mobile-developer` (full-stack mobile/Android TV + painel web embutido em `assets/web/`)
- **Supporting Reviews:** `@database-architect` (schema Room SQLite), `@security-auditor` (PIN hash, upload sanitization, path traversal protection)

## Success Criteria
1. **Reprodução local offline 24/7**: Imagens (JPG, PNG, WebP, GIF) e vídeos (MP4, WebM, MKV) tocam em loop contínuo a partir do armazenamento interno da TV sem depender de internet.
2. **Rotação real (0°/90°/180°/270°) + Ajuste (`contain`, `cover`, `stretch`)**: Tanto imagens quanto vídeos (via `TextureView`) rotacionam corretamente mesmo quando a TV Box trava o HDMI em paisagem.
3. **Motor de Agendamento por Playlists/Campanhas**: Resolve automaticamente a playlist ativa por data, horário (incluindo janelas noturnas como 22:00–06:00), dias da semana (bitmask), prioridade e fallback padrão, com testes unitários cobrindo todos os casos de borda.
4. **Servidor Web Embutido (Ktor CIO)**: Acessível por celular/PC na rede local em `http://<IP-DA-TV>:8080`, servindo painel web responsivo 100% offline (sem CDNs), com upload por streaming para disco, CRUD de playlists/itens, preview de mídias, configurações de tela e controle remoto ao vivo.
5. **Segurança e UX TV**: PIN opcional armazenado com SHA-256 + salt aleatório; proteção contra path traversal em uploads/arquivos; overlay com QR Code/IP via botão OK/Menu do controle remoto; tela sempre ligada e auto-start opcional no boot.
6. **Build & Testes Verificados**: `./gradlew testDebugUnitTest` e `./gradlew assembleDebug` passam com zero erros, gerando `app-debug.apk` pronto para instalação via `adb`.

## Tech Stack
| Camada | Tecnologia | Justificativa |
|---|---|---|
| Linguagem | **Kotlin 2.0.21** + Coroutines / Flow | Oficial Android, nulo-seguro, reatividade nativa com Room e Ktor |
| UI (Android TV) | **Jetpack Compose + Material 3** | Renderização declarativa, foco D-Pad preciso, rotação via `graphicsLayer` |
| Player de Vídeo | **AndroidX Media3 (ExoPlayer)** + `TextureView` | Decodificação por hardware e suporte real à rotação 90°/270° (diferente de `SurfaceView`) |
| Player de Imagem | **Coil Compose** | Cache gerenciado em memória/disco para evitar OOM em TV Boxes de baixa RAM |
| Banco Local | **SQLite via Room (KSP)** | Queries tipadas, `Flow` reativo (mudança no painel web atualiza a TV instantaneamente) |
| Servidor Web Embutido | **Ktor Server CIO** (em Foreground Service) | Leve (sem Netty), streaming multipart direto para disco (suporta vídeos grandes sem estourar RAM) |
| Serialização | **Kotlinx Serialization JSON** | Rápida, sem reflexão pesada no Android |
| QR Code Offline | **ZXing Core** | Gera QR Code `Bitmap` 100% offline para `http://<IP>:<PORT>` |
| Painel Web Embutido | **HTML5 + CSS3 + Vanilla ES6 JS** (`assets/web/`) | Zero dependência externa/CDN (funciona em Wi-Fi sem internet), leve e responsivo no celular |
| Build & Testes | **Gradle Kotlin DSL + JUnit 4** | Padrão nativo Android, testes de agendamento, segurança e API local |

## File Structure
```text
D:\APLICACOES\DISPLAY\
├── DESIGN.md                                  # Tokens visuais e diretrizes (TV + Web Admin)
├── android-tv-signage.md                      # Este plano
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
│   ├── libs.versions.toml                     # Catálogo centralizado de dependências
│   └── wrapper/
│       ├── gradle-wrapper.jar
│       └── gradle-wrapper.properties
├── gradlew / gradlew.bat
└── app/
    ├── build.gradle.kts
    ├── proguard-rules.pro
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml            # LEANBACK_LAUNCHER, ForegroundService, BootReceiver
        │   ├── assets/web/
        │   │   ├── index.html                 # Painel Web SPA (offline-first, mobile-first)
        │   │   ├── styles.css                 # Tokens espelhados de DESIGN.md
        │   │   └── app.js                     # Upload c/ progresso, Playlists, Agenda, Tela, PIN
        │   ├── res/
        │   │   ├── drawable/tv_banner.xml     # Banner Android TV (320x180)
        │   │   ├── mipmap-anydpi-v26/         # Ícone adaptativo do app
        │   │   └── values/strings.xml & themes.xml
        │   └── java/com/display/signage/
        │       ├── SignageApplication.kt      # Container manual de dependências (DI leve)
        │       ├── MainActivity.kt            # Fullscreen, KeepAwake, D-Pad key handling
        │       ├── data/
        │       │   ├── db/
        │       │   │   ├── SignageDatabase.kt # Room SQLite (4 tabelas + índices)
        │       │   │   ├── Entities.kt        # MediaAssetEntity, PlaylistEntity, PlaylistItemEntity, DisplaySettingsEntity
        │       │   │   └── Daos.kt            # MediaDao, PlaylistDao, SettingsDao
        │       │   ├── storage/
        │       │   │   └── MediaStorageManager.kt # Armazenamento interno seguro + metadados
        │       │   └── repository/
        │       │       └── SignageRepository.kt   # Regras de negócio, PIN hash, CRUD transacional
        │       ├── domain/
        │       │   ├── Models.kt              # Enums (ScaleMode, LoopMode, StandbyMode) & DTOs
        │       │   ├── ScheduleResolver.kt    # Motor puro de agendamento (datas/horas/dias/prioridade)
        │       │   └── PinHasher.kt           # SHA-256 + salt + constant-time compare + tokens
        │       ├── server/
        │       │   ├── EmbeddedWebServer.kt   # Ktor CIO: REST API + Streaming Upload + Static UI
        │       │   ├── SignageServerService.kt# Foreground Service mantendo servidor ativo
        │       │   ├── NetworkUtils.kt        # Detecção de IP LAN/Wi-Fi da TV
        │       │   └── PlaybackCommandBus.kt  # Comandos remotos (Next/Prev/Pause/ToggleOverlay)
        │       ├── receiver/
        │       │   └── BootCompletedReceiver.kt # Auto-start opcional ao ligar a TV
        │       └── ui/
        │           ├── theme/Theme.kt         # Cores e tipografia de DESIGN.md
        │           ├── player/
        │           │   ├── SignageViewModel.kt# Estado reativo do player + timer + schedule ticker
        │           │   ├── SignagePlayerScreen.kt # Viewport rotacionável 0/90/180/270 + transições
        │           │   ├── VideoPlayerView.kt # ExoPlayer + TextureView + scale modes
        │           │   ├── StandbyScreen.kt   # Relógio + IP + QR Code ou Tela Preta
        │           │   └── TvControlOverlay.kt# Overlay D-Pad (QR Code, controles, rotação rápida)
        │           └── util/QrCodeGenerator.kt# Geração offline de QR Code via ZXing
        └── test/java/com/display/signage/
            ├── ScheduleResolverTest.kt        # Testes de data, hora, virada de meia-noite, dias, prioridade
            ├── PinHasherTest.kt               # Testes de hash, salt, validação e sessão
            └── SignageApiModelsTest.kt        # Testes de validação de entrada e serialização
```

## Task Breakdown

- [x] **T1 — Scaffold do Projeto Gradle + Configuração Android TV**
  - **Agent/Skill:** `@mobile-developer` (`@mobile-design`, `@clean-code`)
  - **Dependências:** Aprovação do plano e ambiente SDK/Gradle
  - **INPUT → OUTPUT → VERIFY:** Criar `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`, Gradle Wrapper e `AndroidManifest.xml` (com suporte `LEANBACK_LAUNCHER`, banner TV e permissões de rede/foreground/boot) → Projeto Gradle estruturado → `./gradlew tasks` lista tasks Android sem erro.

- [x] **T2 — Camada de Dados SQLite (Room) + Armazenamento Local de Mídias**
  - **Agent/Skill:** `@mobile-developer` + `@database-architect` (`@database-design`, `@clean-code`)
  - **Dependências:** T1
  - **INPUT → OUTPUT → VERIFY:** Implementar `Entities.kt`, `Daos.kt`, `SignageDatabase.kt` (com índices em FKs e `ON DELETE CASCADE`), `MediaStorageManager.kt` (streaming para `filesDir/media/`, sanitização de nomes, extração de resolução/duração de vídeo e limpeza de arquivos órfãos) e `SignageRepository.kt` → Persistência 100% local e reativa via `Flow` → Compilação KSP gera implementações Room sem warnings críticos.

- [x] **T3 — Motor de Agendamento de Playlists + Segurança PIN**
  - **Agent/Skill:** `@mobile-developer` + `@security-auditor` (`@testing-patterns`, `@clean-code`)
  - **Dependências:** T1
  - **INPUT → OUTPUT → VERIFY:** Implementar `Models.kt`, `ScheduleResolver.kt` (data início/fim, hora início/fim inclusive overnight, bitmask dias da semana, prioridade, fallback padrão, loop/shuffle) e `PinHasher.kt` (SHA-256 + SecureRandom salt + tokens de sessão em memória com expiração) + testes unitários (`ScheduleResolverTest`, `PinHasherTest`) → Lógica pura 100% coberta → `./gradlew testDebugUnitTest` passa 100%.

- [x] **T4 — Servidor Web Embutido (Ktor CIO) + Foreground Service + API REST**
  - **Agent/Skill:** `@mobile-developer` (`@api-patterns`, `@mobile-design`)
  - **Dependências:** T2, T3
  - **INPUT → OUTPUT → VERIFY:** Implementar `EmbeddedWebServer.kt` (rotas `/api/status`, `/api/auth/*`, `/api/media`, `/api/media/{id}/file`, `/api/playlists`, `/api/playlists/{id}/items`, `/api/settings`, `/api/control/*` + serviço estático de `assets/web/`), `SignageServerService.kt`, `NetworkUtils.kt`, `PlaybackCommandBus.kt` e `BootCompletedReceiver.kt` → Servidor HTTP completo rodando em background na TV → Compila sem conflitos de empacotamento e respeita autenticação PIN quando ativa.

- [x] **T5 — Painel Web Admin Responsivo (Offline SPA em `assets/web/`)**
  - **Agent/Skill:** `@mobile-developer` (`@design-spec`, `@clean-code`)
  - **Dependências:** T4, `DESIGN.md`
  - **INPUT → OUTPUT → VERIFY:** Criar `index.html`, `styles.css` e `app.js` seguindo rigorosamente os tokens de `DESIGN.md` (sem roxo, dark industrial, alvos ≥ 48px): tela de PIN, dashboard ao vivo com controles remotos, biblioteca com upload múltiplo + barra de progresso, editor completo de Playlists/Campanhas (datas, horários, dias da semana, prioridade, loop, reordenação e duração/enquadramento por item) e configurações de tela (rotação 0°/90°/180°/270°, escala padrão, transição, standby, áudio, porta e PIN) → Painel completo empacotado nos assets → Validação de sintaxe JS e inspeção de todos os fluxos REST.

- [x] **T6 — Player Android TV (Compose + ExoPlayer `TextureView` + Coil) & Overlay D-Pad**
  - **Agent/Skill:** `@mobile-developer` (`@mobile-design`, `@design-spec`)
  - **Dependências:** T2, T3, T4, `DESIGN.md`
  - **INPUT → OUTPUT → VERIFY:** Implementar `Theme.kt`, `QrCodeGenerator.kt`, `SignageViewModel.kt`, `VideoPlayerView.kt` (`TextureView` + `RESIZE_MODE_FIT`/`ZOOM`/`FILL`), `SignagePlayerScreen.kt` (viewport com rotação real 0°/90°/180°/270° + fade), `StandbyScreen.kt` (Relógio + QR Code ou Tela Preta), `TvControlOverlay.kt` (navegação D-Pad com foco nítido e atalhos rápidos), `MainActivity.kt` e `SignageApplication.kt` → App TV completo → Build limpo sem erros de Compose/Media3.

- [x] **T7 — Build Real do APK + Testes + Auditoria Final (Phase X)**
  - **Agent/Skill:** `@mobile-developer` + `@security-auditor`
  - **Dependências:** T5, T6
  - **INPUT → OUTPUT → VERIFY:** Configurar SDK Android CLI (se autorizado/necessário no ambiente Windows), rodar `./gradlew testDebugUnitTest`, `./gradlew assembleDebug`, `security_scan.py` e `mobile_audit.py` → `app/build/outputs/apk/debug/app-debug.apk` compilado e verificado → 100% verde + instruções de instalação via `adb`.

## Nota de Ambiente (Windows)
- **Já disponíveis nesta máquina:** `Java 17 (Temurin)`, `Node v22`, `Git`, `C:\Android\adb.exe` + `scrcpy.exe`, **Android SDK 35** em `%LOCALAPPDATA%\Android\Sdk` e **Gradle 8.10.2 Wrapper** no projeto.

## Phase X: Verification Checklist
- [x] Unit tests (`./gradlew testDebugUnitTest`) passam 100% (10/10 testes: `ScheduleResolverTest`, `PinHasherTest`, `ModelsTest`)
- [x] Build Android (`./gradlew assembleDebug`) gera APK sem erros (`app/build/outputs/apk/debug/app-debug.apk` — 23.68 MB)
- [x] Security scan (`python .agents/skills/vulnerability-scanner/scripts/security_scan.py .`) sem bloqueios críticos (0 findings — `[OK] SECURE`)
- [x] Mobile audit (`python .agents/skills/mobile-design/scripts/mobile_audit.py .`) aprovado (`PASS`)
- [x] Conformidade com `DESIGN.md` (zero roxo/violeta, alvos ≥ 48dp/px, contraste WCAG AA, foco D-Pad visível)
- [x] Revisão de fluxo completo (Upload → Playlist agendada → Rotação 0°/90°/180°/270° → Overlay QR Code → PIN)

## ✅ PHASE X COMPLETE
- Unit Tests: ✅ Pass (10/10 — `ScheduleResolverTest`, `PinHasherTest`, `ModelsTest`)
- JS Syntax (`node --check`): ✅ Pass
- Security (`security_scan.py`): ✅ 0 findings (`[OK] SECURE`)
- Mobile Audit (`mobile_audit.py`): ✅ Pass
- Android APK Build (`./gradlew.bat assembleDebug`): ✅ Success (`app/build/outputs/apk/debug/app-debug.apk`, 23.68 MB)
- Date: 2026-11-21
