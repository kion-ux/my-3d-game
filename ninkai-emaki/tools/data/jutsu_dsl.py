"""忍術マスターの記述用DSL。jutsu_master_*.py が使う。"""
ENTRIES = []
_school = None


def S(school):
    global _school
    _school = school


def _type(kind, **kw):
    return dict(type=kind, **kw)


I = _type('INSTANT')


def C(n): return _type('CHARGE', charge=n)
def H(n, u): return _type('CHANNEL', channel=n, upkeep=u)
def T(u): return _type('TOGGLE', upkeep=u)
def M(u): return _type('MODE', upkeep=u)


def J(name, ja, yomi, en, rank, cast, chakra, cooldown, pose, ai, desc, brief):
    ENTRIES.append(dict(id=f'{_school}/{name}', school=_school, name=name, ja=ja, yomi=yomi, en=en, rank=rank,
                        **cast, chakra=chakra, cooldown=cooldown, pose=pose, ai=list(ai), desc=desc, brief=brief))
