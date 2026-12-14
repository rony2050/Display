---
version: 1.0.0
name: DisplayTV Broadcast Control
description: Industrial broadcast-grade dark design system for an Android TV Digital Signage player (10-foot D-Pad UI) and its embedded mobile-first Web Admin Panel.
colors:
  canvas-black: "#000000"
  surface-base: "#0B0E14"
  surface-elevated: "#131923"
  surface-card: "#1A2230"
  surface-interactive: "#222C3D"
  border-subtle: "#2A3548"
  border-focus: "#F59E0B"
  primary: "#F59E0B"
  primary-hover: "#D97706"
  on-primary: "#0B0E14"
  secondary: "#06B6D4"
  on-secondary: "#062028"
  success: "#10B981"
  warning: "#F59E0B"
  error: "#EF4444"
  on-error: "#FFFFFF"
  text-primary: "#F1F5F9"
  text-secondary: "#94A3B8"
  text-muted: "#64748B"
typography:
  tv-clock:
    fontFamily: Roboto
    fontSize: 88px
    fontWeight: 700
    lineHeight: 1.0
    letterSpacing: -0.03em
  tv-headline:
    fontFamily: Roboto
    fontSize: 32px
    fontWeight: 700
    lineHeight: 1.2
    letterSpacing: -0.01em
  tv-title:
    fontFamily: Roboto
    fontSize: 22px
    fontWeight: 600
    lineHeight: 1.3
  tv-body:
    fontFamily: Roboto
    fontSize: 18px
    fontWeight: 400
    lineHeight: 1.5
  web-h1:
    fontFamily: system-ui, -apple-system, Segoe UI, Roboto, sans-serif
    fontSize: 24px
    fontWeight: 700
    lineHeight: 1.25
    letterSpacing: -0.02em
  web-h2:
    fontFamily: system-ui, -apple-system, Segoe UI, Roboto, sans-serif
    fontSize: 18px
    fontWeight: 600
    lineHeight: 1.3
  web-body:
    fontFamily: system-ui, -apple-system, Segoe UI, Roboto, sans-serif
    fontSize: 15px
    fontWeight: 400
    lineHeight: 1.5
  web-label:
    fontFamily: system-ui, -apple-system, Segoe UI, Roboto, sans-serif
    fontSize: 13px
    fontWeight: 600
    lineHeight: 1.3
    letterSpacing: 0.02em
  mono-url:
    fontFamily: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace
    fontSize: 15px
    fontWeight: 600
    lineHeight: 1.4
rounded:
  none: 0px
  sm: 6px
  md: 10px
  lg: 14px
  xl: 20px
  full: 9999px
spacing:
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  tv-safe-h: 48px
  tv-safe-v: 27px
components:
  button-primary:
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    rounded: "{rounded.md}"
    height: 48px
    padding: 16px
  button-secondary:
    backgroundColor: "{colors.surface-interactive}"
    textColor: "{colors.text-primary}"
    rounded: "{rounded.md}"
    height: 48px
    padding: 16px
  button-danger:
    backgroundColor: "{colors.error}"
    textColor: "{colors.on-error}"
    rounded: "{rounded.md}"
    height: 48px
    padding: 16px
  tv-focus-button:
    backgroundColor: "{colors.surface-card}"
    textColor: "{colors.text-primary}"
    rounded: "{rounded.lg}"
    height: 56px
    padding: 20px
  card-panel:
    backgroundColor: "{colors.surface-card}"
    rounded: "{rounded.lg}"
    padding: 20px
  input-field:
    backgroundColor: "{colors.surface-base}"
    textColor: "{colors.text-primary}"
    rounded: "{rounded.md}"
    height: 48px
    padding: 12px
  day-chip:
    backgroundColor: "{colors.surface-interactive}"
    textColor: "{colors.text-primary}"
    rounded: "{rounded.sm}"
    height: 44px
    width: 44px
---

# DisplayTV — Design Specification

## Overview
**DisplayTV** tem duas interfaces com propósitos distintos, unificadas por uma estética **Broadcast Control** (escura, precisa, sem distrações, com contraste máximo):
1. **Tela Android TV (10-foot UI):** Durante a exibição, o conteúdo (imagens e vídeos) ocupa 100% da tela sobre fundo preto puro (`canvas-black`). Quando ociosa (Standby) ou acionada via controle remoto (Overlay), exibe informações críticas (relógio, IP, QR Code, controles rápidos) legíveis a 3 metros de distância, com anel de foco D-Pad inconfundível.
2. **Painel Web Embutido (Mobile-First):** Acessado pelo celular ou computador na rede local sem internet. Interface limpa com abas diretas (**Ao Vivo**, **Mídias**, **Playlists**, **Tela & Sistema**), alvos de toque ≥ 48px e feedback imediato em cada ação.

