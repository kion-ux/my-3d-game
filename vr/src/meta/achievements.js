// 実績 — original achievement definitions (Japanese name + description). Pure data: detection lives in Progress.js.
//
// DEF { id, name, desc, cat, xp, hidden?,
//       value?(p) -> number, goal?      threshold achievement: done when value(p) >= goal (re-checked when stats change;
//                                       value/goal also drive the progress bar in the panel)
//       on?: factName, test?(d, p) -> bool   fact achievement: done when a fact `on` arrives and test passes
//                                       (facts come from game events via Progress and from progress.note(name, data)) }
// p = the Progress instance (p.stats, p.triedCount(kind?, cat?), p.masteryCount(minStars), p.records, p.game).
// Hidden achievements show as 「？？？」 until unlocked.

import { CATALOGUE } from '../arsenal/catalogue.js';

const ENEMY_TYPES = ['golem', 'wisp', 'brute', 'archer', 'bomber', 'knight', 'shaman'];
const SPELL_CATS = ['fire', 'frost', 'storm', 'wind', 'earth', 'void', 'rift', 'arcane', 'light', 'water', 'nature'];
const s = (p, k) => p.stats[k] || 0;
const cat = (p, c) => p.stats.cats[c] || 0;
const kt = (p, t) => p.stats.killTypes[t] || 0;

export const ACH_CATEGORIES = [
  { id: 'combat', label: '戦闘' },
  { id: 'destruction', label: '破壊' },
  { id: 'elements', label: '属性' },
  { id: 'discovery', label: '探求' },
  { id: 'modes', label: '戦場' },
  { id: 'online', label: '交流' },
  { id: 'feats', label: '妙技' },
];

