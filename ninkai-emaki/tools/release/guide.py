#!/usr/bin/env python3
"""配布用の遊び方ガイドを作る。

  tools/release/guide.py <出力先> [--shots 画像フォルダー] [--url jarのURL]

術・道具・レシピ・建材の表は、mod の実データ（術の登録、言語ファイル、レシピ JSON）から作るので、中身と食い違わない。
出力: README.md（リポジトリ用）と page/index.html（配布ページ）＋画像。
"""
import argparse, collections, html, json, re, shutil, sys
from pathlib import Path
from PIL import Image

ROOT = Path(__file__).resolve().parents[2]
RES = ROOT / 'src/main/resources'
ASSETS = RES / 'assets/ninkai'
DATA = RES / 'data/ninkai'

SCHOOLS = [('katon', '火遁', '1', '#d9471f'), ('futon', '風遁', '2', '#2f9c86'), ('raiton', '雷遁', '3', '#6d63d8'), ('doton', '土遁', '4', '#a8762c'),
           ('suiton', '水遁', '5', '#2a7fc4'), ('kuchiyose', '口寄せ', 'P', '#9a7b52'), ('mokuton', '木遁', 'B', '#4d8a35'), ('taijutsu', '体術', 'N', '#c8553d'),
           ('eiton', '影遁', 'J', '#5b4a86'), ('hyoton', '氷遁', 'K', '#4aa3c7'), ('saton', '砂遁', 'L', '#b8904a'), ('fuuin', '封印・医療', 'Y', '#a8324a'),
           ('yoton', '熔遁', 'U', '#cf5a1b'), ('ninpo', '忍法', 'I', '#5c6470'), ('doujutsu', '瞳術', 'O', '#b04a8f')]
SIGNS = dict(NE='子', USHI='丑', TORA='寅', U='卯', TATSU='辰', MI='巳', UMA='午', HITSUJI='未', SARU='申', TORI='酉', INU='戌', I='亥', GASSHO='合掌')
ROUND = {**SIGNS, 'GASSHO': '合'}  # 丸の中には一字で書く
KIND = dict(INSTANT='', CHARGE='右クリックを押し続けて溜め、離して放つ', CHANNEL='右クリックを押している間つづく', TOGGLE='もう一度使うと解ける', MODE='術を身にまとい、左クリックが専用の攻撃に変わる（X で解除）')

VANILLA = {'copper_block': '銅ブロック', 
    'iron_ingot': '鉄インゴット', 'iron_nugget': '鉄塊', 'iron_block': '鉄ブロック', 'gold_ingot': '金インゴット', 'gold_nugget': '金塊', 'string': '糸', 'stick': '棒', 'paper': '紙',
    'gunpowder': '火薬', 'glowstone_dust': 'グロウストーンダスト', 'charcoal': '木炭', 'clay_ball': '粘土玉', 'leather': '革', 'bamboo': '竹', 'sugar_cane': 'サトウキビ', 'wheat': '小麦',
    'wheat_seeds': '小麦の種', 'honey_bottle': 'ハチミツ入りの瓶', 'honeycomb': 'ハニカム', 'glow_berries': 'グロウベリー', 'sugar': '砂糖', 'brown_mushroom': '茶色のキノコ',
    'amethyst_shard': 'アメジストの欠片', 'lapis_lazuli': 'ラピスラズリ', 'glow_ink_sac': '輝くイカスミ', 'blue_dye': '青色の染料', 'red_dye': '赤色の染料', 'bone_meal': '骨粉', 'bowl': 'ボウル',
    'azalea_leaves': 'ツツジの葉', 'fern': 'シダ', 'egg': '卵', 'cooked_cod': '焼き鱈', 'potato': 'ジャガイモ', 'dried_kelp': '乾燥した昆布', 'cherry_leaves': 'サクラの葉', 'bread': 'パン',
    'pink_petals': '桃色の花びら', 'fermented_spider_eye': '発酵したクモの目', 'beetroot': 'ビートルート', 'torch': '松明',
    '#planks': '板材', 'ancient_debris': '古代の残骸', 'bell': '鐘', 'black_wool': '黒色の羊毛', 'blaze_powder': 'ブレイズパウダー', 'blaze_rod': 'ブレイズロッド', 'bone': '骨',
    'breeze_rod': 'ブリーズロッド', 'copper_ingot': '銅インゴット', 'deepslate': '深層岩', 'feather': '羽根', 'lightning_rod': '避雷針', 'moss_block': '苔ブロック', 'nautilus_shell': 'オウムガイの殻',
    'phantom_membrane': 'ファントムの皮膜', 'pink_dye': '桃色の染料', 'prismarine_crystals': 'プリズマリンクリスタル', 'stone': '石', 'white_dye': '白色の染料',
    'firework_rocket': 'ロケット花火', 'ink_sac': 'イカスミ', 'white_wool': '白色の羊毛', 'chain': '鎖', '#wool': '羊毛', '#logs': '原木', '#small_flowers': '小さな花', '#leaves': '葉',
}

