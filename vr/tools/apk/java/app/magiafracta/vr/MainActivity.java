package app.magiafracta.vr;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Launcher panel: starts the bundled game server and opens the game in Meta Quest Browser (WebXR runs there).
 * Pressing 「VRで遊ぶ」 in the browser enters VR.
 */
public class MainActivity extends Activity {
  private static final String QUEST_BROWSER = "com.oculus.browser";
  private TextView status;
  private Button openBtn;
  private boolean autoOpen;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    // open the browser by itself only on the first launch of this process (a relaunch must not reload a running match)
    autoOpen = saved == null && !ServerHolder.openedOnce;
    setContentView(buildUi());
    ServerService.start(this);
    waitForServer();
  }

  private View buildUi() {
    LinearLayout root = new LinearLayout(this);
    root.setOrientation(LinearLayout.VERTICAL);
    root.setGravity(Gravity.CENTER);
    root.setBackgroundColor(Color.rgb(13, 11, 20));
    int pad = dp(32);
    root.setPadding(pad, pad, pad, pad);

    TextView title = new TextView(this);
    title.setText("MAGIA FRACTA");
    title.setTextColor(Color.rgb(242, 196, 109));
    title.setTextSize(40);
    title.setTypeface(Typeface.SERIF, Typeface.BOLD);
    title.setGravity(Gravity.CENTER);
    root.addView(title);

    TextView sub = new TextView(this);
    sub.setText("マギア・フラクタ ― 世界を砕く物理魔法");
    sub.setTextColor(Color.rgb(244, 236, 220));
    sub.setTextSize(18);
    sub.setGravity(Gravity.CENTER);
    sub.setPadding(0, dp(4), 0, dp(20));
    root.addView(sub);

    status = new TextView(this);
    status.setText("準備中…");
    status.setTextColor(Color.rgb(200, 192, 210));
    status.setTextSize(16);
    status.setGravity(Gravity.CENTER);
    status.setPadding(0, 0, 0, dp(20));
    root.addView(status);

    openBtn = button("ゲームを開く");
    openBtn.setEnabled(false);
    openBtn.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { openGame(); }
    });
    root.addView(openBtn);

    Button alt = button("開かないときはこちら");
    alt.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { openViaSystem(); }
    });
    root.addView(alt);

    Button quit = button("終了する");
    quit.setOnClickListener(new View.OnClickListener() {
      @Override public void onClick(View v) { ServerService.stop(MainActivity.this); finish(); }
    });
    root.addView(quit);

    TextView note = new TextView(this);
    note.setText("ブラウザが開いたら「VRで遊ぶ」を押してください。\nゲームはこのアプリの中のファイルから動きます（オンライン対戦のみインターネットが必要）。");
    note.setTextColor(Color.rgb(150, 142, 160));
    note.setTextSize(14);
    note.setGravity(Gravity.CENTER);
    note.setPadding(0, dp(20), 0, 0);
    root.addView(note);
    return root;
  }

  private Button button(String text) {
    Button b = new Button(this);
    b.setText(text);
    b.setTextSize(20);
    b.setAllCaps(false);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(320), LinearLayout.LayoutParams.WRAP_CONTENT);
    lp.topMargin = dp(8);
    b.setLayoutParams(lp);
    return b;
  }

  private void waitForServer() {
    new Thread(new Runnable() {
      @Override public void run() {
        final int port = ServerHolder.ensure(getApplicationContext());
        runOnUiThread(new Runnable() {
          @Override public void run() {
            if (isFinishing()) return;
            if (port > 0) {
              status.setText("準備完了");
              openBtn.setEnabled(true);
              if (autoOpen) { autoOpen = false; openGame(); }
            } else {
              status.setText("起動に失敗しました: " + ServerHolder.lastError);
            }
          }
        });
      }
    }, "mf-wait-server").start();
  }

  private void openGame() {
    int port = ServerHolder.port();
    if (port <= 0) { ServerService.start(this); waitForServer(); return; }
    Uri uri = Uri.parse("http://127.0.0.1:" + port + "/");
    Intent v = new Intent(Intent.ACTION_VIEW, uri);
    v.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    v.putExtra("com.android.browser.application_id", getPackageName());   // reuse one tab per launch
    v.setPackage(QUEST_BROWSER);
    try {
      startActivity(v);
      ServerHolder.openedOnce = true;
    } catch (ActivityNotFoundException e) {
      if (openViaSystem()) return;
      v.setPackage(null);                                                 // not on Quest: any browser
      try { startActivity(v); ServerHolder.openedOnce = true; } catch (ActivityNotFoundException e2) { status.setText("ブラウザが見つかりません"); }
    }
  }

  /** Meta's documented system deep link into the browser (fallback when the direct browser intent does not open). */
  private boolean openViaSystem() {
    int port = ServerHolder.port();
    if (port <= 0) { ServerService.start(this); waitForServer(); return false; }
    try {
      Intent i = getPackageManager().getLaunchIntentForPackage("com.oculus.vrshell");
      if (i == null) { status.setText("システムのブラウザ起動が使えません。ブラウザで http://127.0.0.1:" + port + "/ を開いてください"); return false; }
      i.putExtra("intent_data", Uri.parse("systemux://browser"));
      i.putExtra("uri", "http://127.0.0.1:" + port + "/");
      i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
      startActivity(i);
      ServerHolder.openedOnce = true;
      return true;
    } catch (Exception e) {
      status.setText("ブラウザで http://127.0.0.1:" + port + "/ を開いてください");
      return false;
    }
  }

  private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
