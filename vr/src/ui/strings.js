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
  // gore level (settings.gore, src/gore/levels.js)
  gore: '流血・切断表現', goreOff: 'なし', goreMagic: '魔法（光）', goreStandard: '標準', goreMax: '最大',
  goreNoteOff: '体は切れず、光になって消えます。血は出ません。',
  goreNoteMagic: '切り口は光る断面になります。血や内臓は表示されません。',
  goreNoteStandard: '骨や内臓の断面、血しぶき、傷が表示されます。',
  goreNoteMax: '内臓がこぼれ、血だまりが大きく広がります。苦手な方はご注意ください。',
  goreConfirmMax: '「最大」にすると、内臓や大量の血が表示されます。よろしいですか？', yes: 'はい', goreCancel: 'やめる',
  goreOnlineNote: 'この設定は自分の画面だけに反映されます（対戦相手の表示は変わりません）。',
  goreClear: '血と肉片を消す',
  goreFirstRun: 'このゲームには流血・人体切断の表現があります。設定の「流血・切断表現」でいつでも変更できます。',
  goreDecide: '決定',
  cutKesa: '袈裟斬り', cutGyakuKesa: '逆袈裟', cutYoko: '胴斬り', cutKiriage: '斬り上げ', cutKaratake: '唐竹割り', cutKubi: '首落とし',
  cutKote: '小手落とし', cutUde: '腕落とし', cutAshi: '脚落とし', cutTsuki: '突き', cutOther: '斬撃',
  cutReadout: '{label} — {list}を両断',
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
  pageRange: (a, b, n) => `${n}件中 ${a}〜${b}`,
  alreadyFav: 'すでに登録済みです', favAdded: 'お気に入りに登録しました', equipped: 'を装備',
  // hud
  hp: '体力', mana: '魔力', ult: '奥義', leftHand: '左手', rightHand: '右手', none: '―',
  charge: '充填',
  status: { burn: '燃', frozen: '凍', wet: '濡', shock: '痺' },
  statusLong: { burn: '炎上', frozen: '凍結', wet: '濡れ', shock: '感電' },
  keyHints: 'WASD 移動 ・ 左/右クリック 詠唱 ・ E/Q 念動 ・ F/G 魔法環 ・ 1-8 装備 ・ B 武具庫 ・ Tab メニュー',
  // sandbox system (src/sandbox/*): spawn categories, placer, refusals (the spawn book adds its own keys here)
  sbx: {
    cats: {
      enemy: ['敵', '敵'], fighter: ['戦士', '戦'], object: ['物', '物'], weapon: ['武器', '武'], target: ['的', '的'], preset: ['編成', '編'],
    },
    subs: {
      enemy: { grunt: '兵', spirit: '霊獣', boss: 'ボス' },
      fighter: { kit: '兵種', named: '名のある魔導士', custom: '自由編成' },
      object: { structure: '建造物', nature: '自然物', prop: '小物', toy: '遊具', explosive: '爆発物' },
      weapon: { blade: '刀剣', blunt: '鈍器', polearm: '長柄', bow: '弓', wand: '杖', throwing: '投擲', shield: '盾', gun: '銃', item: '道具', tool: '工具', spell: '魔法' },
      target: { tame: '試し斬り', shoot: '射的', dummy: '木人' },
      preset: { builtin: '用意された編成', user: '自分の編成' },
    },
    teams: { enemy: '敵', player: '味方', red: '紅組', blue: '蒼組', dummy: '的' },
    aiOn: 'AI作動', aiOff: 'AI停止',
    pedestal: '台座', genericRival: '魔導士',
    // SB5 / SB6 (pick-ups, fighters)
    pickPrompt: 'V：右手に持つ ／ Shift+V：左手に持つ', pickedUp: (hand, name) => `${hand}に「${name}」`,
    aiUnsupported: 'AI未対応', fighterWeapon: (r, l) => `右手：${r || 'なし'} ／ 左手：${l || 'なし'}`,
    styles: { rush: '突撃', guard: '守り', skirmish: '遊撃', caster: '術師' },
    refused: (why) => `これ以上は置けません（${why}）`,
    capActors: (n) => `敵は同時に${n}体まで`, capFighters: (n) => `人間の戦士は${n}人まで`, capBosses: (n) => `ボスは同時に${n}体まで`,
    capThings: (n) => `置いた物は${n}個まで`, capPieces: '破片の空きがありません', capPickups: (n) => `台座は${n}個まで`,
    capTargets: (n) => `的は${n}個まで`, capWorld: '敵の数が多すぎます',
    badPlace: 'ここには置けません', badWater: '水の上には置けません', badSlope: '地面が傾きすぎています', badPlayer: '自分と重なっています',
    placedPart: (n, k) => `${n}体のうち${k}体を置きました`,
    undone: (label) => `取り消しました：${label}`, nothingToUndo: '取り消せるものがありません',
    removed: (label) => `消しました：${label}`, removedWorld: '村の建物を消しました（リセットで戻せます）', nothingPointed: '消せるものを指していません',
    cleared: (what, n) => `${what}を${n}個消しました`, clearedActors: (n) => `敵を${n}体消しました`, clearedAllies: (n) => `味方を${n}体消しました`,
    clearWhat: { enemies: '敵', allies: '味方', actors: '人や獣', objects: '置いた物', debris: '破片', pickups: '台座', all: 'すべて' },
    armed: (label) => `${label} を置く`, cancelled: '配置をやめました', removeArmed: '指して消す',
    hintVR: '引き金：置く ／ 押したまま動かす：向き ／ 握る：やめる',
    hintPC: '左クリック：置く ／ ドラッグ：向き ／ R：回す ／ ホイール：数 ／ C：やめる',
    hintRemoveVR: '引き金：指した物を消す ／ 握る：やめる', hintRemovePC: '左クリック：指した物を消す ／ C：やめる',
    battleStart: 'はじめ！', frozenAll: 'AIを止めました', resumedAll: 'AIを動かしました', spectateOn: '観戦中：敵に狙われません', spectateOff: '観戦をやめました',
    offline: 'サンドボックス道具はオンラインでは使えません',
    // spawn book / clear / world / reset screens (src/sandbox/book.js)
    book: '召喚書', bookSub: '敵・戦士・物・武器を選んで置く', all: 'すべて', unavailable: 'サンドボックス道具は準備中です',
    count: '数', team: '陣営', ai: 'AI', aiMove: '動く', aiStop: '止める', hp: '体力', level: '強さ', elite: '精鋭', formation: '隊形',
    eliteNames: { none: 'なし', burning: '炎', freezing: '氷', shocking: '雷', armored: '鎧', splitting: '分裂' },
    formations: { cluster: 'かたまり', line: '横一列', ring: '輪' },
    armPlace: '指して置く', placeFront: '目の前に置く', again: 'もう一度', pedestal2: '台座を置く', rack: '武器棚を置く',
    start: '開戦', stopAi: 'AI停止', resumeAi: 'AI再開', spectate: '観戦', hold: '開戦まで待機', on: '入', off: '切', auto: '自動',
    undo: 'ひとつ戻す', removePointed: '指して消す', clearMenu: '消去…', resetLink: 'リセット…',
    counter: (n, m) => `体数 ${n} / ${m}`, piecesFree: (n) => `破片の空き ${n.toLocaleString('ja-JP')}`,
    alive: (n) => `×${n}`, pickCard: 'カードを選ぶと、数や陣営を決めて置けます', noEntriesCat: 'ここに置けるものはまだありません',
    placedFront: (label) => `${label} を置きました`, nothingAgain: 'まだ何も置いていません',
    clearTitle: '消去', clearAsk: '置いたものをすべて消しますか？', no: 'いいえ',
    clearBtns: { enemies: '敵を消す', allies: '味方を消す', objects: '置いた物を消す', pickups: '台座と的を消す', debris: '破片を片づける', all: 'すべて消す' },
    world: '世界', worldTitle: '世界の設定', map: '場所', mapNote: '場所を変えるとサンドボックスを始め直します', mapNow: (n) => `いまの場所：${n}`,
    holdNote: '開戦まで待機：置いた敵は「開戦」を押すまで動きません',
    settingsTab: 'サンドボックス', terrainFx: '地形破壊', terrainFull: '派手', terrainLite: 'ひかえめ',
    tameReadout: '試し斬りの採点表示', tameBoard: '札と数字', tamePopup: '数字だけ', tameOff: 'なし',
    tameRespawn: '的の立て直し', respawnFast: 'すぐ', respawnNormal: 'ふつう', respawnManual: '手動',
    // SB7 battle control + presets 編成 (src/sandbox/presets.js, Sandbox.js)
    winner: { red: '紅組の勝ち', blue: '蒼組の勝ち', draw: '相打ち' }, winnerSub: '「開戦」でもう一度', countdownSub: '開戦',
    presetLoad: '読み込む', presetSave: 'いまの配置を保存', presetOverwrite: '上書き', presetDelete: '削除', presetRename: '名前を変える',
    presetAsk: 'いまの配置を消して編成を読み込みます', presetDeleteAsk: (n) => `「${n}」を削除しますか？`,
    presetLoaded: (n, k) => `編成「${n}」を読み込みました（${k}体・個）`, presetRefused: (k) => `${k}つは置けませんでした`,
    presetSkipped: (k) => `${k}つは見つからない項目のため省きました`, presetScaled: 'Quest向けに人数を減らしました',
    presetSaved: (n, k) => `「${n}」に保存しました（${k}項目）`, presetEmpty: '保存するものが置かれていません',
    presetFull: '自分の編成は12個までです（どれかを削除してください）', presetMissing: 'この編成は読み込めません',
    presetBuiltinNote: '用意された編成は上書きや削除はできません', presetUnits: (n) => `${n}体・個`,
    hintBookVR: '右スティックを押し込むと召喚書が開きます', hintBookVRLeft: '左スティックを押し込むと召喚書が開きます', hintBookPC: 'Kキーで召喚書 ・ Lキーで開戦／AI停止',
    presetHint: '「いまの配置を保存」で、置いた敵や物を自分の編成として残せます',
    resetRange: '範囲', resetDone: (s, c) => `元に戻しました（建物 ${s} 棟・地面 ${c} マス）`, resetOnline: 'オンラインではリセットできません',
  },
  // transformation magic (src/arsenal/lib/morph.js): refusals, revert hints, HUD form bar
  morph: {
    refuseRoom: 'ここでは大きくなれない', refuseAlready: 'すでに変身している', refuseSlot: 'これ以上呼び出せない',
    refuseDead: '今は変身できない', refuseUnknown: 'この変身は使えない',
    hintVR: '両手で顔を覆うと元に戻る', hintPC: 'Rキーで元に戻る',
    active: '変身中：', ended: '元の姿に戻った', broken: '変身が解けた',
    comfort: '変身の画面フェード', comfortFade: 'フェード', comfortNone: 'なし', fpBody: '変身中に獣の手足を表示',
  },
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
  nature: '森', arcane: '秘', time: '刻', sound: '響', metal: '鋼', shadow: '影', morph: '変', summon: '召',
  blade: '剣', blunt: '鈍器', polearm: '長柄', bow: '弓', wand: '杖', throwing: '投擲', shield: '盾', gun: '魔銃',
  axe: '斧', dagger: '短剣', chain: '鎖鞭', fist: '拳',
  potion: '薬', bomb: '爆弾', scroll: '巻物', rune: '符', charm: '護符',
  build: '建築', move: '移動', terrain: '地形', utility: '便利',
};

