'use strict';

/**
 * Self-hosted Command & Control Server for FMD Android App.
 * Zero external dependencies — runs on Node.js 18+.
 *
 * Usage:
 *   node server.js
 *
 * Environment variables:
 *   PORT                HTTP port (default: 3000)
 *   DASHBOARD_PASSCODE  Optional admin passcode. If unset on first run,
 *                       open the dashboard in a browser to claim your passcode.
 */

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const PORT = Number(process.env.PORT || 3000);
const PUBLIC_DIR = path.resolve(__dirname);
const DATA_DIR = path.resolve(__dirname, 'data');
const MEDIA_DIR = path.resolve(DATA_DIR, 'media');
const STATE_FILE = path.resolve(DATA_DIR, 'state.json');

const MAX_JSON_BYTES = 10 * 1024 * 1024; // 10 MB for base64 camera/screenshot uploads
const MAX_MEDIA_BYTES = 6 * 1024 * 1024; // 6 MB decoded image cap
const SESSION_TTL_MS = 12 * 60 * 60 * 1000; // 12 hours
const MAX_COMMANDS = 100;
const MAX_LOCATIONS = 200;
const MAX_MEDIA_ITEMS = 60;

const STATIC_FILES = new Map([
  ['/', { file: 'index.html', type: 'text/html; charset=utf-8' }],
  ['/index.html', { file: 'index.html', type: 'text/html; charset=utf-8' }],
  ['/styles.css', { file: 'styles.css', type: 'text/css; charset=utf-8' }],
  ['/app.js', { file: 'app.js', type: 'application/javascript; charset=utf-8' }],
]);

fs.mkdirSync(MEDIA_DIR, { recursive: true });

// In-memory active admin sessions (never written to disk)
const sessions = new Map();

function createDefaultState() {
  return {
    adminPasscodeHash: null, // "saltHex:scryptHex"
    deviceKeyHash: null,     // SHA-256 hex of pairing token
    deviceKeyHint: null,     // last 4 chars for UI display only
    devices: {},
    commands: [],
    locations: [],
    media: [],
  };
}

function loadState() {
  try {
    if (!fs.existsSync(STATE_FILE)) return createDefaultState();
    const raw = fs.readFileSync(STATE_FILE, 'utf8');
    const parsed = JSON.parse(raw);
    return {
      ...createDefaultState(),
      ...parsed,
      devices: parsed && typeof parsed.devices === 'object' ? parsed.devices : {},
      commands: Array.isArray(parsed.commands) ? parsed.commands : [],
      locations: Array.isArray(parsed.locations) ? parsed.locations : [],
      media: Array.isArray(parsed.media) ? parsed.media : [],
    };
  } catch (err) {
    console.error('Failed to read state.json, starting clean:', err.message);
    return createDefaultState();
  }
}

let state = loadState();

function saveState() {
  const tmp = STATE_FILE + '.tmp';
  fs.writeFileSync(tmp, JSON.stringify(state, null, 2), 'utf8');
  fs.renameSync(tmp, STATE_FILE);
}

// ---------------------------------------------------------------------------
// Auth helpers
// ---------------------------------------------------------------------------

function hashPasscode(passcode) {
  const salt = crypto.randomBytes(16).toString('hex');
  const derived = crypto.scryptSync(String(passcode), salt, 32).toString('hex');
  return `${salt}:${derived}`;
}

function verifyScrypt(passcode, stored) {
  if (typeof stored !== 'string' || !stored.includes(':')) return false;
  const [salt, expectedHex] = stored.split(':');
  if (!salt || !expectedHex) return false;
  const derived = crypto.scryptSync(String(passcode), salt, 32);
  const expected = Buffer.from(expectedHex, 'hex');
  if (derived.length !== expected.length) return false;
  return crypto.timingSafeEqual(derived, expected);
}

function sha256Hex(value) {
  return crypto.createHash('sha256').update(String(value)).digest('hex');
}

function timingSafeHexEquals(aHex, bHex) {
  if (typeof aHex !== 'string' || typeof bHex !== 'string') return false;
  if (aHex.length !== bHex.length) return false;
  return crypto.timingSafeEqual(Buffer.from(aHex, 'hex'), Buffer.from(bHex, 'hex'));
}

function hasEnvPasscode() {
  return typeof process.env.DASHBOARD_PASSCODE === 'string' && process.env.DASHBOARD_PASSCODE.trim().length > 0;
}

function isAdminSetupRequired() {
  return !hasEnvPasscode() && !state.adminPasscodeHash;
}

