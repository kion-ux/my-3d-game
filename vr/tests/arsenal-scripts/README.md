# Behaviour scripts for tests/arsenal.cjs (one file per content batch)

Each `*.cjs` file here exports a map `id -> script string`, merged at the start of `tests/arsenal.cjs` after its
in-file `EX` table. Own ONE file per batch (e.g. `spells-time.cjs` for `src/arsenal/content/spells-time.js`), so
batch agents never edit the same lines. An id scripted twice (in two files, or here and in the in-file table) fails
the run; a script for an id that is not in the catalogue fails too. Scripts of ids that have no content def yet are
skipped (only selected, registered ids run).

```js
// tests/arsenal-scripts/spells-time.cjs
module.exports = {
  // body of new Function('W', 'g', 'G', 'ok', code); right hand equipped with the id, dummy at 6 m, W.tel reset
  tardy_dome: `G.mouse(0, true); W.step(2); G.mouse(0, false); W.secs(0.5); ok(g.arsenal.entities.size > 0, 'dome up');`,
};
```

Run only your batch: `timeout 900 nice -n 10 node tests/arsenal.cjs --only id1,id2 [--scripts-only] [--shots]`.
Whole arsenal at ~300 entries: three shards `--shard 1/3`, `--shard 2/3`, `--shard 3/3` (one at a time).
