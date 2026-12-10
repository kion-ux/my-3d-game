// Player-facing Japanese strings shared by the UI (and available to other systems).
// Also holds UI-side fallbacks for data that other systems own (spell list, categories) so the
// menus stay useful while those systems are still stubs.

export const S = {
  gameTitle: 'MAGIA FRACTA',
  gameSubtitle: 'マギア・フラクタ',
  tagline: '世界を砕く物理魔法',
  // main menu
  sandbox: 'サンドボックス', sandboxSub: '全ての魔法と道具で、世界を自由に壊す',
  pve: '迎撃戦（PvE）', pveSub: '押し寄せる軍勢と巨像から村を守れ',
  duel: '決闘（vs AI）', duelSub: '魔導士との三本勝負',
  online: 'オンライン対戦', onlineSub: 'ルームコードで友達と 2〜4 人対戦',
  settings: '設定', howto: '遊び方', arsenal: '魔導書・武具庫',
  tutorial: '修練場', challenge: '試練', records: '記録・実績',
  tutorialSub: 'はじめての方はこちら', tutorialSubDone: '基本のおさらい', challengeSub: '勲章を集める挑戦', skipStep: 'この修練をスキップ',
  back: '戻る', close: '閉じる',
  // pause
  pause: '一時停止', resume: '再開', toTitle: 'モード選択に戻る', sandboxTools: 'サンドボックス道具',
  // settings
  turn: '回転', turnSnap: 'スナップ', turnSmooth: 'スムーズ', snapAngle: 'スナップ角',
  vignette: '視野制限（ビネット）', dominant: '利き手', seated: '座ってプレイ', right: '右', left: '左', volume: '音量',
  quality: '画質', qualityNote: '再読み込みで反映されます', reloadNow: '今すぐ再読み込み', qualityNow: '現在',
  on: 'ON', off: 'OFF',
  tabPlay: '操作・表現', tabAV: '音・画質', tabData: 'データ',
  musicVolume: 'BGM音量', dismember: '切断表現', dismemberFull: '写実', dismemberMagic: '魔法（光の断面）', dismemberOff: 'なし',
  dismemberNote: '「なし」では体は切れずに光となって消えます。',
  wipe: '記録を消去', wipeConfirm: '本当に消去する？（もう一度押す）', wipeNote: '位階・熟練度・実績・記録がすべて消えます。', wiped: '記録を消去しました', cancel: 'やめる',
  noSave: '記録はまだありません。',
  tabAch: '実績', tabMastery: '熟練度', tabRecords: '記録', noMastery: 'まだ何も使っていません。', noRecords: '記録はまだありません。', tried: '使用済み',
  // lobby
  lobby: 'オンライン対戦', createRoom: 'ルームを作る', joinRoom: 'ルームに参加', roomCode: 'ルームコード',
  join: '参加', clear: '消去', start: '開始', leave: '退出', players: '参加者', state: '状態',
  enterCode: 'コードを入力', waitingHost: 'ホストの開始を待っています…', you: 'あなた',
  netStates: { offline: 'オフライン', hosting: 'ホスト中', joining: '接続中…', connected: '接続済み' },
  // sandbox tools
  tabSpawnEnemy: '召喚', tabSpawnBuild: '建造物', tabWorld: '世界',
  infiniteMana: '無限マナ', invulnerable: '無敵', gravity: '重力', timeScale: '時間', fireSpread: '延焼', sky: '空',
  resetWorld: '世界をリセット', spawnHint: '視線の先 約8m に出現します',
  // how to play
  tabVR: 'VR 操作', tabPC: 'PC 操作', tabSpells: '魔法',
  // result
  retry: 'もう一度', ok: 'OK',
  // arsenal
  arsenalTitle: '魔導書・武具庫', count: '収録数', all: 'すべて', allMore: 'すべて…',
  equipRight: '右手に装備', equipLeft: '左手に装備', addFavorite: 'お気に入り登録',
  favSlots: 'お気に入り枠', cost: '消費', cooldown: '再使用', seconds: '秒', ultimate: '奥義',
  selectCard: 'カードを選ぶと詳細が表示されます', page: 'ページ', noEntries: '該当なし',
  alreadyFav: 'すでに登録済みです', favAdded: 'お気に入りに登録しました', equipped: 'を装備',
  // hud
  hp: '体力', mana: '魔力', ult: '奥義', leftHand: '左手', rightHand: '右手', none: '―',
  charge: '充填',
  status: { burn: '燃', frozen: '凍', wet: '濡', shock: '痺' },
  statusLong: { burn: '炎上', frozen: '凍結', wet: '濡れ', shock: '感電' },
  keyHints: 'WASD 移動 ・ 左/右クリック 詠唱 ・ E/Q 念動 ・ F/G 魔法環 ・ 1-8 装備 ・ B 武具庫 ・ Tab メニュー',
};

