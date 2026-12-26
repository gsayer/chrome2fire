package local.chrome2fire;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
import android.os.PowerManager;
import android.util.Log;
import java.net.InetSocketAddress;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

// Keep only the launch listener alive when the TV activity is closed.
public final class WakeService extends Service {
    private static final String CHANNEL = "launch";
    private Listener listener;

    public static final class Startup extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            if (isPaired(context)) start(context);
        }
    }

    static boolean isPaired(Context context) {
        return context.getSharedPreferences("pairing", 0).getBoolean("paired", false);
    }

    static void start(Context context) {
        context.startForegroundService(new Intent(context, WakeService.class));
    }

    static boolean awake(Context context) {
        return context.getSystemService(PowerManager.class).isInteractive();
    }

    @SuppressWarnings("deprecation") // Fire OS 7 can keep an already-created Activity asleep.
    static void launch(Context context) {
        if (!awake(context)) {
            PowerManager power = context.getSystemService(PowerManager.class);
            power.newWakeLock(PowerManager.SCREEN_BRIGHT_WAKE_LOCK | PowerManager.ACQUIRE_CAUSES_WAKEUP,
                "Chrome2Fire:Cast").acquire(5000);
        }
        context.startActivity(new Intent(context, Receiver.class)
            .putExtra("wake", true).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    @Override public void onCreate() {
        super.onCreate();
        NotificationManager manager = getSystemService(NotificationManager.class);
        manager.createNotificationChannel(new NotificationChannel(
            CHANNEL, "Chrome2Fire", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, new Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("Chrome2Fire")
            .setContentText("Prêt à recevoir une demande de diffusion depuis Chrome.")
            .build());
        listener = new Listener();
        listener.start();
    }

    @Override public int onStartCommand(Intent intent, int flags, int id) {
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public void onDestroy() {
        new Thread(() -> {
            try { listener.stop(500); } catch (InterruptedException ignored) {}
        }).start();
        super.onDestroy();
    }

    private final class Listener extends WebSocketServer {
        Listener() {
            super(new InetSocketAddress(8791), 1);
            setReuseAddr(true);
            setMaxPendingConnections(4);
        }

        @Override public void onOpen(WebSocket socket, ClientHandshake handshake) {
            if (!socket.getRemoteSocketAddress().getAddress().isSiteLocalAddress()
                    || !"chrome-extension://gceoefmjenfafeeliodlgkjmckeobgnf".equals(handshake.getFieldValue("Origin"))) {
                socket.close(1008);
            }
        }

        @Override public void onMessage(WebSocket socket, String message) {
            String key = getSharedPreferences("pairing", 0).getString("key", null);
            boolean wake = message.equals("launch " + key);
            if (key == null || (!wake && !message.equals("awake-only " + key)) || !isPaired(WakeService.this)) {
                socket.close(1008);
                return;
            }
            if (!wake && !awake(WakeService.this)) {
                socket.close(1000, "sleeping");
                return;
            }
            socket.close(1000);
            launch(WakeService.this);
        }

        @Override public void onStart() {}
        @Override public void onClose(WebSocket socket, int code, String reason, boolean remote) {}
        @Override public void onError(WebSocket socket, Exception error) {
            if (socket == null) {
                Log.e("Chrome2Fire", "Lancement automatique", error);
                stopSelf();
            }
        }
    }
}
