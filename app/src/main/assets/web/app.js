(() => {
  "use strict";

  const TOKEN_KEY = "displaytv_auth_token";
  const DAY_LABELS = [
    [1, "Dom"],
    [2, "Seg"],
    [4, "Ter"],
    [8, "Qua"],
    [16, "Qui"],
    [32, "Sex"],
    [64, "Sáb"]
  ];

  const state = {
    token: sessionStorage.getItem(TOKEN_KEY) || "",
    pinEnabled: false,
    activeTab: "live",
    status: null,
    media: [],
    playlists: [],
    settings: null,
    editingPlaylistId: null,
    selectedRotation: 0,
    liveTimer: null
  };

  const $ = (id) => document.getElementById(id);

  function h(tag, attrs = {}, children = []) {
    const el = document.createElement(tag);
    Object.entries(attrs).forEach(([key, val]) => {
      if (val === null || val === undefined || val === false) return;
      if (key === "class") {
        el.className = val;
      } else if (key === "dataset") {
        Object.entries(val).forEach(([dk, dv]) => {
          el.dataset[dk] = String(dv);
        });
      } else if (key === "style" && typeof val === "object") {
        Object.assign(el.style, val);
      } else if (key in el && typeof val === "boolean") {
        el[key] = val;
      } else {
        el.setAttribute(key, String(val));
      }
    });
    const list = Array.isArray(children) ? children : [children];
    list.forEach((child) => {
      if (child === null || child === undefined || child === false) return;
      if (typeof child === "string" || typeof child === "number") {
        el.appendChild(document.createTextNode(String(child)));
      } else {
        el.appendChild(child);
      }
    });
    return el;
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return "0 B";
    const units = ["B", "KB", "MB", "GB", "TB"];
    let idx = 0;
    let val = bytes;
    while (val >= 1024 && idx < units.length - 1) {
      val /= 1024;
      idx++;
    }
    return `${val.toFixed(idx >= 2 ? 1 : 0)} ${units[idx]}`;
  }

  function formatDuration(ms) {
    if (!ms || ms <= 0) return "";
    const totalSec = Math.round(ms / 1000);
    const min = Math.floor(totalSec / 60);
    const sec = totalSec % 60;
    return `${min}:${String(sec).padStart(2, "0")}`;
  }

  function mediaUrlWithToken(url) {
    if (!state.token || !state.pinEnabled) return url;
    const sep = url.includes("?") ? "&" : "?";
    return `${url}${sep}token=${encodeURIComponent(state.token)}`;
  }

  function createThumbElement(media) {
    const src = mediaUrlWithToken(media.url);
    if (media.mediaType === "VIDEO") {
      return h("video", {
        src: `${src}#t=0.5`,
        muted: true,
        playsInline: true,
        preload: "metadata"
      });
    }
    return h("img", {
      src,
      alt: media.originalName,
      loading: "lazy"
    });
  }

  let toastTimer = null;
  function showToast(message, isError = false) {
    const el = $("toast");
    el.textContent = message;
    el.classList.toggle("error", isError);
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 3200);
  }

  async function api(path, options = {}) {
    const headers = Object.assign({}, options.headers || {});
    if (state.token) {
      headers["X-Auth-Token"] = state.token;
    }
    if (options.body && !(options.body instanceof FormData) && !headers["Content-Type"]) {
      headers["Content-Type"] = "application/json";
    }
    const res = await fetch(path, Object.assign({}, options, { headers }));
    if (res.status === 401) {
      state.token = "";
      sessionStorage.removeItem(TOKEN_KEY);
      showPinGate();
      throw new Error("Sessão expirada. Informe o PIN novamente.");
    }
    const text = await res.text();
    let payload = null;
    try {
      payload = text ? JSON.parse(text) : null;
    } catch (_) {
      payload = null;
    }
    if (!res.ok) {
      throw new Error((payload && payload.message) || `Erro HTTP ${res.status}`);
    }
    return payload;
  }

  function showPinGate() {
    $("app-shell").classList.add("hidden");
    $("pin-screen").classList.remove("hidden");
    $("pin-error").classList.add("hidden");
    $("pin-input").value = "";
    setTimeout(() => $("pin-input").focus(), 50);
  }

  function showAppShell() {
    $("pin-screen").classList.add("hidden");
    $("app-shell").classList.remove("hidden");
    $("btn-logout").classList.toggle("hidden", !state.pinEnabled);
  }

  async function bootstrap() {
    try {
      const auth = await api("/api/auth/status");
      state.pinEnabled = !!auth.pinEnabled;
      if (auth.pinEnabled && !auth.authenticated) {
        showPinGate();
        return;
      }
      showAppShell();
      await refreshAll();
      startLivePolling();
    } catch (err) {
      showToast(err.message || "Falha ao conectar na TV", true);
    }
  }

  function startLivePolling() {
    clearInterval(state.liveTimer);
    state.liveTimer = setInterval(() => {
      if (state.activeTab === "live" && !$("app-shell").classList.contains("hidden")) {
        loadStatus().catch(() => {});
        const autoEl = $("shot-auto-refresh");
        if (autoEl && autoEl.checked) {
          refreshScreenshot(true);
        }
      }
    }, 5000);
  }

  let shotInFlight = false;
  function refreshScreenshot(silent = false) {
    if (shotInFlight) return;
    shotInFlight = true;
    const imgEl = $("live-screenshot-img");
    const fallbackEl = $("live-screenshot-fallback");
    const tsEl = $("shot-timestamp");
    const url = mediaUrlWithToken(`/api/screenshot?t=${Date.now()}`);

    const loader = new Image();
    loader.onload = () => {
      shotInFlight = false;
      imgEl.src = loader.src;
      imgEl.classList.remove("hidden");
      fallbackEl.classList.add("hidden");
      const nowStr = new Date().toLocaleTimeString("pt-BR");
      tsEl.textContent = `Última captura: ${nowStr}`;
    };
    loader.onerror = () => {
      shotInFlight = false;
      if (imgEl.classList.contains("hidden")) {
        fallbackEl.textContent = "Tela indisponível no momento (verifique se o app está aberto na tela).";
        fallbackEl.classList.remove("hidden");
      }
      if (!silent) {
        showToast("Não foi possível capturar a tela agora.", true);
      }
    };
    loader.src = url;
  }

  async function downloadScreenshot() {
    try {
      const headers = {};
      if (state.token) headers["X-Auth-Token"] = state.token;
      const res = await fetch(`/api/screenshot?t=${Date.now()}`, { headers });
      if (!res.ok) throw new Error("Tela indisponível para download.");
      const blob = await res.blob();
      const blobUrl = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = blobUrl;
      link.download = `displaytv-print-${Date.now()}.jpg`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      setTimeout(() => URL.revokeObjectURL(blobUrl), 2000);
      showToast("Print salvo!");
    } catch (err) {
      showToast(err.message || "Falha ao baixar print.", true);
    }
  }

  async function refreshAll() {
    await Promise.all([loadStatus(), loadMedia(), loadPlaylists()]);
    if (state.activeTab === "live") {
      refreshScreenshot(true);
    }
  }

  async function loadStatus() {
    const data = await api("/api/status");
    state.status = data;
    state.settings = data.settings;
    state.pinEnabled = !!data.settings.pinEnabled;
    $("btn-logout").classList.toggle("hidden", !state.pinEnabled);
    renderLive();
    renderSettingsForm();
  }

  async function loadMedia() {
    state.media = await api("/api/media");
    renderMediaGrid();
  }

  async function loadPlaylists() {
    state.playlists = await api("/api/playlists");
    renderPlaylistsList();
    if (state.editingPlaylistId) {
      const current = state.playlists.find((p) => p.id === state.editingPlaylistId);
      if (current) renderPlaylistItems(current);
    }
  }

  /* ==================== RENDER LIVE ==================== */
  function renderLive() {
    const st = state.status;
    if (!st) return;

    $("header-url").textContent = st.serverUrl;
    $("stat-url").textContent = st.serverUrl;

    const dt = new Date(st.serverTimeIso);
    const clockStr = isNaN(dt.getTime())
      ? st.serverTimeIso
      : dt.toLocaleString("pt-BR", { dateStyle: "short", timeStyle: "medium" });
    $("live-clock").textContent = `Horário da TV: ${clockStr}`;

    const pb = st.playback || {};
    $("live-playlist-name").textContent = pb.activePlaylistName || "Em espera (Standby)";
    $("live-media-name").textContent = pb.currentMediaName
      ? `Mídia ${pb.currentItemIndex + 1}/${pb.totalItemsInPlaylist}: ${pb.currentMediaName}`
      : "Nenhuma mídia ativa no horário atual";

    $("btn-toggle-pause").textContent = pb.isPaused ? "▶ Retomar" : "⏸ Pausar";

    const badges = [];
    if (pb.isPaused) {
      badges.push(h("span", { class: "badge badge-amber" }, "Pausado"));
    } else if (pb.isPlaying) {
      badges.push(h("span", { class: "badge badge-live" }, "Em reprodução"));
    } else {
      badges.push(h("span", { class: "badge" }, "Standby"));
    }
    if (pb.currentMediaType) {
      badges.push(h("span", { class: "badge badge-cyan" }, pb.currentMediaType));
    }
    if (pb.isOverlayVisible) {
      badges.push(h("span", { class: "badge badge-amber" }, "Overlay Visível"));
    }
    $("live-badges").replaceChildren(...badges);

    const scaleNames = { CONTAIN: "Ajustar", COVER: "Preencher", STRETCH: "Esticar" };
    $("stat-display").textContent = `${st.settings.rotationDegrees}° • ${scaleNames[st.settings.defaultScaleMode] || st.settings.defaultScaleMode}`;
    $("stat-media-count").textContent = `${st.storage.mediaCount} arquivo(s) (${formatBytes(st.storage.mediaUsedBytes)})`;
    $("stat-storage").textContent = `${formatBytes(st.storage.freeBytes)} livres`;

    const usedTotal = Math.max(0, st.storage.totalBytes - st.storage.freeBytes);
    const pct = st.storage.totalBytes > 0 ? Math.min(100, Math.round((usedTotal / st.storage.totalBytes) * 100)) : 0;
    $("storage-bar").style.width = `${pct}%`;
  }

  /* ==================== RENDER MEDIA ==================== */
  function renderMediaGrid() {
    const grid = $("media-grid");
    const empty = $("media-empty");

    if (!state.media.length) {
      grid.replaceChildren();
      empty.classList.remove("hidden");
      return;
    }
    empty.classList.add("hidden");

    const cards = state.media.map((m) => {
      const isVideo = m.mediaType === "VIDEO";
      const dim = m.width && m.height ? `${m.width}×${m.height}` : "";
      const dur = isVideo && m.durationMs ? ` • ${formatDuration(m.durationMs)}` : "";
      const details = `${formatBytes(m.sizeBytes)}${dim ? " • " + dim : ""}${dur}`;

      return h("article", { class: "media-card" }, [
        h("div", { class: "media-thumb", dataset: { previewId: m.id } }, [
          createThumbElement(m),
          h("span", { class: "media-type-tag" }, isVideo ? "VÍDEO" : "FOTO")
        ]),
        h("div", { class: "media-meta" }, [
          h("div", { class: "media-name", title: m.originalName }, m.originalName),
          h("div", { class: "muted", style: { fontSize: "12px" } }, details)
        ]),
        h("div", { class: "media-actions" }, [
          h("button", { type: "button", class: "btn btn-secondary", dataset: { previewId: m.id } }, "Ver"),
          h("button", { type: "button", class: "btn btn-danger", dataset: { deleteMedia: m.id } }, "Excluir")
        ])
      ]);
    });

    grid.replaceChildren(...cards);
  }

  function uploadFiles(fileList, playlistId = null) {
    if (!fileList || !fileList.length) return;
    const formData = new FormData();
    Array.from(fileList).forEach((f) => formData.append("file", f, f.name));

    const url = playlistId
      ? `/api/media/upload?playlistId=${encodeURIComponent(playlistId)}`
      : "/api/media/upload";

    const progressWrap = $("upload-progress-wrap");
    const progressBar = $("upload-progress-bar");
    const progressPct = $("upload-progress-pct");
    const progressLabel = $("upload-progress-label");

    if (!playlistId) {
      progressWrap.classList.remove("hidden");
      progressBar.style.width = "0%";
      progressPct.textContent = "0%";
      progressLabel.textContent = `Enviando ${fileList.length} arquivo(s)...`;
    } else {
      showToast(`Enviando ${fileList.length} arquivo(s) para a playlist...`);
    }

    const xhr = new XMLHttpRequest();
    xhr.open("POST", url, true);
    if (state.token) {
      xhr.setRequestHeader("X-Auth-Token", state.token);
    }

    xhr.upload.onprogress = (ev) => {
      if (ev.lengthComputable && !playlistId) {
        const pct = Math.round((ev.loaded / ev.total) * 100);
        progressBar.style.width = `${pct}%`;
        progressPct.textContent = `${pct}%`;
      }
    };

    xhr.onload = async () => {
      if (!playlistId) progressWrap.classList.add("hidden");
      if (xhr.status === 401) {
        showPinGate();
        return;
      }
      let data = null;
      try { data = JSON.parse(xhr.responseText); } catch (_) {}
      if (xhr.status >= 200 && xhr.status < 300) {
        const count = (data && data.uploaded && data.uploaded.length) || 0;
        const errs = (data && data.errors) || [];
        showToast(
          errs.length
            ? `${count} enviado(s), ${errs.length} erro(s): ${errs[0]}`
            : `${count} mídia(s) salva(s) na TV!`,
          errs.length > 0 && count === 0
        );
        await refreshAll();
      } else {
        showToast((data && data.message) || "Falha ao enviar arquivo.", true);
      }
    };

    xhr.onerror = () => {
      if (!playlistId) progressWrap.classList.add("hidden");
      showToast("Erro de rede durante o upload.", true);
    };

    xhr.send(formData);
  }

  /* ==================== RENDER PLAYLISTS ==================== */
  function describeDays(mask) {
    if (mask === 127) return "Todos os dias";
    if (mask === 62) return "Seg–Sex";
    if (mask === 65) return "Fim de semana";
    const names = DAY_LABELS.filter(([bit]) => (mask & bit) !== 0).map(([, name]) => name);
    return names.length ? names.join(", ") : "Nenhum dia";
  }

  function describeSchedule(p) {
    if (p.isDefaultFallback) return "Exibida automaticamente quando nenhuma campanha agendada está ativa";
    const parts = [];
    if (p.startDate || p.endDate) {
      parts.push(`${p.startDate || "..."} até ${p.endDate || "..."}`);
    } else {
      parts.push("Sem limite de data");
    }
    if (p.startTime || p.endTime) {
      parts.push(`${p.startTime || "00:00"}–${p.endTime || "23:59"}`);
    } else {
      parts.push("24h");
    }
    parts.push(describeDays(p.daysOfWeekMask));
    return parts.join(" • ");
  }

  function renderPlaylistsList() {
    const container = $("playlists-list");
    const empty = $("playlists-empty");
    if (!state.playlists.length) {
      container.replaceChildren();
      empty.classList.remove("hidden");
      return;
    }
    empty.classList.add("hidden");

    const loopNames = { LOOP: "Loop Contínuo", SHUFFLE: "Aleatório", ONCE: "Uma vez" };
    const activeId = state.status && state.status.playback ? state.status.playback.activePlaylistId : null;

    const cards = state.playlists.map((p) => {
      const isNow = p.id === activeId;
      const badgeChildren = [];
      if (isNow) badgeChildren.push(h("span", { class: "badge badge-live" }, "● No ar agora"));
      badgeChildren.push(h("span", { class: `badge ${p.isEnabled ? "badge-cyan" : ""}` }, p.isEnabled ? "Ativa" : "Desativada"));
      badgeChildren.push(
        p.isDefaultFallback
          ? h("span", { class: "badge badge-amber" }, "Fallback Padrão")
          : h("span", { class: "badge" }, `Prioridade ${p.priority}`)
      );
      badgeChildren.push(h("span", { class: "badge" }, loopNames[p.loopMode] || p.loopMode));
      badgeChildren.push(h("span", { class: "badge" }, `${p.items.length} mídia(s)`));

      return h("article", { class: "playlist-card" }, [
        h("div", { class: "playlist-card-head" }, [
          h("div", {}, [
            h("div", { class: "playlist-title" }, p.name),
            h("p", { class: "muted" }, describeSchedule(p))
          ]),
          h("div", { class: "btn-group" }, [
            h("button", { type: "button", class: "btn btn-primary btn-sm", dataset: { editPl: p.id } }, "Editar / Mídias"),
            h("button", { type: "button", class: "btn btn-secondary btn-sm", dataset: { dupPl: p.id } }, "Duplicar"),
            h("button", { type: "button", class: "btn btn-danger btn-sm", dataset: { delPl: p.id } }, "Excluir")
          ])
        ]),
        h("div", { class: "badge-row" }, badgeChildren)
      ]);
    });

    container.replaceChildren(...cards);
  }

  function openPlaylistModal(playlist = null) {
    state.editingPlaylistId = playlist ? playlist.id : null;
    $("playlist-modal-title").textContent = playlist ? `Editar: ${playlist.name}` : "Nova Playlist / Campanha";
    $("pl-id").value = playlist ? playlist.id : "";
    $("pl-name").value = playlist ? playlist.name : "";
    $("pl-loop").value = playlist ? playlist.loopMode : "LOOP";
    $("pl-priority").value = playlist ? String(playlist.priority) : "0";
    $("pl-enabled").checked = playlist ? !!playlist.isEnabled : true;
    $("pl-fallback").checked = playlist ? !!playlist.isDefaultFallback : false;
    $("pl-start-date").value = (playlist && playlist.startDate) || "";
    $("pl-end-date").value = (playlist && playlist.endDate) || "";
    $("pl-start-time").value = (playlist && playlist.startTime) || "";
    $("pl-end-time").value = (playlist && playlist.endTime) || "";

    const mask = playlist ? playlist.daysOfWeekMask : 127;
    $("pl-days-picker").querySelectorAll(".day-chip").forEach((chip) => {
      const bit = Number(chip.dataset.bit);
      chip.classList.toggle("selected", (mask & bit) !== 0);
    });

    const itemsSec = $("playlist-items-section");
    if (playlist) {
      itemsSec.classList.remove("hidden");
      renderPlaylistItems(playlist);
    } else {
      itemsSec.classList.add("hidden");
    }

    $("playlist-modal").classList.remove("hidden");
  }

  function renderPlaylistItems(playlist) {
    const listEl = $("playlist-items-list");
    const emptyEl = $("playlist-items-empty");

    if (!playlist.items.length) {
      listEl.replaceChildren();
      emptyEl.classList.remove("hidden");
      return;
    }
    emptyEl.classList.add("hidden");

    const rows = playlist.items.map((item, idx) => {
      const m = item.media;
      const isVideo = m.mediaType === "VIDEO";
      const durVal = item.durationSec != null ? String(item.durationSec) : "";
      const scaleVal = item.scaleModeOverride || "";

      const scaleSelect = h("select", {
        style: { width: "138px" },
        dataset: { itemScale: item.id },
        title: "Enquadramento"
      }, [
        h("option", { value: "", selected: scaleVal === "" }, "Escala Global"),
        h("option", { value: "CONTAIN", selected: scaleVal === "CONTAIN" }, "Contain"),
        h("option", { value: "COVER", selected: scaleVal === "COVER" }, "Cover"),
        h("option", { value: "STRETCH", selected: scaleVal === "STRETCH" }, "Stretch")
      ]);

      return h("div", { class: "pl-item-row", dataset: { itemId: item.id } }, [
        h("div", { class: "pl-item-thumb" }, [createThumbElement(m)]),
        h("div", {}, [
          h("div", { class: "media-name" }, [
            `${idx + 1}. ${m.originalName} `,
            h("span", { class: "muted" }, isVideo ? "(Vídeo)" : "(Foto)")
          ]),
          h("div", { class: "pl-item-controls" }, [
            h("button", {
              type: "button",
              class: "btn btn-secondary btn-sm",
              dataset: { moveItem: item.id, dir: "-1" },
              disabled: idx === 0
            }, "▲"),
            h("button", {
              type: "button",
              class: "btn btn-secondary btn-sm",
              dataset: { moveItem: item.id, dir: "1" },
              disabled: idx === playlist.items.length - 1
            }, "▼"),
            h("input", {
              type: "number",
              min: "1",
              max: "3600",
              placeholder: isVideo ? "Vídeo todo" : "Padrão (s)",
              value: durVal,
              style: { width: "110px" },
              dataset: { itemDur: item.id },
              title: "Duração em segundos (vazio = padrão)"
            }),
            scaleSelect,
            h("button", { type: "button", class: "btn btn-secondary btn-sm", dataset: { saveItem: item.id } }, "Salvar"),
            h("button", { type: "button", class: "btn btn-danger btn-sm", dataset: { removeItem: item.id } }, "Remover")
          ])
        ])
      ]);
    });

    listEl.replaceChildren(...rows);
  }

  function readSelectedDaysMask() {
    let mask = 0;
    $("pl-days-picker").querySelectorAll(".day-chip.selected").forEach((chip) => {
      mask |= Number(chip.dataset.bit);
    });
    return mask;
  }

  /* ==================== RENDER SETTINGS ==================== */
  function renderSettingsForm() {
    const s = state.settings;
    if (!s) return;

    state.selectedRotation = s.rotationDegrees;
    $("rotation-picker").querySelectorAll(".choice-card").forEach((card) => {
      card.classList.toggle("selected", Number(card.dataset.rotation) === state.selectedRotation);
    });

    $("set-scale-mode").value = s.defaultScaleMode;
    $("set-image-duration").value = String(s.defaultImageDurationSec);
    $("set-transition-type").value = s.transitionType;
    $("set-transition-ms").value = String(s.transitionDurationMs);
    $("set-standby-mode").value = s.standbyMode;
    const volPct = Math.round((s.videoVolume ?? 1) * 100);
    $("set-video-volume").value = String(volPct);
    $("vol-label").textContent = `${volPct}%`;
    $("set-video-muted").checked = !!s.videoMuted;
    $("set-autostart").checked = !!s.autoStartOnBoot;
    $("set-server-port").value = String(s.serverPort);

    $("pin-cfg-enabled").checked = !!s.pinEnabled;
    $("pin-current-wrap").classList.toggle("hidden", !s.pinEnabled);

    const auto = (state.status && state.status.autostartStatus) || {};
    const launcherBadge = $("badge-launcher-status");
    if (launcherBadge) {
      launcherBadge.textContent = auto.isDefaultLauncher ? "Ativo" : "Inativo";
      launcherBadge.className = `badge ${auto.isDefaultLauncher ? "badge-live" : "badge-amber"}`;
    }
    const overlayBadge = $("badge-overlay-status");
    if (overlayBadge) {
      overlayBadge.textContent = auto.canDrawOverlays ? "Permitido" : "Pendente";
      overlayBadge.className = `badge ${auto.canDrawOverlays ? "badge-live" : "badge-amber"}`;
    }
  }

  /* ==================== EVENTS ==================== */
  function bindEvents() {
    $("pin-login-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      $("pin-error").classList.add("hidden");
      try {
        const res = await api("/api/auth/login", {
          method: "POST",
          body: JSON.stringify({ pin: $("pin-input").value.trim() })
        });
        state.token = res.token;
        sessionStorage.setItem(TOKEN_KEY, res.token);
        showAppShell();
        await refreshAll();
        startLivePolling();
      } catch (err) {
        $("pin-error").textContent = err.message || "PIN inválido.";
        $("pin-error").classList.remove("hidden");
      }
    });

    $("btn-logout").addEventListener("click", async () => {
      try { await api("/api/auth/logout", { method: "POST" }); } catch (_) {}
      state.token = "";
      sessionStorage.removeItem(TOKEN_KEY);
      showPinGate();
    });

    document.querySelectorAll(".nav-item").forEach((btn) => {
      btn.addEventListener("click", () => {
        const tab = btn.dataset.tab;
        state.activeTab = tab;
        document.querySelectorAll(".nav-item").forEach((n) => n.classList.toggle("active", n.dataset.tab === tab));
        document.querySelectorAll(".tab-panel").forEach((p) => p.classList.toggle("active", p.id === `tab-${tab}`));
        if (tab === "live") {
          loadStatus().catch(() => {});
          refreshScreenshot(true);
        }
        if (tab === "media") loadMedia().catch(() => {});
        if (tab === "playlists") loadPlaylists().catch(() => {});
        if (tab === "settings") loadStatus().catch(() => {});
      });
    });

    $("btn-refresh-live").addEventListener("click", () => {
      loadStatus().then(() => {
        refreshScreenshot(false);
        showToast("Status atualizado.");
      }).catch((e) => showToast(e.message, true));
    });

    $("btn-refresh-shot").addEventListener("click", () => refreshScreenshot(false));
    $("btn-download-shot").addEventListener("click", () => downloadScreenshot());

    $("btn-open-home-settings").addEventListener("click", async () => {
      try {
        await api("/api/control/open-home-settings", { method: "POST" });
        showToast("Tela de escolha do Launcher aberta na TV!");
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("btn-open-overlay-perm").addEventListener("click", async () => {
      try {
        await api("/api/control/open-overlay-permission", { method: "POST" });
        showToast("Permissão de sobreposição aberta na TV!");
      } catch (err) {
        showToast(err.message, true);
      }
    });

    document.querySelectorAll("[data-control]").forEach((btn) => {
      btn.addEventListener("click", async () => {
        try {
          await api(`/api/control/${btn.dataset.control}`, { method: "POST" });
          setTimeout(() => {
            loadStatus().catch(() => {});
            refreshScreenshot(true);
          }, 350);
        } catch (err) {
          showToast(err.message, true);
        }
      });
    });

    const dropzone = $("upload-dropzone");
    const fileInput = $("media-file-input");

    $("btn-choose-files").addEventListener("click", (e) => {
      e.stopPropagation();
      fileInput.click();
    });
    dropzone.addEventListener("click", () => fileInput.click());
    dropzone.addEventListener("dragover", (e) => {
      e.preventDefault();
      dropzone.classList.add("dragover");
    });
    dropzone.addEventListener("dragleave", () => dropzone.classList.remove("dragover"));
    dropzone.addEventListener("drop", (e) => {
      e.preventDefault();
      dropzone.classList.remove("dragover");
      uploadFiles(e.dataTransfer.files);
    });
    fileInput.addEventListener("change", () => {
      uploadFiles(fileInput.files);
      fileInput.value = "";
    });

    $("media-grid").addEventListener("click", async (e) => {
      const delBtn = e.target.closest("[data-delete-media]");
      if (delBtn) {
        const id = delBtn.dataset.deleteMedia;
        if (!confirm("Excluir esta mídia permanentemente da Android TV?")) return;
        try {
          await api(`/api/media/${encodeURIComponent(id)}`, { method: "DELETE" });
          showToast("Mídia excluída.");
          await refreshAll();
        } catch (err) {
          showToast(err.message, true);
        }
        return;
      }
      const prevEl = e.target.closest("[data-preview-id]");
      if (prevEl) {
        const media = state.media.find((m) => m.id === prevEl.dataset.previewId);
        if (!media) return;
        const src = mediaUrlWithToken(media.url);
        $("preview-title").textContent = media.originalName;
        const previewNode = media.mediaType === "VIDEO"
          ? h("video", { src, controls: true, autoplay: true, playsInline: true })
          : h("img", { src, alt: media.originalName });
        $("preview-container").replaceChildren(previewNode);
        $("preview-modal").classList.remove("hidden");
      }
    });

    $("btn-close-preview").addEventListener("click", () => {
      $("preview-modal").classList.add("hidden");
      $("preview-container").replaceChildren();
    });

    $("btn-new-playlist").addEventListener("click", () => openPlaylistModal(null));
    $("btn-close-playlist-modal").addEventListener("click", () => {
      state.editingPlaylistId = null;
      $("playlist-modal").classList.add("hidden");
    });

    $("playlists-list").addEventListener("click", async (e) => {
      const editBtn = e.target.closest("[data-edit-pl]");
      if (editBtn) {
        const pl = state.playlists.find((p) => p.id === editBtn.dataset.editPl);
        if (pl) openPlaylistModal(pl);
        return;
      }
      const dupBtn = e.target.closest("[data-dup-pl]");
      if (dupBtn) {
        try {
          await api(`/api/playlists/${encodeURIComponent(dupBtn.dataset.dupPl)}/duplicate`, { method: "POST" });
          showToast("Playlist duplicada.");
          await loadPlaylists();
        } catch (err) {
          showToast(err.message, true);
        }
        return;
      }
      const delBtn = e.target.closest("[data-del-pl]");
      if (delBtn) {
        if (!confirm("Excluir esta playlist e sua programação?")) return;
        try {
          await api(`/api/playlists/${encodeURIComponent(delBtn.dataset.delPl)}`, { method: "DELETE" });
          showToast("Playlist excluída.");
          await refreshAll();
        } catch (err) {
          showToast(err.message, true);
        }
      }
    });

    $("pl-days-picker").addEventListener("click", (e) => {
      const chip = e.target.closest(".day-chip");
      if (chip) chip.classList.toggle("selected");
    });

    $("playlist-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const id = $("pl-id").value;
      const startDate = $("pl-start-date").value || null;
      const endDate = $("pl-end-date").value || null;
      const startTime = $("pl-start-time").value || null;
      const endTime = $("pl-end-time").value || null;

      try {
        let saved;
        if (id) {
          saved = await api(`/api/playlists/${encodeURIComponent(id)}`, {
            method: "PUT",
            body: JSON.stringify({
              name: $("pl-name").value.trim(),
              loopMode: $("pl-loop").value,
              priority: Number($("pl-priority").value) || 0,
              isEnabled: $("pl-enabled").checked,
              isDefaultFallback: $("pl-fallback").checked,
              startDate,
              endDate,
              clearScheduleDates: !startDate && !endDate,
              startTime,
              endTime,
              clearScheduleTimes: !startTime && !endTime,
              daysOfWeekMask: readSelectedDaysMask()
            })
          });
          showToast("Playlist atualizada!");
        } else {
          saved = await api("/api/playlists", {
            method: "POST",
            body: JSON.stringify({
              name: $("pl-name").value.trim(),
              loopMode: $("pl-loop").value,
              priority: Number($("pl-priority").value) || 0,
              isEnabled: $("pl-enabled").checked,
              isDefaultFallback: $("pl-fallback").checked,
              startDate,
              endDate,
              startTime,
              endTime,
              daysOfWeekMask: readSelectedDaysMask()
            })
          });
          showToast("Playlist criada! Agora adicione mídias abaixo.");
        }
        await refreshAll();
        openPlaylistModal(saved);
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("pl-direct-upload").addEventListener("change", (e) => {
      if (state.editingPlaylistId) {
        uploadFiles(e.target.files, state.editingPlaylistId);
      }
      e.target.value = "";
    });

    $("btn-open-picker").addEventListener("click", () => {
      const grid = $("picker-grid");
      if (!state.media.length) {
        grid.replaceChildren(
          h("div", { class: "empty-state" }, "Envie mídias primeiro na aba Mídias ou use \"Enviar Direto\".")
        );
      } else {
        const items = state.media.map((m) => {
          const isVideo = m.mediaType === "VIDEO";
          return h("article", { class: "media-card" }, [
            h("div", { class: "media-thumb" }, [
              createThumbElement(m),
              h("span", { class: "media-type-tag" }, isVideo ? "VÍDEO" : "FOTO")
            ]),
            h("div", { class: "media-meta" }, [
              h("div", { class: "media-name" }, m.originalName)
            ]),
            h("div", { class: "media-actions" }, [
              h("button", { type: "button", class: "btn btn-primary", dataset: { pickMedia: m.id } }, "+ Adicionar")
            ])
          ]);
        });
        grid.replaceChildren(...items);
      }
      $("picker-modal").classList.remove("hidden");
    });

    $("btn-close-picker").addEventListener("click", () => $("picker-modal").classList.add("hidden"));

    $("picker-grid").addEventListener("click", async (e) => {
      const btn = e.target.closest("[data-pick-media]");
      if (!btn || !state.editingPlaylistId) return;
      try {
        const updated = await api(`/api/playlists/${encodeURIComponent(state.editingPlaylistId)}/items`, {
          method: "POST",
          body: JSON.stringify({ mediaId: btn.dataset.pickMedia })
        });
        showToast("Mídia adicionada à playlist!");
        await refreshAll();
        renderPlaylistItems(updated);
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("playlist-items-list").addEventListener("click", async (e) => {
      const moveBtn = e.target.closest("[data-move-item]");
      if (moveBtn && state.editingPlaylistId) {
        const pl = state.playlists.find((p) => p.id === state.editingPlaylistId);
        if (!pl) return;
        const ids = pl.items.map((i) => i.id);
        const idx = ids.indexOf(moveBtn.dataset.moveItem);
        const dir = Number(moveBtn.dataset.dir);
        const target = idx + dir;
        if (idx < 0 || target < 0 || target >= ids.length) return;
        [ids[idx], ids[target]] = [ids[target], ids[idx]];
        try {
          const updated = await api(`/api/playlists/${encodeURIComponent(pl.id)}/reorder`, {
            method: "PUT",
            body: JSON.stringify({ itemIds: ids })
          });
          await loadPlaylists();
          renderPlaylistItems(updated);
        } catch (err) {
          showToast(err.message, true);
        }
        return;
      }

      const saveBtn = e.target.closest("[data-save-item]");
      if (saveBtn) {
        const itemId = saveBtn.dataset.saveItem;
        const row = saveBtn.closest(".pl-item-row");
        const durRaw = row.querySelector(`[data-item-dur="${itemId}"]`).value.trim();
        const scaleRaw = row.querySelector(`[data-item-scale="${itemId}"]`).value;
        try {
          const updated = await api(`/api/playlist-items/${encodeURIComponent(itemId)}`, {
            method: "PUT",
            body: JSON.stringify({
              durationSec: durRaw ? Number(durRaw) : null,
              clearDurationOverride: !durRaw,
              scaleModeOverride: scaleRaw || null,
              clearScaleOverride: !scaleRaw
            })
          });
          showToast("Item salvo!");
          await loadPlaylists();
          renderPlaylistItems(updated);
        } catch (err) {
          showToast(err.message, true);
        }
        return;
      }

      const rmBtn = e.target.closest("[data-remove-item]");
      if (rmBtn) {
        const itemId = rmBtn.dataset.removeItem;
        try {
          const updated = await api(`/api/playlist-items/${encodeURIComponent(itemId)}`, { method: "DELETE" });
          showToast("Item removido da playlist.");
          await refreshAll();
          renderPlaylistItems(updated);
        } catch (err) {
          showToast(err.message, true);
        }
      }
    });

    $("rotation-picker").addEventListener("click", (e) => {
      const card = e.target.closest(".choice-card");
      if (!card) return;
      state.selectedRotation = Number(card.dataset.rotation);
      $("rotation-picker").querySelectorAll(".choice-card").forEach((c) => {
        c.classList.toggle("selected", Number(c.dataset.rotation) === state.selectedRotation);
      });
    });

    $("set-video-volume").addEventListener("input", (e) => {
      $("vol-label").textContent = `${e.target.value}%`;
    });

    $("settings-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const prevPort = state.settings ? state.settings.serverPort : 8080;
      const newPort = Number($("set-server-port").value) || 8080;
      try {
        await api("/api/settings", {
          method: "PUT",
          body: JSON.stringify({
            rotationDegrees: state.selectedRotation,
            defaultScaleMode: $("set-scale-mode").value,
            defaultImageDurationSec: Number($("set-image-duration").value) || 10,
            transitionType: $("set-transition-type").value,
            transitionDurationMs: Number($("set-transition-ms").value) || 0,
            standbyMode: $("set-standby-mode").value,
            videoMuted: $("set-video-muted").checked,
            videoVolume: (Number($("set-video-volume").value) || 0) / 100,
            autoStartOnBoot: $("set-autostart").checked,
            serverPort: newPort
          })
        });
        if (newPort !== prevPort) {
          showToast(`Porta alterada para ${newPort}. Acesse a nova porta no navegador.`);
        } else {
          showToast("Configurações aplicadas na TV!");
          await loadStatus();
        }
      } catch (err) {
        showToast(err.message, true);
      }
    });

    $("pin-settings-form").addEventListener("submit", async (e) => {
      e.preventDefault();
      const enabled = $("pin-cfg-enabled").checked;
      const currentPin = $("pin-cfg-current").value.trim();
      const newPin = $("pin-cfg-new").value.trim();
      try {
        const res = await api("/api/settings/pin", {
          method: "PUT",
          body: JSON.stringify({
            enabled,
            currentPin: currentPin || null,
            newPin: newPin || null
          })
        });
        if (res.token) {
          state.token = res.token;
          sessionStorage.setItem(TOKEN_KEY, res.token);
        } else if (!enabled) {
          state.token = "";
          sessionStorage.removeItem(TOKEN_KEY);
        }
        $("pin-cfg-current").value = "";
        $("pin-cfg-new").value = "";
        showToast(enabled ? "Proteção por PIN ativada!" : "Proteção por PIN desativada.");
        await loadStatus();
      } catch (err) {
        showToast(err.message, true);
      }
    });
  }

  document.addEventListener("DOMContentLoaded", () => {
    bindEvents();
    bootstrap();
  });
})();
