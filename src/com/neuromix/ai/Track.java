package com.neuromix.ai;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

/** Pista de la biblioteca local (URI + nombre + análisis cacheado). */
final class Track {

    final Uri uri;
    final String name;
    /** Artista derivado del nombre de archivo cuando el proveedor no lo da. */
    String artist;
    /** Tonalidad: se deja en "—" hasta que haya análisis que la aporte. */
    String key = "—";
    final long addedAt;
    AudioAnalyzer.Result analysis;
    boolean favorite;

    Track(Uri uri, String name) {
        this.uri = uri;
        String value = name == null ? "pista" : name;
        // "Artista - Título.mp3" es el formato más común en archivos locales.
        int dash = value.indexOf(" - ");
        if (dash > 0 && dash < value.length() - 3) {
            this.artist = value.substring(0, dash).trim();
            value = value.substring(dash + 3).trim();
        } else {
            this.artist = "—";
        }
        this.name = value;
        this.addedAt = System.currentTimeMillis();
    }

    static Track from(Context ctx, Uri uri) {
        String value = uri.getLastPathSegment();
        ContentResolver cr = ctx.getContentResolver();
        Cursor c = cr.query(uri, null, null, null, null);
        if (c != null) {
            try {
                int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && c.moveToFirst()) {
                    String v = c.getString(idx);
                    if (v != null && !v.isEmpty()) value = v;
                }
            } catch (Exception ignored) {
            } finally {
                c.close();
            }
        }
        return new Track(uri, value == null ? "pista" : value);
    }

    String label() {
        if (analysis != null && analysis.bpm > 0) {
            return String.format("%.0f BPM · %s", analysis.bpm, name);
        }
        return name;
    }

    @Override
    public boolean equals(Object other) {
        if (!(other instanceof Track)) return false;
        Track t = (Track) other;
        return uri.toString().equals(t.uri.toString());
    }

    @Override
    public int hashCode() {
        return uri.toString().hashCode();
    }
}
