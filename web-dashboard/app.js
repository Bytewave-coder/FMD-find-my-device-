'use strict';

// Session token is kept strictly in memory (never written to localStorage/sessionStorage).
let sessionToken = null;
let pollTimer = null;
const mediaObjectUrls = new Map();

const els = {
  authScreen: document.getElementById('auth-screen'),
  setupPanel: document.getElementById('setup-panel'),
  loginPanel: document.getElementById('login-panel'),
  setupForm: document.getElementById('setup-form'),
  loginForm: document.getElementById('login-form'),
  authError: document.getElementById('auth-error'),
  dashboardScreen: document.getElementById('dashboard-screen'),
  connectionSubtitle: document.getElementById('connection-subtitle'),
  onlinePill: document.getElementById('online-pill'),
  pairingBtn: document.getElementById('pairing-btn'),
  refreshBtn: document.getElementById('refresh-btn'),
  logoutBtn: document.getElementById('logout-btn'),
  newKeyBanner: document.getElementById('new-key-banner'),
  newKeyValue: document.getElementById('new-key-value'),
  copyKeyBtn: document.getElementById('copy-key-btn'),
  dismissKeyBtn: document.getElementById('dismiss-key-btn'),
  deviceSelect: document.getElementById('device-select'),
  statModel: document.getElementById('stat-model'),
  statBattery: document.getElementById('stat-battery'),
  statStolen: document.getElementById('stat-stolen'),
  statLastSeen: document.getElementById('stat-lastseen'),
  customCmdForm: document.getElementById('custom-cmd-form'),
  customCmdInput: document.getElementById('custom-cmd-input'),
  actionToast: document.getElementById('action-toast'),
  mapContainer: document.getElementById('map-container'),
  osmLink: document.getElementById('osm-link'),
  locationMeta: document.getElementById('location-meta'),
  locationHistory: document.getElementById('location-history'),
  cmdCount: document.getElementById('cmd-count'),
  commandList: document.getElementById('command-list'),
  mediaCount: document.getElementById('media-count'),
  mediaGallery: document.getElementById('media-gallery'),
  imageModal: document.getElementById('image-modal'),
  modalTitle: document.getElementById('modal-title'),
  modalImg: document.getElementById('modal-img'),
  modalCaption: document.getElementById('modal-caption'),
  modalCloseBtn: document.getElementById('modal-close-btn'),
};

function clearChildren(node) {
  while (node.firstChild) node.removeChild(node.firstChild);
}

function formatTime(ms) {
  if (!ms) return '—';
  const d = new Date(ms);
  return d.toLocaleString();
}

function showToast(text, isError = false) {
  els.actionToast.textContent = text;
  els.actionToast.style.color = isError ? '#ff9c97' : '#2ad83c';
  els.actionToast.classList.remove('hidden');
  clearTimeout(showToast._timer);
  showToast._timer = setTimeout(() => els.actionToast.classList.add('hidden'), 4500);
}

function showAuthError(msg) {
  els.authError.textContent = msg;
  els.authError.classList.remove('hidden');
}

function hideAuthError() {
  els.authError.classList.add('hidden');
  els.authError.textContent = '';
}

async function apiFetch(url, options = {}) {
  const headers = Object.assign({}, options.headers || {});
  if (sessionToken) {
    headers.Authorization = `Bearer ${sessionToken}`;
  }
  if (options.body && !headers['Content-Type']) {
    headers['Content-Type'] = 'application/json';
  }
  const res = await fetch(url, Object.assign({}, options, { headers }));
  if (res.status === 401 && sessionToken) {
    stopDashboard();
    showAuthScreen(false);
    showAuthError('Session expired. Please sign in again.');
    throw new Error('Unauthorized');
  }
  return res;
}

function showAuthScreen(setupRequired) {
  els.dashboardScreen.classList.add('hidden');
  els.authScreen.classList.remove('hidden');
  els.setupPanel.classList.toggle('hidden', !setupRequired);
  els.loginPanel.classList.toggle('hidden', setupRequired);
}

function showNewKeyBanner(key) {
  els.newKeyValue.textContent = key;
  els.newKeyBanner.classList.remove('hidden');
}

function startDashboard() {
  els.authScreen.classList.add('hidden');
  els.dashboardScreen.classList.remove('hidden');
  refreshState();
  clearInterval(pollTimer);
  pollTimer = setInterval(refreshState, 5000);
}

function stopDashboard() {
  clearInterval(pollTimer);
  pollTimer = null;
  sessionToken = null;
  for (const url of mediaObjectUrls.values()) {
    URL.revokeObjectURL(url);
  }
  mediaObjectUrls.clear();
}