function verifyAdminPasscode(input) {
  if (typeof input !== 'string' || input.length === 0) return false;
  if (hasEnvPasscode()) {
    const expectedHash = sha256Hex(process.env.DASHBOARD_PASSCODE.trim());
    const actualHash = sha256Hex(input);
    return timingSafeHexEquals(actualHash, expectedHash);
  }
  return verifyScrypt(input, state.adminPasscodeHash);
}

function createSessionToken() {
  const token = crypto.randomBytes(32).toString('base64url');
  sessions.set(token, { expiresAt: Date.now() + SESSION_TTL_MS });
  return token;
}

function extractBearer(req) {
  const header = req.headers.authorization || '';
  if (!header.startsWith('Bearer ')) return null;
  const token = header.slice(7).trim();
  return token.length > 0 ? token : null;
}

function requireAdmin(req, res) {
  const token = extractBearer(req);
  if (!token) {
    sendJson(res, 401, { error: 'Authentication required.' });
    return false;
  }
  const session = sessions.get(token);
  if (!session || session.expiresAt < Date.now()) {
    sessions.delete(token);
    sendJson(res, 401, { error: 'Session expired. Please sign in again.' });
    return false;
  }
  session.expiresAt = Date.now() + SESSION_TTL_MS;
  return true;
}

function requireDevice(req, res) {
  if (!state.deviceKeyHash) {
    sendJson(res, 403, { error: 'No device pairing token configured on server.' });
    return false;
  }
  const token = extractBearer(req);
  if (!token) {
    sendJson(res, 401, { error: 'Device Bearer token required.' });
    return false;
  }
  const ok = timingSafeHexEquals(sha256Hex(token), state.deviceKeyHash);
  if (!ok) {
    sendJson(res, 401, { error: 'Invalid device pairing token.' });
    return false;
  }
  return true;
}

// ---------------------------------------------------------------------------
// HTTP helpers
// ---------------------------------------------------------------------------

function applySecurityHeaders(res) {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader(
    'Content-Security-Policy',
    "default-src 'self'; img-src 'self' blob:; style-src 'self'; script-src 'self'; frame-src https://www.openstreetmap.org; connect-src 'self'; base-uri 'none'; form-action 'self'"
  );
}

function sendJson(res, statusCode, payload) {
  applySecurityHeaders(res);
  const body = JSON.stringify(payload);
  res.writeHead(statusCode, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(body);
}

function readJsonBody(req, maxBytes = MAX_JSON_BYTES) {
  return new Promise((resolve, reject) => {
    let total = 0;
    const chunks = [];
    req.on('data', (chunk) => {
      total += chunk.length;
      if (total > maxBytes) {
        reject(new Error('Request body too large.'));
        req.destroy();
        return;
      }
      chunks.push(chunk);
    });
    req.on('end', () => {
      if (chunks.length === 0) {
        resolve({});
        return;
      }
      try {
        const text = Buffer.concat(chunks).toString('utf8');
        const parsed = JSON.parse(text);
        if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
          reject(new Error('Expected a JSON object.'));
          return;
        }
        resolve(parsed);
      } catch {
        reject(new Error('Invalid JSON payload.'));
      }
    });
    req.on('error', () => reject(new Error('Failed to read request body.')));
  });
}

function sanitizeText(value, maxLen = 200) {
  if (typeof value !== 'string') return '';
  return value.trim().slice(0, maxLen);
}

function sanitizeDeviceId(value) {
  const cleaned = sanitizeText(value, 64).replace(/[^a-zA-Z0-9._-]/g, '-');
  return cleaned || 'android-device-1';
}

function detectImageType(buffer) {
  if (buffer.length < 12) return null;
  // JPEG magic: FF D8 FF
  if (buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) {
    return { ext: 'jpg', mime: 'image/jpeg' };
  }
  // PNG magic: 89 50 4E 47 0D 0A 1A 0A
  if (
    buffer[0] === 0x89 && buffer[1] === 0x50 && buffer[2] === 0x4e && buffer[3] === 0x47 &&
    buffer[4] === 0x0d && buffer[5] === 0x0a && buffer[6] === 0x1a && buffer[7] === 0x0a
  ) {
    return { ext: 'png', mime: 'image/png' };
  }
  return null;
}

function resolveMediaPath(fileName) {
  const safeName = path.basename(String(fileName || ''));
  const resolved = path.resolve(MEDIA_DIR, safeName);
  if (!resolved.startsWith(MEDIA_DIR + path.sep)) return null;
  return resolved;
}

