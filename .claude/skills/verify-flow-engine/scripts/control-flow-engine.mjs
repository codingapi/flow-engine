#!/usr/bin/env node
/**
 * control-flow-engine — 驱动 Flow Engine 示例应用的验证助手。
 *
 * 零第三方依赖：使用本机 Google Chrome 的无头模式 + Chrome DevTools Protocol（Node 内置 WebSocket/fetch）。
 * 每个 run-id 拥有独立的临时目录、H2 数据库文件、Chrome profile 与端口，可并行运行互不干扰。
 *
 * 命令：
 *   server start [--run-id ID] [--port 19090] [--jar scripts/server.jar] [--timeout 120000]
 *   server stop  [--run-id ID]
 *   browser start  [--run-id ID]
 *   browser stop   [--run-id ID]
 *   browser navigate --url URL [--run-id ID]
 *   browser snapshot [--path FILE] [--run-id ID]
 *   browser click --role ROLE --name NAME [--index N] [--partial] [--download] [--run-id ID] (--download waits for Browser.downloadProgress completed and prints saved path)
 *   browser click --text TEXT [--index N] [--run-id ID]
 *   browser click --selector CSS [--index N] [--run-id ID]
 *   browser hover --selector CSS [--index N] [--run-id ID]
 *   browser field --label LABEL --value VALUE [--index N] [--run-id ID]
 *   browser click-in --label LABEL --text TEXT [--index N] [--run-id ID]
 *   browser upload --path FILE [--index N] [--run-id ID]
 *   browser wheel --delta-y N [--delta-x N] [--selector CSS] [--run-id ID]
 *   browser fill --role ROLE --name NAME --value VALUE [--index N] [--partial] [--run-id ID]
 *   browser press --key KEY [--run-id ID]
 *   browser wait --text TEXT [--absent] [--timeout MS] [--run-id ID]
 *   browser wait --js EXPRESSION [--timeout MS] [--run-id ID]
 *   browser wait --role ROLE --name NAME [--partial] [--absent] [--timeout MS] [--run-id ID]
 *   browser eval --js EXPRESSION [--run-id ID]
 *   browser screenshot --path FILE [--run-id ID]
 *   browser url [--run-id ID]
 *   doctor [--run-id ID]
 *   down [--run-id ID]
 */
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import net from 'node:net';
import crypto from 'node:crypto';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const SCRIPT_DIR = path.dirname(fileURLToPath(import.meta.url));
const SKILL_DIR = path.resolve(SCRIPT_DIR, '..');
const REPO_ROOT = path.resolve(SKILL_DIR, '../../..');
const DEFAULT_JAR = path.join(REPO_ROOT, 'scripts/server.jar');
const DEFAULT_PORT = 19090;
const SCRATCH_ROOT = process.env.FLOW_VERIFY_SCRATCH_ROOT || path.join(os.tmpdir(), 'flow-engine-verify');
const ARTIFACTS_ROOT = process.env.FLOW_VERIFY_ARTIFACTS_ROOT || path.join(REPO_ROOT, 'artifacts/verify-flow-engine');
const DEMO_WORKFLOW_CODE = 'identity-demo';

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function parseArgs(argv) {
  const positional = [];
  const flags = {};
  for (let i = 0; i < argv.length; i++) {
    const arg = argv[i];
    if (arg.startsWith('--')) {
      const key = arg.slice(2);
      const next = argv[i + 1];
      if (next === undefined || next.startsWith('--')) {
        flags[key] = true;
      } else {
        flags[key] = next;
        i++;
      }
    } else {
      positional.push(arg);
    }
  }
  return { positional, flags };
}

function context(flags) {
  const rawRunId = flags['run-id'] || process.env.FLOW_VERIFY_RUN_ID || 'default';
  const runId = String(rawRunId);
  if (!/^[A-Za-z0-9][A-Za-z0-9._-]*$/.test(runId)) {
    throw new Error(`invalid run-id: ${runId} (allowed: letters, digits, . _ -)`);
  }
  const scratchDir = path.join(SCRATCH_ROOT, runId);
  const artifactsDir = path.join(ARTIFACTS_ROOT, runId);
  return {
    runId,
    scratchDir,
    artifactsDir,
    statePath: path.join(scratchDir, 'state.json'),
    serverLogPath: path.join(scratchDir, 'server.log'),
    chromeLogPath: path.join(scratchDir, 'chrome.log'),
  };
}

function loadState(ctx) {
  if (!fs.existsSync(ctx.statePath)) return {};
  try {
    return JSON.parse(fs.readFileSync(ctx.statePath, 'utf8'));
  } catch {
    return {};
  }
}

function saveState(ctx, state) {
  fs.mkdirSync(ctx.scratchDir, { recursive: true });
  fs.writeFileSync(ctx.statePath, JSON.stringify(state, null, 2));
}

function processAlive(pid) {
  if (!pid) return false;
  try {
    process.kill(pid, 0);
    return true;
  } catch (err) {
    return err.code === 'EPERM';
  }
}

async function stopProcess(pid) {
  if (!pid || !processAlive(pid)) return 'already stopped';
  const signal = (sig) => {
    try {
      process.kill(-pid, sig);
    } catch {
      try {
        process.kill(pid, sig);
      } catch {
        /* ignore */
      }
    }
  };
  signal('SIGTERM');
  for (let i = 0; i < 60; i++) {
    if (!processAlive(pid)) return 'stopped';
    await sleep(100);
  }
  signal('SIGKILL');
  await sleep(300);
  if (processAlive(pid)) throw new Error(`无法停止进程 ${pid}，保留实例目录和状态供重试`);
  return 'killed';
}

function resolveArtifactPath(file) {
  if (!file) throw new Error('--path is required');
  const abs = path.isAbsolute(file) ? file : path.join(REPO_ROOT, file);
  fs.mkdirSync(path.dirname(abs), { recursive: true });
  return abs;
}