TOOLS = ['kunai', 'shuriken', 'senbon', 'oofuusha', 'bakufu', 'bakufu_kunai', 'kemuridama', 'hikaridama', 'makibishi', 'kousen', 'kaginawa', 'migawari_fuda']
FUMI = {'donrou': '鞘鳴りの篠突', 'komon': '鐘の大鐘坊', 'rokuson': '十指の繰音', 'mongoku': '言霊の硯海', 'rentei': '宵花火の玉緒', 'mugoku': '笈の鉄心', 'hagun': '水鏡の名無'}  # 果たし状の届く夜叉
USE = {**{f'hatashijou_{h}': f'夜、空の見える広い所で開くと「{n}」がやって来る。負けても手元に戻る' for h, n in FUMI.items()},
       'amayami': '篠突の長刀。篠突に初めて勝つともらえる。長押しの溜めの間に足を止めると輪が閉じ、鯉口が鳴ってから放つと10ブロック先まで一本の線が走る',
       'hyakuhachi': '大鐘坊の大槌。大鐘坊に初めて勝つともらえる。長押しで溜めている間、足もとで拍が鳴る。拍に合わせて放つと響きが二重になり、輪が五歩から八歩へ広がる',
       'jusshi': '繰音の糸の手甲。繰音に初めて勝つともらえる。長押しで糸を張り、放つと離れた相手を目の前まで手繰り寄せる',
       'kenkai': '硯海の大筆。硯海に初めて勝つともらえる。長押しのあいだ穂先に重・滑・止・燃・眠の字が順に浮かび、放つと前の地面にその字が書かれて、踏んだ敵に本当になる',
       'yoihanabi': '玉緒の手筒。玉緒に初めて勝つともらえる。長押しで溜めるほど太く遠くまで火の粉の柱が噴き、噴いている間は後ろへ押される。下へ向ければ体が浮く。最後の「ハネ」で持ち主ごと跳ね上がる',
       'nanatsudougu': '鉄心の笈。鉄心に初めて勝つともらえる。左クリックのたびに、薙刀・鉞・槍・鎖分銅・刺股・金砕棒が順に手に来て、一打ごとに違う斬れ方をする。長押しで千代の強弓を引き、放つと遠くまで貫く矢が飛ぶ',
       'nanashi': '名無の忍刀。六つの星を灯した者だけが会える名無に、初めて勝つともらえる。長押しで溜めて放つと持ち主ごと水に沈み、狙った相手の足元から斬り上がって現れる',
       'omote_hokushin': '名無の白い面。名無に初めて勝つと、忍刀と一緒にもらえる。作ることはできない。化身の気が満ちた時に使うと「北辰」を覚える。どの系統の術も、印を結ばずに放てるようになる唯一の化身',
       'oofude': '両手で振るう大筆。連撃のたびに墨を含み、左クリックの長押しで叩きつける。手に持っている間だけ、墨染流の術が使える',
       'hiryuusou': '緋の吹き流しを結んだ槍。突きと回転の連撃。手に持っている間だけ、緋龍流の術が使える',
       'sumi_no_kubimaki': '首に巻く。動くと、墨の帯になって後ろへ流れる',
       'uchikomi_mokujin': '置いて、忍モードで叩くと打ち返してくる稽古の相手。右クリックで手ごわさが三段階に変わり、素手でしゃがみながら右クリックすると片づく'}
