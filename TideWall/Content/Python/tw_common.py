"""共通の道具: 場所、記録、失敗の収集、プロパティ設定、差分判定"""
import contextlib
import json
import os
import time
import traceback

import unreal

PROJECT = os.path.abspath(unreal.Paths.convert_relative_path_to_full(unreal.Paths.project_dir()))
SOURCE = os.path.join(PROJECT, "SourceAssets")
SAVED = os.path.join(PROJECT, "Saved", "TideWall")

GAME = "/Game/TideWall"
MESHES, MATERIALS, TEXTURES = GAME + "/Meshes", GAME + "/Materials", GAME + "/Textures"
AUDIO, INPUT, MAPS = GAME + "/Audio", GAME + "/Input", GAME + "/Maps"
MAP = MAPS + "/L_Hohenwehr"

EAL = unreal.EditorAssetLibrary
MEL = unreal.MaterialEditingLibrary


# ---------------------------------------------------------------- 記録
class Report:
    """1 回の構築の結果。失敗しても残りを続け、最後にまとめて知らせる"""

    def __init__(self):
        self.errors, self.warnings, self.counts = [], [], {}
        self.started = time.time()
        os.makedirs(SAVED, exist_ok=True)
        with contextlib.suppress(OSError):                     # 結果のファイルが無い = 途中で止まった、とバッチが判断する
            os.remove(os.path.join(SAVED, "build_result.txt"))
        self.path = os.path.join(SAVED, "build.log")
        self._out = open(self.path, "w", encoding="utf-8")
        self._line("INFO", f"TIDEWALL build, engine {unreal.SystemLibrary.get_engine_version()}")

    def _line(self, level, text):
        self._out.write(f"{time.strftime('%H:%M:%S')} {level:5} {text}\n")
        self._out.flush()

    def info(self, text):
        self._line("INFO", text)
        unreal.log("[TIDEWALL] " + text)

    def warn(self, text):
        self.warnings.append(text)
        self._line("WARN", text)
        unreal.log_warning("[TIDEWALL] " + text)

    def error(self, text):
        self.errors.append(text)
        self._line("ERROR", text)
        unreal.log_error("[TIDEWALL] " + text)

    def count(self, key, n=1):
        self.counts[key] = self.counts.get(key, 0) + n

    @contextlib.contextmanager
    def guard(self, what):
        """中で起きた例外を記録して先へ進む"""
        try:
            yield
        except Cancelled:
            raise
        except Exception as e:  # noqa: BLE001  1 つの失敗で全体を止めない
            self.error(f"{what}: {e}")
            self._line("TRACE", traceback.format_exc())

    def close(self):
        """結果を 1 行目に書いたファイルを残す。Tools のバッチはこれを読んで成否を判断する"""
        head = "ERROR" if self.errors else "WARN" if self.warnings else "OK"
        lines = [head, f"seconds {time.time() - self.started:.0f}"]
        lines += [f"count {k} {v}" for k, v in sorted(self.counts.items())]
        lines += ["error " + e for e in self.errors] + ["warning " + w for w in self.warnings]
        with open(os.path.join(SAVED, "build_result.txt"), "w", encoding="utf-8") as f:
            f.write("\n".join(lines) + "\n")
        for line in lines:
            self._line("END", line)
        self._out.close()
        return head


class Cancelled(Exception):
    """進行表示の「キャンセル」が押された"""


R = None


def begin():
    global R
    R = Report()
    return R


def report():
    return R if R is not None else begin()


@contextlib.contextmanager
def progress(total, title):
    """進行表示。返す関数を 1 件ごとに呼ぶ"""
    with unreal.ScopedSlowTask(max(1, total), title) as task:
        task.make_dialog(True)

        def step(text, amount=1):
            if task.should_cancel():
                raise Cancelled(title)
            task.enter_progress_frame(amount, f"{title}  {text}")

        yield step


# ---------------------------------------------------------------- 設定の書き込み
def sp(target, value, *names):
    """最初に見つかった名前で書き込む。版によって名前が違うものだけ複数渡す"""
    last = None
    for name in names:
        try:
            target.set_editor_property(name, value)
            return True
        except Exception as e:  # noqa: BLE001
            last = e
    report().warn(f"{type(target).__name__}.{'/'.join(names)} could not be set: {last}")
    return False


def props(target, **values):
    """まとめて書き込む。アセットの作り直しが 1 回で済むよう、まず一括で試す"""
    if isinstance(target, unreal.Object):
        try:
            target.set_editor_properties(values)
            return
        except Exception:  # noqa: BLE001  どの名前が悪いかは個別に試して記録する
            pass
    for name, value in values.items():
        sp(target, value, name)


def cvar(command):
    world = unreal.get_editor_subsystem(unreal.UnrealEditorSubsystem).get_editor_world()
    unreal.SystemLibrary.execute_console_command(world, command)