function sha256File(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

function logTail(file, lines = 30) {
  if (!fs.existsSync(file)) return '(no log)';
  const content = fs.readFileSync(file, 'utf8').split('\n');
  return content.slice(-lines).join('\n');
}

function isPortFree(port) {
  return new Promise((resolve) => {
    const srv = net.createServer();
    srv.once('error', () => resolve(false));
    srv.once('listening', () => srv.close(() => resolve(true)));
    srv.listen(port, '127.0.0.1');
  });
}

async function fetchText(url, options = {}, timeoutMs = 3000) {
  const res = await fetch(url, { ...options, signal: AbortSignal.timeout(timeoutMs) });
  const text = await res.text();
  return { status: res.status, text };
}

async function apiLogin(baseUrl, username, password) {
  const res = await fetch(`${baseUrl}/user/login`, {
    method: 'POST',
    headers: { 'content-type': 'application/json' },
    body: JSON.stringify({ username, password }),
    signal: AbortSignal.timeout(5000),
  });
  const body = await res.json();
  const ok = res.ok && body?.success === true && typeof body?.data?.token === 'string';
  return { ok, token: body?.data?.token, body };
}

async function apiOptions(baseUrl, token) {
  const res = await fetch(`${baseUrl}/api/query/workflow/options`, {
    headers: { Authorization: token },
    signal: AbortSignal.timeout(5000),
  });
  const body = await res.json();
  const list = Array.isArray(body?.data?.list) ? body.data.list : [];
  return { ok: body?.success === true, list };
}

async function waitServerReady(state, timeoutMs) {
  const deadline = Date.now() + timeoutMs;
  let lastReason = 'no response';
  while (Date.now() < deadline) {
    if (!processAlive(state.serverPid)) {
      throw new Error(`server process exited during startup\n${logTail(state.logPath)}`);
    }
    try {
      const index = await fetchText(`${state.url}/`, {}, 2000);
      if (index.status === 200 && index.text.includes('id="root"')) {
        const login = await apiLogin(state.url, 'admin', 'admin');
        if (login.ok) {
          const options = await apiOptions(state.url, login.token);
          if (options.list.some((item) => item.value === DEMO_WORKFLOW_CODE)) {
            return;
          }
          lastReason = `server answers and login works, but demo data (${DEMO_WORKFLOW_CODE}) is not seeded yet`;
        } else {
          lastReason = 'login admin/admin not accepted yet';
        }
      } else {
        lastReason = `GET / returned ${index.status} without root element`;
      }
    } catch (err) {
      lastReason = err.message;
    }
    await sleep(400);
  }
  throw new Error(`server not ready within ${timeoutMs}ms (${lastReason})\n${logTail(state.logPath)}`);
}

async function cmdServerStart(ctx, flags) {
  const existing = loadState(ctx);
  if (existing.serverPid && processAlive(existing.serverPid)) {
    throw new Error(`server already running for run-id=${ctx.runId} at ${existing.url} (pid ${existing.serverPid}); run "down" first`);
  }
  const jarPath = path.resolve(REPO_ROOT, flags.jar || DEFAULT_JAR);
  if (!fs.existsSync(jarPath)) {
    throw new Error(`jar not found: ${jarPath} (run "cd scripts && bash package.sh" from repo root first)`);
  }
  const port = Number(flags.port || DEFAULT_PORT);
  if (!Number.isInteger(port) || port < 1 || port > 65535) {
    throw new Error(`invalid --port: ${flags.port}`);
  }
  if (!(await isPortFree(port))) {
    throw new Error(`port ${port} is already in use; pass --port <free-port> or run "down" for the previous run`);
  }
  const timeoutMs = Number(flags.timeout || 120000);
  fs.mkdirSync(ctx.scratchDir, { recursive: true });
  fs.mkdirSync(ctx.artifactsDir, { recursive: true });

  const javaBin = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin/java') : 'java';
  const logFd = fs.openSync(ctx.serverLogPath, 'a');
  const child = spawn(javaBin, ['-jar', jarPath, '--server.address=127.0.0.1', `--server.port=${port}`], {
    cwd: ctx.scratchDir,
    detached: true,
    stdio: ['ignore', logFd, logFd],
  });
  child.unref();
  fs.closeSync(logFd);

  const state = {
    runId: ctx.runId,
    port,
    url: `http://127.0.0.1:${port}`,
    serverPid: child.pid,
    jarPath,
    jarSha256: sha256File(jarPath),
    logPath: ctx.serverLogPath,
    scratchDir: ctx.scratchDir,
    artifactsDir: ctx.artifactsDir,
    startedAt: new Date().toISOString(),
  };
  saveState(ctx, state);

  try {
    await waitServerReady(state, timeoutMs);
  } catch (err) {
    const result = await stopProcess(child.pid);
    state.serverPid = null;
    saveState(ctx, state);
    throw new Error(`${err.message}\n(stopped server: ${result})`);
  }

  console.log(`server ready: ${state.url} (run-id=${ctx.runId}, pid=${state.serverPid})`);
  console.log(`server log: ${ctx.serverLogPath}`);
  console.log(`artifacts: ${ctx.artifactsDir}`);
  console.log('demo login: admin/admin, demo users: user1 / user2, password 123456');
}

async function cmdServerStop(ctx) {
  const state = loadState(ctx);
  if (!state.serverPid) {
    console.log(`server not running for run-id=${ctx.runId}`);
    return;
  }
  const result = await stopProcess(state.serverPid);
  state.serverPid = null;
  saveState(ctx, state);
  console.log(`server ${result} (pid ${state.serverPid ?? 'n/a'})`);
}

function findChrome() {
  const candidates = [
    process.env.FLOW_VERIFY_CHROME,
    '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome',
    '/Applications/Chromium.app/Contents/MacOS/Chromium',
    '/Applications/Microsoft Edge.app/Contents/MacOS/Microsoft Edge',
    'google-chrome',
    'chromium',
    'chromium-browser',
  ].filter(Boolean);
  for (const candidate of candidates) {
    if (candidate.startsWith('/')) {
      if (fs.existsSync(candidate)) return candidate;
    } else {
      const which = spawnSync('which', [candidate], { encoding: 'utf8' });
      if (which.status === 0 && which.stdout.trim()) return which.stdout.trim();
    }
  }
  throw new Error('Google Chrome/Chromium not found; set FLOW_VERIFY_CHROME to a browser binary path');
}

async function getPageWebSocketUrl(port) {
  const res = await fetch(`http://127.0.0.1:${port}/json/list`, { signal: AbortSignal.timeout(3000) });
  const targets = await res.json();
  const page = targets.find((target) => target.type === 'page' && target.webSocketDebuggerUrl);
  if (!page) throw new Error('Chrome has no page target');
  return page.webSocketDebuggerUrl;
}

async function getBrowserWebSocketUrl(port) {
  const res = await fetch(`http://127.0.0.1:${port}/json/version`, { signal: AbortSignal.timeout(3000) });
  const info = await res.json();
  if (!info.webSocketDebuggerUrl) throw new Error('Chrome has no browser websocket');
  return info.webSocketDebuggerUrl;
}

async function cmdBrowserStart(ctx) {
  const state = loadState(ctx);
  if (state.browserPid && processAlive(state.browserPid)) {
    console.log(`browser already running for run-id=${ctx.runId} (pid ${state.browserPid}, port ${state.browserPort})`);
    return;
  }
  fs.mkdirSync(ctx.scratchDir, { recursive: true });
  fs.mkdirSync(ctx.artifactsDir, { recursive: true });
  const chromePath = findChrome();
  const profileDir = path.join(ctx.scratchDir, 'chrome-profile');
  fs.rmSync(profileDir, { recursive: true, force: true });
  fs.mkdirSync(profileDir, { recursive: true });

  const logFd = fs.openSync(ctx.chromeLogPath, 'a');
  const child = spawn(
    chromePath,
    [
      '--headless=new',
      '--remote-debugging-port=0',
      `--user-data-dir=${profileDir}`,
      '--no-first-run',
      '--no-default-browser-check',
      '--disable-gpu',
      '--disable-background-networking',
      '--disable-sync',
      '--disable-search-engine-choice-screen',
      '--password-store=basic',
      '--force-device-scale-factor=1',
      '--window-size=1440,900',
      'about:blank',
    ],
    { detached: true, stdio: ['ignore', logFd, logFd] },
  );
  child.unref();
  fs.closeSync(logFd);

  const portFile = path.join(profileDir, 'DevToolsActivePort');
  let port = null;
  const deadline = Date.now() + 15000;
  while (Date.now() < deadline) {
    if (!processAlive(child.pid)) {
      throw new Error(`Chrome exited during startup\n${logTail(ctx.chromeLogPath)}`);
    }
    if (fs.existsSync(portFile)) {
      const lines = fs.readFileSync(portFile, 'utf8').trim().split('\n');
      const parsed = Number(lines[0]);
      if (Number.isInteger(parsed) && parsed > 0) {
        port = parsed;
        break;
      }
    }
    await sleep(100);
  }
  if (!port) {
    await stopProcess(child.pid);
    throw new Error(`Chrome DevTools port not published within 15s\n${logTail(ctx.chromeLogPath)}`);
  }

  const downloadsDir = path.join(ctx.scratchDir, 'downloads');
  fs.mkdirSync(downloadsDir, { recursive: true });
  state.downloadsDir = downloadsDir;

  state.browserPid = child.pid;
  state.browserPort = port;
  state.chromePath = chromePath;
  state.browserProfileDir = profileDir;
  state.browserStartedAt = new Date().toISOString();
  saveState(ctx, state);
  console.log(`browser ready: chrome pid=${child.pid}, cdp port=${port}`);
}

async function cmdBrowserStop(ctx) {
  const state = loadState(ctx);
  if (!state.browserPid) {
    console.log(`browser not running for run-id=${ctx.runId}`);
    return;
  }
  const result = await stopProcess(state.browserPid);
  if (state.browserProfileDir) {
    fs.rmSync(state.browserProfileDir, { recursive: true, force: true });
  }
  state.browserPid = null;
  state.browserPort = null;
  saveState(ctx, state);
  console.log(`browser ${result}`);
}

class CDP {
  constructor(wsUrl) {
    this.wsUrl = wsUrl;
    this.nextId = 0;
    this.pending = new Map();
    this.ws = null;
  }

  async connect() {
    this.ws = new WebSocket(this.wsUrl);
    await new Promise((resolve, reject) => {
      const timer = setTimeout(() => reject(new Error('CDP websocket connect timeout')), 5000);
      this.ws.addEventListener(
        'open',
        () => {
          clearTimeout(timer);
          resolve();
        },
        { once: true },
      );
      this.ws.addEventListener(
        'error',
        () => {
          clearTimeout(timer);
          reject(new Error('CDP websocket connection failed'));
        },
        { once: true },
      );
    });
    this.ws.addEventListener('message', (event) => {
      let message;
      try {
        message = JSON.parse(typeof event.data === 'string' ? event.data : String(event.data));
      } catch {
        return;
      }
      if (message.id && this.pending.has(message.id)) {
        const { resolve, reject } = this.pending.get(message.id);
        this.pending.delete(message.id);
        if (message.error) {
          reject(new Error(`${message.error.message} (code ${message.error.code})`));
        } else {
          resolve(message.result);
        }
      }
    });
  }

  send(method, params = {}) {
    const id = ++this.nextId;
    return new Promise((resolve, reject) => {
      this.pending.set(id, { resolve, reject });
      this.ws.send(JSON.stringify({ id, method, params }));
    });
  }

  close() {
    try {
      this.ws?.close();
    } catch {
      /* ignore */
    }
  }
}

async function withPage(ctx, fn) {
  const state = loadState(ctx);
  if (!state.browserPid || !processAlive(state.browserPid) || !state.browserPort) {
    throw new Error(`browser not running for run-id=${ctx.runId}; run "browser start" first`);
  }
  const wsUrl = await getPageWebSocketUrl(state.browserPort);
  const cdp = new CDP(wsUrl);
  await cdp.connect();
  try {
    return await fn(cdp, state);
  } finally {
    cdp.close();
  }
}

const DRIVER_JS = String.raw`
(() => {
  const norm = (s) => (s || '').replace(/\s+/g, ' ').trim();
  const isVisible = (el) => {
    if (!el || !el.isConnected) return false;
    if (typeof el.checkVisibility === 'function') {
      try {
        if (!el.checkVisibility({ checkOpacity: true, checkVisibilityCSS: true })) return false;
      } catch (e) { /* ignore */ }
    }
    const rect = el.getBoundingClientRect();
    if (rect.width <= 0 || rect.height <= 0) return false;
    const style = getComputedStyle(el);
    if (style.visibility === 'hidden' || style.display === 'none') return false;
    return true;
  };
  const roleOf = (el) => {
    const explicit = el.getAttribute('role');
    if (explicit) return explicit;
    const tag = el.tagName.toLowerCase();
    if (tag === 'button') return 'button';
    if (tag === 'a') return 'link';
    if (tag === 'textarea') return 'textbox';
    if (tag === 'select') return 'combobox';
    if (tag === 'input') {
      const type = (el.getAttribute('type') || 'text').toLowerCase();
      if (type === 'hidden') return 'hidden';
      if (type === 'checkbox' || type === 'radio' || type === 'button' || type === 'submit') return type;
      if (type === 'search') return 'searchbox';
      return 'textbox';
    }
    if (/^h[1-6]$/.test(tag)) return 'heading';
    if (tag === 'p') return 'paragraph';
    if (el.isContentEditable) return 'textbox';
    return '';
  };
  const labelText = (el) => {
    if (el.labels && el.labels.length) {
      return norm([...el.labels].map((label) => label.textContent || '').join(' '));
    }
    if (el.id) {
      const label = document.querySelector('label[for="' + CSS.escape(el.id) + '"]');
      if (label) return norm(label.textContent);
    }
    return '';
  };
  const TEXT_NAME_ROLES = new Set(['button', 'link', 'tab', 'heading', 'menuitem', 'option', 'checkbox', 'radio', 'switch', 'paragraph']);
  const nameOf = (el) => {
    const aria = el.getAttribute('aria-label');
    if (aria) return norm(aria);
    const labelledBy = el.getAttribute('aria-labelledby');
    if (labelledBy) {
      const text = labelledBy
        .split(/\s+/)
        .map((id) => {
          const node = document.getElementById(id);
          return node ? node.textContent || '' : '';
        })
        .join(' ');
      if (norm(text)) return norm(text);
    }
    const label = labelText(el);
    if (label) return label;
    const tag = el.tagName;
    if (tag === 'INPUT' || tag === 'TEXTAREA') {
      const placeholder = el.getAttribute('placeholder');
      if (placeholder) return norm(placeholder);
      const type = (el.getAttribute('type') || '').toLowerCase();
      if ((type === 'button' || type === 'submit') && el.value) return norm(el.value);
    }
    const title = el.getAttribute('title');
    if (title) return norm(title);
    const alt = el.getAttribute('alt');
    if (alt) return norm(alt);
    const role = roleOf(el);
    if (TEXT_NAME_ROLES.has(role)) {
      const text = norm(el.innerText || el.textContent || '');
      if (text) return text.length > 160 ? text.slice(0, 157) + '...' : text;
    }
    return '';
  };
  const roleSet = new Set([
    'button', 'link', 'textbox', 'searchbox', 'combobox', 'tab', 'heading', 'dialog',
    'checkbox', 'radio', 'switch', 'menuitem', 'option', 'alert',
  ]);
  const findMatches = (role, name, partial) => {
    const target = norm(name);
    const all = [...document.querySelectorAll('body *')].filter((el) => isVisible(el) && roleOf(el) === role);
    let matches = all.filter((el) => nameOf(el) === target);
    if (!matches.length) {
      matches = all.filter((el) => nameOf(el).toLowerCase() === target.toLowerCase());
    }
    if (!matches.length && target) {
      const squash = (value) => value.replace(/\s+/g, '').toLowerCase();
      matches = all.filter((el) => squash(nameOf(el)) === squash(target));
    }
    if (!matches.length && partial) {
      matches = all.filter((el) => nameOf(el).includes(target));
    }
    return matches;
  };
  const findTextMatches = (text, within) => {
    const target = norm(text);
    const scope = within ? [...document.querySelectorAll(within)] : [document.body];
    const all = scope
      .flatMap((root) => [...root.querySelectorAll('*')])
      .filter((el, i, arr) => arr.indexOf(el) === i)
      .filter((el) => isVisible(el) && norm(el.innerText) === target);
    const interactive = all.filter((el) => {
      const role = roleOf(el);
      return role === 'button' || role === 'link' || role === 'tab' || role === 'option' || role === 'menuitem';
    });
    if (interactive.length) return interactive;
    return all.filter((el) => ![...el.children].some((child) => norm(child.innerText) === target));
  };
  const scrollTo = (el) => {
    const first = el.getBoundingClientRect();
    const inView =
      first.width > 0 &&
      first.height > 0 &&
      first.top >= 0 &&
      first.left >= 0 &&
      first.bottom <= window.innerHeight &&
      first.right <= window.innerWidth;
    if (!inView) el.scrollIntoView({ block: 'center', inline: 'center' });
    const rect = el.getBoundingClientRect();
    return { x: rect.left + rect.width / 2, y: rect.top + rect.height / 2, rect };
  };
  const describe = (el) => ({
    tag: el.tagName.toLowerCase(),
    role: roleOf(el),
    name: nameOf(el),
    text: norm(el.innerText || el.textContent || '').slice(0, 80),
  });
  const fillEl = (el, value) => {
    scrollTo(el);
    el.focus();
    if (el.isContentEditable) {
      const range = document.createRange();
      range.selectNodeContents(el);
      const sel = window.getSelection();
      sel.removeAllRanges();
      sel.addRange(range);
      const ok = document.execCommand('insertText', false, value);
      if (!ok) {
        el.textContent = value;
        el.dispatchEvent(new Event('input', { bubbles: true }));
      }
    } else {
      const proto =
        el.tagName === 'TEXTAREA'
          ? HTMLTextAreaElement.prototype
          : el.tagName === 'SELECT'
            ? HTMLSelectElement.prototype
            : HTMLInputElement.prototype;
      const desc = Object.getOwnPropertyDescriptor(proto, 'value');
      if (desc && desc.set) desc.set.call(el, value);
      else el.value = value;
    }
    el.dispatchEvent(new Event('input', { bubbles: true }));
    el.dispatchEvent(new Event('change', { bubbles: true }));
    return { ok: true, element: describe(el), value: 'value' in el ? el.value : el.textContent };
  };
  window.__flowVerify = {
    roleOf,
    nameOf,
    findMatches,
    findTextMatches,
    snapshot: () => {
      const lines = [];
      const seen = new Set();
      for (const el of document.querySelectorAll('body *')) {
        if (!isVisible(el)) continue;
        const role = roleOf(el);
        if (!roleSet.has(role)) continue;
        const name = nameOf(el);
        if (!name && (role === 'heading' || role === 'paragraph')) continue;
        let line = role + ' ' + JSON.stringify(name);
        if ((role === 'textbox' || role === 'searchbox' || role === 'combobox') && 'value' in el && el.value) {
          line += ' = ' + JSON.stringify(el.value);
        }
        if (el.disabled || el.getAttribute('aria-disabled') === 'true') line += ' [disabled]';
        const rect = el.getBoundingClientRect();
        const key = line + '@' + Math.round(rect.top) + ',' + Math.round(rect.left);
        if (seen.has(key)) continue;
        seen.add(key);
        lines.push(line);
      }
      const textLines = (document.body.innerText || '')
        .split('\n')
        .map((line) => line.replace(/\s+/g, ' ').trim())
        .filter(Boolean);
      return lines.join('\n') + '\n\n[text]\n' + textLines.join('\n');
    },
    locate: (role, name, partial, index) => {
      const matches = findMatches(role, name, partial);
      if (!matches.length) return { error: 'no visible element with role=' + role + ' name=' + JSON.stringify(name) };
      const el = matches[index];
      if (!el) return { error: 'index ' + index + ' out of range; ' + matches.length + ' match(es) for role=' + role + ' name=' + JSON.stringify(name) };
      const pos = scrollTo(el);
      const top = document.elementFromPoint(pos.x, pos.y);
      const hit = !!top && (top === el || el.contains(top));
      return { x: pos.x, y: pos.y, hit, count: matches.length, element: describe(el) };
    },
    clickByIndex: (role, name, partial, index) => {
      const matches = findMatches(role, name, partial);
      const el = matches[index];
      if (!el) return { error: 'no visible element with role=' + role + ' name=' + JSON.stringify(name) };
      scrollTo(el);
      el.click();
      return { ok: true, element: describe(el), count: matches.length };
    },
    locateText: (text, index, within) => {
      const matches = findTextMatches(text, within);
      if (!matches.length) return { error: 'no visible element with text ' + JSON.stringify(text) };
      const el = matches[index];
      if (!el) return { error: 'index ' + index + ' out of range; ' + matches.length + ' text match(es)' };
      const pos = scrollTo(el);
      const top = document.elementFromPoint(pos.x, pos.y);
      const hit = !!top && (top === el || el.contains(top));
      return { x: pos.x, y: pos.y, hit, count: matches.length, element: describe(el) };
    },
    clickTextByIndex: (text, index, within) => {
      const matches = findTextMatches(text, within);
      const el = matches[index];
      if (!el) return { error: 'no visible element with text ' + JSON.stringify(text) };
      scrollTo(el);
      el.click();
      return { ok: true, element: describe(el), count: matches.length };
    },
    locateSelector: (selector, index) => {
      const all = [...document.querySelectorAll(selector)].filter(isVisible);
      if (!all.length) return { error: 'no visible element for selector=' + selector };
      const el = all[index];
      if (!el) return { error: 'index ' + index + ' out of range; ' + all.length + ' match(es) for selector=' + selector };
      const pos = scrollTo(el);
      const top = document.elementFromPoint(pos.x, pos.y);
      const hit = !!top && (top === el || el.contains(top));
      return { x: pos.x, y: pos.y, hit, count: all.length, element: describe(el) };
    },
    clickSelectorByIndex: (selector, index) => {
      const all = [...document.querySelectorAll(selector)].filter(isVisible);
      const el = all[index];
      if (!el) return { error: 'no visible element for selector=' + selector };
      scrollTo(el);
      el.click();
      return { ok: true, element: describe(el), count: all.length };
    },
    locateFormControl: (label, index) => {
      const target = norm(label).replace(/\s+/g, '').toLowerCase();
      const labels = [...document.querySelectorAll('.ant-form-item-label label')].filter(isVisible);
      const matches = labels.filter((l) => norm(l.innerText).replace(/\s+/g, '').toLowerCase() === target);
      if (!matches.length) return { error: 'no visible form label ' + JSON.stringify(label) };
      const lab = matches[index];
      if (!lab) return { error: 'index ' + index + ' out of range; ' + matches.length + ' form label match(es) for ' + JSON.stringify(label) };
      const item = lab.closest('.ant-form-item');
      if (!item) return { error: 'label has no .ant-form-item: ' + label };
      const select = item.querySelector('.ant-select');
      const sw = item.querySelector('.ant-switch');
      const input = item.querySelector('textarea, input:not([type="hidden"])');
      if (select) {
        const clickable = select.querySelector('.ant-select-content') || select;
        const pos = scrollTo(clickable);
        return { kind: 'select', x: pos.x, y: pos.y, current: norm(select.innerText || clickable.getAttribute('title') || ''), count: matches.length };
      }
      if (sw) {
        const pos = scrollTo(sw);
        const checked = sw.classList.contains('ant-switch-checked') || sw.getAttribute('aria-checked') === 'true';
        return { kind: 'switch', x: pos.x, y: pos.y, checked, count: matches.length };
      }
      if (input) {
        const pos = scrollTo(input);
        return { kind: 'input', x: pos.x, y: pos.y, current: input.value, tag: input.tagName.toLowerCase(), count: matches.length };
      }
      return { error: 'no supported control found in form item: ' + label };
    },
    locateFormButton: (label, text, index) => {
      const targetLabel = norm(label).replace(/\s+/g, '').toLowerCase();
      const targetText = norm(text).replace(/\s+/g, '').toLowerCase();
      const labels = [...document.querySelectorAll('.ant-form-item-label label')].filter(isVisible)
        .filter((l) => norm(l.innerText).replace(/\s+/g, '').toLowerCase() === targetLabel);
      if (!labels.length) return { error: 'no visible form label ' + JSON.stringify(label) };
      const item = labels[0].closest('.ant-form-item');
      const buttons = [...item.querySelectorAll('button, a, [role="button"], [role="link"]')].filter(isVisible)
        .filter((b) => norm(b.innerText).replace(/\s+/g, '').toLowerCase() === targetText);
      if (!buttons.length) return { error: 'no visible control with text ' + JSON.stringify(text) + ' in form item ' + JSON.stringify(label) };
      const el = buttons[index];
      if (!el) return { error: 'index ' + index + ' out of range; ' + buttons.length + ' match(es)' };
      const pos = scrollTo(el);
      const top = document.elementFromPoint(pos.x, pos.y);
      const hit = !!top && (top === el || el.contains(top));
      return { x: pos.x, y: pos.y, hit, count: buttons.length, element: describe(el) };
    },
    fillFormInput: (label, value, index) => {
      const target = norm(label).replace(/\s+/g, '').toLowerCase();
      const labels = [...document.querySelectorAll('.ant-form-item-label label')].filter(isVisible)
        .filter((l) => norm(l.innerText).replace(/\s+/g, '').toLowerCase() === target);
      const lab = labels[index];
      if (!lab) return { error: 'no visible form label ' + JSON.stringify(label) };
      const item = lab.closest('.ant-form-item');
      const el = item.querySelector('textarea, input:not([type="hidden"])');
      if (!el) return { error: 'no input for form label ' + JSON.stringify(label) };
      scrollTo(el);
      el.focus();
      const proto = el.tagName === 'TEXTAREA' ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
      const desc = Object.getOwnPropertyDescriptor(proto, 'value');
      if (desc && desc.set) desc.set.call(el, value);
      else el.value = value;
      el.dispatchEvent(new Event('input', { bubbles: true }));
      el.dispatchEvent(new Event('change', { bubbles: true }));
      el.blur();
      return { ok: true, value: el.value, tag: el.tagName.toLowerCase() };
    },
    selectOptionByText: (text) => {
      const target = norm(text).replace(/\s+/g, '').toLowerCase();
      const opts = [...document.querySelectorAll('.ant-select-dropdown:not(.ant-select-dropdown-hidden) .ant-select-item-option')].filter(isVisible);
      const opt = opts.find((o) => norm(o.innerText).replace(/\s+/g, '').toLowerCase() === target);
      if (!opt) return { error: 'option not found: ' + JSON.stringify(text), available: opts.map((o) => norm(o.innerText)) };
      const pos = scrollTo(opt);
      opt.dispatchEvent(new MouseEvent('mousedown', { bubbles: true, cancelable: true, view: window }));
      opt.dispatchEvent(new MouseEvent('mouseup', { bubbles: true, cancelable: true, view: window }));
      opt.click();
      return { ok: true, option: norm(opt.innerText) };
    },
    fill: (role, name, value, partial, index) => {
      const matches = findMatches(role, name, partial);
      const el = matches[index];
      if (!el) return { error: 'no visible element with role=' + role + ' name=' + JSON.stringify(name) };
      return fillEl(el, value);
    },
    dispatchHover: (selector, index) => {
      const all = [...document.querySelectorAll(selector)].filter(isVisible);
      const el = all[index];
      if (!el) return { error: 'no visible element for selector=' + selector };
      scrollTo(el);
      const target = el.firstElementChild || el;
      target.dispatchEvent(new MouseEvent('mouseover', { bubbles: true, relatedTarget: document.body }));
      return { ok: true, count: all.length };
    },
    wheel: (selector, deltaY, deltaX) => {
      const root = selector ? document.querySelector(selector) : document.querySelector('[data-testid="sdk.workflow.canvas"]');
      if (!root) return { error: 'no element for wheel target' };
      const r = root.getBoundingClientRect();
      const x = r.left + r.width / 2;
      const y = r.top + r.height / 2;
      const target = document.elementFromPoint(x, y) || root;
      target.dispatchEvent(new WheelEvent('wheel', { bubbles: true, cancelable: true, deltaY, deltaX, clientX: x, clientY: y }));
      return { ok: true, x, y };
    },
    fillSelector: (selector, index, value) => {
      const all = [...document.querySelectorAll(selector)].filter(isVisible);
      if (!all.length) return { error: 'no visible element for selector=' + selector };
      const el = all[index];
      if (!el) return { error: 'index ' + index + ' out of range; ' + all.length + ' match(es) for selector=' + selector };
      return fillEl(el, value);
    },
  };
  return true;
})()
`;

async function evalPage(cdp, expression, { awaitPromise = true } = {}) {
  const result = await cdp.send('Runtime.evaluate', {
    expression,
    awaitPromise,
    returnByValue: true,
    userGesture: true,
  });
  if (result.exceptionDetails) {
    const detail = result.exceptionDetails.exception?.description || result.exceptionDetails.text || 'evaluation failed';
    throw new Error(`page evaluation failed: ${detail}`);
  }
  return result.result?.value;
}

async function injectDriver(cdp) {
  await evalPage(cdp, DRIVER_JS, { awaitPromise: false });
}

async function mouseClick(cdp, x, y) {
  await cdp.send('Input.dispatchMouseEvent', { type: 'mouseMoved', x, y });
  await cdp.send('Input.dispatchMouseEvent', { type: 'mousePressed', x, y, button: 'left', clickCount: 1 });
  await cdp.send('Input.dispatchMouseEvent', { type: 'mouseReleased', x, y, button: 'left', clickCount: 1 });
}

async function cmdBrowserNavigate(ctx, flags) {
  const url = flags.url;
  if (!url || url === true) throw new Error('--url is required');
  await withPage(ctx, async (cdp) => {
    const result = await cdp.send('Page.navigate', { url });
    if (result.errorText) throw new Error(`navigation failed: ${result.errorText}`);
    const deadline = Date.now() + 15000;
    while (Date.now() < deadline) {
      try {
        const state = await evalPage(cdp, '({ready: document.readyState, href: location.href})', { awaitPromise: false });
        if (state.ready === 'complete' && state.href !== 'about:blank') break;
      } catch {
        /* context may be swapping during navigation */
      }
      await sleep(150);
    }
    await sleep(200);
    const finalUrl = await evalPage(cdp, 'location.href', { awaitPromise: false });
    console.log(`navigated: ${finalUrl}`);
  });
}

async function cmdBrowserReload(ctx) {
  await withPage(ctx, async (cdp) => {
    await cdp.send('Page.reload');
    await sleep(500);
    const deadline = Date.now() + 15000;
    while (Date.now() < deadline) {
      try {
        const ready = await evalPage(cdp, 'document.readyState', { awaitPromise: false });
        if (ready === 'complete') break;
      } catch {
        /* execution context swaps during reload */
      }
      await sleep(150);
    }
    await sleep(200);
    const url = await evalPage(cdp, 'location.href', { awaitPromise: false });
    console.log(`reloaded: ${url}`);
  });
}

async function cmdBrowserSnapshot(ctx, flags) {
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const snapshot = await evalPage(cdp, 'window.__flowVerify.snapshot()');
    console.log(snapshot);
    if (flags.path && flags.path !== true) {
      const abs = resolveArtifactPath(flags.path);
      fs.writeFileSync(abs, snapshot + '\n');
      console.log(`\n[saved] ${abs}`);
    }
  });
}