# 文章だけの章。beta.json に同じ名の箇条書きがあれば出す（見出し、目次の短い名）
CHAPTERS = (('yasha', '七忍夜叉'), ('sato', '里と村と砦'), ('chikei', '忍びの国'), ('keshin', '化身'), ('mise', '店と行商人'))
YASHA = ['hatashijou_donrou', 'hatashijou_komon', 'hatashijou_rokuson', 'hatashijou_mongoku', 'hatashijou_rentei', 'hatashijou_mugoku', 'hatashijou_hagun', 'amayami', 'hyakuhachi', 'jusshi', 'kenkai', 'yoihanabi', 'nanatsudougu', 'nanashi']
HIDEN = ['oofude', 'sumi_no_kubimaki', 'hiryuusou', 'uchikomi_mokujin']
BUKI = ['ninjatou', 'kodachi', 'katana', 'oodachi', 'naginata', 'rokushaku', 'kusarigama', 'tekkoukagi', 'kanasaibou', 'tessen']
MEI = ['okibi', 'wasurejio', 'nowaki', 'yukiokoshi', 'yamanemuri']
YOROI = [f'{a}_{b}' for a, l in (('shinobi', ('hood', 'top', 'hakama', 'tabi')), ('kusari', ('hood', 'top', 'hakama', 'tabi')), ('kurogane', ('kabuto', 'doumaru', 'haidate', 'suneate')), ('jounin', ('hachigane', 'jinbaori', 'hakama', 'tabi'))) for b in l]
MEN = ['kitsune_men', 'oni_men', 'tengu_men', 'okina_men', 'hyottoko_men', 'karasu_men', 'amigasa', 'sandogasa', 'yamaoka_zukin', 'hachigane']
HAORI = ['yoiyami_no_gaitou', 'haori_homura', 'haori_mio', 'haori_hayate', 'haori_ikazuchi', 'haori_iwao']
OMOTE = ['omote_hiougi', 'omote_mio', 'omote_chihaya', 'omote_toonari', 'omote_iwato', 'omote_hokushin']
SOUZOU = ['banjutsu_no_emaki', 'shoukaku_no_inrou', 'mujin_no_magatama', 'sokuin_no_yubinuki', 'keikoba_no_maki', 'kokuten_no_sunadokei', 'kassatsu_no_suzu', 'hakushi_gaeri', 'tekiyose_no_fue']
MEDICINE = ['hyourougan', 'nurigusuri', 'houtai', 'kitsukegusuri', 'onigiri', 'dango', 'soba', 'manjuu', 'senbei', 'oden', 'sakuramochi', 'matcha', 'amazake']
MATERIALS = ['satetsu', 'tamahagane', 'kikou', 'washi', 'sumi', 'shuniku', 'kinzumi', 'fude', 'hakushi_makimono', 'aranawa', 'kinuito', 'aizome']

KEYS = [('R', '忍モードの入・切。切っている間は、いつものマイクラの操作のまま'),
        ('右クリック', '選んだ術を使う。印は自動で結ばれる。溜める術・続く術は押し続ける'),
        ('左クリック', '体術と武器の連撃。前・後ろ・宙で技が変わる。長押しで溜め打ち。術のあとの「追撃」もこれ'),
        ('1〜5、P B N J K L Y U I O', '系統を選ぶ。同じキーをもう一度で、その系統の次の術'),
        ('Tab', '忍術絵巻（覚えた術、印、説明を見て選ぶ）'),
        ('H', '忍の書（自分の状態と手引き）'),
        ('G を押しながら', '自分で印を結ぶ。上の段 Q W E R＝子丑寅卯、中の段 A S D F＝辰巳午未、下の段 Z X C V＝申酉戌亥、Space＝合掌。離すと術が出る。威力1.25倍・消費0.8倍'),
        ('方向キー + Q', '瞬身。押している向きへ一気に加速する。前は押し続けると速いまま駆ける。続けて別の向きへ三度まで。攻撃を受けた直後なら、丸太と入れ替わる変わり身'),
        (',（カンマ）', '化身。気が満ちた時に面を着けて呼び出す。もう一度押すと、大技「舞納め」を放って終わる'),
        ('F', '受け。当たる直前に押すと弾く。連撃には一打ごとに押し直す'),
        ('武器を持って右クリックを長押し', '武器ごとに決まった固有の技（居合一閃、三日月、手繰りなど）'),
        ('左 Alt を押し続ける', 'チャクラを練って回復'),
        ('走る（ダッシュ）', '忍者走り。壁に向かえば壁走りと駆け上がり、水の上も走れる'),
        ('空中で Space', '空中跳躍（忍レベルが上がると2回）'),
        ('空中で Space を長押し', '宵闇の外套を背に羽織っていれば、翼に開いて滑空する。下を向くと速く、上を向くと昇る。スニークで畳む'),
        ('C を長押し', '鉤糸（忍レベル5から）。見ている塔や木へ糸を掛けて振り子で飛ぶ。離すと前へ放たれる'),
        ('しゃがみ', '走りながらで滑り込み、空中で急降下、止まって溜めてから Space で大跳び'),
        ('V', '一人称と肩越し三人称の切り替え'),
        ('中クリック', '照準の固定'),
        ('Z', '刀を持っている時は構えを替える。押したままホイールで、中段、上段、脇構え、居合腰からじかに選ぶ。ほかの時は直前の術へ戻す'),
        ('X', '術や術装をやめる。大技の見せ場は X か左 Shift で飛ばせる')]

FIND = [('', 'どの系統でも', '普通のモンスターの部屋、村の家、ゾンビやスケルトンなどの敵'), ('katon', '火遁', '荒廃したポータル'), ('futon', '風遁', '砂漠の寺院'), ('saton', '砂遁', '砂漠の寺院'),
        ('raiton', '雷遁', 'ピリジャーの前哨基地'), ('doton', '土遁', '廃坑'), ('suiton', '水遁', '難破船、海底遺跡、埋もれた宝'), ('hyoton', '氷遁', 'イグルー、古代都市の氷室'), ('mokuton', '木遁', 'ジャングルの寺院'),
        ('eiton', '影遁', '古代都市'), ('yoton', '熔遁', 'ネザー要塞、砦の遺跡'), ('fuuin', '封癒術', '要塞の図書室と通路'), ('taijutsu', '体術', 'トライアルチャンバー、村の武器鍛冶'), ('kuchiyose', '口寄せ', '森の洋館'),
        ('ninpo', '忍法', 'エンドシティ'), ('hiden', '秘伝', '古代都市、要塞の図書室、エンドシティ（まれ）')]