## Colors
- **Broadcast Canvas (`canvas-black`, `#000000`):** Fundo absoluto do player e barras letterbox (economia de energia em TVs OLED e zero vazamento de borda).
- **Obsidian Surfaces (`surface-base` `#0B0E14`, `surface-elevated` `#131923`, `surface-card` `#1A2230`):** Hierarquia tonal limpa sem sombras borradas.
- **Signal Amber (`primary`, `#F59E0B`):** Cor primária de ação, destaque de foco D-Pad na TV e indicadores de seleção ativa. Alto contraste contra escuro (`#0B0E14` sobre `#F59E0B` > 9.5:1).
- **Live Cyan (`secondary`, `#06B6D4`):** Badges informativos (URL do servidor, estado "Em reprodução", metadados técnicos).
- **Semantic Status:** Emerald (`#10B981`) para servidor online/playlist ativa; Crimson (`#EF4444`) exclusivamente para exclusão e erros.
- **Zero Purple/Violet:** Nenhum tom roxo ou gradiente neon genérico.

## Typography
- **Android TV:** Roboto nativo do sistema com escala generosa (`88sp` relógio de standby, `32sp` títulos de overlay, mínimo `18sp` para textos lidos à distância) e `tabular-nums` no relógio/temporizadores.
- **Web Admin:** Pilha de fontes nativas do sistema (`system-ui`, `Roboto`, `Segoe UI`) para carregamento instantâneo 100% offline, e fonte monoespaçada (`mono-url`) para IPs, portas e horários (`08:00–18:00`).

## Layout
- **Android TV Overscan Safe Area:** Margem mínima de `48dp` horizontal e `27dp` vertical em telas de Standby e Overlay para evitar cortes em TVs antigas.
- **Viewport Rotacionável:** O contêiner do player suporta rotação geométrica completa (`0°`, `90°`, `180°`, `270°`), trocando largura e altura úteis quando em `90°` ou `270°`.
- **Web Admin:** Layout de coluna única fluida no celular (com barra de navegação inferior fixa na zona do polegar) que se expande para grade de 2–3 colunas em tablets e desktops (max-width `1120px`).

## Elevation & Depth
- Superfícies separadas por degraus tonais (`surface-base` → `surface-elevated` → `surface-card`) + borda fina de `1px` em `border-subtle` (`#2A3548`).
- No Overlay da TV, scrim translúcido `rgba(11, 14, 20, 0.88)` garante leitura perfeita sobre qualquer vídeo/imagem em pausa.
- Elementos em foco no D-Pad ganham borda de `3dp` em `border-focus` (`#F59E0B`) e leve escala (`1.03x`).

## Shapes
- Cantos técnicos e consistentes: `10px` para botões e inputs, `14px` para cards e blocos de mídia, `20px` para o painel de QR Code na TV, `9999px` para badges de status.
- O player em tela cheia usa `0px` (edge-to-edge sem bordas).

## Components
- **TV QR Card:** Fundo branco puro `#FFFFFF` em volta do QR Code (zona silenciosa de `16dp`) dentro de um container `surface-card` para leitura instantânea pela câmera do celular mesmo em ambientes escuros.
- **TV Control Overlay:** Botões D-Pad com altura mínima `56dp`, espaçamento `12dp`, ícones vetoriais nítidos + rótulo curto em português.
- **Web Navigation Bar:** 4 destinos fixos na base no mobile (`Ao Vivo`, `Mídias`, `Playlists`, `Sistema`), altura `64px`, alvos ≥ `48px`.
- **Day-of-Week Selector:** 7 botões quadrados (`D S T Q Q S S`, `44×44px` cada) com estado selecionado em `primary` (`#F59E0B`) e texto `on-primary`.
- **Upload Dropzone:** Área destacada com progresso percentual linear em tempo real e validação imediata de tipo de arquivo.

## Do's and Don'ts
- **Do** manter o player 100% limpo durante a reprodução (nenhum ícone, marca d'água ou barra visível quando o overlay está fechado).
- **Do** garantir contraste WCAG AA+ e foco D-Pad explícito em todos os controles da TV.
- **Do** manter o painel web 100% autocontido (sem Google Fonts, sem CDNs externos).
- **Don't** usar roxo/violeta ou animações pesadas que causem queda de FPS em TV Boxes modestas.
- **Don't** usar `SurfaceView` para vídeo no player rotacionável (usar `TextureView` para rotação 90°/270° sem clipping).