async function withDownloadCapture(ctx, fn) {
  const state = loadState(ctx);
  if (!state.browserPort || !state.downloadsDir) {
    throw new Error('browser not running or downloads directory missing; run "browser start" first');
  }
  const wsUrl = await getBrowserWebSocketUrl(state.browserPort);
  const ws = new WebSocket(wsUrl);
  let nextId = 0;
  const pending = new Map();
  const events = [];
  ws.addEventListener('message', (event) => {
    let message;
    try {
      message = JSON.parse(typeof event.data === 'string' ? event.data : String(event.data));
    } catch {
      return;
    }
    if (message.id && pending.has(message.id)) {
      const { resolve, reject } = pending.get(message.id);
      pending.delete(message.id);
      if (message.error) reject(new Error(`${message.error.message} (code ${message.error.code})`));
      else resolve(message.result);
    } else if (message.method) {
      events.push(message);
    }
  });
  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('download CDP connect timeout')), 5000);
    ws.addEventListener('open', () => { clearTimeout(timer); resolve(); }, { once: true });
    ws.addEventListener('error', () => { clearTimeout(timer); reject(new Error('download CDP connection failed')); }, { once: true });
  });
  const send = (method, params = {}) =>
    new Promise((resolve, reject) => {
      const id = ++nextId;
      pending.set(id, { resolve, reject });
      ws.send(JSON.stringify({ id, method, params }));
    });
  try {
    const contexts = await send('Target.getBrowserContexts');
    const browserContextId = contexts.defaultBrowserContextId;
    // Keep this browser-level CDP session open while the click runs: the download
    // behavior is released as soon as the session that set it closes.
    await send('Browser.setDownloadBehavior', {
      behavior: 'allow',
      downloadPath: state.downloadsDir,
      eventsEnabled: true,
      ...(browserContextId ? { browserContextId } : {}),
    });
    await fn();
    const filenames = new Map();
    let completed = null;
    const deadline = Date.now() + 15000;
    while (Date.now() < deadline) {
      for (const event of events) {
        if (event.method === 'Browser.downloadWillBegin') {
          filenames.set(event.params.guid, event.params.suggestedFilename);
        }
        if (event.method === 'Browser.downloadProgress') {
          if (event.params.state === 'completed') completed = event.params.guid;
          if (event.params.state === 'canceled') throw new Error('download was canceled');
        }
      }
      if (completed) break;
      await sleep(50);
    }
    if (!completed) throw new Error('no completed download detected within 15000ms');
    const filename = filenames.get(completed) || completed;
    console.log(`downloaded: ${path.join(state.downloadsDir, filename)}`);
  } finally {
    try {
      ws.close();
    } catch {
      /* ignore */
    }
  }
}