COMMANDS = [('/ninkai learn all', 'この版の術をすべて覚える（すぐ試したい時に）'), ('/ninkai learn katon', '系統ごとに覚える。術ひとつなら katon/guren_ohdama のように書く'), ('/ninkai level 60', '忍レベルを決める'),
            ('/ninkai chakra 9999', 'チャクラを満たす'), ('/ninkai cooldown reset', '待ち時間をなくす'), ('/ninkai info', '自分の状態を見る'),
            ('/ninkai mise street', '足もとから北へ、店の並ぶ通りを建てる（平らな所で使う。地面は均される）'), ('/ninkai mise keeper makimono', '目の前に店の主を立たせる。makimono 巻物屋、buki 武器屋、dougu 道具屋、yorozu よろず屋、kusuri 薬屋、chaya 茶屋、gofuku 装束屋、gyoushou 行商人'),
            ('/ninkai money 1000', '銭を1000文もらう'), ('/ninkai keshin learn', '化身をすべて覚える'), ('/ninkai keshin full', '化身の気を満たす'),
            ('/locate structure ninkai:homura', '焔ノ里の場所を調べる。山里の村は ninkai:yamazato、黒縄衆の砦は ninkai:kokujou_toride'),
            ('/give @s ninkai:hatashijou[ninkai:hoshi=donrou]', '「鞘鳴りの篠突」への果たし状をもらう。星の名を替えると、komon 大鐘坊、rokuson 繰音、mongoku 硯海、rentei 玉緒、mugoku 鉄心、hagun 名無'), ('/ninkai yasha clear', '来ている夜叉を帰らせる')]


def load(p):
    return json.loads(Path(p).read_text(encoding='utf-8'))


def lang():
    out = {}
    for p in sorted((ROOT / 'src/main/lang/ja_jp').glob('*.json')):
        out.update(load(p))
    return out


def registered():
    ids = set()
    for p in (ROOT / 'src/main/java/dev/kiso/ninkai/jutsu/pack').glob('*Pack.java'):
        t = p.read_text(encoding='utf-8')
        m = re.search(r'School S = School\.(\w+)', t)
        if m:
            ids |= {f'{m[1].lower()}/{r}' for r in re.findall(r'register\(S, "(\w+)"', t)}
    return ids


def found(ids):
    """巻物の在りか。この版に術がある系統だけを並べる"""
    have = {i.split('/')[0] for i in ids}
    return [(a, c) for s, a, c in FIND if not s or s in have]


class Book:
    def __init__(self):
        self.t = lang()
        self.recipes = collections.defaultdict(list)
        for p in sorted((DATA / 'recipe').rglob('*.json')):
            d = load(p)
            r = d.get('result')
            if isinstance(r, dict) and 'id' in r:
                self.recipes[p.stem if p.stem.startswith('hatashijou_') else r['id'].split(':')[1]].append((p.stem, d))
        for h in FUMI:
            self.t[f'item.ninkai.hatashijou_{h}'] = self.t['item.ninkai.hatashijou.na'].replace('%s', self.t[f'hoshi.ninkai.{h}'])

    def name(self, rid):
        if isinstance(rid, list):
            return self.name(rid[0])
        if isinstance(rid, dict):
            rid = '#' + rid['tag'] if 'tag' in rid else rid['item']
        tag = rid.startswith('#')
        ns, _, k = rid.lstrip('#').partition(':')
        if ns == 'ninkai':
            return self.t.get(f'item.ninkai.{k}') or self.t.get(f'block.ninkai.{k}') or k
        key = ('#' if tag else '') + k
        if key not in VANILLA:
            print('名前がない:', rid, file=sys.stderr)
        return VANILLA.get(key, k)

    def recipe(self, k):
        """いちばん素直な作り方を文にする"""
        rs = [r for r in self.recipes.get(k, []) if r[0] == k] or self.recipes.get(k, [])
        if not rs:
            return ''
        d = rs[0][1]
        kind = d['type'].split(':')[1]
        n = d['result'].get('count', 1)
        c = collections.Counter()
        if kind == 'crafting_shaped':
            for row in d['pattern']:
                for ch in row:
                    if ch != ' ':
                        c[self.name(d['key'][ch])] += 1
        elif kind == 'crafting_shapeless':
            for i in d['ingredients']:
                c[self.name(i)] += 1
        elif kind == 'smithing_transform':
            for i in ('template', 'base', 'addition'):
                if d.get(i):
                    c[self.name(d[i])] += 1
            return '＋'.join(f'{a}{b if b > 1 else ""}' for a, b in c.items()) + '（鍛冶台で）'
        else:
            return f"{self.name(d['ingredient'])}を{'溶鉱炉' if kind == 'blasting' else 'かまど'}で焼く"
        return '＋'.join(f'{a}{b if b > 1 else ""}' for a, b in c.items()) + (f'（{n}個できる）' if n > 1 else '')

    def use(self, k):
        out = []
        if k in USE:
            return USE[k]
        if k in OMOTE:
            kind = {'hiougi': '火', 'mio': '水', 'chihaya': '風', 'toonari': '雷', 'iwato': '土'}[k[6:]]
            return f'{kind}の化身。化身の気が満ちた時に使うと、この化身を覚えて共に戦う。二度目からは「,」で呼べる'
        if k in YOROI:
            return self.t.get(f'item.ninkai.{k}.lore', '').rstrip('。')
        if k in BUKI:
            return self.t.get(f'item.ninkai.{k}.lore', '') + f"右クリックの長押し（忍モードでは左クリックの長押し）で「{self.t.get(f'item.ninkai.{k}.waza', '')}」"
        for s in ('use', 'use2', 'use3'):
            v = self.t.get(f'item.ninkai.{k}.{s}')
            if v:
                v = v.replace('%1$s', '右クリック').replace('%2$s', 'しゃがみ').replace('%4$s', 'ジャンプ').replace('＋右クリック', 'ながら右クリック')
                out.append(re.sub(r' ?(右クリック|しゃがみ|ジャンプ) ?', r'\1', v))
        return '。'.join(x.rstrip('。') for x in out)