async function boot() {
  try {
    const res = await fetch('/api/auth/status');
    const data = await res.json();
    showAuthScreen(Boolean(data.setupRequired));
  } catch {
    showAuthScreen(false);
    showAuthError('Cannot reach the command server.');
  }
}

els.setupForm.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  hideAuthError();
  const pw = document.getElementById('setup-passcode').value;
  const confirmPw = document.getElementById('setup-passcode-confirm').value;
  if (pw !== confirmPw) {
    showAuthError('Passcodes do not match.');
    return;
  }
  try {
    const res = await fetch('/api/auth/setup', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ passcode: pw }),
    });
    const data = await res.json();
    if (!res.ok) {
      showAuthError(data.error || 'Setup failed.');
      return;
    }
    sessionToken = data.token;
    if (data.initialDeviceKey) showNewKeyBanner(data.initialDeviceKey);
    startDashboard();
  } catch {
    showAuthError('Network error while saving passcode.');
  }
});

els.loginForm.addEventListener('submit', async (ev) => {
  ev.preventDefault();
  hideAuthError();
  const pw = document.getElementById('login-passcode').value;
  try {
    const res = await fetch('/api/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ passcode: pw }),
    });
    const data = await res.json();
    if (!res.ok) {
      showAuthError(data.error || 'Invalid passcode.');
      return;
    }
    sessionToken = data.token;
    document.getElementById('login-passcode').value = '';
    startDashboard();
  } catch {
    showAuthError('Network error while signing in.');
  }
});

els.logoutBtn.addEventListener('click', async () => {
  try {
    await apiFetch('/api/auth/logout', { method: 'POST' });
  } catch {
    // ignore logout error
  }
  stopDashboard();
  els.newKeyBanner.classList.add('hidden');
  boot();
});

els.refreshBtn.addEventListener('click', () => refreshState());

els.pairingBtn.addEventListener('click', async () => {
  if (!window.confirm('Generate a new device pairing token? The previous token will stop working immediately.')) {
    return;
  }
  try {
    const res = await apiFetch('/api/admin/device-key', { method: 'POST' });
    const data = await res.json();
    if (!res.ok) {
      showToast(data.error || 'Could not rotate token.', true);
      return;
    }
    showNewKeyBanner(data.deviceKey);
    showToast('New device pairing token generated.');
  } catch {
    showToast('Failed to generate pairing token.', true);
  }
});

els.copyKeyBtn.addEventListener('click', async () => {
  try {
    await navigator.clipboard.writeText(els.newKeyValue.textContent || '');
    showToast('Pairing token copied to clipboard.');
  } catch {
    showToast('Copy manually from the green banner.', true);
  }
});

els.dismissKeyBtn.addEventListener('click', () => {
  els.newKeyBanner.classList.add('hidden');
  els.newKeyValue.textContent = '';
});

document.querySelectorAll('.action-btn').forEach((btn) => {
  btn.addEventListener('click', () => {
    const cmd = btn.getAttribute('data-cmd');
    if (cmd) enqueueCommand(cmd);
  });
});

els.customCmdForm.addEventListener('submit', (ev) => {
  ev.preventDefault();
  const cmd = els.customCmdInput.value.trim();
  if (!cmd) return;
  enqueueCommand(cmd);
  els.customCmdInput.value = '';
});

async function enqueueCommand(commandText) {
  try {
    const res = await apiFetch('/api/admin/commands', {
      method: 'POST',
      body: JSON.stringify({
        command: commandText,
        deviceId: els.deviceSelect.value || 'all',
      }),
    });
    const data = await res.json();
    if (!res.ok) {
      showToast(data.error || 'Failed to queue command.', true);
      return;
    }
    showToast(`Queued: "${data.command.raw}"`);
    refreshState();
  } catch {
    showToast('Could not reach server to queue command.', true);
  }
}

async function refreshState() {
  try {
    const res = await apiFetch('/api/admin/state');
    if (!res.ok) return;
    const data = await res.json();
    renderDevices(data.devices || []);
    renderLocations(data.locations || []);
    renderCommands(data.commands || []);
    await renderMedia(data.media || []);
  } catch {
    // quiet retry on next interval
  }
}

