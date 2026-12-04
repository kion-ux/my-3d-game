// 突風 gust — push: release (or thrust the hand forward) to blast a 32° cone of wind;
// pull: draw the hand back toward the body while holding to yank things toward you.
import * as THREE from 'three';
import { colorOf, palm, hapticRamp } from './common.js';

const _o = new THREE.Vector3(), _d = new THREE.Vector3(), _h = new THREE.Vector3(), _v = new THREE.Vector3(), _p = new THREE.Vector3();
const PUSH = { pull: 0 }, PULL = { pull: 1 };
const IMP = { dir: new THREE.Vector3(), coneCos: Math.cos(32 * Math.PI / 180), up: 0.22, owner: null };
const STREAK = { speed: 22, life: 0.45, length: 2.2, width: 0.05, curl: 0.9, color: null };
const DUST = { dir: new THREE.Vector3(), spread: 0.6, speed: [4, 9], size: [0.4, 0.8], life: [0.6, 1.1] };

function fire(ctx, pull) {
  const def = ctx.def;
  if (!ctx.commit()) { ctx.fizzle('mana'); return; }
  palm(ctx, _o, 0.15);
  ctx.aim(_d, 4, 20);
  ctx.haptic(0.85, 70);
  ctx.cast(_o, _d, 1, pull ? PULL : PUSH);
  ctx.state.charge = 0;
  ctx.finish();
}

export default {
  id: 'gust', kind: 'spell', category: 'wind', name: '突風', glyph: '風', color: '#d8f5e6',
  cost: 10, cooldown: 0.45, rarity: 1, costMode: 'cast',
  description: '前方へ突風を放ち、敵や瓦礫を吹き飛ばす。押さえたまま手を引くと引き寄せる。',
  press(ctx) { ctx.state.charge = 0; },
  hold(ctx, dt) {
    const h = ctx.hand, g = ctx.game, st = ctx.state, col = colorOf(this);
    st.charge = Math.min(1, ctx.t / 0.35);
    palm(ctx, _o, 0.1);
    // swirling air around the palm
    const t = g.time.real, fx = ctx.spells.fx;
    for (let i = 0; i < 4; i++) {
      const a = t * 9 + i * Math.PI / 2;
      _p.set(Math.cos(a) * 0.09, Math.sin(a * 1.3) * 0.04, Math.sin(a) * 0.09).add(_o);
      fx.glows.add(_p.x, _p.y, _p.z, 0.03, col.r, col.g, col.b, 0.5 * st.charge + 0.2, 0.3);
    }
    hapticRamp(ctx, dt, 0.1 + 0.15 * st.charge, 0.09, 20);
    if (!ctx.local || g.rig?.isXR) {
      // gesture: hand velocity relative to the head (toward = pull, away = push)
      const head = ctx.local ? g.rig?.head : (ctx.owner.head || ctx.owner.center || ctx.owner.position);
      if (head) {
        _h.subVectors(h.pos, head); _h.y *= 0.5;
        const len = _h.length();
        if (len > 1e-3) {
          const radial = h.vel.dot(_h) / len;
          if (ctx.t > 0.06 && radial < -1.4) return fire(ctx, true);
          if (ctx.t > 0.06 && radial > 1.8 && h.vel.dot(h.aimDir) > 1.2) return fire(ctx, false);
        }
      }
    }
  },
  release(ctx) {
    if (ctx.cancelled) { ctx.state.charge = 0; return; }
    // flat mode: tap = push, long hold (> 0.45 s) = pull; XR uses the hand gesture, release = push
    fire(ctx, ctx.t > 0.45 && ctx.local && !ctx.game.rig?.isXR);
  },
  execute(ctx, pl) {
    const g = ctx.game, wfx = g.worldFX, col = colorOf(this);
    const amp = pl.power >= 2, pull = !!(pl.extra && pl.extra.pull);
    const s = amp ? 1.8 : 1;
    IMP.owner = ctx.owner;
    if (!pull) {
      IMP.dir.copy(pl.dir); IMP.coneCos = Math.cos((amp ? 40 : 32) * Math.PI / 180); IMP.up = 0.22;
      wfx?.impulse?.(pl.origin, 10 * s, 9 * s, IMP);
    } else {
      _v.copy(pl.origin).addScaledVector(pl.dir, 10 * s);
      IMP.dir.copy(pl.dir).negate(); IMP.coneCos = 0.55; IMP.up = 0.12;
      wfx?.impulse?.(_v, 10 * s, 7 * s, IMP);
    }
    // visuals: wind streaks racing out (or in), ring and dust
    const eff = ctx.spells.effects;
    STREAK.color = col; STREAK.speed = pull ? -20 : 24;
    for (let i = 0; i < (amp ? 18 : 12); i++) {
      _d.copy(pl.dir);
      _d.x += (Math.random() - 0.5) * 0.7; _d.y += (Math.random() - 0.5) * 0.45; _d.z += (Math.random() - 0.5) * 0.7;
      _d.normalize();
      if (pull) _p.copy(pl.origin).addScaledVector(_d, 9 + Math.random() * 3);
      else _p.copy(pl.origin).addScaledVector(_d, 0.2 + Math.random() * 0.5);
      STREAK.life = 0.35 + Math.random() * 0.25; STREAK.curl = (Math.random() - 0.5) * 2.2;
      eff?.streak?.(_p, _d, STREAK);
    }
    _p.copy(pl.origin).addScaledVector(pl.dir, pull ? 6 : 1.2);
    g.vfx?.ring?.(_p, pl.dir, { color: 0xe8fff2, radius: pull ? 2.5 : 3.2 * s, life: 0.35, width: 0.25 });
    DUST.dir.copy(pl.dir); if (pull) DUST.dir.negate();
    _p.copy(pl.origin).addScaledVector(pl.dir, 4);
    const ter = g.terrain;
    if (ter && ter.inside(_p.x, _p.z)) { const gy = ter.heightAt(_p.x, _p.z); if (_p.y - gy < 3) { _p.y = gy + 0.3; g.particles?.emit?.('dust', _p, 6, DUST); } }
    g.fire?.extinguish?.(_p, amp ? 3 : 1.6);
    g.audio?.play?.('gust', pl.origin, { volume: 0.9, pitch: pull ? 0.8 : 1 });
  },
};