async function cmdBrowserClick(ctx, flags) {
  const index = Number(flags.index || 0);
  const run = async () => withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    let locateExpr;
    let fallback;
    if (flags.role !== undefined || flags.name !== undefined) {
      if (flags.role === undefined || flags.name === undefined) throw new Error('both --role and --name are required for role-based click');
      const args = JSON.stringify([String(flags.role), String(flags.name), flags.partial === true, index]);
      locateExpr = `window.__flowVerify.locate(...${args})`;
      fallback = `window.__flowVerify.clickByIndex(...${args})`;
    } else if (flags.text) {
      const args = JSON.stringify([String(flags.text), index, flags.within ? String(flags.within) : undefined]);
      locateExpr = `window.__flowVerify.locateText(...${args})`;
      fallback = `window.__flowVerify.clickTextByIndex(...${args})`;
    } else if (flags.selector) {
      const args = JSON.stringify([String(flags.selector), index]);
      locateExpr = `window.__flowVerify.locateSelector(...${args})`;
      fallback = `window.__flowVerify.clickSelectorByIndex(...${args})`;
    } else {
      throw new Error('provide --role/--name, --text or --selector');
    }
    let located = await evalPage(cdp, locateExpr);
    if (located.error) throw new Error(located.error);
    // Wait for position to settle: drawers/modals animate on open, and a click
    // dispatched against a moving target can miss the element.
    for (let i = 0; i < 12 && located.hit; i++) {
      await sleep(80);
      const next = await evalPage(cdp, locateExpr);
      if (next.error) throw new Error(next.error);
      const stable = Math.abs(next.x - located.x) < 1 && Math.abs(next.y - located.y) < 1 && next.hit === located.hit;
      located = next;
      if (stable) break;
    }
    if (located.hit) {
      await mouseClick(cdp, located.x, located.y);
    } else {
      const result = await evalPage(cdp, fallback);
      if (result.error) throw new Error(result.error);
    }
    console.log(`clicked: ${located.element.role} "${located.element.name || located.element.text}" (matches=${located.count})`);
  });
  if (flags.download === true) {
    await withDownloadCapture(ctx, run);
  } else {
    await run();
  }
}