/** Kinds of arsenal entries (tab order) with Japanese labels. */
export const KINDS = [
  { id: 'spell', label: '魔法' },
  { id: 'weapon', label: '武器' },
  { id: 'item', label: 'アイテム' },
  { id: 'tool', label: '道具' },
];

/** Japanese category labels (CONTRACTS 10.1). Unknown categories fall back to their id. */
export const CATEGORY_LABELS = {
  fire: '炎', frost: '氷', storm: '雷', wind: '風', earth: '地', void: '虚', light: '光', rift: '断', water: '水',
  nature: '森', arcane: '秘',
  blade: '剣', blunt: '鈍器', polearm: '長柄', bow: '弓', wand: '杖', throwing: '投擲', shield: '盾', gun: '魔銃',
  potion: '薬', bomb: '爆弾', scroll: '巻物', rune: '符', charm: '護符',
  build: '建築', move: '移動', terrain: '地形', utility: '便利',
};

/** Canonical category order per kind (used to sort the filter chips). */
export const CATEGORY_ORDER = [
  'fire', 'frost', 'storm', 'wind', 'earth', 'void', 'light', 'rift', 'water', 'nature', 'arcane',
  'blade', 'blunt', 'polearm', 'bow', 'wand', 'throwing', 'shield', 'gun',
  'potion', 'bomb', 'scroll', 'rune', 'charm',
  'build', 'move', 'terrain', 'utility',
];

/** Rarity tint colours (1..5) and labels. */
export const RARITY = [
  null,
  { color: '#b9b4aa', label: '一般' },
  { color: '#7fd38a', label: '良品' },
  { color: '#6fb6ff', label: '希少' },
  { color: '#c58cff', label: '秘宝' },
  { color: '#ffc95a', label: '伝説' },
];

/**
 * Fallback spell list (docs/DESIGN.md table) used while game.spells has no registry yet.
 * Same shape as registry defs.
 */
export const FALLBACK_SPELLS = [
  { id: 'fireball', kind: 'spell', category: 'fire', name: '火球', glyph: '火', color: '#ff7a2a', cost: 12, cooldown: 0.4, rarity: 1, description: '握って溜め、投げて爆発。草や木に燃え広がる。' },
  { id: 'lightning', kind: 'spell', category: 'storm', name: '雷撃', glyph: '雷', color: '#c9b8ff', cost: 15, cooldown: 0.5, rarity: 2, description: '瞬時に雷を放つ。濡れた敵や水を伝って連鎖する。' },
  { id: 'frost', kind: 'spell', category: 'frost', name: '氷霜', glyph: '氷', color: '#8fe3ff', cost: 10, cooldown: 0.2, rarity: 1, description: '長押しで凍てつく吹雪、短押しで氷の礫。水面を凍らせる。' },
  { id: 'gust', kind: 'spell', category: 'wind', name: '突風', glyph: '風', color: '#d8f5e6', cost: 10, cooldown: 0.5, rarity: 1, description: '掌で押し出す突風。瓦礫を吹き飛ばし、炎をあおり、弾を逸らす。' },
  { id: 'rift', kind: 'spell', category: 'rift', name: '断弧', glyph: '断', color: '#ff3b4e', cost: 25, cooldown: 0.7, rarity: 3, description: '二本指で空中に線をなぞり（トリガー）、グリップで解き放つ。なぞった線の向こうにあるものが、見たとおりに断ち切られる。素早く振れば三日月の刃を飛ばす。' },
  { id: 'earth', kind: 'spell', category: 'earth', name: '隆起', glyph: '岩', color: '#d0a060', cost: 15, cooldown: 0.8, rarity: 2, description: '地面から石柱を突き上げる。横に引くと石壁になる。' },
  { id: 'gravity', kind: 'spell', category: 'void', name: '重力核', glyph: '重', color: '#8a6bff', cost: 30, cooldown: 3, rarity: 3, description: '虚空の核を投げる。周囲を引き寄せ、最後に炸裂する。' },
  { id: 'ward', kind: 'spell', category: 'arcane', name: '結界', glyph: '盾', color: '#ffe9a8', cost: 4, cooldown: 0.3, rarity: 2, description: '六角の障壁で防ぐ。構えた直後に受けると弾を反射する。' },
  { id: 'meteor', kind: 'spell', category: 'fire', name: '隕星', glyph: '星', color: '#ffb347', cost: 0, cooldown: 10, ult: true, rarity: 5, description: '奥義。指した地点に隕石を落とし、大地を焼き払う。' },
  { id: 'summon', kind: 'spell', category: 'earth', name: '召喚：石守', glyph: '召', color: '#9ad07a', cost: 45, cooldown: 8, rarity: 4, description: '石の守護者を呼び出して共に戦う（最大2体）。' },
];