/** Canonical category order per kind (used to sort the filter chips). */
export const CATEGORY_ORDER = [
  'fire', 'frost', 'storm', 'wind', 'earth', 'void', 'light', 'rift', 'water', 'nature', 'arcane',
  'time', 'sound', 'metal', 'shadow', 'morph', 'summon',
  'blade', 'axe', 'dagger', 'blunt', 'polearm', 'chain', 'fist', 'bow', 'wand', 'throwing', 'shield', 'gun',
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
  { id: 'wolf', label: '霊狼', glyph: '狼' },
  { id: 'drake', label: '飛竜', glyph: '竜' },
  { id: 'spirit_knight', label: '鎧霊', glyph: '鎧' },
  { id: 'guardian', label: '石守', glyph: '守' },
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

/** World layouts (maps, sandbox design 2.1): display names, card text, the reset screen's confirmations and results. */
export const MAP_NAMES = { village: 'はじまりの村', arena: '闘技場' };
export const MAP_NOTES = {
  village: '川と丘のある村。家や塔を壊せる',
  arena: '闘技場 ― 建物のない砂の円形闘技場。地面は深くえぐれ、石壁は崩せる',
};
/** Reset (sandbox design 2.6.2): the screen itself is built on worldgen.resetWorld by the spawn-book UI. */
export const RESET_TEXT = {
  title: 'リセット',
  terrain: '地形だけ元に戻す', terrainNote: '地面のえぐれ・盛り上がり・焦げ跡を元に戻します（建物はそのまま）',
  structures: '建物だけ建て直す', structuresNote: '壊れた建物を建て直し、がれきを片づけます（建物の足元の地面だけ整えます）',
  all: 'すべて元に戻す', allNote: '地形・建物・がれきをすべて元に戻します',
  near: '自分のまわりだけ', nearNote: '範囲（地形と建物）',
  spawned: '置いたものも消す', actors: '敵・味方も消す',
  kept: '残るもの：自分の位置・装備・時刻',
  askTerrain: '地形を元に戻しますか？', askStructures: '建物を建て直しますか？', askAll: '世界をすべて元に戻しますか？', askNear: 'まわり{r} mを元に戻しますか？',
  done: '元に戻しました（建物 {s} 棟・地面 {c} マス）',
  scoredWarn: 'この挑戦は記録に残らなくなります',
  assisted: '記録なし（リセット使用）',
};

/** Room-code alphabet: A-Z 0-9 without the ambiguous I O 0 1. */
export const CODE_CHARS = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';

export const MODE_NAMES = {
  title: 'タイトル', sandbox: 'サンドボックス', pve: '迎撃戦', duel: '決闘', online: 'オンライン対戦',
  tutorial: '修練場', challenge: '試練', ch_wrecker: '試練「壊し屋」', ch_targets: '試練「的当て」', ch_endless: '試練「無限迎撃」', ch_boss: '試練「討伐」', ch_forbidden: '試練「禁術縛り」',
};

/** Gore cut report names (design gore.md 2.14): anatomy element kind -> Japanese. '{n}' = count (ribs). */
export const GORE_BONE_NAMES = {
  skull: '頭蓋骨', mandible: '下顎骨', cervical: '頸椎', thoracic: '胸椎', lumbar: '腰椎', rib: '肋骨{n}本', sternum: '胸骨',
  clavicle: '鎖骨', scapula: '肩甲骨', pelvis: '骨盤', humerus: '上腕骨', radius: '橈骨', ulna: '尺骨', femur: '大腿骨',
  tibia: '脛骨', fibula: '腓骨', patella: '膝蓋骨', hand: '手の骨', foot: '足の骨',
};
export const GORE_ORGAN_NAMES = {
  brain: '脳', eye: '眼球', trachea: '気管', heart: '心臓', lung: '肺', liver: '肝臓', stomach: '胃', spleen: '脾臓',
  kidney: '腎臓', colon: '大腸', intestine: '小腸', bladder: '膀胱', aorta: '大動脈',
};
/** Gore level -> label / note string keys (settings row, first-run panel). */
export const GORE_LEVEL_KEYS = { off: ['goreOff', 'goreNoteOff'], magic: ['goreMagic', 'goreNoteMagic'], standard: ['goreStandard', 'goreNoteStandard'], max: ['goreMax', 'goreNoteMax'] };

/** Weapon float texts / toasts (weapons design 2.7; used by arsenal content through the grips archetypes). */
export const WEAPON_TEXT = {
  clean: '一刀', wedge: '食い込んだ', disarm: '武器を落とした', fracture: '骨折', absorb: '吸収', mimicFizzle: '写せない魔法だ',
  reload: '装填', knockdown: '引き倒した', planted: '盾を据えた', recovered: '盾を回収した', pinned: '縫い止めた', tornOut: '引き抜いた',
  noAi: 'AI未対応',
};

/** 試し斬り (sandbox SB10 / challenge SB11): readout board, dojo, body, challenge orders. */
export const TAME_TEXT = {
  board: '採点札', speed: '速さ', hasuji: '刃筋', follow: '抜け', clean: '両断', graze: 'かすり', pieces: (n) => `${n}片`,
  streak: (n) => `連 ${n}`, today: (s, t) => `今日の最高 連 ${s} / 合計 ${t.toLocaleString('ja-JP')}`, spell: '魔法の太刀',
  ropeOk: '縄だけを断った', discHit: '的に当たった', na: '—', miss: '空振り',
  limb: { upperArmL: '左腕', forearmL: '左の前腕', handL: '左手', upperArmR: '右腕', forearmR: '右の前腕', handR: '右手', thighL: '左脚', shinL: '左のすね', footL: '左足', thighR: '右脚', shinR: '右のすね', footR: '右足', head: '首' }, limbCut: (p) => `${p}を切断`,
  bodyCut: '胴を両断', body: '稽古体', respawn: '的を立て直す', dojo: '稽古場',
  ch: {
    name: '試し斬り', desc: '指示どおりの太刀筋で巻藁と青竹を斬れ。刃筋・速さ・正確さで採点',
    prep: '武器棚から刃物を取れ（「はじめる」ですぐ開始）', start: 'はじめる', order: (i, n, t) => `お題 ${i}/${n}：${t}`,
    timeUp: '時間切れ', done: '試し斬り 終了', total: '合計', best: '最高の一太刀', noBlade: '刃物を持っていない',
    orders: ['巻藁を袈裟に斬れ', '逆袈裟', '横一文字', '青竹を斜めに', '一本を三つに（二太刀）', '縄だけを斬れ', '三本束を一太刀で', '竹垣を横一文字で五本', '斬り上げ', '藁人形を好きに斬れ（5秒）'],
  },
};

/** MOD core messages (validation / loading reasons; src/mods/*.js, mods.md 2.8). Functions take the variable part. */
export const MOD_ERRORS = {
  notObject: 'マニフェストがオブジェクトではありません',
  json: (line) => `JSONの形式が正しくありません（${line}行目）`,
  id: 'IDは英小文字で始まる3〜12文字の英数字にしてください',
  idReserved: (id) => `ID「${id}」はゲームが使うため使えません`,
  name: '名前がありません',
  version: 'バージョンは「1.0.0」の形にしてください',
  apiVersion: 'apiVersionは1以上の整数にしてください',
  tooNew: 'このMODは新しいバージョンのゲーム向けです',
  tooOld: 'このMODは古いバージョンのゲーム向けのため使えません',
  type: '種類（type）は "data" か "script" にしてください',
  main: 'スクリプトMODには main（ファイル名）か script（中身）が必要です',
  mainName: (n) => `ファイル名「${n}」は使えません`,
  mainMissing: (n) => `ファイル「${n}」が見つかりません`,
  dataType: 'data はオブジェクトかJSONファイル名にしてください',
  dataMissing: 'データMODには data が必要です',
  requires: 'requires は「ID: 必要なメジャーバージョン」の形にしてください',
  loadAfter: 'loadAfter はMOD IDの配列にしてください',
  online: 'online は "gameplay" か "cosmetic" にしてください',
  cosmeticData: 'texts・presets 以外を含むデータMODは「見た目のみ」にできません',
  tooBig: 'サイズが大きすぎます（2MBまで）',
  tooManyFiles: 'ファイルが多すぎます（8個まで）',
  fileType: (n) => `「${n}」は読み込めません（.json と .js のみ）`,
  noPackage: 'MODの形式がわかりません（mod.json・.json・.js のどれかを選んでください）',
  header: '.js のMODは先頭に /*@mf-mod { … } */ の説明が必要です',
  headerType: '.js 1つのMODはスクリプトMODにしてください',
  cors: 'サーバーが読み込みを許可していません（CORS）',
  fetch: (s) => `ダウンロードできませんでした（${s}）`,
  timeout: '読み込みが時間切れになりました',
  missingDep: (id) => `必要なMOD「${id}」がありません`,
  depVersion: (id, v) => `必要なMOD「${id}」のバージョン${v}系がありません`,
  depBlocked: (id) => `必要なMOD「${id}」を読み込めません`,
  cycle: '依存関係が循環しています',
  duplicate: (id) => `同じID「${id}」のMODが2つあります`,
  tooManyMods: 'MODは24個までです',
  entry: (what, name, msg) => `${what}「${name}」: ${msg}`,
  category: (c) => `分類「${c}」はありません`,
  archetype: (a) => `型「${a}」は使えません`,
  nameRule: '名前は英小文字・数字・_ の1〜28文字にしてください',
  dupName: '同じ名前がすでにあります',
  tooMany: (n) => `${n}個までです`,
  modelOp: (op) => `モデルの部品「${op}」は使えません`,
  modelOps: 'モデルの部品が多すぎます（64個まで）',
  modelBig: 'モデルが大きすぎます',
  scriptOnly: 'この種類はスクリプトMODでのみ追加できます',
  make: 'make には actor・blueprint・arsenal のどれか1つを指定してください',
  texts: 'texts は { ja: { キー: 文字 } } の形にしてください',
};
