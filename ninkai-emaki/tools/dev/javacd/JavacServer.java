import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

/**
 * 常駐コンパイラ。javac は起動直後が一番遅いので、1つを温めたまま全員で使い回す（全体ビルドの計算量が約5分の1になる）。
 * 起動と呼び出しは tools/dev/javac.py が行う。30分使われなければ自分で終わる。
 * 依頼: 引数の個数と引数（@ファイル可）。返事: 終了コードと出力。
 */
public final class JavacServer {
    private static final AtomicInteger busy = new AtomicInteger();
    private static volatile long last = System.nanoTime();

    public static void main(String[] a) throws Exception {
        Path sock = Path.of(a[0]);
        Files.deleteIfExists(sock);
        JavaCompiler javac = ToolProvider.getSystemJavaCompiler();
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try (ServerSocketChannel server = ServerSocketChannel.open(StandardProtocolFamily.UNIX)) {
            server.bind(UnixDomainSocketAddress.of(sock));
            Thread idle = new Thread(() -> {
                while (busy.get() > 0 || System.nanoTime() - last < 1_800_000_000_000L) {
                    try {
                        Thread.sleep(20_000);
                    } catch (InterruptedException e) {
                        return;
                    }
                }
                try {
                    Files.deleteIfExists(sock);
                } catch (Exception ignored) {
                }
                System.exit(0);
            });
            idle.setDaemon(true);
            idle.start();
            while (true) {
                SocketChannel c = server.accept();
                busy.incrementAndGet();
                pool.execute(() -> {
                    try (c) {
                        serve(javac, c);
                    } catch (Throwable t) {
                        t.printStackTrace();
                    } finally {
                        last = System.nanoTime();
                        busy.decrementAndGet();
                    }
                });
            }
        }
    }

    private static void serve(JavaCompiler javac, SocketChannel c) throws Exception {
        DataInputStream in = new DataInputStream(Channels.newInputStream(c));
        List<String> opts = new ArrayList<>();
        List<Path> files = new ArrayList<>();
        int n = in.readInt();
        for (int i = 0; i < n; i++) {
            String s = new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
            if (s.startsWith("@")) for (String f : Files.readAllLines(Path.of(s.substring(1)))) {
                if (!f.isBlank()) files.add(Path.of(f));
            }
            else if (s.endsWith(".java")) files.add(Path.of(s));
            else if (!s.startsWith("-J")) opts.add(s);
        }
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        int code;
        try (PrintWriter out = new PrintWriter(new OutputStreamWriter(buf, StandardCharsets.UTF_8));
             StandardJavaFileManager fm = javac.getStandardFileManager(null, Locale.ENGLISH, StandardCharsets.UTF_8)) {
            Iterable<? extends JavaFileObject> units = fm.getJavaFileObjectsFromPaths(files);
            code = javac.getTask(out, fm, null, opts, null, units).call() ? 0 : 1;
        } catch (Throwable t) {
            buf.writeBytes(("[javacd] " + t + "\n").getBytes(StandardCharsets.UTF_8));
            code = 99; // 呼び出し側が普通の javac でやり直す
        }
        DataOutputStream o = new DataOutputStream(Channels.newOutputStream(c));
        o.writeInt(code);
        o.writeInt(buf.size());
        buf.writeTo(o);
        o.flush();
    }
}