async function cmdBrowserFill(ctx, flags) {
  if (flags.value === undefined || flags.value === true) throw new Error('--value is required');
  const index = Number(flags.index || 0);
  let call;
  if (flags.selector !== undefined) {
    const args = JSON.stringify([String(flags.selector), index, String(flags.value)]);
    call = `window.__flowVerify.fillSelector(...${args})`;
  } else if (flags.role !== undefined && flags.name !== undefined) {
    const args = JSON.stringify([String(flags.role), String(flags.name), String(flags.value), flags.partial === true, index]);
    call = `window.__flowVerify.fill(...${args})`;
  } else {
    throw new Error('--selector, or --role and --name, are required with --value');
  }
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const result = await evalPage(cdp, call);
    if (result.error) throw new Error(result.error);
    console.log(`filled: ${result.element.role} "${result.element.name}" = ${JSON.stringify(result.value)}`);
  });
}

async function cmdBrowserHover(ctx, flags) {
  if (!flags.selector || flags.selector === true) throw new Error('--selector is required');
  const index = Number(flags.index || 0);
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const args = JSON.stringify([String(flags.selector), index]);
    const located = await evalPage(cdp, `window.__flowVerify.locateSelector(...${args})`);
    if (located.error) throw new Error(located.error);
    const hovered = await evalPage(cdp, `window.__flowVerify.dispatchHover(...${args})`);
    if (hovered.error) throw new Error(hovered.error);
    console.log(`hovered: ${flags.selector} (matches=${located.count})`);
  });
}

