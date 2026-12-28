"""アイコンの登録。各系統のファイルで @icon('katon/hibana') を付けた関数が Icon を返す。"""
SCHOOLS = ['katon', 'futon', 'raiton', 'doton', 'suiton', 'kuchiyose', 'mokuton', 'taijutsu', 'eiton', 'hyoton', 'saton', 'fuuin',
           'yoton', 'ninpo', 'doujutsu', 'kenjutsu', 'hiden']
ICONS = {}


def icon(key):
    def deco(f):
        ICONS[key] = f
        return f
    return deco
