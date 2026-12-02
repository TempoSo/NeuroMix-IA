package com.neuromix.ai;

import android.content.Context;
import android.content.pm.PackageManager;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Registro en archivo de lo que no se puede mirar sin ADB.
 *
 * Las pruebas reales se hacen en un movil sin cable, asi que un fallo que solo
 * aparece en el logcat es un fallo invisible. Esto deja las lineas en
 * files/logs/session.log, dentro de la carpeta privada de la app, para poder
 * leerlas despues con un explorador de archivos.
 */
final class SessionLog {

    /** Al pasar de este tamano el archivo se rota a session.old.log. */
    private static final long MAX_BYTES = 256L * 1024L;
    /** Un mensaje larguisimo no debe llenar el disco. */
    private static final int MAX_CHARS = 400;

    private static final SimpleDateFormat STAMP =
            new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US);

    private static File file;

    private SessionLog() {
    }

    /** Prepara files/logs/session.log y deja la version de la app como primera linea. */
    static synchronized void init(Context ctx) {
        if (ctx == null || file != null) return;
        try {
            File dir = new File(ctx.getFilesDir(), "logs");
            if (!dir.isDirectory() && !dir.mkdirs()) {
                Log.w("NeuroMix", "no se pudo crear " + dir);
                return;
            }
            file = new File(dir, "session.log");
            String version = "?";
            try {
                version = ctx.getPackageManager()
                        .getPackageInfo(ctx.getPackageName(), 0).versionName;
            } catch (PackageManager.NameNotFoundException ignored) {
            }
            write("app", "arranque v" + version);
        } catch (Exception e) {
            Log.w("NeuroMix", "SessionLog.init fallo", e);
        }
    }

    /** Ruta del archivo, o null si no se pudo abrir. */
    static synchronized File file() {
        return file;
    }

    /** Anade una linea con fecha. Nunca lanza: el registro no puede tumbar la app. */
    static synchronized void write(String tag, String msg) {
        String text = msg == null ? "" : msg;
        text = text.replace('\n', ' ').replace('\r', ' ');
        if (text.length() > MAX_CHARS) text = text.substring(0, MAX_CHARS) + "…";
        String line = STAMP.format(new Date()) + " " + tag + ": " + text;
        Log.d("NeuroMix", line);
        if (file == null) return;
        try {
            if (file.length() > MAX_BYTES) {
                File old = new File(file.getParentFile(), "session.old.log");
                if (old.exists() && !old.delete()) {
                    // si no se puede borrar el viejo, se sigue escribiendo en el actual
                } else if (!file.renameTo(old)) {
                    // idem: mejor seguir escribiendo que perder la linea
                }
            }
            FileOutputStream out = new FileOutputStream(file, true);
            try {
                Writer w = new OutputStreamWriter(out, "UTF-8");
                w.write(line);
                w.write("\n");
                w.flush();
            } finally {
                out.close();
            }
        } catch (Exception e) {
            Log.w("NeuroMix", "SessionLog.write fallo", e);
        }
    }
}