async function cmdBrowserField(ctx, flags) {
  if (flags.label === undefined || flags.value === undefined) throw new Error('--label and --value are required');
  if (flags.value === true) throw new Error('--value requires a value');
  const index = Number(flags.index || 0);
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const args = JSON.stringify([String(flags.label), index]);
    let info = await evalPage(cdp, `window.__flowVerify.locateFormControl(...${args})`);
    if (info.error) throw new Error(info.error);
    // locateFormControl scrolls offscreen controls into view; wait for the panel
    // scroll to settle so the mouse click lands on the control instead of mid-scroll.
    for (let i = 0; i < 12; i++) {
      await sleep(60);
      const next = await evalPage(cdp, `window.__flowVerify.locateFormControl(...${args})`);
      if (next.error) break;
      const stable =
        Math.abs((next.x || 0) - (info.x || 0)) < 1 &&
        Math.abs((next.y || 0) - (info.y || 0)) < 1 &&
        next.kind === info.kind &&
        next.checked === info.checked &&
        next.current === info.current;
      info = next;
      if (stable) break;
    }
    const raw = String(flags.value);
    if (info.kind === 'select') {
      await mouseClick(cdp, info.x, info.y);
      let selected = null;
      for (let i = 0; i < 30 && !selected; i++) {
        await sleep(100);
        const res = await evalPage(cdp, `window.__flowVerify.selectOptionByText(${JSON.stringify(raw)})`);
        if (res.ok) selected = res.option;
        else if (i === 29) throw new Error(res.error + (res.available ? ` (available: ${res.available.join(', ')})` : ''));
      }
      await sleep(150);
      console.log(`field "${flags.label}" select = ${JSON.stringify(selected)} (was ${JSON.stringify(info.current)})`);
    } else if (info.kind === 'switch') {
      const truthy = ['true', 'on', '1', 'yes', '是', '开启', '启用'].includes(raw.toLowerCase());
      const falsy = ['false', 'off', '0', 'no', '否', '关闭', '禁用'].includes(raw.toLowerCase());
      if (!truthy && !falsy) throw new Error('switch value must be on/off/true/false/开启/关闭');
      const want = truthy;
      const initial = info.checked;
      let now = info;
      for (let attempt = 0; attempt < 3 && now.checked !== want; attempt++) {
        // 等待面板位置稳定再点开关，避免滚动中的点击落空。
        let target = await evalPage(cdp, `window.__flowVerify.locateFormControl(...${args})`);
        if (target.error) throw new Error(target.error);
        for (let i = 0; i < 12; i++) {
          await sleep(60);
          const next = await evalPage(cdp, `window.__flowVerify.locateFormControl(...${args})`);
          if (next.error) break;
          const stable = Math.abs((next.x || 0) - (target.x || 0)) < 1 && Math.abs((next.y || 0) - (target.y || 0)) < 1;
          target = next;
          if (stable) break;
        }
        if (target.checked === want) {
          now = target;
          break;
        }
        await mouseClick(cdp, target.x, target.y);
        for (let i = 0; i < 10; i++) {
          await sleep(100);
          const next = await evalPage(cdp, `window.__flowVerify.locateFormControl(...${args})`);
          if (next.error) continue;
          now = next;
          if (next.checked === want) break;
        }
      }
      if (now.checked !== want) {
        throw new Error(`switch "${flags.label}" did not reach ${want} after 3 attempts (now ${now.checked})`);
      }
      console.log(`field "${flags.label}" switch = ${now.checked} (was ${initial})`);
    } else if (info.kind === 'input') {
      const res = await evalPage(cdp, `window.__flowVerify.fillFormInput(${JSON.stringify(String(flags.label))}, ${JSON.stringify(raw)}, ${index})`);
      if (res.error) throw new Error(res.error);
      console.log(`field "${flags.label}" input = ${JSON.stringify(res.value)}`);
    } else {
      throw new Error(`unsupported form control: ${info.kind}`);
    }
  });
}

