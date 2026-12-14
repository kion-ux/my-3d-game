// The 編成 (presets) detail pane of the spawn book (design sandbox.md 2.5.2, package SB7). book.js calls presetRows for
// the category 'preset' and puts the rows in place of the entry options. Declarative widget specs (Panel / FlatUI).
//   no card selected   : hint + 「いまの配置を保存」
//   a card selected    : head (name, units), summary, 「読み込む」 (asks 「いまの配置を消して編成を読み込みます」),
//                        「いまの配置を保存」, user presets also 「上書き」「名前を変える」(desktop prompt)「削除」 (asks)
import { S } from '../ui/strings.js';
import { summary, unitCount } from './presets.js';

const T = S.sbx;

export function presetRows(ui, st, sbx, sel) {
  const g = ui.game, store = sbx.presets, rows = [];
  const p = sel && sel.preset ? store.get(sel.preset) : null;
  const save = { type: 'button', id: 'sbxPresetSave', label: T.presetSave, size: 26, h: 64, disabled: store.full,
    action: () => { const v = sbx.savePreset(); if (v) { const m = sbx.ui || (sbx.ui = {}); if (m.sel) m.sel.preset = `user:preset.${v.id}`; } } };
  if (st.presetAsk && (!p || st.presetAsk.id !== p.id)) st.presetAsk = null;
  if (st.presetAsk) {
    const del = st.presetAsk.what === 'delete';
    rows.push({ type: 'label', box: true, text: del ? T.presetDeleteAsk(p.name) : T.presetAsk, size: 28, align: 'center', color: '#ffd27a' });
    rows.push({ type: 'row', gap: 10, items: [
      { type: 'button', id: 'sbxPresetYes', label: S.yes, style: 'danger', size: 30, h: 72, action: () => {
        st.presetAsk = null;
        if (del) { sbx.deletePreset(p.id); return; }
        ui.hideMenu();
        sbx.loadPreset(p.id);
      } },
      { type: 'button', id: 'sbxPresetNo', label: T.no, size: 30, h: 72, action: () => { st.presetAsk = null; } },
    ] });
    return rows;
  }
  if (!p) {
    rows.push({ type: 'label', box: true, text: T.presetHint, size: 24, align: 'center', color: 'rgba(244,236,220,0.6)' });
    rows.push(save);
    return rows;
  }
  const tier = sbx.tier === 'desktop' ? 'desktop' : 'quest';
  rows.push({ type: 'button', id: 'sbxHead', label: p.name, sub: T.presetUnits(unitCount(p, tier)), glyph: sel.glyph, glyphColor: '#c9b8ff', style: 'ghost', align: 'left', h: 92, size: 30 });
  const nameOf = (id) => sbx.registry.get(id)?.name || null;
  const sum = summary(p, nameOf);
  if (p.desc) rows.push({ type: 'label', id: 'sbxDesc', text: p.desc, size: 23, maxLines: 2, color: 'rgba(244,236,220,0.72)' });
  if (sum) rows.push({ type: 'label', id: 'sbxPresetSum', text: sum, size: 22, maxLines: 3, color: 'rgba(244,236,220,0.6)' });
  rows.push({ type: 'button', id: 'sbxPresetLoad', label: T.presetLoad, style: 'accent', size: 30, h: 72, action: () => { st.presetAsk = { id: p.id, what: 'load' }; } });
  if (store.isBuiltin(p.id)) {
    rows.push(save);
    rows.push({ type: 'label', text: T.presetBuiltinNote, size: 21, color: 'rgba(244,236,220,0.5)' });
  } else {
    rows.push({ type: 'row', gap: 10, items: [
      save,
      { type: 'button', id: 'sbxPresetOver', label: T.presetOverwrite, size: 26, h: 64, action: () => sbx.overwritePreset(p.id) },
    ] });
    const canPrompt = !g.rig?.isXR && typeof window !== 'undefined' && typeof window.prompt === 'function' && !g.testMode;
    rows.push({ type: 'row', gap: 10, items: [
      ...(canPrompt ? [{ type: 'button', id: 'sbxPresetRename', label: T.presetRename, size: 24, h: 60, action: () => {
        const v = window.prompt(T.presetRename, p.name);
        if (v) { store.rename(p.id, v); sbx._syncPresetEntries(); }
      } }] : []),
      { type: 'button', id: 'sbxPresetDel', label: T.presetDelete, style: 'danger', size: 24, h: 60, action: () => { st.presetAsk = { id: p.id, what: 'delete' }; } },
    ] });
  }
  return rows;
}
