package local.chrome2fire;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.security.MessageDigest;
import javax.net.ssl.HttpsURLConnection;
import org.json.JSONArray;
import org.json.JSONObject;

final class ExtensionRelease {
    private static final String REPO = "gsayer/chrome2fire";
    private static final int LIMIT = 8 * 1024 * 1024;
    final String filename;
    final String digest;
    final String url;
    final int size;

    private ExtensionRelease(String tag, JSONObject asset) throws Exception {
        filename = asset.getString("name");
        digest = asset.getString("digest");
        size = asset.getInt("size");
        url = "https://github.com/" + REPO + "/releases/download/" + tag + "/" + filename;
        if (!digest.matches("sha256:[a-f0-9]{64}") || size <= 0 || size > LIMIT ||
            !url.equals(asset.getString("browser_download_url"))) {
            throw new IOException("Métadonnées invalides");
        }
    }

    static ExtensionRelease latest() throws Exception {
        byte[] response = read("https://api.github.com/repos/" + REPO + "/releases/latest", 1024 * 1024);
        JSONObject release = new JSONObject(new String(response, "UTF-8"));
        String tag = release.getString("tag_name");
        if (!tag.matches("v[0-9]+\\.[0-9]+\\.[0-9]+")) throw new IOException("Version invalide");
        String expected = "Chrome2Fire-" + tag.substring(1) + ".zip";
        JSONArray assets = release.getJSONArray("assets");
        for (int i = 0; i < assets.length(); i++) {
            JSONObject asset = assets.getJSONObject(i);
            if (expected.equals(asset.optString("name")) && "uploaded".equals(asset.optString("state")))
                return new ExtensionRelease(tag, asset);
        }
        throw new IOException("ZIP absent de la version publiée");
    }

    byte[] download() throws Exception {
        byte[] data = read(url, size);
        if (!matches(data)) throw new IOException("Archive invalide");
        return data;
    }

    boolean matches(byte[] data) throws Exception {
        if (data.length != size) return false;
        StringBuilder hash = new StringBuilder("sha256:");
        for (byte value : MessageDigest.getInstance("SHA-256").digest(data))
            hash.append(String.format(java.util.Locale.ROOT, "%02x", value & 255));
        return digest.equals(hash.toString());
    }

    private static byte[] read(String url, int limit) throws IOException {
        HttpsURLConnection connection = (HttpsURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(7000);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent", "Chrome2Fire-FireTV");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("GitHub " + connection.getResponseCode());
            try (InputStream input = connection.getInputStream()) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[8192];
                int count;
                while ((count = input.read(chunk)) != -1) {
                    if (buffer.size() + count > limit) throw new IOException("Fichier trop volumineux");
                    buffer.write(chunk, 0, count);
                }
                return buffer.toByteArray();
            }
        } finally {
            connection.disconnect();
        }
    }
}
