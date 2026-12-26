package local.chrome2fire;

import java.net.InetSocketAddress;
import java.security.SecureRandom;
import java.util.UUID;
import org.java_websocket.WebSocket;
import org.java_websocket.exceptions.WebsocketNotConnectedException;
import org.java_websocket.handshake.ClientHandshake;
import org.java_websocket.server.WebSocketServer;

final class LocalServer extends WebSocketServer {
    private final Receiver receiver;
    private final String code = Integer.toString(100000 + new SecureRandom().nextInt(900000));
    private final String key;
    private WebSocket active;
    private int attempts;

    LocalServer(Receiver receiver, String address) {
        super(new InetSocketAddress(address, 8789), 1);
        this.receiver = receiver;
        android.content.SharedPreferences prefs = receiver.getSharedPreferences("pairing", 0);
        key = prefs.getString("key", UUID.randomUUID().toString());
        prefs.edit().putString("key", key).apply();
        setReuseAddr(true);
        setMaxPendingConnections(4);
    }

    @Override public void onStart() {
        receiver.showPairing(this, code);
    }

    @Override public void onOpen(WebSocket socket, ClientHandshake handshake) {
        if (!handshake.getFieldValue("Origin").startsWith("chrome-extension://")) {
            socket.close(1008);
            return;
        }
        socket.send("hello");
    }

    @Override public synchronized void onMessage(WebSocket socket, String message) {
        if (message.length() > 100000) {
            socket.close(1009);
            return;
        }
        if (socket != active) {
            if (active != null) {
                socket.send("busy");
                socket.close();
            } else if (message.equals("auth " + key) || (attempts < 5 && message.equals("auth " + code))) {
                active = socket;
                if (!WakeService.isPaired(receiver)) {
                    receiver.getSharedPreferences("pairing", 0).edit().putBoolean("paired", true).apply();
                    WakeService.start(receiver);
                }
                socket.send("key " + key);
                receiver.connected(this);
            } else {
                if (message.matches("auth [0-9]{6}")) attempts++;
                socket.send(attempts >= 5 ? "locked" : "pair");
                socket.close();
            }
            return;
        }
        receiver.command(socket, message, value -> {
            if (socket.isOpen()) socket.send(value);
        });
    }

    synchronized boolean isActive(Object source) {
        return active == source;
    }

    synchronized boolean stopCasting() {
        if (active == null) return false;
        WebSocket socket = active;
        active = null;
        try {
            socket.send("stop");
            socket.close(1000, "stop");
        } catch (WebsocketNotConnectedException ignored) {
            // The connection dropped while the user pressed Back.
        }
        receiver.showPairing(this, code);
        return true;
    }

    @Override public synchronized void onClose(WebSocket socket, int code, String reason, boolean remote) {
        if (active == socket) {
            active = null;
            receiver.showPairing(this, this.code);
        }
    }

    @Override public void onError(WebSocket socket, Exception error) {
        if (socket == null) receiver.failed(this);
    }
}
