package dev.shirushi.engine.rig;

import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * 骨の木。座標は模型の絶対座標[px]（16px=1ブロック）、上+Y・正面+Z・右手側-X。
 * 親は必ず子より先に並ぶ。
 */
public final class Skeleton {
    public final String[] names;
    public final int[] parent;
    public final Vector3f[] pivot;
    /** 休めの姿勢での回転（親に対して）。 */
    public final Quaternionf[] bind;
    private final Object2IntOpenHashMap<String> index = new Object2IntOpenHashMap<>();

    private Skeleton(List<String> n, List<Integer> p, List<Vector3f> v, List<Quaternionf> b) {
        names = n.toArray(String[]::new);
        parent = p.stream().mapToInt(Integer::intValue).toArray();
        pivot = v.toArray(Vector3f[]::new);
        bind = b.toArray(Quaternionf[]::new);
        index.defaultReturnValue(-1);
        for (int i = 0; i < names.length; i++) index.put(names[i], i);
    }

    public int size() { return names.length; }

    /** なければ -1。 */
    public int find(String name) { return index.getInt(name); }

    public int bone(String name) {
        int i = find(name);
        if (i < 0) throw new IllegalArgumentException("骨がありません: " + name);
        return i;
    }

    /** bone とその子孫すべてに印を付ける（上半身だけ動かす、など）。 */
    public float[] mask(String... roots) {
        float[] m = new float[size()];
        for (String r : roots) { int i = find(r); if (i >= 0) m[i] = 1; }
        for (int i = 0; i < m.length; i++) if (parent[i] >= 0 && m[parent[i]] > 0) m[i] = Math.max(m[i], m[parent[i]]);
        return m;
    }

    public static Builder builder() { return new Builder(); }

    public static final class Builder {
        private final List<String> n = new ArrayList<>();
        private final List<Integer> p = new ArrayList<>();
        private final List<Vector3f> v = new ArrayList<>();
        private final List<Quaternionf> b = new ArrayList<>();

        public Builder bone(String name, String parent, float x, float y, float z) { return bone(name, parent, x, y, z, new Quaternionf()); }

        public Builder bone(String name, String parent, float x, float y, float z, Quaternionf bind) {
            if (n.contains(name)) throw new IllegalArgumentException("骨の名前が重複: " + name);
            int pi = parent == null ? -1 : n.indexOf(parent);
            if (parent != null && pi < 0) throw new IllegalArgumentException(name + " の親 " + parent + " が先に定義されていません");
            n.add(name); p.add(pi); v.add(new Vector3f(x, y, z)); b.add(bind);
            return this;
        }

        public Skeleton build() { return new Skeleton(n, p, v, b); }
    }
}