export const ACHIEVEMENTS = [
  // ------------------------------------------------------------------------------------------- combat
  { id: 'first_blood', cat: 'combat', name: '初陣', desc: '初めて敵を倒す', xp: 50, value: (p) => s(p, 'kills'), goal: 1 },
  { id: 'kills_100', cat: 'combat', name: '百討ち', desc: '敵を累計100体倒す', xp: 200, value: (p) => s(p, 'kills'), goal: 100 },
  { id: 'kills_1000', cat: 'combat', name: '千討ち', desc: '敵を累計1000体倒す', xp: 800, value: (p) => s(p, 'kills'), goal: 1000 },
  { id: 'elite_10', cat: 'combat', name: '纏いを剥ぐ者', desc: '纏いを持つ精鋭を10体倒す', xp: 250, value: (p) => s(p, 'eliteKills'), goal: 10 },
  { id: 'all_enemies', cat: 'combat', name: '万象の敵', desc: '7種すべての敵を倒す', xp: 300, value: (p) => ENEMY_TYPES.reduce((n, t) => n + (kt(p, t) > 0 ? 1 : 0), 0), goal: ENEMY_TYPES.length },
  { id: 'shaman_5', cat: 'combat', name: '祈りを断つ', desc: '祈祷師を5体倒す', xp: 150, value: (p) => kt(p, 'shaman'), goal: 5 },
  { id: 'knight_10', cat: 'combat', name: '盾の向こう側', desc: '盾騎士を10体倒す', xp: 150, value: (p) => kt(p, 'knight'), goal: 10 },
  { id: 'combo_5', cat: 'combat', name: '連鎖の嵐', desc: '2秒以内に5体の敵を倒す', xp: 200, value: (p) => s(p, 'maxCombo'), goal: 5 },
  { id: 'combo_10', cat: 'combat', name: '殲滅の刻', desc: '2秒以内に10体の敵を倒す', xp: 500, hidden: true, value: (p) => s(p, 'maxCombo'), goal: 10 },
  { id: 'summon_kill', cat: 'combat', name: '石守の友', desc: '召喚した石守が敵を倒す', xp: 100, value: (p) => s(p, 'summonKills'), goal: 1 },
  { id: 'thrown_kill', cat: 'combat', name: '投擲の妙', desc: '念動で投げたもので敵を倒す', xp: 120, value: (p) => s(p, 'thrownKills'), goal: 1 },
  { id: 'golem_toss', cat: 'combat', name: '石兵砲', desc: '投げた石兵で火霊を倒す', xp: 300, hidden: true, on: 'kill',
    test: (d) => d.actorType === 'wisp' && d.killerType === 'golem' && d.thrown },
  { id: 'wet_shock', cat: 'combat', name: '感電注意', desc: '濡れた敵を雷で倒す', xp: 120, on: 'kill', test: (d) => d.type === 'shock' && d.wet },
  { id: 'shatter', cat: 'combat', name: '砕氷', desc: '凍りついた敵を打ち砕く', xp: 120, on: 'kill', test: (d) => d.frozen && (d.type === 'impact' || d.type === 'cut') },
  { id: 'sever_first', cat: 'combat', name: '部位断ち', desc: '敵の手足を斬り落とす', xp: 100, value: (p) => s(p, 'severs'), goal: 1 },
  { id: 'meteor_5', cat: 'combat', name: '天災', desc: '隕星の一撃で5体以上を倒す', xp: 400, hidden: true, on: 'spellBurst', test: (d) => d.spellId === 'meteor' && d.kills >= 5 },

  // ------------------------------------------------------------------------------------------- destruction
  { id: 'pieces_100', cat: 'destruction', name: '解体見習い', desc: '建物の欠片を累計100個壊す', xp: 100, value: (p) => s(p, 'pieces'), goal: 100 },
  { id: 'pieces_1000', cat: 'destruction', name: '瓦礫の山', desc: '建物の欠片を累計1000個壊す', xp: 300, value: (p) => s(p, 'pieces'), goal: 1000 },
  { id: 'pieces_10000', cat: 'destruction', name: '破壊の権化', desc: '建物の欠片を累計10000個壊す', xp: 1000, value: (p) => s(p, 'pieces'), goal: 10000 },
  { id: 'explosions_100', cat: 'destruction', name: '爆心', desc: '爆発を累計100回起こす', xp: 150, value: (p) => s(p, 'explosions'), goal: 100 },
  { id: 'burst_30', cat: 'destruction', name: '大崩落', desc: '1秒の間に欠片を30個以上崩す', xp: 200, value: (p) => s(p, 'maxBurst'), goal: 30 },
  { id: 'tower_cut', cat: 'destruction', name: '一刀両断', desc: '断ちの一振りで欠片を20個以上切り崩す', xp: 300, on: 'cutBurst', test: (d) => d.n >= 20 },
  { id: 'burst_100', cat: 'destruction', name: '村ひとつ分', desc: '1秒の間に欠片を100個以上崩す', xp: 500, hidden: true, value: (p) => s(p, 'maxBurst'), goal: 100 },
  { id: 'grass_2000', cat: 'destruction', name: '野焼き', desc: '草地を累計2000区画焼く', xp: 150, value: (p) => s(p, 'grassBurnt'), goal: 2000 },
  { id: 'inferno', cat: 'destruction', name: '大火', desc: '500区画の草を同時に燃やす', xp: 300, hidden: true, value: (p) => s(p, 'maxBurning'), goal: 500 },
  { id: 'reset_world', cat: 'destruction', name: '更地から', desc: '壊した世界を再生する', xp: 50, value: (p) => s(p, 'resets'), goal: 1 },
  { id: 'boss_parts_5', cat: 'destruction', name: '部位破壊', desc: 'ボスの部位を累計5つ破壊する', xp: 250, value: (p) => s(p, 'bossParts'), goal: 5 },

  // ------------------------------------------------------------------------------------------- elements
  { id: 'fire_100', cat: 'elements', name: '炎の申し子', desc: '火の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'fire'), goal: 100 },
  { id: 'frost_100', cat: 'elements', name: '氷の申し子', desc: '氷の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'frost'), goal: 100 },
  { id: 'storm_100', cat: 'elements', name: '雷の申し子', desc: '雷の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'storm'), goal: 100 },
  { id: 'wind_100', cat: 'elements', name: '風の申し子', desc: '風の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'wind'), goal: 100 },
  { id: 'earth_100', cat: 'elements', name: '地の申し子', desc: '地の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'earth'), goal: 100 },
  { id: 'void_100', cat: 'elements', name: '虚の申し子', desc: '虚の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'void'), goal: 100 },
  { id: 'rift_100', cat: 'elements', name: '断の申し子', desc: '断の魔法を100回唱える', xp: 120, value: (p) => cat(p, 'rift'), goal: 100 },
  { id: 'minor_20', cat: 'elements', name: '四つの小径', desc: '秘・光・水・樹の魔法をそれぞれ20回唱える', xp: 200,
    value: (p) => Math.min(cat(p, 'arcane'), cat(p, 'light'), cat(p, 'water'), cat(p, 'nature')), goal: 20 },
  { id: 'all_elements', cat: 'elements', name: '全属性', desc: '11の属性すべての魔法を唱える', xp: 250, value: (p) => SPELL_CATS.reduce((n, c) => n + (cat(p, c) > 0 ? 1 : 0), 0), goal: SPELL_CATS.length },
  { id: 'casts_5000', cat: 'elements', name: '詠唱五千', desc: '累計5000回唱える・振るう', xp: 600, value: (p) => s(p, 'casts'), goal: 5000 },

  // ------------------------------------------------------------------------------------------- discovery / collection
  { id: 'tried_10', cat: 'discovery', name: '好奇心', desc: '10種の魔法・武具を試す', xp: 80, value: (p) => p.triedCount(), goal: 10 },
  { id: 'tried_50', cat: 'discovery', name: '収集家', desc: '50種の魔法・武具を試す', xp: 250, value: (p) => p.triedCount(), goal: 50 },
  { id: 'tried_all', cat: 'discovery', name: '万象の使い手', desc: `${CATALOGUE.length}種すべてを使った`, xp: 1500, value: (p) => p.triedCount(), goal: CATALOGUE.length },
  { id: 'all_spells', cat: 'discovery', name: '魔導書の主', desc: '全ての魔法を使った', xp: 600, value: (p) => p.triedCount('spell'), goal: (p) => p.catalogueCount('spell') },
  { id: 'all_weapons', cat: 'discovery', name: '武器庫の主', desc: '全ての武器を使った', xp: 500, value: (p) => p.triedCount('weapon'), goal: (p) => p.catalogueCount('weapon') },
  { id: 'all_blades', cat: 'discovery', name: '剣の目利き', desc: '全ての剣を使った', xp: 200, value: (p) => p.triedCount('weapon', 'blade'), goal: (p) => p.catalogueCount('weapon', 'blade') },
  { id: 'tools_25', cat: 'discovery', name: '道具箱', desc: '道具25種を試した', xp: 300, value: (p) => p.triedCount('tool'), goal: 25 },
  { id: 'all_items', cat: 'discovery', name: '雑嚢の底まで', desc: '全てのアイテムを使った', xp: 300, value: (p) => p.triedCount('item'), goal: (p) => p.catalogueCount('item') },
  { id: 'legend_5', cat: 'discovery', name: '伝説に触れる', desc: '伝説級の品を5種使う', xp: 200, value: (p) => p.triedRarity(5), goal: 5 },
  { id: 'mastery_5star', cat: 'discovery', name: '極めし一芸', desc: 'いずれかの熟練度を★5にする', xp: 400, value: (p) => p.masteryCount(5), goal: 1 },
  { id: 'mastery_3x10', cat: 'discovery', name: '多芸', desc: '10種の熟練度を★3以上にする', xp: 400, value: (p) => p.masteryCount(3), goal: 10 },
  { id: 'play_1h', cat: 'discovery', name: '没頭', desc: '累計1時間遊ぶ', xp: 150, value: (p) => s(p, 'playTime') / 60, goal: 60 },
  { id: 'play_10h', cat: 'discovery', name: '魔導に生きる', desc: '累計10時間遊ぶ', xp: 800, value: (p) => s(p, 'playTime') / 60, goal: 600 },
  { id: 'walk_10k', cat: 'discovery', name: '旅人', desc: '累計10km歩く', xp: 200, value: (p) => s(p, 'distance') / 1000, goal: 10 },
  { id: 'tutorial', cat: 'discovery', name: '修練完了', desc: '修練場を最後までやり遂げる', xp: 100, on: 'tutorialDone' },

  // ------------------------------------------------------------------------------------------- modes
  { id: 'wave_first', cat: 'modes', name: '防衛成功', desc: '防衛戦で初めてウェーブを突破する', xp: 80, value: (p) => s(p, 'waveClears'), goal: 1 },
  { id: 'wave_10', cat: 'modes', name: '堅守', desc: '1回の防衛戦で10ウェーブを突破する', xp: 400, on: 'waveClear', test: (d) => (d.wave | 0) >= 10 },
  { id: 'no_hit_wave', cat: 'modes', name: '無傷の守り', desc: '一度も傷を負わずにウェーブを突破する', xp: 250, on: 'waveClear', test: (d) => d.untouched },
  { id: 'pve_win', cat: 'modes', name: '守護者', desc: '防衛戦で勝利する', xp: 300, value: (p) => s(p, 'pveWins'), goal: 1 },
  { id: 'pve_extreme', cat: 'modes', name: '極みの守護者', desc: '難易度「極」の防衛戦で勝利する', xp: 1000, on: 'modeEnd', test: (d) => d.modeId === 'pve' && d.outcome === 'victory' && d.difficulty === 'extreme' },
  { id: 'boss_colossus', cat: 'modes', name: '巨像討伐', desc: '巨像ガルムを倒す', xp: 500, on: 'bossDown', test: (d) => d.type === 'colossus' },
  { id: 'boss_serpent', cat: 'modes', name: '天蛇討伐', desc: '天蛇ヴァルナを倒す', xp: 500, on: 'bossDown', test: (d) => d.type === 'serpent' },
  { id: 'duel_first', cat: 'modes', name: '初勝利', desc: '決闘で勝利する', xp: 150, value: (p) => s(p, 'duelWins'), goal: 1 },
  { id: 'duel_ladder', cat: 'modes', name: '好敵手の頂', desc: '8人の好敵手すべてに勝利する', xp: 1200, value: (p) => p.recordValue('duel:ladder'), goal: 8 },
  { id: 'duel_streak_5', cat: 'modes', name: '連勝街道', desc: '決闘で5連勝する', xp: 400, value: (p) => p.recordValue('duel:streak'), goal: 5 },
  { id: 'duel_close', cat: 'modes', name: '紙一重', desc: '体力1割以下で決闘に勝つ', xp: 250, hidden: true, on: 'duelWin', test: (d) => d.hpFrac > 0 && d.hpFrac <= 0.1 },
  { id: 'duel_tools', cat: 'modes', name: '職人の決闘', desc: '道具だけを使って決闘に勝つ', xp: 500, hidden: true, on: 'duelWin', test: (d) => d.onlyTools },
  { id: 'challenge_gold', cat: 'modes', name: '金の誉れ', desc: '試練で金メダル以上を取る', xp: 300, on: 'challenge', test: (d) => d.medal === 'gold' || d.medal === 'platinum' || d.medal === '金' || d.medal === '極' },

  // ------------------------------------------------------------------------------------------- online
  { id: 'online_first', cat: 'online', name: '繋がる世界', desc: 'オンライン対戦に参加する', xp: 100, value: (p) => s(p, 'onlineMatches'), goal: 1 },
  { id: 'online_win', cat: 'online', name: '異界の覇者', desc: 'オンライン対戦で1位になる', xp: 400, value: (p) => s(p, 'onlineWins'), goal: 1 },
  { id: 'online_kills_50', cat: 'online', name: '遠き好敵手', desc: 'オンライン対戦で累計50回倒す', xp: 400, value: (p) => s(p, 'onlineKills'), goal: 50 },

  // ------------------------------------------------------------------------------------------- feats (silly physics)
  { id: 'parry_first', cat: 'feats', name: '跳ね返し', desc: '結界で飛来物を弾き返す', xp: 80, value: (p) => s(p, 'parries'), goal: 1 },
  { id: 'parry_50', cat: 'feats', name: '鉄壁の返し', desc: '結界で累計50回弾き返す', xp: 300, value: (p) => s(p, 'parries'), goal: 50 },
  { id: 'parry_boulder', cat: 'feats', name: '岩をも返す', desc: '投げつけられた大岩を結界で弾き返す', xp: 300, hidden: true, on: 'parry', test: (d) => d.projectileType === 'boulder' },
  { id: 'ice_walk', cat: 'feats', name: '氷の橋', desc: '凍らせた水面を10m渡る', xp: 200, value: (p) => s(p, 'iceWalk'), goal: 10 },
  { id: 'air_jump', cat: 'feats', name: '空を踏む', desc: '空中でもう一度跳ぶ', xp: 50, value: (p) => s(p, 'airJumps'), goal: 1 },
  { id: 'sky_high', cat: 'feats', name: '天高く', desc: '地上30m以上の高さに到達する', xp: 200, hidden: true, value: (p) => s(p, 'maxHeight'), goal: 30 },
  { id: 'hard_landing', cat: 'feats', name: '受け身上手', desc: '秒速20m以上で着地して生き延びる', xp: 150, hidden: true, on: 'land', test: (d) => d.speed >= 20 && d.alive },
  { id: 'self_hit', cat: 'feats', name: '自業自得', desc: '自分の魔法で倒れる', xp: 50, hidden: true, on: 'death', test: (d) => d.self },
];

export const ACH_BY_ID = new Map(ACHIEVEMENTS.map((a) => [a.id, a]));
export { ENEMY_TYPES, SPELL_CATS };
