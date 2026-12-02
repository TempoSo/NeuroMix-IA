package com.neuromix.ai;

import android.Manifest;
import android.content.ContentUris;
import android.content.Context;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.provider.MediaStore;

import java.util.ArrayList;
import java.util.List;

/**
 * Lectura de la música del teléfono con MediaStore.
 *
 * Es lo que hace MediaLibrary en djay: preguntar al sistema por las pistas en
 * vez de esperar a que el usuario las arrastre una a una. Solo lectura: no
 * copia archivos ni los mueve.
 */
final class PhoneLibrary {

    /** Código de permiso compartido con MainActivity. */
    static final int REQ_AUDIO = 4201;

    private PhoneLibrary() {
    }

    static boolean hasPermission(Context ctx) {
        String perm = Build.VERSION.SDK_INT >= 33
                ? Manifest.permission.READ_MEDIA_AUDIO
                : Manifest.permission.READ_EXTERNAL_STORAGE;
        return ctx.checkSelfPermission(perm) == PackageManager.PERMISSION_GRANTED;
    }

    static String[] permissions() {
        if (Build.VERSION.SDK_INT >= 33) {
            return new String[]{Manifest.permission.READ_MEDIA_AUDIO};
        }
        return new String[]{Manifest.permission.READ_EXTERNAL_STORAGE};
    }

    /** Devuelve todas las pistas de música del dispositivo, ordenadas por título. */
    static List<Track> scan(Context ctx) {
        List<Track> out = new ArrayList<>();
        String[] columns = {
                MediaStore.Audio.Media._ID,
                MediaStore.Audio.Media.TITLE,
                MediaStore.Audio.Media.ARTIST,
                MediaStore.Audio.Media.DURATION,
                MediaStore.Audio.Media.ALBUM
        };
        String selection = MediaStore.Audio.Media.IS_MUSIC + " != 0";
        String order = MediaStore.Audio.Media.TITLE + " COLLATE NOCASE ASC";
        Cursor c = null;
        try {
            c = ctx.getContentResolver().query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    columns, selection, null, order);
            if (c == null) return out;
            int idCol = c.getColumnIndex(MediaStore.Audio.Media._ID);
            int titleCol = c.getColumnIndex(MediaStore.Audio.Media.TITLE);
            int artistCol = c.getColumnIndex(MediaStore.Audio.Media.ARTIST);
            int durCol = c.getColumnIndex(MediaStore.Audio.Media.DURATION);
            while (c.moveToNext()) {
                long id = c.getLong(idCol);
                long duration = durCol >= 0 ? c.getLong(durCol) : 0;
                if (duration > 0 && duration < 20000) continue; // avisos y tonos
                String title = titleCol >= 0 ? c.getString(titleCol) : null;
                if (title == null || title.trim().isEmpty()) continue;
                Uri uri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id);
                Track t = new Track(uri, title.trim());
                String artist = artistCol >= 0 ? c.getString(artistCol) : null;
                if (artist != null && !artist.isEmpty()
                        && !MediaStore.UNKNOWN_STRING.equals(artist)) {
                    t.artist = artist;
                }
                out.add(t);
            }
        } catch (SecurityException e) {
            // Sin permiso: se devuelve lo que haya, la UI avisa.
        } catch (Exception ignored) {
        } finally {
            if (c != null) c.close();
        }
        return out;
    }
}
