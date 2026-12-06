package app.magiafracta.vr;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Minimal static file server for the bundled game, bound to the loopback interface only.
 * Plain Java (no Android imports) so it can also be tested on a desktop JVM (tools/apk/test/DesktopServer.java).
 * http://127.0.0.1 is a secure context, so the browser allows WebXR and service workers on it.
 */
public final class AssetHttpServer {
  /** Opens a bundled file by its relative path ("index.html", "assets/x.js"). */
  public interface Source { InputStream open(String path) throws IOException; }

  private final Source source;
  private final Map<String, Long> sizes;   // relative path -> byte length (also the whitelist of servable files)
  private ServerSocket socket;
  private ExecutorService pool;
  private volatile boolean running;
  private int port = -1;

  public AssetHttpServer(Source source, Map<String, Long> sizes) {
    this.source = source;
    this.sizes = sizes;
  }

  public synchronized int port() { return running ? port : -1; }

  /** Binds 127.0.0.1:firstPort (or the next free port among `tries`) and starts serving. Returns the port. */
  public synchronized int start(int firstPort, int tries) throws IOException {
    if (running) return port;
    IOException last = null;
    InetAddress lo = InetAddress.getByName("127.0.0.1");
    for (int i = 0; i < tries; i++) {
      ServerSocket s = new ServerSocket();
      try {
        s.setReuseAddress(true);
        s.bind(new InetSocketAddress(lo, firstPort + i), 64);
        socket = s;
        port = firstPort + i;
        break;
      } catch (IOException e) {
        last = e;
        try { s.close(); } catch (IOException ignored) { }
      }
    }
    if (socket == null) throw last != null ? last : new IOException("no free port");
    running = true;
    pool = Executors.newFixedThreadPool(8);
    final ServerSocket ss = socket;
    Thread t = new Thread(new Runnable() {
      @Override public void run() { acceptLoop(ss); }
    }, "mf-http-accept");
    t.setDaemon(true);
    t.start();
    return port;
  }

  public synchronized void stop() {
    running = false;
    if (socket != null) { try { socket.close(); } catch (IOException ignored) { } socket = null; }
    if (pool != null) { pool.shutdownNow(); pool = null; }
    port = -1;
  }

  private void acceptLoop(ServerSocket ss) {
    while (running) {
      final Socket c;
      try { c = ss.accept(); } catch (IOException e) { if (!running) return; continue; }
      ExecutorService p = pool;
      if (p == null) { closeQuietly(c); return; }
      try {
        p.execute(new Runnable() { @Override public void run() { handle(c); } });
      } catch (RuntimeException e) { closeQuietly(c); }
    }
  }

  private void handle(Socket c) {
    try {
      c.setSoTimeout(20000);
      InputStream in = new BufferedInputStream(c.getInputStream());
      OutputStream out = c.getOutputStream();
      String line = readLine(in);
      if (line == null) return;
      // drain headers (we need none of them)
      for (int n = 0; n < 100; n++) { String h = readLine(in); if (h == null || h.isEmpty()) break; }
      String[] parts = line.split(" ");
      if (parts.length < 2) { status(out, 400, "Bad Request"); return; }
      String method = parts[0];
      boolean head = "HEAD".equals(method);
      if (!head && !"GET".equals(method)) { status(out, 405, "Method Not Allowed"); return; }
      String path = resolve(parts[1]);
      Long len = path == null ? null : sizes.get(path);
      if (len == null) { status(out, 404, "Not Found"); return; }
      StringBuilder hdr = new StringBuilder(256);
      hdr.append("HTTP/1.1 200 OK\r\n")
         .append("Content-Type: ").append(mime(path)).append("\r\n")
         .append("Content-Length: ").append(len.longValue()).append("\r\n")
         .append("Cache-Control: ").append(path.startsWith("assets/") ? "public, max-age=31536000, immutable" : "no-cache").append("\r\n")
         .append("X-Content-Type-Options: nosniff\r\n")
         .append("Connection: close\r\n\r\n");
      out.write(hdr.toString().getBytes("ISO-8859-1"));
      if (!head) {
        InputStream f = source.open(path);
        try {
          byte[] buf = new byte[64 * 1024];
          int r;
          while ((r = f.read(buf)) > 0) out.write(buf, 0, r);
        } finally { f.close(); }
      }
      out.flush();
    } catch (IOException ignored) {
      // client went away
    } finally {
      closeQuietly(c);
    }
  }

  /** Request target -> relative file path, or null when it escapes the root. "/" and directories map to index.html. */
  static String resolve(String target) {
    int q = target.indexOf('?');
    if (q >= 0) target = target.substring(0, q);
    int h = target.indexOf('#');
    if (h >= 0) target = target.substring(0, h);
    String p;
    try { p = URLDecoder.decode(target.replace("+", "%2B"), "UTF-8"); } catch (Exception e) { return null; }
    if (!p.startsWith("/")) return null;
    if (p.contains("\\") || p.contains("\0")) return null;
    for (String seg : p.split("/")) if (seg.equals("..") || seg.equals(".")) return null;
    if (p.endsWith("/")) p = p + "index.html";
    return p.substring(1);
  }

  static String mime(String path) {
    String p = path.toLowerCase();
    if (p.endsWith(".html")) return "text/html; charset=utf-8";
    if (p.endsWith(".js") || p.endsWith(".mjs")) return "text/javascript; charset=utf-8";
    if (p.endsWith(".css")) return "text/css; charset=utf-8";
    if (p.endsWith(".json")) return "application/json; charset=utf-8";
    if (p.endsWith(".webmanifest")) return "application/manifest+json";
    if (p.endsWith(".wasm")) return "application/wasm";
    if (p.endsWith(".glb")) return "model/gltf-binary";
    if (p.endsWith(".gltf")) return "model/gltf+json";
    if (p.endsWith(".png")) return "image/png";
    if (p.endsWith(".jpg") || p.endsWith(".jpeg")) return "image/jpeg";
    if (p.endsWith(".webp")) return "image/webp";
    if (p.endsWith(".svg")) return "image/svg+xml";
    if (p.endsWith(".ico")) return "image/x-icon";
    if (p.endsWith(".ktx2")) return "image/ktx2";
    if (p.endsWith(".mp3")) return "audio/mpeg";
    if (p.endsWith(".ogg")) return "audio/ogg";
    if (p.endsWith(".wav")) return "audio/wav";
    if (p.endsWith(".md") || p.endsWith(".txt")) return "text/plain; charset=utf-8";
    return "application/octet-stream";
  }

  private static void status(OutputStream out, int code, String text) throws IOException {
    byte[] body = (code + " " + text + "\n").getBytes("UTF-8");
    String h = "HTTP/1.1 " + code + " " + text + "\r\nContent-Type: text/plain; charset=utf-8\r\nContent-Length: " + body.length
        + "\r\nConnection: close\r\n\r\n";
    out.write(h.getBytes("ISO-8859-1"));
    out.write(body);
    out.flush();
  }

  /** Reads one CRLF/LF-terminated ASCII line (max 8 KB); null at end of stream. */
  private static String readLine(InputStream in) throws IOException {
    StringBuilder sb = new StringBuilder(128);
    int b;
    while ((b = in.read()) >= 0) {
      if (b == '\n') break;
      if (b != '\r') sb.append((char) b);
      if (sb.length() > 8192) throw new IOException("line too long");
    }
    if (b < 0 && sb.length() == 0) return null;
    return sb.toString();
  }

  private static void closeQuietly(Socket s) { try { s.close(); } catch (IOException ignored) { } }
}
