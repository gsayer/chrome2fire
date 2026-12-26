package local.chrome2fire;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.util.Arrays;
import org.json.JSONObject;

@SuppressWarnings("deprecation") // Fire OS 7 returns null SigningInfo for an APK archive.
final class AppUpdater extends BroadcastReceiver {
    private static final String TAG = "Chrome2Fire";
    private static final String RESULT = "local.chrome2fire.INSTALL_RESULT";
    private final Receiver activity;
    private final Button button;
    private final PackageManager packages;
    private final PackageInfo installed;
    private File ready;
    private boolean idle;
    private boolean installing;

    AppUpdater(Receiver activity, FrameLayout root) {
        this.activity = activity;
        packages = activity.getPackageManager();
        try {
            installed = packages.getPackageInfo(activity.getPackageName(), PackageManager.GET_SIGNATURES);
        } catch (PackageManager.NameNotFoundException e) {
            throw new IllegalStateException(e);
        }
        button = new Button(activity);
        button.setFocusableInTouchMode(true);
        button.setOnFocusChangeListener((view, focused) -> {
            button.setBackgroundColor(focused ? 0xffff9865 : 0xff404040);
            button.setTextColor(focused ? 0xff231b15 : 0xffffffff);
        });
        button.setVisibility(View.GONE);
        button.setOnClickListener(v -> install());
        FrameLayout.LayoutParams layout = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        layout.bottomMargin = 72;
        root.addView(button, layout);
        activity.registerReceiver(this, new IntentFilter(RESULT), RESULT, null);
    }

    void destroy() {
        activity.unregisterReceiver(this);
    }

    void setIdle(boolean idle) {
        this.idle = idle;
        button.setVisibility(idle && ready != null ? View.VISIBLE : View.GONE);
        if (button.isShown()) button.requestFocus();
    }

    void check(JSONObject release) {
        try {
            int version = ReleaseAsset.versionCode(release);
            if (version <= installed.getLongVersionCode()) return;
            ReleaseAsset apk = ReleaseAsset.find(release, ".apk");
            if (apk == null) return;
            File file = new File(activity.getCacheDir(), apk.filename);
            if (!file.isFile() || file.length() != apk.size || !apk.matches(read(file, apk.size))) {
                byte[] bytes = apk.download();
                try (FileOutputStream stream = new FileOutputStream(file)) {
                    stream.write(bytes);
                }
            }
            PackageInfo candidate = packages.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNATURES);
            if (candidate == null || !installed.packageName.equals(candidate.packageName)
                || candidate.getLongVersionCode() != version
                || installed.signatures == null || installed.signatures.length == 0
                || !Arrays.equals(installed.signatures, candidate.signatures)) {
                throw new IOException("APK incompatible");
            }
            Log.i(TAG, "Mise à jour vérifiée " + candidate.versionName);
            activity.runOnUiThread(() -> {
                if (activity.isDestroyed()) return;
                ready = file;
                button.setText("Installer Chrome2Fire " + candidate.versionName);
                setIdle(idle);
            });
        } catch (Exception e) {
            Log.w(TAG, "Vérification de la mise à jour Android", e);
        }
    }

    private static byte[] read(File file, int size) throws IOException {
        byte[] bytes = new byte[size];
        try (java.io.DataInputStream input = new java.io.DataInputStream(new java.io.FileInputStream(file))) {
            input.readFully(bytes);
        }
        return bytes;
    }

    private void install() {
        if (installing || ready == null) return;
        installing = true;
        button.setEnabled(false);
        File file = ready;
        new Thread(() -> {
            PackageInstaller installer = packages.getPackageInstaller();
            int id = -1;
            try {
                PackageInstaller.SessionParams params = new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                params.setAppPackageName(installed.packageName);
                params.setSize(file.length());
                id = installer.createSession(params);
                try (PackageInstaller.Session session = installer.openSession(id)) {
                    try (OutputStream output = session.openWrite("base.apk", 0, file.length())) {
                        java.nio.file.Files.copy(file.toPath(), output);
                        session.fsync(output);
                    }
                    Intent result = new Intent(RESULT).setPackage(installed.packageName);
                    PendingIntent callback = PendingIntent.getBroadcast(activity, id, result, PendingIntent.FLAG_UPDATE_CURRENT);
                    session.commit(callback.getIntentSender());
                }
            } catch (Exception e) {
                if (id >= 0) installer.abandonSession(id);
                Log.e(TAG, "Installation", e);
                activity.runOnUiThread(() -> failed("Installation indisponible."));
            }
        }, "AppUpdate").start();
    }

    @Override public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent confirmation = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (confirmation != null) {
                activity.startActivity(confirmation);
                return;
            }
        }
        if (status != PackageInstaller.STATUS_SUCCESS)
            failed("Installation annulée ou refusée par Fire OS.");
    }

    private void failed(String message) {
        button.setEnabled(true);
        installing = false;
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
