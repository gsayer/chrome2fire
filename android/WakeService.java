package local.chrome2fire;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.IBinder;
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
            if (key == null || !message.equals("launch " + key) || !isPaired(WakeService.this)) {
                socket.close(1008);
                return;
            }
            socket.close(1000);
            startActivity(new Intent(WakeService.this, Receiver.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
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
