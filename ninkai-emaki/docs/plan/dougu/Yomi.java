import java.io.*; import java.util.*; import java.util.stream.*; import java.util.zip.*; import java.util.concurrent.atomic.*;
import net.minecraft.client.sounds.JOrbisAudioStream;
public class Yomi {
    public static void main(String[] a) throws Exception {
        try (ZipFile z = new ZipFile(a[0]); ZipFile o = new ZipFile(a[1])) {
            byte[][] heads = new byte[10][];
            List<String> lines = new BufferedReader(new InputStreamReader(z.getInputStream(z.getEntry("oto/mokuroku.txt")), "UTF-8")).lines().toList();
            for (int i = 0; i < 10; i++) if (z.getEntry("oto/atama" + i) != null) heads[i] = z.getInputStream(z.getEntry("oto/atama" + i)).readAllBytes();
            AtomicInteger bad = new AtomicInteger(), ok = new AtomicInteger(); DoubleAdder sec = new DoubleAdder();
            lines.parallelStream().forEach(l -> {
                String n = l.substring(2);
                try {
                    double[] p = yomu(new SequenceInputStream(new ByteArrayInputStream(heads[l.charAt(0) - '0']), z.getInputStream(z.getEntry("oto/" + n + ".oto"))));
                    double[] q = yomu(o.getInputStream(o.getEntry("assets/ninkai/sounds/" + n + ".ogg")));
                    sec.add(p[0]);
                    double db = 20 * Math.log10((p[1] + 1e-9) / (q[1] + 1e-9));
                    if (Math.abs(p[0] - q[0]) > 0.003 || Math.abs(db) > 1.05 || p[2] != q[2] || p[0] <= 0) { bad.incrementAndGet(); System.out.printf("違う %s 秒 %.4f/%.4f 大きさ %.2fdB%n", n, p[0], q[0], db); } else ok.incrementAndGet();
                } catch (Throwable x) { bad.incrementAndGet(); System.out.println("読めない " + n + " " + x); }
            });
            System.out.printf("読めた %d 悪い %d 合わせて %.0f 秒%n", ok.get(), bad.get(), sec.sum());
        }
    }
    static double[] yomu(InputStream in) throws IOException {
        try (var s = new JOrbisAudioStream(in)) {
            var f = s.getFormat(); long[] n = {0}; double[] e = {0};
            while (s.readChunk(v -> { n[0]++; e[0] += v * v; })) {}
            return new double[]{n[0] / (double) f.getChannels() / f.getSampleRate(), Math.sqrt(e[0] / Math.max(1, n[0])), f.getChannels()};
        }
    }
}