async function cmdBrowserClickIn(ctx, flags) {
  if (flags.label === undefined || flags.text === undefined) throw new Error('--label and --text are required');
  const index = Number(flags.index || 0);
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const args = JSON.stringify([String(flags.label), String(flags.text), index]);
    const located = await evalPage(cdp, `window.__flowVerify.locateFormButton(...${args})`);
    if (located.error) throw new Error(located.error);
    await mouseClick(cdp, located.x, located.y);
    console.log(`clicked in "${flags.label}": ${located.element.role} "${located.element.name || located.element.text}"`);
  });
}

async function cmdBrowserWheel(ctx, flags) {
  const deltaY = Number(flags['delta-y'] || 0);
  const deltaX = Number(flags['delta-x'] || 0);
  const selector = flags.selector && flags.selector !== true ? String(flags.selector) : null;
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const args = JSON.stringify([selector, deltaY, deltaX]);
    const res = await evalPage(cdp, `window.__flowVerify.wheel(...${args})`);
    if (res.error) throw new Error(res.error);
    console.log(`wheel: deltaY=${deltaY} deltaX=${deltaX}`);
  });
}

async function cmdBrowserUpload(ctx, flags) {
  if (!flags.path || flags.path === true) throw new Error('--path is required');
  const abs = path.isAbsolute(flags.path) ? flags.path : path.resolve(flags.path);
  if (!fs.existsSync(abs)) throw new Error(`file not found: ${abs}`);
  const index = Number(flags.index || 0);
  await withPage(ctx, async (cdp) => {
    const res = await cdp.send('Runtime.evaluate', {
      expression: `[...document.querySelectorAll('input[type=file]')][${index}]`,
      returnByValue: false,
    });
    const objectId = res.result?.objectId;
    if (!objectId) throw new Error(`no file input at index ${index}`);
    await cdp.send('DOM.setFileInputFiles', { files: [abs], objectId });
    console.log(`uploaded: ${abs} (input index ${index})`);
  });
}

const KEY_CODES = {
  Enter: { key: 'Enter', code: 'Enter', windowsVirtualKeyCode: 13 },
  Tab: { key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 },
  Escape: { key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 },
  Backspace: { key: 'Backspace', code: 'Backspace', windowsVirtualKeyCode: 8 },
};

async function cmdBrowserPress(ctx, flags) {
  const key = flags.key;
  if (!key || key === true) throw new Error('--key is required (Enter, Tab, Escape, Backspace)');
  const info = KEY_CODES[key];
  if (!info) throw new Error(`unsupported key: ${key} (supported: ${Object.keys(KEY_CODES).join(', ')})`);
  await withPage(ctx, async (cdp) => {
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyDown', ...info });
    await cdp.send('Input.dispatchKeyEvent', { type: 'keyUp', ...info });
    console.log(`pressed: ${key}`);
  });
}

async function cmdBrowserWait(ctx, flags) {
  const timeout = Number(flags.timeout || 15000);
  const deadline = Date.now() + timeout;
  let last = '';
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    while (Date.now() < deadline) {
      if (flags.js && flags.js !== true) {
        const value = await evalPage(cdp, String(flags.js));
        if (value) {
          console.log(`js condition true: ${flags.js}`);
          return;
        }
        last = `js condition false: ${flags.js}`;
      } else if (flags.text) {
        const text = String(flags.text);
        const found = await evalPage(
          cdp,
          `(document.body ? document.body.innerText.includes(${JSON.stringify(text)}) : false)`,
          { awaitPromise: false },
        );
        if (flags.absent === true ? !found : found) {
          console.log(`visible text ${flags.absent === true ? 'absent' : 'present'}: ${text}`);
          return;
        }
        last = `text ${JSON.stringify(text)} ${flags.absent === true ? 'still visible' : 'not visible'}`;
      } else if (flags.role !== undefined && flags.name !== undefined) {
        const args = JSON.stringify([String(flags.role), String(flags.name), flags.partial === true]);
        const count = await evalPage(
          cdp,
          `window.__flowVerify.findMatches(...${args}).length`,
          { awaitPromise: false },
        );
        if (flags.absent === true ? count === 0 : count > 0) {
          console.log(`visible element ${flags.absent === true ? 'absent' : 'present'}: ${flags.role} "${flags.name}"`);
          return;
        }
        last = `role=${flags.role} name=${JSON.stringify(flags.name)} ${flags.absent === true ? 'still visible' : 'not visible'}`;
      } else {
        throw new Error('provide --text, --role/--name or --js');
      }
      await sleep(200);
    }
    throw new Error(`wait timed out after ${timeout}ms: ${last}`);
  });
}

