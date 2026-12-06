package app.magiafracta.vr;

import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.IBinder;

/**
 * Keeps the process (and with it the game server) alive while Meta Quest Browser is in front, by running as a
 * foreground service. API 26+ calls go through reflection because the build compiles against API 23.
 */
public class ServerService extends Service {
  private static final String CHANNEL = "mf-server";

  @Override
  public int onStartCommand(Intent intent, int flags, int startId) {
    startForegroundCompat();
    new Thread(new Runnable() {
      @Override public void run() { ServerHolder.ensure(getApplicationContext()); }
    }, "mf-server-start").start();
    return START_STICKY;
  }

  @Override
  public void onDestroy() {
    ServerHolder.stop();
    super.onDestroy();
  }

  @Override
  public IBinder onBind(Intent intent) { return null; }

  @SuppressWarnings("deprecation")
  private void startForegroundCompat() {
    try {
      Notification.Builder b;
      if (Build.VERSION.SDK_INT >= 26) {
        Class<?> chC = Class.forName("android.app.NotificationChannel");
        Object ch = chC.getConstructor(String.class, CharSequence.class, int.class)
            .newInstance(CHANNEL, "ゲームサーバー", 2 /* NotificationManager.IMPORTANCE_LOW */);
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationManager.class.getMethod("createNotificationChannel", chC).invoke(nm, ch);
        b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(this, CHANNEL);
      } else {
        b = new Notification.Builder(this);
      }
      b.setContentTitle("MAGIA FRACTA")
       .setContentText("ゲームを動かしています（終了はアプリの「終了する」から）")
       .setSmallIcon(getApplicationInfo().icon)
       .setOngoing(true);
      startForeground(1, b.build());
    } catch (Exception e) {
      // without a notification the service still runs (lower priority); the game keeps working from the browser cache
    }
  }

  /** Context.startForegroundService on API 26+, startService before. */
  static void start(Context ctx) {
    Intent i = new Intent(ctx, ServerService.class);
    try {
      if (Build.VERSION.SDK_INT >= 26) {
        Context.class.getMethod("startForegroundService", Intent.class).invoke(ctx, i);
        return;
      }
    } catch (Exception ignored) { }
    try { ctx.startService(i); } catch (Exception ignored) { }
  }

  static void stop(Context ctx) {
    try { ctx.stopService(new Intent(ctx, ServerService.class)); } catch (Exception ignored) { }
    ServerHolder.stop();
  }
}