function renderDevices(devices) {
  const prevSelection = els.deviceSelect.value || 'all';
  clearChildren(els.deviceSelect);

  const allOpt = document.createElement('option');
  allOpt.value = 'all';
  allOpt.textContent = 'All paired devices';
  els.deviceSelect.appendChild(allOpt);

  for (const dev of devices) {
    const opt = document.createElement('option');
    opt.value = dev.deviceId;
    opt.textContent = `${dev.model || dev.deviceId} (${dev.deviceId})`;
    els.deviceSelect.appendChild(opt);
  }
  if (Array.from(els.deviceSelect.options).some((o) => o.value === prevSelection)) {
    els.deviceSelect.value = prevSelection;
  }

  const primary = devices[0];
  if (!primary) {
    els.onlinePill.textContent = 'NO DEVICE';
    els.onlinePill.className = 'pill pill-offline';
    els.connectionSubtitle.textContent = 'Pair your Android app using Device Pairing';
    els.statModel.textContent = '—';
    els.statBattery.textContent = '—';
    els.statStolen.textContent = '—';
    els.statLastSeen.textContent = '—';
    return;
  }

  const isOnline = Date.now() - (primary.lastSeenAt || 0) < 45000;
  if (primary.stolenModeActive) {
    els.onlinePill.textContent = 'STOLEN MODE';
    els.onlinePill.className = 'pill pill-stolen';
  } else if (isOnline) {
    els.onlinePill.textContent = 'ONLINE';
    els.onlinePill.className = 'pill pill-online';
  } else {
    els.onlinePill.textContent = 'OFFLINE';
    els.onlinePill.className = 'pill pill-offline';
  }

  els.connectionSubtitle.textContent = `Connected device: ${primary.model} (${primary.deviceId})`;
  els.statModel.textContent = primary.model || primary.deviceId;
  els.statBattery.textContent = primary.batteryPct >= 0
    ? `${primary.batteryPct}%${primary.charging ? ' (Charging)' : ''}`
    : '—';
  els.statStolen.textContent = primary.stolenModeActive ? 'ACTIVE' : 'Standby';
  els.statLastSeen.textContent = formatTime(primary.lastSeenAt);
}

function renderLocations(locations) {
  clearChildren(els.locationHistory);
  if (locations.length === 0) {
    clearChildren(els.mapContainer);
    const p = document.createElement('p');
    p.className = 'muted';
    p.textContent = 'No GPS fix received yet. Click Send Live Location or Run Pitbull.';
    els.mapContainer.appendChild(p);
    els.osmLink.classList.add('hidden');
    els.locationMeta.textContent = '';
    return;
  }

  const latest = locations[0];
  const lat = Number(latest.lat);
  const lon = Number(latest.lon);
  const delta = 0.005;
  const bbox = `${lon - delta}%2C${lat - delta}%2C${lon + delta}%2C${lat + delta}`;
  const embedSrc = `https://www.openstreetmap.org/export/embed.html?bbox=${bbox}&layer=mapnik&marker=${lat}%2C${lon}`;
  const mapUrl = `https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=16/${lat}/${lon}`;

  if (els.mapContainer.getAttribute('data-coords') !== `${lat},${lon}`) {
    clearChildren(els.mapContainer);
    const iframe = document.createElement('iframe');
    iframe.title = 'Device live location map';
    iframe.src = embedSrc;
    iframe.loading = 'lazy';
    els.mapContainer.appendChild(iframe);
    els.mapContainer.setAttribute('data-coords', `${lat},${lon}`);
  }

  els.osmLink.href = mapUrl;
  els.osmLink.classList.remove('hidden');
  els.locationMeta.textContent = `${lat.toFixed(6)}, ${lon.toFixed(6)} (±${Math.round(latest.accuracy || 0)}m • ${latest.provider}) • ${formatTime(latest.receivedAt)}`;

  for (const loc of locations.slice(0, 6)) {
    const li = document.createElement('li');
    li.className = 'list-item';
    const top = document.createElement('div');
    top.className = 'list-item-top';
    const coords = document.createElement('span');
    coords.className = 'mono';
    coords.textContent = `${Number(loc.lat).toFixed(5)}, ${Number(loc.lon).toFixed(5)}`;
    const link = document.createElement('a');
    link.href = `https://www.openstreetmap.org/?mlat=${Number(loc.lat)}&mlon=${Number(loc.lon)}#map=16/${Number(loc.lat)}/${Number(loc.lon)}`;
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    link.className = 'small muted';
    link.textContent = 'Map ↗';
    top.append(coords, link);

    const sub = document.createElement('span');
    sub.className = 'muted small';
    sub.textContent = `${loc.provider} • ±${Math.round(loc.accuracy || 0)}m • ${formatTime(loc.receivedAt)}`;
    li.append(top, sub);
    els.locationHistory.appendChild(li);
  }
}

