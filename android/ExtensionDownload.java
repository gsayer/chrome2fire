package local.chrome2fire;

import android.content.Context;
import android.os.SystemClock;
import android.util.AtomicFile;
import android.util.Log;
import fi.iki.elonen.NanoHTTPD;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

final class ExtensionDownload extends NanoHTTPD {
    private static final String TAG = "Chrome2Fire";
    private final AtomicFile cache;
    private final AppUpdater updater;
    private final String guide;
    private final byte[] icon;
    private final ScheduledExecutorService updates = Executors.newSingleThreadScheduledExecutor();
    private String filename;
    private byte[] archive;
    private long checkedAt;
    private boolean online;

    ExtensionDownload(String address, Context context, AppUpdater updater) throws IOException {
        super(address, 8790);
        this.updater = updater;
        icon = readAsset(context, "lips.png");
        guide = new String(readAsset(context, "install.html"), StandardCharsets.UTF_8)
            .replace("{{address}}", address);
        cache = new AtomicFile(new File(context.getFilesDir(), "extension.cache"));
        String[] files = context.getAssets().list("extension");
        if (files == null || files.length != 1) throw new IOException("Archive manquante");
        filename = files[0];
        archive = readAsset(context, "extension/" + filename);
        try (DataInputStream input = new DataInputStream(cache.openRead())) {
            String name = input.readUTF();
            int size = input.readInt();
            if (!name.matches("Chrome2Fire-[0-9]+\\.[0-9]+\\.[0-9]+\\.zip") || size < 1 || size > 8388608)
                throw new IOException("Cache invalide");
            byte[] data = new byte[size];
            input.readFully(data);
            filename = name;
            archive = data;
        } catch (IOException ignored) {
            // The archive shipped with the APK is always available offline.
        }
    }

    private static byte[] readAsset(Context context, String path) throws IOException {
        try (DataInputStream input = new DataInputStream(context.getAssets().open(path))) {
            byte[] data = new byte[input.available()];
            input.readFully(data);
            return data;
        }
    }

    void startUpdates() {
        updates.scheduleWithFixedDelay(this::refresh, 0, 15, TimeUnit.MINUTES);
    }

    @Override public void stop() {
        updates.shutdownNow();
        super.stop();
    }

    private synchronized void refresh() {
        if (checkedAt != 0 && SystemClock.elapsedRealtime() - checkedAt < 60000) return;
        try {
            org.json.JSONObject release = ReleaseAsset.latest();
            updater.check(release);
            ReleaseAsset latest = ReleaseAsset.find(release, ".zip");
            if (latest == null) throw new IOException("ZIP absent de la version publiée");
            if (!latest.matches(archive)) {
                byte[] data = latest.download();
                FileOutputStream file = cache.startWrite();
                try {
                    DataOutputStream output = new DataOutputStream(file);
                    output.writeUTF(latest.filename);
                    output.writeInt(data.length);
                    output.write(data);
                    cache.finishWrite(file);
                } catch (IOException error) {
                    cache.failWrite(file);
                    throw error;
                }
                archive = data;
            }
            filename = latest.filename;
            online = true;
            Log.i(TAG, "GitHub vérifié : " + filename);
        } catch (Exception error) {
            online = false;
            Log.w(TAG, "GitHub indisponible, archive locale : " + filename, error);
        } finally {
            checkedAt = SystemClock.elapsedRealtime();
        }
    }

    @Override public Response serve(IHTTPSession request) {
        if (request.getMethod() != Method.GET && request.getMethod() != Method.HEAD)
            return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "");
        Response response;
        switch (request.getUri()) {
            case "/":
                response = newFixedLengthResponse(Response.Status.OK, "text/html; charset=utf-8", guide);
                break;
            case "/lips.png":
                response = newFixedLengthResponse(Response.Status.OK, "image/png",
                    new ByteArrayInputStream(icon), icon.length);
                break;
            case "/download":
                response = download();
                break;
            default:
                return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "");
        }
        response.addHeader("Cache-Control", "no-store");
        response.addHeader("X-Content-Type-Options", "nosniff");
        return response;
    }

    private synchronized Response download() {
        refresh();
        Response response = newFixedLengthResponse(Response.Status.OK, "application/zip",
            new ByteArrayInputStream(archive), archive.length);
        response.addHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        response.addHeader("X-Chrome2Fire-Source", online ? "github" : "offline");
        return response;
    }
}
