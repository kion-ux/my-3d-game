"""音の取り込み (SourceAssets/Audio -> /Game/TideWall/Audio)。減衰は C++ が実行時に作る"""
import unreal

import tw_common as tw

RULES = 1


def build(state, force=False):
    r = tw.report()
    facts = {}
    for name, data in (tw.read_json("Audio", "audio.json") or {}).items():
        for file in data.get("files", [name]):
            facts[file] = data
    todo = []
    for path in tw.files("Audio", ".wav"):
        name = tw.stem(path)
        data = facts.get(name)
        if data is None:
            r.warn(f"{name}.wav is not listed in audio.json")
            data = {"loop": name.endswith("_Loop"), "class": "music" if name.startswith("M_") else "world"}
        mark = tw.signature(path, RULES, data["loop"], data["class"])
        if force or not state.fresh(f"{tw.AUDIO}/{name}", mark):
            todo.append((path, name, data, mark))
        else:
            r.count("sounds kept")
    groups = {"music": unreal.SoundGroup.SOUNDGROUP_MUSIC, "ui": unreal.SoundGroup.SOUNDGROUP_UI}
    with tw.progress(len(todo), "音") as step:
        for first in range(0, len(todo), 20):
            part = todo[first:first + 20]
            step(f"{first + len(part)}/{len(todo)}", len(part))
            with r.guard("sounds " + part[0][1]):
                got = tw.import_files([(path, tw.AUDIO, name) for path, name, _, _ in part])
                for _, name, data, mark in part:
                    wave = got.get(name)
                    if not isinstance(wave, unreal.SoundWave):
                        continue
                    tw.props(wave, looping=bool(data["loop"]), sound_group=groups.get(data["class"], unreal.SoundGroup.SOUNDGROUP_EFFECTS))
                    tw.save(wave)
                    state.done(f"{tw.AUDIO}/{name}", mark)
                    r.count("sounds imported")
            state.save()