// ---------------------------------------------------------------------------
// Request router
// ---------------------------------------------------------------------------

async function handleRequest(req, res) {
  const reqUrl = new URL(req.url || '/', `http://${req.headers.host || 'localhost'}`);
  const pathname = reqUrl.pathname;
  const method = (req.method || 'GET').toUpperCase();

  // Public health check
  if (method === 'GET' && pathname === '/api/health') {
    return sendJson(res, 200, {
      ok: true,
      name: 'FMD Custom Command Server',
      version: '1.0.0',
      time: Date.now(),
    });
  }

  // Auth status (tells frontend whether first-run setup or login is needed)
  if (method === 'GET' && pathname === '/api/auth/status') {
    return sendJson(res, 200, {
      setupRequired: isAdminSetupRequired(),
      envManaged: hasEnvPasscode(),
    });
  }

  // First-run admin passcode setup (locks itself permanently once claimed or env var set)
  if (method === 'POST' && pathname === '/api/auth/setup') {
    if (!isAdminSetupRequired()) {
      return sendJson(res, 409, { error: 'Admin passcode is already configured.' });
    }
    const body = await readJsonBody(req, 8 * 1024);
    const passcode = typeof body.passcode === 'string' ? body.passcode.trim() : '';
    if (passcode.length < 6 || passcode.length > 128) {
      return sendJson(res, 400, { error: 'Choose a passcode between 6 and 128 characters.' });
    }
    state.adminPasscodeHash = hashPasscode(passcode);
    // Also generate an initial device pairing token if none exists
    let initialDeviceKey = null;
    if (!state.deviceKeyHash) {
      initialDeviceKey = 'fmd_' + crypto.randomBytes(24).toString('base64url');
      state.deviceKeyHash = sha256Hex(initialDeviceKey);
      state.deviceKeyHint = initialDeviceKey.slice(-4);
    }
    saveState();
    const token = createSessionToken();
    return sendJson(res, 201, { token, initialDeviceKey });
  }

  // Admin login
  if (method === 'POST' && pathname === '/api/auth/login') {
    if (isAdminSetupRequired()) {
      return sendJson(res, 409, { error: 'Complete first-run setup first.' });
    }
    const body = await readJsonBody(req, 8 * 1024);
    const passcode = typeof body.passcode === 'string' ? body.passcode : '';
    if (!verifyAdminPasscode(passcode)) {
      return sendJson(res, 401, { error: 'Invalid passcode.' });
    }
    const token = createSessionToken();
    return sendJson(res, 200, { token });
  }

  if (method === 'POST' && pathname === '/api/auth/logout') {
    const token = extractBearer(req);
    if (token) sessions.delete(token);
    return sendJson(res, 200, { ok: true });
  }

  // -------------------------------------------------------------------------
  // Device API (authenticated via device pairing Bearer token)
  // -------------------------------------------------------------------------

  if (method === 'POST' && pathname === '/api/device/heartbeat') {
    if (!requireDevice(req, res)) return;
    const body = await readJsonBody(req, 16 * 1024);
    const deviceId = sanitizeDeviceId(body.deviceId);
    state.devices[deviceId] = {
      deviceId,
      model: sanitizeText(body.model, 80) || 'Android Device',
      androidVersion: sanitizeText(body.androidVersion, 32),
      batteryPct: Number.isFinite(Number(body.batteryPct)) ? Math.max(-1, Math.min(100, Math.round(Number(body.batteryPct)))) : -1,
      charging: Boolean(body.charging),
      stolenModeActive: Boolean(body.stolenModeActive),
      triggerWord: sanitizeText(body.triggerWord, 32) || 'fmd',
      screenshotReady: Boolean(body.screenshotReady),
      cameraReady: Boolean(body.cameraReady),
      deviceAdminReady: Boolean(body.deviceAdminReady),
      lastSeenAt: Date.now(),
    };
    saveState();
    return sendJson(res, 200, { ok: true, serverTime: Date.now() });
  }

  if (method === 'GET' && pathname === '/api/device/commands/next') {
    if (!requireDevice(req, res)) return;
    const deviceId = sanitizeDeviceId(reqUrl.searchParams.get('deviceId') || '');
    const now = Date.now();
    const pending = [];
    for (const cmd of state.commands) {
      if (cmd.status === 'queued' && (!cmd.deviceId || cmd.deviceId === 'all' || cmd.deviceId === deviceId)) {
        cmd.status = 'running';
        cmd.claimedAt = now;
        cmd.claimedBy = deviceId;
        pending.push({ id: cmd.id, raw: cmd.raw, createdAt: cmd.createdAt });
        if (pending.length >= 5) break;
      }
    }
    if (pending.length > 0) saveState();
    return sendJson(res, 200, { commands: pending });
  }

  const cmdResultMatch = pathname.match(/^\/api\/device\/commands\/([a-zA-Z0-9_-]+)\/result$/);
  if (method === 'POST' && cmdResultMatch) {
    if (!requireDevice(req, res)) return;
    const cmdId = cmdResultMatch[1];
    const body = await readJsonBody(req, 32 * 1024);
    const cmd = state.commands.find((c) => c.id === cmdId);
    if (!cmd) return sendJson(res, 404, { error: 'Command not found.' });
    cmd.status = body.status === 'error' ? 'error' : 'completed';
    cmd.result = sanitizeText(body.output, 2000);
    cmd.completedAt = Date.now();
    saveState();
    return sendJson(res, 200, { ok: true });
  }

  if (method === 'POST' && pathname === '/api/device/location') {
    if (!requireDevice(req, res)) return;
    const body = await readJsonBody(req, 16 * 1024);
    const lat = Number(body.lat);
    const lon = Number(body.lon);
    if (!Number.isFinite(lat) || !Number.isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180) {
      return sendJson(res, 400, { error: 'Invalid coordinates.' });
    }
    const entry = {
      id: crypto.randomUUID(),
      deviceId: sanitizeDeviceId(body.deviceId),
      lat,
      lon,
      accuracy: Number.isFinite(Number(body.accuracy)) ? Number(body.accuracy) : 0,
      altitude: Number.isFinite(Number(body.altitude)) ? Number(body.altitude) : 0,
      speed: Number.isFinite(Number(body.speed)) ? Number(body.speed) : 0,
      provider: sanitizeText(body.provider, 32) || 'gps',
      timestampMillis: Number.isFinite(Number(body.timestampMillis)) ? Number(body.timestampMillis) : Date.now(),
      receivedAt: Date.now(),
    };
    state.locations.unshift(entry);
    if (state.locations.length > MAX_LOCATIONS) state.locations.length = MAX_LOCATIONS;
    saveState();
    return sendJson(res, 201, { ok: true, id: entry.id });
  }

  if (method === 'POST' && pathname === '/api/device/media') {
    if (!requireDevice(req, res)) return;
    const body = await readJsonBody(req, MAX_JSON_BYTES);
    const b64 = typeof body.imageBase64 === 'string' ? body.imageBase64.trim() : '';
    if (!b64) return sendJson(res, 400, { error: 'Missing imageBase64.' });
    const stripped = b64.includes(',') ? b64.split(',').pop() : b64;
    const buffer = Buffer.from(stripped, 'base64');
    if (buffer.length === 0 || buffer.length > MAX_MEDIA_BYTES) {
      return sendJson(res, 400, { error: 'Image size must be between 1 byte and 6 MB.' });
    }
    const imgType = detectImageType(buffer);
    if (!imgType) {
      return sendJson(res, 400, { error: 'Only valid JPEG or PNG images are accepted.' });
    }
    const allowedTypes = new Set(['camera_front', 'camera_back', 'screenshot']);
    const mediaType = allowedTypes.has(body.type) ? body.type : 'camera_back';
    const id = crypto.randomUUID();
    const fileName = `${id}.${imgType.ext}`;
    const dest = resolveMediaPath(fileName);
    if (!dest) return sendJson(res, 400, { error: 'Invalid file destination.' });
    fs.writeFileSync(dest, buffer);

    const record = {
      id,
      fileName,
      mimeType: imgType.mime,
      type: mediaType,
      deviceId: sanitizeDeviceId(body.deviceId),
      caption: sanitizeText(body.caption, 200),
      sizeBytes: buffer.length,
      createdAt: Date.now(),
    };
    state.media.unshift(record);
    while (state.media.length > MAX_MEDIA_ITEMS) {
      const removed = state.media.pop();
      const oldPath = resolveMediaPath(removed && removed.fileName);
      if (oldPath && fs.existsSync(oldPath)) fs.unlinkSync(oldPath);
    }
    saveState();
    return sendJson(res, 201, { ok: true, id: record.id });
  }

  // -------------------------------------------------------------------------
  // Admin Dashboard API (authenticated via in-memory session Bearer token)
  // -------------------------------------------------------------------------

  if (method === 'GET' && pathname === '/api/admin/state') {
    if (!requireAdmin(req, res)) return;
    return sendJson(res, 200, {
      deviceKeyConfigured: Boolean(state.deviceKeyHash),
      deviceKeyHint: state.deviceKeyHint,
      devices: Object.values(state.devices).sort((a, b) => (b.lastSeenAt || 0) - (a.lastSeenAt || 0)),
      commands: state.commands.slice(0, 40),
      locations: state.locations.slice(0, 30),
      media: state.media.slice(0, 30).map((m) => ({
        id: m.id,
        type: m.type,
        deviceId: m.deviceId,
        caption: m.caption,
        sizeBytes: m.sizeBytes,
        createdAt: m.createdAt,
        mimeType: m.mimeType,
      })),
    });
  }

  if (method === 'POST' && pathname === '/api/admin/commands') {
    if (!requireAdmin(req, res)) return;
    const body = await readJsonBody(req, 8 * 1024);
    const raw = sanitizeText(body.command, 300);
    if (!raw) return sendJson(res, 400, { error: 'Command text cannot be empty.' });
    const deviceId = body.deviceId ? sanitizeDeviceId(body.deviceId) : 'all';
    const cmd = {
      id: crypto.randomUUID(),
      deviceId,
      raw,
      status: 'queued',
      result: '',
      createdAt: Date.now(),
    };
    state.commands.unshift(cmd);
    if (state.commands.length > MAX_COMMANDS) state.commands.length = MAX_COMMANDS;
    saveState();
    return sendJson(res, 201, { command: cmd });
  }

  if (method === 'POST' && pathname === '/api/admin/device-key') {
    if (!requireAdmin(req, res)) return;
    const newKey = 'fmd_' + crypto.randomBytes(24).toString('base64url');
    state.deviceKeyHash = sha256Hex(newKey);
    state.deviceKeyHint = newKey.slice(-4);
    saveState();
    return sendJson(res, 201, { deviceKey: newKey, hint: state.deviceKeyHint });
  }

  const mediaMatch = pathname.match(/^\/api\/admin\/media\/([a-zA-Z0-9-]+)$/);
  if (mediaMatch && method === 'GET') {
    if (!requireAdmin(req, res)) return;
    const record = state.media.find((m) => m.id === mediaMatch[1]);
    if (!record) return sendJson(res, 404, { error: 'Image not found.' });
    const filePath = resolveMediaPath(record.fileName);
    if (!filePath || !fs.existsSync(filePath)) return sendJson(res, 404, { error: 'Image file missing.' });
    applySecurityHeaders(res);
    res.writeHead(200, {
      'Content-Type': record.mimeType || 'image/jpeg',
      'Cache-Control': 'private, no-store',
    });
    fs.createReadStream(filePath).pipe(res);
    return;
  }

  if (mediaMatch && method === 'DELETE') {
    if (!requireAdmin(req, res)) return;
    const idx = state.media.findIndex((m) => m.id === mediaMatch[1]);
    if (idx === -1) return sendJson(res, 404, { error: 'Image not found.' });
    const [removed] = state.media.splice(idx, 1);
    const filePath = resolveMediaPath(removed.fileName);
    if (filePath && fs.existsSync(filePath)) fs.unlinkSync(filePath);
    saveState();
    return sendJson(res, 200, { ok: true });
  }

  // Static dashboard assets
  if (method === 'GET' && STATIC_FILES.has(pathname)) {
    const entry = STATIC_FILES.get(pathname);
    const filePath = path.resolve(PUBLIC_DIR, entry.file);
    if (!filePath.startsWith(PUBLIC_DIR + path.sep) || !fs.existsSync(filePath)) {
      return sendJson(res, 404, { error: 'Not found.' });
    }
    applySecurityHeaders(res);
    res.writeHead(200, { 'Content-Type': entry.type, 'Cache-Control': 'no-cache' });
    fs.createReadStream(filePath).pipe(res);
    return;
  }

  sendJson(res, 404, { error: 'Route not found.' });
}

const server = http.createServer((req, res) => {
  handleRequest(req, res).catch((err) => {
    console.error('Request error:', err.message);
    if (!res.headersSent) {
      sendJson(res, 400, { error: err.message || 'Bad request.' });
    }
  });
});

server.listen(PORT, '0.0.0.0', () => {
  console.log(`FMD Custom Command Server listening on http://0.0.0.0:${PORT}`);
  if (isAdminSetupRequired()) {
    console.log('First-run setup ready: open the dashboard URL to set your admin passcode.');
  }
});
