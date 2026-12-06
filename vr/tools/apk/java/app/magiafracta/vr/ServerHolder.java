package app.magiafracta.vr;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/** Process-wide game server: bundled files live in assets/www/, listed with their sizes in assets/www.idx. */
final class ServerHolder {
  /** Fixed port: the page origin (and with it the save data in localStorage) stays the same on every launch. */
  static final int PORT = 47615;
  private static AssetHttpServer server;

  private ServerHolder() { }

  /** Starts the server once; returns its port, or -1 (error text in lastError). */
  static synchronized int ensure(Context ctx) {
    if (server != null && server.port() > 0) return server.port();
    try {
      final AssetManager am = ctx.getApplicationContext().getAssets();
      Map<String, Long> sizes = readIndex(am);
      server = new AssetHttpServer(new AssetHttpServer.Source() {
        @Override public InputStream open(String path) throws IOException { return am.open("www/" + path); }
      }, sizes);
      lastError = null;
      return server.start(PORT, 10);
    } catch (IOException e) {
      lastError = String.valueOf(e.getMessage());
      server = null;
      return -1;
    }
  }

  static volatile String lastError;
  /** The game was opened in the browser during this process (MainActivity opens it by itself only once). */
  static volatile boolean openedOnce;

  static synchronized int port() { return server == null ? -1 : server.port(); }

  static synchronized void stop() {
    if (server != null) { server.stop(); server = null; }
  }

  private static Map<String, Long> readIndex(AssetManager am) throws IOException {
    Map<String, Long> m = new HashMap<String, Long>();
    BufferedReader r = new BufferedReader(new InputStreamReader(am.open("www.idx"), "UTF-8"));
    try {
      String line;
      while ((line = r.readLine()) != null) {
        int tab = line.lastIndexOf('\t');
        if (tab <= 0) continue;
        m.put(line.substring(0, tab), Long.valueOf(line.substring(tab + 1).trim()));
      }
    } finally { r.close(); }
    return m;
  }
}