/** Controls tables for 遊び方. */
export const CONTROLS_VR = [
  ['左スティック', '移動（押し込みでダッシュ）'],
  ['右スティック 左右', 'スナップ回転（設定でスムーズ）'],
  ['B ボタン', 'ジャンプ'],
  ['トリガー', 'その手の魔法・武器を使う'],
  ['グリップ', '念動：瓦礫や敵をつかんで投げる'],
  ['A / X 長押し', '魔法環：手を動かして選び、離して装備'],
  ['Y ボタン', 'ポーズ・メニュー'],
  ['両手を合わせて両トリガー', '引き離すと融合魔法'],
  ['メニューを指してトリガー', '決定'],
];
export const CONTROLS_PC = [
  ['W A S D', '移動（Shift でダッシュ）'],
  ['マウス', '視点'],
  ['Space', 'ジャンプ'],
  ['左クリック / 右クリック', '右手 / 左手 で詠唱'],
  ['E / Q', '右手 / 左手 で念動'],
  ['1〜8（Shift で左手）', 'お気に入りを装備'],
  ['F / G 長押し', '魔法環（右手 / 左手）'],
  ['ホイール', '右手の魔法を切り替え'],
  ['B', '魔導書・武具庫'],
  ['Tab / M', 'メニュー'],
];

/** Sandbox spawn tables. */
export const SPAWN_ENEMIES = [
  { id: 'golem', label: '石兵', glyph: '兵' },
  { id: 'wisp', label: '火霊', glyph: '霊' },
  { id: 'brute', label: '岩投げ', glyph: '投' },
  { id: 'archer', label: '石弓兵', glyph: '弓' },
  { id: 'bomber', label: '爆ぜ蟲', glyph: '蟲' },
  { id: 'knight', label: '盾騎士', glyph: '騎' },
  { id: 'shaman', label: '祈祷師', glyph: '祈' },
  { id: 'serpent', label: '天蛇', glyph: '蛇' },
  { id: 'colossus', label: '巨像', glyph: '巨' },
  { id: 'rival', label: '魔導士', glyph: '魔' },
  { id: 'dummy', label: '木人', glyph: '木' },
];
export const SPAWN_STRUCTURES = [
  { id: 'house', label: '家', glyph: '家' },
  { id: 'tower', label: '塔', glyph: '塔' },
  { id: 'wall', label: '城壁', glyph: '壁' },
  { id: 'ruins', label: '遺跡', glyph: '跡' },
  { id: 'windmill', label: '風車', glyph: '車' },
  { id: 'tree', label: '木', glyph: '樹' },
  { id: 'pine', label: '松', glyph: '松' },
  { id: 'crates', label: '木箱', glyph: '箱' },
  { id: 'boulder', label: '岩', glyph: '岩' },
];
export const SKY_MOODS = [
  { id: 'day', label: '昼' }, { id: 'dusk', label: '夕暮れ' }, { id: 'storm', label: '嵐' },
  { id: 'ember', label: '残照' }, { id: 'crimson', label: '紅' }, { id: 'night', label: '夜' },
];

/** Room-code alphabet: A-Z 0-9 without the ambiguous I O 0 1. */
export const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

export const MODE_NAMES = {
  title: 'タイトル', sandbox: 'サンドボックス', pve: '迎撃戦', duel: '決闘', online: 'オンライン対戦',
  tutorial: '修練場', challenge: '試練', ch_wrecker: '試練「壊し屋」', ch_targets: '試練「的当て」', ch_endless: '試練「無限迎撃」', ch_boss: '試練「討伐」', ch_forbidden: '試練「禁術縛り」',
};
