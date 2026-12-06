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
  if (label) label.textContent = '準備完了';
  // A system that failed to load / init was replaced by a null proxy: tell the player and offer a reload.
  const failed = (game.errors || []).filter((m) => /^(load|init) /.test(m));
  if (failed.length) {
    const fatal = !!(game.ui?.__null || game.modes?.__null);   // no menu / no modes: the game cannot be played
    note.textContent = fatal
      ? '読み込みに失敗したため開始できません。通信状態を確認して再読み込みしてください。'
      : '一部の機能の読み込みに失敗しました。再読み込みで直る場合があります。';
    const reload = document.createElement('button');
    reload.textContent = '再読み込み';
    reload.className = 'secondary';
    reload.onclick = () => location.reload();
    note.appendChild(document.createElement('br'));
    note.appendChild(reload);
    if (fatal) return;                  // keep the play buttons hidden
  }
  let vrOk = false;
  try { vrOk = !!(navigator.xr && await navigator.xr.isSessionSupported('immersive-vr')); } catch (e) { vrOk = false; }
  vrBtn.hidden = false; flatBtn.hidden = false;
  if (!vrOk) { vrBtn.disabled = true; note.prepend('この端末ではVRを開始できません（Meta Quest のブラウザで開いてください）。ブラウザ版はマウスとキーボードで遊べます。', ...(failed.length ? [document.createElement('br')] : [])); }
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
  game.renderer.xr.addEventListener('sessionend', () => {
    game.xrHidden = false;            // the system menu may end the session without a final 'visible'
    overlay.classList.remove('hidden');
    // leaving VR mid-match: pause (offline only) so enemies do not keep hitting the motionless player
    const cur = game.modes?.current?.id;
    if (cur && cur !== 'title' && cur !== 'online' && !game.ui?.isMenuOpen?.()) game.ui?.showPause?.();
  });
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
  try { game.perfGuard?.onSession(session); } catch (e) { /* ignore */ }
  // System menu / headset off: freeze the simulation through a separate flag so the UI pause (time.paused) is
  // never overwritten, and so the freeze cannot outlive the session (cleared on 'end' and in the sessionend handler).
  game.xrHidden = false;
  session.addEventListener('visibilitychange', () => {
    game.xrHidden = session.visibilityState !== 'visible';
  });
  session.addEventListener('end', () => { game.xrHidden = false; });
  game.events.emit('xr:start', { session });
  return session;
}

boot().catch((e) => {
  console.error(e);
  const label = $('boot-label');
  if (label) label.textContent = `起動エラー: ${e.message || e}`;
  window.__bootError = String(e && e.stack || e);
});
