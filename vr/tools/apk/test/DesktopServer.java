import app.magiafracta.vr.AssetHttpServer;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.HashMap;
import java.util.Map;

/** Desktop harness for the APK's server (tests/apk.cjs): java DesktopServer <wwwDir> <indexFile> <port> */
public class DesktopServer {
  public static void main(String[] args) throws Exception {
    final File www = new File(args[0]);
    Map<String, Long> sizes = new HashMap<String, Long>();
    BufferedReader r = new BufferedReader(new InputStreamReader(new FileInputStream(args[1]), "UTF-8"));
    String line;
    while ((line = r.readLine()) != null) {
      int tab = line.lastIndexOf('\t');
      if (tab > 0) sizes.put(line.substring(0, tab), Long.valueOf(line.substring(tab + 1).trim()));
    }
    r.close();
    AssetHttpServer s = new AssetHttpServer(new AssetHttpServer.Source() {
      @Override public InputStream open(String path) throws IOException { return new FileInputStream(new File(www, path)); }
    }, sizes);
    int port = s.start(Integer.parseInt(args[2]), 10);
    System.out.println("READY " + port);
    System.out.flush();
    Thread.sleep(Long.MAX_VALUE);
  }
}
