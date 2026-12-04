// Tiny synchronous event bus. Handlers run in registration order; errors are caught and logged
// so one broken listener cannot stop the frame.
export class Events {
  constructor(game) { this.game = game; this.map = new Map(); }
  on(type, fn) {
    let list = this.map.get(type);
    if (!list) { list = []; this.map.set(type, list); }
    list.push(fn);
    return () => this.off(type, fn);
  }
  off(type, fn) {
    const list = this.map.get(type);
    if (!list) return;
    const i = list.indexOf(fn);
    if (i >= 0) list.splice(i, 1);
  }
  emit(type, payload) {
    const list = this.map.get(type);
    if (!list) return;
    for (let i = 0; i < list.length; i++) {
      try { list[i](payload); } catch (e) { this.game?.reportError?.(`event ${type}`, e); }
    }
  }
}

/*
Event catalogue (payload shapes). Emitters must use exactly these names.
  'spell:cast'      { caster, spellId, side, origin:Vector3, dir:Vector3 }
  'damage'          { target, amount, type, source, point }       after a damage was applied to an actor/player
  'kill'            { target, source }                             an actor or player died
  'piece:break'     { piece, point }                               a static piece got knocked loose / shattered
  'explosion'       { pos, radius }
  'mode:start'      { mode }
  'mode:end'        { mode, result }
  'player:respawn'  { player }
  'ui:toast'        { text, seconds }
  'net:status'      { state, text }
*/
