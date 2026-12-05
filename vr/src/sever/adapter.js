// Integration adapter: gives any humanoid Combatant an onCut(plane, owner, hit) implementing the §15 policy.
//
//   import { attachSever } from '../sever/adapter.js';
//   attachSever(combatant, () => combatant.avatar, { onLimb, onBody, fallback });
//
// - dead / lethal cut   -> game.sever.cutAvatar along the real plane (the body becomes re-cuttable flesh pieces);
//                          when nothing could be cut (settings.dismember 'off', no avatar) opts.fallback(plane) runs
//                          (e.g. the type's own dissolve).
// - alive               -> the limb whose bounds the blade region crossed is severed (game.sever.severLimb);
//                          opts.onLimb(parts[]) lets the owner react (drop the weapon, disable a hand, limp...).
// WorldFX.cut calls onCut AFTER the damage, so a cut that killed the target arrives with combatant.alive === false.
// Returns a detach() function restoring the previous onCut.
export function attachSever(combatant, avatarGetter, opts = {}) {
  const prev = combatant.onCut;
  combatant.onCut = function onCut(plane, owner, hit) {
    const g = combatant.game || combatant.sys?.game || opts.game;
    const sever = g?.sever;
    const avatar = typeof avatarGetter === 'function' ? avatarGetter() : avatarGetter;
    let result = null;
    if (sever && avatar) {
      const before = avatar.severed ? new Set(avatar.severed) : null;
      result = sever.handleCut(combatant, avatar, plane, owner, hit) || null;
      if (result === 'limb' && opts.onLimb) {
        const lost = before ? [...avatar.severed].filter((p) => !before.has(p)) : [];
        opts.onLimb(lost, plane, owner);
      }
      if (result === 'body') opts.onBody?.(plane, owner);
    }
    if (!result && !combatant.alive) opts.fallback?.(plane, owner);
    if (prev && opts.chain) prev.call(combatant, plane, owner, hit);
    return result;
  };
  return () => { combatant.onCut = prev; };
}
