// Boot: loading screen, optional XR emulation (?emu=1), "Enter VR" / "Play in browser".
import { Game } from './core/Game.js';

const params = new URLSearchParams(location.search);
const $ = (id) => document.getElementById(id);

async function boot() {
  if (params.has('emu')) {
    const { XRDevice, metaQuest3 } = await import('iwer');
    const dev = new XRDevice(metaQuest3, { stereoEnabled: params.get('emu') !== 'mono' });
    dev.installRuntime({ forceInstall: true });
    window.__xrDevice = dev;
  }
  const game = new Game(params);
  window.__magia = game;
  const bar = $('boot-bar'), label = $('boot-label');
  await game.init((p, what) => {
    if (bar) bar.style.width = `${Math.round(p * 100)}%`;
    if (label) label.textContent = what ? `${what}…` : '';
  });
  const overlay = $('boot');
  if (params.has('test')) { overlay?.remove(); return; }
  $('boot-progress')?.classList.add('done');
  const vrBtn = $('btn-vr'), flatBtn = $('btn-flat'), note = $('boot-note');
  let vrOk = false;
  try { vrOk = !!(navigator.xr && await navigator.xr.isSessionSupported('immersive-vr')); } catch (e) { vrOk = false; }
  vrBtn.hidden = false; flatBtn.hidden = false;
  if (!vrOk) { vrBtn.disabled = true; note.textContent = 'この端末ではVRを開始できません（Meta Quest のブラウザで開いてください）。ブラウザ版はマウスとキーボードで遊べます。'; }
  vrBtn.onclick = async () => {
    try {
      game.audio?.unlock?.();
      await enterVR(game);
      overlay.classList.add('hidden');
    } catch (e) {
      note.textContent = `VRを開始できませんでした: ${e.message || e}`;
    }
  };
  flatBtn.onclick = () => {
    game.audio?.unlock?.();
    overlay.classList.add('hidden');
    game.renderer.domElement.requestPointerLock?.();
    game.events.emit('flat:start', {});
  };
  game.renderer.xr.addEventListener('sessionend', () => overlay.classList.remove('hidden'));
  if (params.has('emu') && params.has('autovr')) await enterVR(game).then(() => overlay.classList.add('hidden'));
}

export async function enterVR(game) {
  const session = await navigator.xr.requestSession('immersive-vr', {
    optionalFeatures: ['local-floor', 'bounded-floor', 'layers', 'hand-tracking'],
  });
  await game.renderer.xr.setSession(session);
  try { game.renderer.xr.setFoveation(game.quality.foveation); } catch (e) { /* ignore */ }
  try {
    if (session.supportedFrameRates && session.updateTargetFrameRate) {
      const rates = Array.from(session.supportedFrameRates);
      const want = rates.includes(72) ? 72 : rates[0];
      if (want) await session.updateTargetFrameRate(want);
    }
  } catch (e) { /* ignore */ }
  session.addEventListener('visibilitychange', () => {
    game.time.paused = session.visibilityState !== 'visible';
  });
  game.events.emit('xr:start', { session });
  return session;
}

boot().catch((e) => {
  console.error(e);
  const label = $('boot-label');
  if (label) label.textContent = `起動エラー: ${e.message || e}`;
  window.__bootError = String(e && e.stack || e);
});