function renderCommands(commands) {
  els.cmdCount.textContent = `${commands.length} command${commands.length === 1 ? '' : 's'}`;
  clearChildren(els.commandList);

  if (commands.length === 0) {
    const li = document.createElement('li');
    li.className = 'list-item muted small';
    li.textContent = 'No commands sent yet.';
    els.commandList.appendChild(li);
    return;
  }

  for (const cmd of commands) {
    const li = document.createElement('li');
    li.className = 'list-item';

    const top = document.createElement('div');
    top.className = 'list-item-top';

    const raw = document.createElement('span');
    raw.className = 'mono';
    raw.textContent = cmd.raw;

    const badge = document.createElement('span');
    badge.className = `status-badge status-${cmd.status}`;
    badge.textContent = cmd.status;
    top.append(raw, badge);

    const time = document.createElement('span');
    time.className = 'muted small';
    time.textContent = `Target: ${cmd.deviceId || 'all'} • ${formatTime(cmd.createdAt)}`;
    li.append(top, time);

    if (cmd.result) {
      const result = document.createElement('p');
      result.className = 'small';
      result.textContent = cmd.result;
      li.appendChild(result);
    }

    els.commandList.appendChild(li);
  }
}

async function fetchMediaBlobUrl(mediaId) {
  if (mediaObjectUrls.has(mediaId)) return mediaObjectUrls.get(mediaId);
  const res = await apiFetch(`/api/admin/media/${encodeURIComponent(mediaId)}`);
  if (!res.ok) return null;
  const blob = await res.blob();
  const objectUrl = URL.createObjectURL(blob);
  mediaObjectUrls.set(mediaId, objectUrl);
  return objectUrl;
}

async function renderMedia(items) {
  els.mediaCount.textContent = `${items.length} image${items.length === 1 ? '' : 's'}`;
  const validIds = new Set(items.map((i) => i.id));
  for (const [id, url] of mediaObjectUrls.entries()) {
    if (!validIds.has(id)) {
      URL.revokeObjectURL(url);
      mediaObjectUrls.delete(id);
    }
  }

  clearChildren(els.mediaGallery);
  if (items.length === 0) {
    const p = document.createElement('p');
    p.className = 'muted small';
    p.textContent = 'No camera photos or screenshots uploaded yet.';
    els.mediaGallery.appendChild(p);
    return;
  }

  for (const item of items) {
    const card = document.createElement('article');
    card.className = 'media-card';

    const img = document.createElement('img');
    img.alt = `${item.type} captured at ${formatTime(item.createdAt)}`;
    card.appendChild(img);

    const body = document.createElement('div');
    body.className = 'media-card-body';

    const title = document.createElement('strong');
    title.className = 'small';
    title.textContent = item.type === 'screenshot'
      ? 'Screenshot'
      : item.type === 'camera_front'
        ? 'Front Camera'
        : 'Back Camera';

    const meta = document.createElement('span');
    meta.className = 'muted small';
    meta.textContent = `${item.deviceId} • ${formatTime(item.createdAt)}`;

    const delBtn = document.createElement('button');
    delBtn.type = 'button';
    delBtn.className = 'btn btn-ghost small';
    delBtn.textContent = 'Delete';
    delBtn.addEventListener('click', async () => {
      try {
        await apiFetch(`/api/admin/media/${encodeURIComponent(item.id)}`, { method: 'DELETE' });
        refreshState();
      } catch {
        showToast('Could not delete image.', true);
      }
    });

    body.append(title, meta);
    if (item.caption) {
      const cap = document.createElement('span');
      cap.className = 'small';
      cap.textContent = item.caption;
      body.appendChild(cap);
    }
    body.appendChild(delBtn);
    card.appendChild(body);
    els.mediaGallery.appendChild(card);

    fetchMediaBlobUrl(item.id).then((objUrl) => {
      if (!objUrl) return;
      img.src = objUrl;
      img.addEventListener('click', () => {
        els.modalTitle.textContent = title.textContent;
        els.modalImg.src = objUrl;
        els.modalCaption.textContent = `${item.caption || ''} • ${formatTime(item.createdAt)}`;
        els.imageModal.classList.remove('hidden');
      });
    });
  }
}

els.modalCloseBtn.addEventListener('click', () => {
  els.imageModal.classList.add('hidden');
  els.modalImg.removeAttribute('src');
});
els.imageModal.querySelector('.modal-backdrop').addEventListener('click', () => {
  els.imageModal.classList.add('hidden');
  els.modalImg.removeAttribute('src');
});

boot();