async function cmdBrowserEval(ctx, flags) {
  if (!flags.js || flags.js === true) throw new Error('--js is required');
  await withPage(ctx, async (cdp) => {
    await injectDriver(cdp);
    const value = await evalPage(cdp, String(flags.js));
    if (typeof value === 'string') {
      console.log(value);
    } else {
      console.log(JSON.stringify(value, null, 2));
    }
  });
}

async function cmdBrowserScreenshot(ctx, flags) {
  const abs = resolveArtifactPath(flags.path);
  await withPage(ctx, async (cdp) => {
    const result = await cdp.send('Page.captureScreenshot', { format: 'png' });
    fs.writeFileSync(abs, Buffer.from(result.data, 'base64'));
    console.log(`screenshot: ${abs}`);
  });
}

async function cmdBrowserUrl(ctx) {
  await withPage(ctx, async (cdp) => {
    const url = await evalPage(cdp, 'location.href', { awaitPromise: false });
    console.log(url);
  });
}

async function cmdDoctor(ctx) {
  const state = loadState(ctx);
  const checks = [];
  const record = (name, ok, detail) => checks.push({ name, ok, detail });

  record('state', !!state.url, state.url ? `run-id=${ctx.runId}, url=${state.url}` : `no state at ${ctx.statePath}; run "server start" first`);

  if (state.jarPath) {
    const exists = fs.existsSync(state.jarPath);
    const sha = exists ? sha256File(state.jarPath) : null;
    const matches = exists && sha === state.jarSha256;
    record('jar', matches, matches ? `${state.jarPath} sha256=${sha.slice(0, 12)}...` : `missing or changed: ${state.jarPath}`);
  } else {
    record('jar', false, 'state has no jarPath');
  }

  const serverAlive = !!state.serverPid && processAlive(state.serverPid);
  record('server process', serverAlive, serverAlive ? `pid ${state.serverPid} alive` : `pid ${state.serverPid || 'n/a'} not running`);

  if (state.url && serverAlive) {
    try {
      const index = await fetchText(`${state.url}/`, {}, 3000);
      const ok = index.status === 200 && index.text.includes('id="root"');
      record('frontend index', ok, ok ? `GET / -> 200, root element present` : `GET / -> ${index.status}, root element missing`);
    } catch (err) {
      record('frontend index', false, err.message);
    }
    try {
      const login = await apiLogin(state.url, 'admin', 'admin');
      record('login admin/admin', login.ok, login.ok ? 'token issued' : `rejected: ${JSON.stringify(login.body).slice(0, 160)}`);
      if (login.ok) {
        const options = await apiOptions(state.url, login.token);
        const seeded = options.list.some((item) => item.value === DEMO_WORKFLOW_CODE);
        record('demo seed', seeded, seeded ? `workflow ${DEMO_WORKFLOW_CODE} present` : `workflow ${DEMO_WORKFLOW_CODE} missing (options=${JSON.stringify(options.list)})`);
      }
    } catch (err) {
      record('login admin/admin', false, err.message);
    }
  }

  const browserAlive = !!state.browserPid && processAlive(state.browserPid);
  let cdpOk = false;
  let cdpDetail = browserAlive ? `pid ${state.browserPid} alive` : `pid ${state.browserPid || 'n/a'} not running; run "browser start"`;
  if (browserAlive && state.browserPort) {
    try {
      await getPageWebSocketUrl(state.browserPort);
      cdpOk = true;
      cdpDetail = `pid ${state.browserPid} alive, cdp port ${state.browserPort}`;
    } catch (err) {
      cdpDetail = `cdp unreachable: ${err.message}`;
    }
  }
  record('browser', browserAlive && cdpOk, cdpDetail);

  for (const check of checks) {
    console.log(`${check.ok ? 'ok  ' : 'FAIL'} ${check.name}: ${check.detail}`);
  }
  const failed = checks.filter((check) => !check.ok);
  if (failed.length) {
    throw new Error(`doctor failed (${failed.length} check(s))`);
  }
  console.log('doctor: all checks passed');
}

async function cmdDown(ctx) {
  const state = loadState(ctx);
  if (state.browserPid || state.browserPort || state.browserProfileDir) {
    const result = await stopProcess(state.browserPid);
    if (state.browserProfileDir) fs.rmSync(state.browserProfileDir, { recursive: true, force: true });
    console.log(`browser ${result}`);
  }
  if (state.serverPid) {
    const result = await stopProcess(state.serverPid);
    console.log(`server ${result}`);
  }
  fs.rmSync(ctx.scratchDir, { recursive: true, force: true });
  console.log(`scratch removed: ${ctx.scratchDir}`);
  if (fs.existsSync(ctx.artifactsDir)) {
    console.log(`artifacts kept: ${ctx.artifactsDir}`);
  } else {
    console.log(`no artifacts recorded for run-id=${ctx.runId}`);
  }
}

async function main() {
  const { positional, flags } = parseArgs(process.argv.slice(2));
  const ctx = context(flags);
  const [group, action] = positional;

  if (!group || group === 'help' || group === '--help') {
    console.log('usage: control-flow-engine <server|browser|doctor|down> [action] [options]');
    console.log('see header of scripts/control-flow-engine.mjs or SKILL.md for details');
    return;
  }

  if (group === 'server') {
    if (action === 'start') return cmdServerStart(ctx, flags);
    if (action === 'stop') return cmdServerStop(ctx);
    throw new Error(`unknown server action: ${action || '(none)'}`);
  }
  if (group === 'browser') {
    if (action === 'start') return cmdBrowserStart(ctx);
    if (action === 'stop') return cmdBrowserStop(ctx);
    if (action === 'navigate') return cmdBrowserNavigate(ctx, flags);
    if (action === 'reload') return cmdBrowserReload(ctx);
    if (action === 'snapshot') return cmdBrowserSnapshot(ctx, flags);
    if (action === 'click') return cmdBrowserClick(ctx, flags);
    if (action === 'fill') return cmdBrowserFill(ctx, flags);
    if (action === 'hover') return cmdBrowserHover(ctx, flags);
    if (action === 'field') return cmdBrowserField(ctx, flags);
    if (action === 'click-in') return cmdBrowserClickIn(ctx, flags);
    if (action === 'upload') return cmdBrowserUpload(ctx, flags);
    if (action === 'wheel') return cmdBrowserWheel(ctx, flags);
    if (action === 'press') return cmdBrowserPress(ctx, flags);
    if (action === 'wait') return cmdBrowserWait(ctx, flags);
    if (action === 'eval') return cmdBrowserEval(ctx, flags);
    if (action === 'screenshot') return cmdBrowserScreenshot(ctx, flags);
    if (action === 'url') return cmdBrowserUrl(ctx);
    throw new Error(`unknown browser action: ${action || '(none)'}`);
  }
  if (group === 'doctor') return cmdDoctor(ctx);
  if (group === 'down') return cmdDown(ctx);
  throw new Error(`unknown command: ${group}`);
}

main().catch((err) => {
  console.error(`error: ${err.message}`);
  process.exit(1);
});
