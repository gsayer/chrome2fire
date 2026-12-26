package local.chrome2fire;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import org.webrtc.*;
import java.util.Collections;
import java.util.function.Consumer;
import android.os.Bundle;
import android.util.Log;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;


public final class Receiver extends Activity {
    private SurfaceViewRenderer video;
    private EglBase egl;
    private PeerConnectionFactory factory;
    private Session session;
    private TextView status;
    private PairingView pairing;
    private Socket connection;
    private LocalServer local;
    private boolean visible;
    private MediaSession media;
    private ExtensionDownload download;
    private AppUpdater updater;
    private String address;
    private static final String TAG = "Chrome2Fire";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setTurnScreenOn(getIntent().getBooleanExtra("wake", false));
        if (WakeService.isPaired(this)) WakeService.start(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        PeerConnectionFactory.initialize(PeerConnectionFactory.InitializationOptions.builder(this).createInitializationOptions());
        egl = EglBase.create();
        factory = PeerConnectionFactory.builder()
            .setVideoDecoderFactory(new DefaultVideoDecoderFactory(egl.getEglBaseContext()))
            .createPeerConnectionFactory();
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);
        video = new SurfaceViewRenderer(this);
        video.init(egl.getEglBaseContext(), null);
        video.setScalingType(RendererCommon.ScalingType.SCALE_ASPECT_FIT);
        root.addView(video);
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(26);
        status.setGravity(Gravity.CENTER);
        root.addView(status);
        pairing = new PairingView(this);
        pairing.setVisibility(View.GONE);
        root.addView(pairing);
        updater = new AppUpdater(this, root);
        media = new MediaSession(this, TAG);
        media.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { control("play"); }
            @Override public void onPause() { control("pause"); }
            @Override public void onFastForward() { control("forward"); }
            @Override public void onRewind() { control("back"); }
            @Override public boolean onMediaButtonEvent(Intent intent) {
                KeyEvent event = intent.getParcelableExtra(Intent.EXTRA_KEY_EVENT);
                return event != null && handleKey(event);
            }
        });
        media.setPlaybackState(new PlaybackState.Builder()
            .setActions(PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_FAST_FORWARD | PlaybackState.ACTION_REWIND)
            .setState(PlaybackState.STATE_PLAYING, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1)
            .build());
        setContentView(root);
        connect();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        setTurnScreenOn(intent.getBooleanExtra("wake", false));
        if (local == null || intent.hasExtra("host")) connect();
    }

    @Override protected void onStart() {
        super.onStart();
        visible = true;
    }

    @Override protected void onStop() {
        visible = false;
        setTurnScreenOn(false);
        if (local != null) local.stopCasting();
        super.onStop();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        return handleKey(event) || super.dispatchKeyEvent(event);
    }

    private boolean handleKey(KeyEvent event) {
        if (session == null || local == null) return false;
        String command;
        switch (event.getKeyCode()) {
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: command = "toggle"; break;
            case KeyEvent.KEYCODE_MEDIA_PLAY: command = "play"; break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: command = "pause"; break;
            case KeyEvent.KEYCODE_MEDIA_REWIND:
            case KeyEvent.KEYCODE_DPAD_LEFT: command = "back"; break;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
            case KeyEvent.KEYCODE_DPAD_RIGHT: command = "forward"; break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER: command = "fullscreen"; break;
            default: return false;
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) control(command);
        return true;
    }

    private void control(String command) {
        if (session != null && local != null) session.output.accept("control " + command);
    }

    @Override public void onBackPressed() {
        if (local != null && local.stopCasting()) return;
        if (connection != null && session != null) {
            disconnect();
            status.setText("Chrome2Fire\nReconnecte la Fire TV depuis le Mac.");
            return;
        }
        super.onBackPressed();
    }

    @Override protected void onDestroy() {
        disconnect();
        media.release();
        updater.destroy();
        signaling.shutdown();
        video.release();
        factory.dispose();
        egl.release();
        super.onDestroy();
    }

    private void disconnect() {
        if (download != null) {
            download.stop();
            download = null;
        }
        if (local != null) {
            LocalServer old = local;
            local = null;
            new Thread(() -> {
                try { old.stop(500); } catch (InterruptedException ignored) {}
            }).start();
        }
        if (connection != null) {
            try { connection.close(); } catch (IOException ignored) {}
            connection = null;
        }
        stop();
    }

    private void stop() {
        if (session != null) {
            media.setActive(false);
            setCrop(null);
            session.peer.dispose();
            session = null;
        }
        video.clearImage();
        status.setText("Chrome2Fire\nChoisis un onglet sur ton Mac.");
    }

    private void connect() {
        updater.setIdle(false);
        pairing.setVisibility(View.GONE);
        disconnect();
        String host = getIntent().getStringExtra("host");
        String token = getIntent().getStringExtra("token");
        if (host == null || token == null) {
            try {
                for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                    if (!network.isUp() || network.isLoopback()) continue;
                    for (InetAddress ip : Collections.list(network.getInetAddresses())) {
                        if (ip instanceof Inet4Address && ip.isSiteLocalAddress()) {
                            address = ip.getHostAddress();
                            try {
                                download = new ExtensionDownload(address, this, updater);
                                download.start();
                                download.startUpdates();
                            } catch (IOException error) {
                                download = null;
                                Log.e(TAG, "Téléchargement", error);
                            }
                            local = new LocalServer(this, address);
                            local.start();
                            return;
                        }
                    }
                }
            } catch (SocketException e) {
                Log.e(TAG, "Réseau", e);
            }
            status.setText("Connecte la Fire TV au Wi-Fi puis rouvre Chrome2Fire.");
            return;
        }
        status.setText("Chrome2Fire\nConnexion au Mac…");
        Socket socket = connection = new Socket();
        new Thread(() -> receive(socket, host, token), "Signaling").start();
    }

    private void receive(Socket socket, String host, String token) {
        try {
            socket.connect(new InetSocketAddress(host, 8788), 5000);
            socket.setTcpNoDelay(true);
            DataInputStream input = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            DataOutputStream output = new DataOutputStream(socket.getOutputStream());
            output.write(token.getBytes("US-ASCII"));
            runOnUiThread(() -> {
                if (connection == socket) stop();
            });
            while (!socket.isClosed()) {
                int size = input.readInt();
                if (size < 1 || size > 100000) throw new IOException("Taille invalide");
                byte[] packet = new byte[size];
                input.readFully(packet);
                String message = new String(packet, "UTF-8");
                command(socket, message, value -> {
                    signaling.execute(() -> {
                        try {
                            byte[] bytes = value.getBytes("UTF-8");
                            output.writeInt(bytes.length);
                            output.write(bytes);
                        } catch (IOException e) {
                            Log.e(TAG, "Signalisation", e);
                        }
                    });
                });
            }
        } catch (EOFException ignored) {
        } catch (IOException e) {
            if (!socket.isClosed()) Log.e(TAG, "Connexion", e);
        } finally {
            runOnUiThread(() -> {
                if (socket == connection) {
                    disconnect();
                    status.setText("Chrome2Fire\nReconnecte la Fire TV depuis le Mac.");
                }
            });
        }
    }

    private final java.util.concurrent.ExecutorService signaling = java.util.concurrent.Executors.newSingleThreadExecutor();
    void showPairing(LocalServer server, String code) {
        runOnUiThread(() -> {
            if (local != server) return;
            stop();
            updater.setIdle(true);
            status.setText("");
            pairing.show(address, code, download != null);
        });
    }

    void connected(LocalServer server) {
        runOnUiThread(() -> {
            if (local == server) {
                if (!visible && WakeService.awake(this)) startActivity(new Intent(this, Receiver.class));
                updater.setIdle(false);
                pairing.setVisibility(View.GONE);
                stop();
            }
        });
    }

    void failed(LocalServer server) {
        runOnUiThread(() -> {
            if (local == server) {
                pairing.setVisibility(View.GONE);
                status.setText("Rouvre Chrome2Fire sur la télé.");
            }
        });
    }

    void command(Object source, String message, Consumer<String> output) {
        runOnUiThread(() -> {
            if (source != connection && (local == null || !local.isActive(source))) return;
            if (message.equals("wake") || message.equals("awake-only")) {
                if (!WakeService.awake(this)) {
                    if (message.equals("wake")) WakeService.launch(this);
                    else output.accept("sleeping");
                }
                return;
            }
            if (message.equals("unavailable") || message.equals("disabled")) {
                Toast.makeText(this, message.equals("disabled") ? "Télécommande désactivée dans Chrome2Fire"
                    : "Commande indisponible sur ce lecteur", Toast.LENGTH_SHORT).show();
                return;
            }
            if (session != null && (message.startsWith("crop ") || message.equals("uncrop"))) {
                setCrop(parseCrop(message));
                return;
            }
            if (message.startsWith("ice ") && session != null) {
                session.peer.addIceCandidate(new IceCandidate("0", 0, message.substring(4)));
                return;
            }
            if (message.equals("stop")) {
                stop();
            } else if (message.startsWith("v=0")) {
                stop();
                session = new Session(message, output);
                if (local != null) media.setActive(true);
            }
        });
    }

    private void setCrop(int[] rect) {
        if ((session.crop == null) != (rect == null)) {
            int size = rect == null ? FrameLayout.LayoutParams.MATCH_PARENT : FrameLayout.LayoutParams.WRAP_CONTENT;
            video.setLayoutParams(new FrameLayout.LayoutParams(size, size, Gravity.CENTER));
        }
        session.crop = rect;
    }

    private static int[] parseCrop(String message) {
        if (!message.matches("crop( [0-9]{1,6}){5}")) return null;
        String[] parts = message.split(" ");
        int[] rect = new int[5];
        for (int i = 0; i < rect.length; i++) rect[i] = Integer.parseInt(parts[i + 1]);
        if (rect[2] < 100 || rect[3] < 100 || rect[4] < 1
                || rect[0] + rect[2] > 10001 || rect[1] + rect[3] > 10001)
            return null;
        return rect;
    }

    private final class Session implements PeerConnection.Observer, SdpObserver {
        final PeerConnection peer;
        final Consumer<String> output;
        volatile int[] crop;

        Session(String offer, Consumer<String> output) {
            this.output = output;
            PeerConnection.RTCConfiguration config = new PeerConnection.RTCConfiguration(Collections.emptyList());
            config.sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN;
            peer = factory.createPeerConnection(config, this);
            peer.setRemoteDescription(this, new SessionDescription(SessionDescription.Type.OFFER, offer));
        }

        public void onSetSuccess() {
            runOnUiThread(() -> {
                if (session == this && peer.getLocalDescription() == null)
                    peer.createAnswer(this, new MediaConstraints());
            });
        }

        public void onCreateSuccess(SessionDescription answer) {
            runOnUiThread(() -> {
                if (session == this) peer.setLocalDescription(this, answer);
            });
        }

        public void onIceGatheringChange(PeerConnection.IceGatheringState state) {}

        public void onIceCandidate(IceCandidate candidate) {
            runOnUiThread(() -> {
                if (session != this) return;
                if (!answered) {
                    answered = true;
                    output.accept(peer.getLocalDescription().description);
                } else {
                    output.accept("ice " + candidate.sdp);
                }
            });
        }
        private boolean answered;

        public void onTrack(RtpTransceiver transceiver) {
            MediaStreamTrack track = transceiver.getReceiver().track();
            if (track instanceof VideoTrack) {
                ((VideoTrack) track).addSink(this::render);
                runOnUiThread(() -> {
                    if (session == this) status.setText("");
                });
            }
        }

        private void render(VideoFrame frame) {
            int[] rect = crop;
            if (rect == null) {
                video.onFrame(frame);
                return;
            }
            VideoFrame.Buffer buffer = frame.getBuffer();
            int width = buffer.getWidth(), height = buffer.getHeight();
            // Chrome centers the captured viewport inside the encoded frame after a resize.
            float aspect = rect[4] / 10000f;
            float pageWidth = Math.min(width, height * aspect);
            float pageHeight = Math.min(height, width / aspect);
            int x = Math.round((width - pageWidth) / 2 + rect[0] * pageWidth / 10000);
            int y = Math.round((height - pageHeight) / 2 + rect[1] * pageHeight / 10000);
            int w = Math.min(width - x, Math.round(rect[2] * pageWidth / 10000));
            int h = Math.min(height - y, Math.round(rect[3] * pageHeight / 10000));
            if (w < 2 || h < 2) return;
            VideoFrame cropped = new VideoFrame(buffer.cropAndScale(x, y, w, h, w, h),
                frame.getRotation(), frame.getTimestampNs());
            try { video.onFrame(cropped); }
            finally { cropped.release(); }
        }

        public void onIceConnectionChange(PeerConnection.IceConnectionState state) {
            Log.i(TAG, "ICE " + state);
        }
        public void onCreateFailure(String error) { Log.e(TAG, error); }
        public void onSetFailure(String error) { Log.e(TAG, error); }
        public void onSignalingChange(PeerConnection.SignalingState state) {}
        public void onIceConnectionReceivingChange(boolean receiving) {}
        public void onIceCandidatesRemoved(IceCandidate[] candidates) {}
        public void onAddStream(MediaStream stream) {}
        public void onRemoveStream(MediaStream stream) {}
        public void onDataChannel(DataChannel channel) {}
        public void onRenegotiationNeeded() {}
    }
}
