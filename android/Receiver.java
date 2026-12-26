package local.chrome2fire;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.media.MediaPlayer;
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
    private MediaPlayer player;
    private SurfaceView movie;
    private TextView status;
    private PairingView pairing;
    private Socket connection;
    private LocalServer local;
    private ExtensionDownload download;
    private AppUpdater updater;
    private String address;
    private static final String TAG = "Chrome2Fire";

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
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
        movie = new SurfaceView(this);
        root.addView(movie);
        movie.setVisibility(View.INVISIBLE);
        status = new TextView(this);
        status.setTextColor(Color.WHITE);
        status.setTextSize(26);
        status.setGravity(Gravity.CENTER);
        root.addView(status);
        pairing = new PairingView(this);
        pairing.setVisibility(View.GONE);
        root.addView(pairing);
        updater = new AppUpdater(this, root);
        setContentView(root);
        connect();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (local == null || intent.hasExtra("host")) connect();
    }

    @Override protected void onDestroy() {
        disconnect();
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
        if (player != null) {
            player.release();
            player = null;
        }
        if (session != null) {
            session.peer.dispose();
            session = null;
        }
        video.clearImage();
        movie.setVisibility(View.INVISIBLE);
        video.setVisibility(View.VISIBLE);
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
            if (source != local && source != connection) return;
            if (message.startsWith("ice ") && session != null) {
                session.peer.addIceCandidate(new IceCandidate("0", 0, message.substring(4)));
                return;
            }
            stop();
            if (message.startsWith("video ")) playVideo(message.substring(6), output);
            else if (message.startsWith("v=0")) session = new Session(message, output);
        });
    }

    private void playVideo(String url, Consumer<String> output) {
        if (!url.startsWith("https://")) return;
        status.setText("Chargement de la vidéo…");
        video.setVisibility(View.INVISIBLE);
        movie.setVisibility(View.VISIBLE);
        player = new MediaPlayer();
        player.setOnPreparedListener(mp -> {
            status.setText("");
            mp.start();
            output.accept("playing");
        });
        player.setOnCompletionListener(mp -> {
            stop();
            output.accept("ended");
        });
        player.setOnErrorListener((mp, code, extra) -> {
            stop();
            output.accept("unavailable");
            return true;
        });
        try {
            player.setDataSource(url);
            player.setOnVideoSizeChangedListener((mp, width, height) -> {
                if (width <= 0 || height <= 0) return;
                View parent = (View) movie.getParent();
                float scale = Math.min((float) parent.getWidth() / width, (float) parent.getHeight() / height);
                movie.setLayoutParams(new FrameLayout.LayoutParams(
                    Math.round(width * scale), Math.round(height * scale), Gravity.CENTER));
            });
            movie.getHolder().addCallback(new SurfaceHolder.Callback() {
                public void surfaceCreated(SurfaceHolder holder) {
                    if (player != null) player.setDisplay(holder);
                }
                public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}
                public void surfaceDestroyed(SurfaceHolder holder) {
                    holder.removeCallback(this);
                }
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Lecture directe", e);
            stop();
            output.accept("unavailable");
        }
    }

    private final class Session implements PeerConnection.Observer, SdpObserver {
        final PeerConnection peer;
        final Consumer<String> output;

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
                ((VideoTrack) track).addSink(video);
                runOnUiThread(() -> {
                    if (session == this) status.setText("");
                });
            }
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
