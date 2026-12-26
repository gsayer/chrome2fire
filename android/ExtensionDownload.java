package local.chrome2fire;

import android.content.res.AssetManager;
import fi.iki.elonen.NanoHTTPD;
import java.io.IOException;
import java.io.InputStream;

final class ExtensionDownload extends NanoHTTPD {
    private final AssetManager assets;
    private final String filename;
    private final long size;

    ExtensionDownload(String address, AssetManager assets) throws IOException {
        super(address, 8790);
        this.assets = assets;
        String[] files = assets.list("extension");
        if (files == null || files.length != 1) throw new IOException("Archive manquante");
        filename = files[0];
        try (InputStream archive = assets.open("extension/" + filename)) {
            size = archive.available();
        }
    }

    @Override public Response serve(IHTTPSession request) {
        if (request.getMethod() != Method.GET && request.getMethod() != Method.HEAD)
            return newFixedLengthResponse(Response.Status.METHOD_NOT_ALLOWED, MIME_PLAINTEXT, "");
        if (!request.getUri().equals("/"))
            return newFixedLengthResponse(Response.Status.NOT_FOUND, MIME_PLAINTEXT, "");
        try {
            Response response = newFixedLengthResponse(Response.Status.OK, "application/zip",
                assets.open("extension/" + filename), size);
            response.addHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
            response.addHeader("Cache-Control", "no-store");
            response.addHeader("X-Content-Type-Options", "nosniff");
            return response;
        } catch (IOException error) {
            return newFixedLengthResponse(Response.Status.INTERNAL_ERROR, MIME_PLAINTEXT, "Archive indisponible");
        }
    }
}
