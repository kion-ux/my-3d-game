// Duel ladder: the 8 rival mages of 決闘 (DESIGN "Duel ranks"). Pure data (no imports): read by src/modes/Modes.js
// (ladderFromModule picks up RIVALS) and by src/actors/Rival.js (spawn opts.rivalId -> entry).
//
// entry: { id, name (ja), title (ja), color (css), difficulty 0..1, loadout [spell ids, verified at spawn],
//          personality { aggression, defence, mobility, trickery } (0..1 weights for the behaviour tree),
//          preset (index into game.avatars.presets, mapped by ladder position), colors { primary, secondary, accent },
//          taunts { start, hit, hurt, low, win, lose } (ja, shown as floatText above the mage) }
// ids r1..r8 and the names match the fallback ladder in src/modes/waves.js so saved ladder records stay valid.

export const RIVALS = [
  {
    id: 'r1', name: 'ルカ', title: '灯火の見習い', color: '#ffb35a', difficulty: 0.1,
    loadout: ['fireball', 'ward', 'gust'],
    personality: { aggression: 0.55, defence: 0.3, mobility: 0.3, trickery: 0.05 },
    colors: { primary: '#7a3a1c', secondary: '#e8c48a', accent: '#ffb35a' },
    taunts: {
      start: ['よ、よろしくお願いします！', '師匠に習った火、見せます！'],
      hit: ['当たった…！', 'やった！'], hurt: ['あつっ…', 'うわっ！'], low: ['ま、まだです…！'],
      win: ['か、勝てた…？'], lose: ['参りました…'],
    },
  },
  {
    id: 'r2', name: 'セツ', title: '霜織り', color: '#8fe3ff', difficulty: 0.22,
    loadout: ['frost', 'lightning', 'ward', 'gust'],
    personality: { aggression: 0.45, defence: 0.45, mobility: 0.35, trickery: 0.2 },
    colors: { primary: '#2a4a6a', secondary: '#dff6ff', accent: '#8fe3ff' },
    taunts: {
      start: ['凍える覚悟はいい？', '静かに終わらせるわ。'],
      hit: ['凍りなさい。', 'ほら、冷たいでしょう。'], hurt: ['…っ。', '乱暴ね。'], low: ['まだ溶けないわ。'],
      win: ['霜は全てを覆う。'], lose: ['…春が来たのね。'],
    },
  },
  {
    id: 'r3', name: 'ハヤテ', title: '風渡り', color: '#d8f5e6', difficulty: 0.35,
    loadout: ['gust', 'lightning', 'fireball', 'ward'],
    personality: { aggression: 0.5, defence: 0.35, mobility: 0.9, trickery: 0.35 },
    colors: { primary: '#2f5a46', secondary: '#f2fff8', accent: '#9fe8c4' },
    taunts: {
      start: ['追いつけるかな？', '風は待ってくれないぜ。'],
      hit: ['遅い遅い！', 'こっちだ！'], hurt: ['おっと！', 'ちっ！'], low: ['まだ風は止んでない！'],
      win: ['風の勝ちだ。'], lose: ['向かい風だったか…'],
    },
  },
  {
    id: 'r4', name: 'ゴウ', title: '岩守', color: '#d0a060', difficulty: 0.48,
    loadout: ['earth', 'gravity', 'ward', 'summon', 'fireball'],
    personality: { aggression: 0.35, defence: 0.85, mobility: 0.2, trickery: 0.55 },
    colors: { primary: '#5a4228', secondary: '#c8b08a', accent: '#d0a060' },
    taunts: {
      start: ['この岩を越えてみよ。', '山は動かぬ。'],
      hit: ['重いだろう。', '大地の一撃だ。'], hurt: ['ぬう…', '効かぬ！'], low: ['山は崩れぬ…！'],
      win: ['石の如く、揺るがず。'], lose: ['見事…岩をも穿つか。'],
    },
  },
  {
    id: 'r5', name: 'シデン', title: '雷走り', color: '#c9b8ff', difficulty: 0.6,
    loadout: ['lightning', 'frost', 'rift', 'ward', 'gust'],
    personality: { aggression: 0.8, defence: 0.4, mobility: 0.7, trickery: 0.3 },
    colors: { primary: '#2c2450', secondary: '#e6defd', accent: '#c9b8ff' },
    taunts: {
      start: ['一瞬で終わらせる！', '雷より速く動けるか？'],
      hit: ['痺れたか！', '閃け！'], hurt: ['くっ！', 'やるな！'], low: ['まだ光は消えない！'],
      win: ['稲妻は二度落ちる。'], lose: ['光が…尽きた…'],
    },
  },
  {
    id: 'r6', name: 'ヨミ', title: '虚ろ目', color: '#8a6bff', difficulty: 0.72,
    loadout: ['gravity', 'fireball', 'rift', 'earth', 'ward'],
    personality: { aggression: 0.55, defence: 0.5, mobility: 0.45, trickery: 0.95 },
    colors: { primary: '#1c1430', secondary: '#6a5a8a', accent: '#8a6bff' },
    taunts: {
      start: ['虚ろに沈め…', 'あなたの重さ、量らせて。'],
      hit: ['落ちていく…', 'ふふ、捕まえた。'], hurt: ['…痛い。', 'あら。'], low: ['虚無はまだ口を開けている…'],
      win: ['全ては虚へ還る。'], lose: ['…見えなかった。'],
    },
  },
  {
    id: 'r7', name: 'アカネ', title: '断弧の剣士', color: '#ff3b4e', difficulty: 0.86,
    loadout: ['rift', 'ward', 'gust', 'lightning', 'frost'],
    personality: { aggression: 0.95, defence: 0.55, mobility: 0.75, trickery: 0.25 },
    colors: { primary: '#4a0c14', secondary: '#f0e0d8', accent: '#ff3b4e' },
    taunts: {
      start: ['断弧の刃、受けてみよ。', '斬る。それだけ。'],
      hit: ['斬った。', '浅い！'], hurt: ['…っ！', 'いい太刀筋だ。'], low: ['刃はまだ折れていない！'],
      win: ['未熟。'], lose: ['…見事な一閃だった。'],
    },
  },
  {
    id: 'r8', name: 'オルド', title: '大魔導', color: '#ffe9a8', difficulty: 1,
    loadout: ['fireball', 'lightning', 'frost', 'gust', 'rift', 'earth', 'gravity', 'ward', 'summon', 'meteor'],
    personality: { aggression: 0.7, defence: 0.75, mobility: 0.55, trickery: 0.7 },
    colors: { primary: '#3a3020', secondary: '#fff4d6', accent: '#ffe9a8' },
    taunts: {
      start: ['よくぞここまで来た。', '全ての術を見せてやろう。'],
      hit: ['まだまだ。', '術とはこう使う。'], hurt: ['ほう。', '悪くない。'], low: ['面白い…本気を出そう。'],
      win: ['精進せよ。'], lose: ['…新たな大魔導の誕生か。'],
    },
  },
];

/** Default entry for spawns without a rivalId (scaled by opts.difficulty). */
export const GENERIC_RIVAL = {
  id: 'generic', name: '魔導士', title: '', color: '#ff7a5a', difficulty: 0.5,
  loadout: ['fireball', 'lightning', 'frost', 'ward', 'rift', 'gust'],
  personality: { aggression: 0.6, defence: 0.5, mobility: 0.5, trickery: 0.4 },
  colors: { primary: '#3a2a3a', secondary: '#e8dcd0', accent: '#ff7a5a' },
  taunts: { start: ['いざ！'], hit: ['どうだ！'], hurt: ['くっ…'], low: ['まだだ！'], win: ['勝負あり。'], lose: ['無念…'] },
};

/** Ladder entry by id (or ladder index); null when unknown. */
export function rivalById(id) {
  if (id === undefined || id === null) return null;
  const e = RIVALS.find((r) => r.id === String(id));
  if (e) return e;
  const n = Number(id);
  return Number.isInteger(n) && RIVALS[n] ? RIVALS[n] : null;
}

export default RIVALS;