def blocks(t):
    ids = [k.split('.')[2] for k in t if k.startswith('block.ninkai.') and k.count('.') == 2]
    return [i for i in ids if i != 'jutsu_fire']


def groups(b):
    """道具の組。まだ入っていない品は出さない"""
    return [(t, ids) for t, l in (('武器', BUKI), ('銘のある得物', MEI), ('七忍夜叉の品', YASHA), ('化身の面', OMOTE), ('装束', YOROI), ('面と笠', MEN), ('羽織と外套', HAORI), ('忍具', TOOLS), ('秘伝と稽古の道具', HIDEN), ('薬と食べ物', MEDICINE), ('素材', MATERIALS)) if (ids := here(b, l))]


def here(b, ids):
    return [k for k in ids if f'item.ninkai.{k}' in b.t]


def esc(s):
    return html.escape(str(s), quote=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('out')
    ap.add_argument('--shots')
    ap.add_argument('--url', default='')
    ap.add_argument('--new', type=int, default=0, help='前の版から増えた術の数')
    ap.add_argument('--jar', help='大きさを書くための jar')
    ap.add_argument('--text', default=str(ROOT / 'tools/release/beta.json'))
    o = ap.parse_args()
    b = Book()
    reg = registered()
    master = [j for j in load(ROOT / 'tools/data/jutsu_master.json') if j['id'] in reg and j['school'] != 'hiden']
    TOTAL = len([j for j in load(ROOT / 'tools/data/jutsu_master.json') if j['school'] != 'hiden'])
    extra = load(o.text)
    if o.jar:
        extra['size'] = f'{round(Path(o.jar).stat().st_size / 1e6)}MB'
    ver = re.search(r'mod_version=(.+)', (ROOT / 'gradle.properties').read_text())[1].strip()
    by = collections.OrderedDict((s[0], [j for j in master if j['school'] == s[0]]) for s in SCHOOLS)
    info = dict(ver=ver, n=len(master), blocks=len(blocks(b.t)), total=TOTAL, rest=TOTAL - len(master), new=o.new, empty=[s[1] for s in SCHOOLS if not by[s[0]]], url=o.url)
    fill = lambda s: s.format(**{**info, 'empty': '、'.join(info['empty'])})
    out = Path(o.out)
    (out / 'page').mkdir(parents=True, exist_ok=True)
    (out / 'README.md').write_text(markdown(b, by, info, extra, fill), encoding='utf-8')
    (out / 'page/index.html').write_text(page(b, by, info, extra, fill, out / 'page', Path(o.shots) if o.shots else None), encoding='utf-8')
    print(f"術 {info['n']}  建材 {info['blocks']}  空の系統 {len(info['empty'])}")


def signs(j):
    return ''.join(SIGNS[s] if s != 'GASSHO' else '合掌' for s in j['signs']) if len(j['signs']) < 2 or 'GASSHO' not in j['signs'] else '・'.join(SIGNS[s] for s in j['signs'])


def news(extra, info):
    """この版で変わったこと。見出しと箇条書きの組。版の番号が合わない時は出さない"""
    n = extra.get('news') or {}
    if n.get('ver') != info['ver']:
        return []
    parts = [('### 足したもの', n.get('added')), ('### 直したところ', n.get('fixed')), ('### 変わったところ', n.get('changed'))]
    return [('## この版で変わったこと', [])] + [p for p in parts if p[1]]


# ------------------------------------------------------------ README.md
def markdown(b, by, info, extra, fill):
    L = ['# 忍界絵巻 -NINKAI EMAKI-  ベータ版 ' + info['ver'], '', extra['lead'], '',
         f"- 対応: Minecraft Java Edition **1.21.1** ／ **NeoForge 21.1.x**（21.1.268 で確認）", f"- 制作: きそ", '']
    if info['url']:
        L += [f"**ダウンロード**: [ninkai-emaki-1.21.1-{info['ver']}.jar]({info['url']})", '']
    for t, x in news(extra, info):
        L += [t, ''] + ['- ' + fill(i) for i in x] + ['']
    L += ['## この版に入っているもの', ''] + ['- ' + fill(x) for x in extra['have']] + ['', '### まだ入っていないもの', ''] + ['- ' + fill(x) for x in extra['notyet']] + ['']
    L += ['## 導入', ''] + [f'{i}. {fill(x)}' for i, x in enumerate(extra['install'], 1)] + [''] + ['- ' + fill(x) for x in extra['install_notes']] + ['']
    L += ['## 最初の10分', ''] + [f'{i}. {fill(x)}' for i, x in enumerate(extra['first'], 1)] + ['']
    L += ['## 基本操作', '', '| 入力 | はたらき |', '|---|---|'] + [f'| {a} | {c} |' for a, c in KEYS] + ['', 'キーはすべて「設定 → 操作設定 → 忍界絵巻」で変えられます。', '']
    if here(b, SOUZOU):
        L += ['## 創造専用の秘具', '', extra['souzou'], '', '| 名前 | 使い方 |', '|---|---|'] + [f"| {b.t['item.ninkai.' + k]} | {b.use(k) or '—'} |" for k in here(b, SOUZOU)] + ['']
    L += ['## 忍術', '', f"この版で使えるのは **{info['n']}術**（完成形は{info['total']}術）。等級は E→D→C→B→A→S の順に強くなります。", '']
    for s, ja, key, _ in SCHOOLS:
        if by[s]:
            L += [f'### {ja}（{key}）', '', '| 術 | 等級 | 印 | はたらき |', '|---|---|---|---|']
            L += [f"| {j['ja']}（{j['yomi']}） | {j['rank']} | {signs(j) or 'なし'} | {j['desc']}{(KIND[j['type']] + '。') if KIND[j['type']] else ''} |" for j in by[s]] + ['']
    for k, t in CHAPTERS:
        if extra.get(k):
            L += [f'## {t}', ''] + ['- ' + fill(x) for x in extra[k]] + ['']
    L += ['## 巻物の見つけ方', '', '| 系統 | 見つかる所 |', '|---|---|'] + [f'| {a} | {c} |' for a, c in found(registered())] + [''] + ['- ' + x for x in extra['find_notes']] + ['']
    for title, ids in groups(b):
        L += [f'## {title}', '', '| 名前 | 使い方 | 作り方 |', '|---|---|---|']
        L += [f"| {b.t['item.ninkai.' + k]} | {b.use(k) or '—'} | {b.recipe(k) or '—'} |" for k in ids] + ['']
    L += ['## 建材', '', fill(extra['build']), '']
    L += ['## コマンド', '', '| コマンド | はたらき |', '|---|---|'] + [f'| `{a}` | {c} |' for a, c in COMMANDS] + ['', extra['command_note'], '']
    L += ['## 設定', '', extra['config'], '']
    L += ['## まだ分かっていないこと、直っていないこと', ''] + ['- ' + fill(x) for x in extra['known']] + ['']
    L += ['## 実機で確かめてほしいこと', ''] + ['- ' + fill(x) for x in extra['check']] + ['']
    L += ['## 利用規約', ''] + ['- ' + x for x in extra['terms']] + ['']
    return '\n'.join(L)


# ------------------------------------------------------------ 配布ページ
CSS = (Path(__file__).parent / 'page.css')


def shot(src, dst, width, q=82):
    im = Image.open(src).convert('RGB')
    if im.width > width:
        im = im.resize((width, round(im.height * width / im.width)), Image.LANCZOS)
    im.save(dst, quality=q, optimize=True, progressive=True)
    return im.size


def page(b, by, info, extra, fill, out, shots):
    figs = {}
    if shots:
        for f in extra['shots']:
            p = shots / (f['file'] + '.png')
            if p.exists():
                w, h = shot(p, out / f"{f['file']}.jpg", 1600 if f['file'] == 'hero' else 1100, 84)
                figs[f['file']] = (f, w, h)
            else:
                print('画像がない:', p, file=sys.stderr)
    shutil.copy(RES / 'ninkai_logo.png', out / 'logo.png')

    def fig(k):
        if k not in figs:
            return ''
        f, w, h = figs[k]
        return f'<figure><img src="{k}.jpg" width="{w}" height="{h}" alt="{esc(f["alt"])}" loading="lazy"><figcaption>{esc(f["alt"])}</figcaption></figure>'

    sheet = {}

    def icon(kind, k):
        p = ASSETS / f'textures/{kind}/{k}.png'
        if not p.exists():
            return ''
        n = kind[0] + '_' + k.replace('/', '_') + '.png'
        im = Image.open(p).convert('RGBA')
        if im.height > im.width:
            im = im.crop((0, 0, im.width, im.width))
        if im.width <= 32:
            dot, im = im.resize((96, 96), Image.NEAREST), Image.new('RGBA', (128, 128))
            im.paste(dot, (16, 16))
        else:
            im = im.resize((128, 128), Image.LANCZOS)
        # 絵柄は一枚の icons.webp に並べる（術が増えてもファイルが増えない）
        if n not in sheet:
            sheet[n] = im
        i = list(sheet).index(n)
        return f'<i class="ic" style="background-position:-{i % 10 * 64}px -{i // 10 * 64}px"></i>'

    H = []
    w = H.append
    w(f'''<!DOCTYPE html>
<html lang="ja"><head><meta charset="utf-8"><title>忍界絵巻 ベータ版</title>
<meta name="claude:search" content="マイクラJava版の忍術MOD「忍界絵巻」ベータ版の配布と遊び方のページ。入れ方、最初の10分、操作、忍術の一覧、巻物の見つけ方、忍具の作り方、コマンド、利用規約がのっている。黒と朱の忍者らしい見た目。">
<meta name="viewport" content="width=device-width,initial-scale=1">
<link rel="stylesheet" href="https://fonts.googleapis.com/css2?family=Yuji+Boku&family=Zen+Kaku+Gothic+New:wght@400;500;700&display=swap">
<style>{CSS.read_text(encoding='utf-8')}</style></head><body>''')
    hero = f'<img class="bg" src="hero.jpg" alt="{esc(figs["hero"][0]["alt"])}">' if 'hero' in figs else ''
    get = f'<a class="get" href="{esc(info["url"])}">ベータ版をダウンロード<small>jar・約{extra["size"]}</small></a>' if info['url'] else ''
    w(f'<header>{hero}<div class="in"><h1><img src="logo.png" width="960" height="300" alt="忍界絵巻"></h1><p>{esc(extra["lead"])}</p>{get}</div></header>')
    w(f'<p class="facts"><span><b>1.21.1</b>Minecraft Java版</span><span><b>21.1.x</b>NeoForge</span><span><b>{info["n"]}</b>使える忍術</span><span><b>{len(TOOLS)}</b>忍具</span><span><b>{info["blocks"]}</b>和の建材</span></p>')
    w('<nav class="scroll">' + ('<a href="#new">変わったこと</a>' if news(extra, info) else '') + '<a href="#in">入れ方</a><a href="#first">最初の10分</a><a href="#keys">操作</a>' + ('<a href="#souzou">創造の秘具</a>' if here(b, SOUZOU) else '') + '<a href="#jutsu">忍術</a><a href="#find">巻物の場所</a>' + ''.join(f'<a href="#{k}">{t}</a>' for k, t in CHAPTERS if extra.get(k)) + '<a href="#tools">武器と忍具</a><a href="#build">建材</a><a href="#more">コマンドと設定</a><a href="#beta">お願い</a></nav><main>')
    nw = news(extra, info)
    if nw:
        w('<section id="new">' + ''.join((f'<h2>{esc(t[3:])}</h2>' if t.startswith('## ') else f'<h3>{esc(t[4:])}</h3>') + ('<ul>' + ''.join(f'<li>{esc(fill(i))}</li>' for i in x) + '</ul>' if x else '') for t, x in nw) + '</section>')
    w('<section id="what"><h2>この版でできること</h2><ul class="have">' + ''.join(f'<li>{esc(fill(x))}</li>' for x in extra['have']) + '</ul><h3>まだ入っていないもの</h3><ul class="notyet">' + ''.join(f'<li>{esc(fill(x))}</li>' for x in extra['notyet']) + '</ul><div class="shots">' + ''.join(fig(f['file']) for f in extra['shots'] if f.get('group') == 'move') + '</div></section>')
    w('<section id="in"><h2>入れ方</h2><ol class="steps">' + ''.join(f'<li>{link(fill(x))}</li>' for x in extra['install']) + '</ol><ul>' + ''.join(f'<li>{link(fill(x))}</li>' for x in extra['install_notes']) + '</ul></section>')
    w('<section id="first"><h2>最初の10分</h2><ol class="steps">' + ''.join(f'<li>{esc(fill(x))}</li>' for x in extra['first']) + '</ol><div class="shots">' + fig('kannou') + fig('signs') + '</div></section>')
    w('<section id="keys"><h2>基本操作</h2><dl>' + ''.join(f'<div><dt>{esc(a)}</dt><dd>{esc(c)}</dd></div>' for a, c in KEYS) + '</dl><p>キーはすべて「設定 → 操作設定 → 忍界絵巻」で変えられます。</p></section>')
    if here(b, SOUZOU):
        w(f'<section id="souzou"><h2>創造専用の秘具</h2><p>{esc(extra["souzou"])}</p>' + fig('souzou') + '<ul class="items">')
        for k in here(b, SOUZOU):
            w(f'<li>{icon("item", k)}<div><h4>{esc(b.t["item.ninkai." + k])}</h4><p>{esc(b.use(k))}。</p></div></li>')
        w('</ul></section>')
    w(f'<section id="jutsu" class="dark"><h2>忍術</h2><p>この版で使えるのは{info["n"]}術です。完成形は{info["total"]}術で、残りは版を重ねて入れていきます。等級は E、D、C、B、A、S の順に強くなります。</p>' + fig('emaki'))
    for s, ja, key, col in SCHOOLS:
        if by[s]:
            w(f'<h3 style="--c:{col}">{ja}<kbd>{key}</kbd></h3><ul class="jutsu" style="--c:{col}">')
            for j in by[s]:
                k = KIND[j['type']]
                sg = ''.join(f'<i>{ROUND[x]}</i>' for x in j['signs']) or '<em>印なし</em>'
                w(f'<li>{icon("jutsu", j["id"])}<div><h4>{esc(j["ja"])}<small>{esc(j["yomi"])}</small><b>{j["rank"]}</b></h4><p class="sg">{sg}</p><p>{esc(j["desc"])}{esc(k + "。") if k else ""}</p></div></li>')
            w('</ul>')
    w('<div class="shots">' + ''.join(fig(f['file']) for f in extra['shots'] if f.get('group') == 'jutsu') + '</div></section>')
    w('<section id="find"><h2>巻物の見つけ方</h2><dl>' + ''.join(f'<div><dt>{esc(a)}</dt><dd>{esc(c)}</dd></div>' for a, c in found(registered())) + '</dl><ul>' + ''.join(f'<li>{esc(x)}</li>' for x in extra['find_notes']) + '</ul></section>')
    for k, t in CHAPTERS:
        if extra.get(k):
            w(f'<section id="{k}"><h2>{t}</h2><ul>' + ''.join(f'<li>{link(fill(x))}</li>' for x in extra[k]) + '</ul><div class="shots">' + ''.join(fig(f['file']) for f in extra['shots'] if f.get('group') == k) + '</div></section>')
    w('<section id="tools"><h2>武器と忍具</h2>' + '<div class="shots">' + ''.join(fig(f['file']) for f in extra['shots'] if f.get('group') == 'tools') + '</div>')
    for title, ids in groups(b):
        w(f'<h3>{title}</h3><ul class="items">')
        for k in ids:
            r, u = b.recipe(k), b.use(k)
            w(f'<li>{icon("item", k)}<div><h4>{esc(b.t["item.ninkai." + k])}</h4>' + (f'<p>{esc(u)}。</p>' if u else '') + (f'<p class="r">{esc(r)}</p>' if r else '') + '</div></li>')
        w('</ul>')
    w('</section>')
    w(f'<section id="build"><h2>建材</h2><p>{esc(fill(extra["build"]))}</p><div class="shots">' + fig('build') + fig('build_night') + '</div></section>')
    w('<section id="more"><h2>コマンドと設定</h2><dl class="cmd">' + ''.join(f'<div><dt><code>{esc(a)}</code></dt><dd>{esc(c)}</dd></div>' for a, c in COMMANDS) + f'</dl><p>{esc(extra["command_note"])}</p><p>{esc(extra["config"])}</p></section>')
    w('<section id="beta" class="red"><h2>確かめてほしいこと</h2><ul>' + ''.join(f'<li>{esc(fill(x))}</li>' for x in extra['check']) + '</ul><h3>まだ分かっていないこと、直っていないこと</h3><ul>' + ''.join(f'<li>{esc(fill(x))}</li>' for x in extra['known']) + '</ul></section>')
    w('<section id="terms"><h2>利用規約</h2><ul>' + ''.join(f'<li>{esc(x)}</li>' for x in extra['terms']) + '</ul></section>')
    w(f'</main><footer>忍界絵巻 {esc(info["ver"])}　制作: きそ</footer></body></html>')
    board = Image.new('RGBA', (1280, 128 * ((len(sheet) + 9) // 10)))
    for i, im in enumerate(sheet.values()):
        board.paste(im, (i % 10 * 128, i // 10 * 128))
    board.save(out / 'icons.webp', quality=92, method=6)
    return '\n'.join(H)


def link(s):
    s = esc(s)
    s = re.sub(r'`([^`]+)`', r'<code>\1</code>', s)
    return re.sub(r'(https://[^\s、。）]+)', r'<a href="\1">\1</a>', s)


if __name__ == '__main__':
    main()