# ---------------------------------------------------------------- アセット
def load(path):
    return EAL.load_asset(path) if EAL.does_asset_exist(path) else None


def make(name, folder, cls, factory):
    """あれば読み、無ければ作る"""
    path = f"{folder}/{name}"
    have = load(path)
    if have is not None:
        if isinstance(have, cls):
            return have
        report().warn(f"{path} is a {type(have).__name__}, replacing it")
        EAL.delete_asset(path)
    asset = unreal.AssetToolsHelpers.get_asset_tools().create_asset(name, folder, cls, factory)
    if asset is None:
        raise RuntimeError("create_asset failed: " + path)
    return asset


def save(asset):
    if not EAL.save_loaded_asset(asset, False):
        report().error(f"could not save {asset.get_path_name()}")


def import_files(items, options=None, replace_settings=True):
    """[(ファイル, フォルダー, 名前)] を取り込む。options は 1 件ごとに新しい設定を返す関数。{名前: アセット} を返す"""
    tasks = []
    for path, folder, name in items:
        task = unreal.AssetImportTask()
        props(task, filename=path, destination_path=folder, destination_name=name, automated=True,
              replace_existing=True, replace_existing_settings=replace_settings, save=False, async_=False)
        if options is not None:
            sp(task, options(), "options")
        tasks.append(task)
    unreal.AssetToolsHelpers.get_asset_tools().import_asset_tasks(tasks)
    done = {}
    for (path, folder, name), task in zip(items, tasks):
        asset = load(f"{folder}/{name}")
        if asset is None:
            # Interchange が別の名前を付けたときは、取り込んだものを正しい名前へ直す
            for made in task.get_editor_property("imported_object_paths"):
                made = str(made).split(".")[0]
                if made != f"{folder}/{name}" and EAL.rename_asset(made, f"{folder}/{name}"):
                    asset = load(f"{folder}/{name}")
                    break
        if asset is None:
            report().error(f"import failed: {os.path.relpath(path, PROJECT)}")
        else:
            done[name] = asset
    return done


# ---------------------------------------------------------------- 元データと差分
def read_json(*parts):
    """SourceAssets からの相対パス。無ければ None"""
    path = os.path.join(SOURCE, *parts)
    if not os.path.isfile(path):
        return None
    with open(path, encoding="utf-8") as f:
        return json.load(f)


def files(folder, *extensions):
    """SourceAssets/<folder> 以下を再帰的に探す。名前順の絶対パス"""
    found = []
    for base, dirs, names in os.walk(os.path.join(SOURCE, folder)):
        dirs.sort()
        found += [os.path.join(base, n) for n in names if n.lower().endswith(extensions)]
    return sorted(found, key=lambda p: os.path.basename(p).lower())


def stem(path):
    return os.path.splitext(os.path.basename(path))[0]


def signature(path, *rules):
    """元ファイルと取り込み規則の印。どちらかが変われば取り込み直す"""
    info = os.stat(path)
    return "|".join([str(info.st_size), str(int(info.st_mtime)), *map(str, rules)])


class State:
    """前回どの元データから作ったか (Saved/TideWall/build_state.json)"""

    def __init__(self):
        self.path = os.path.join(SAVED, "build_state.json")
        self.data = {}
        with contextlib.suppress(OSError, ValueError):
            with open(self.path, encoding="utf-8") as f:
                self.data = json.load(f)

    def fresh(self, asset_path, mark):
        return self.data.get(asset_path) == mark and EAL.does_asset_exist(asset_path)

    def done(self, asset_path, mark):
        self.data[asset_path] = mark

    def save(self):
        os.makedirs(SAVED, exist_ok=True)
        with open(self.path + ".new", "w", encoding="utf-8") as f:
            json.dump(self.data, f, indent=0, sort_keys=True)
        os.replace(self.path + ".new", self.path)              # 書いている途中で落ちても、前の記録が残る


# ---------------------------------------------------------------- 幾何
def vec(v):
    return unreal.Vector(float(v[0]), float(v[1]), float(v[2]))


def color(c, a=1.0):
    return unreal.LinearColor(float(c[0]), float(c[1]), float(c[2]), float(a))


def sun():
    """太陽と空の値。sun.json が無いうちは街の設計値 (仰角 18 度、大堰へ向かって左後ろ) を使う"""
    data = read_json("Data", "sun.json") or {}
    to_sun = data.get("dir_to_sun_ue", [-0.620, 0.720, 0.309])
    size = sum(c * c for c in to_sun) ** 0.5
    return {"to_sun": [c / size for c in to_sun],
            "horizon": data.get("horizon_linear", [0.62, 0.52, 0.40]),
            "zenith": data.get("zenith_linear", [0.16, 0.24, 0.38])}
