package com.neuromix.ai;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Build;

/**
 * Paleta con superficies grafito estables y acentos Material You.
 *
 * El fondo NO toma el color del wallpaper: así un fondo verde oliva no tiñe
 * toda la interfaz. Monet solo aporta los acentos (Deck A / Deck B / acciones),
 * que se usan en estados activos, ondas y platos. En API < 31 se usa una
 * paleta fija cyan / magenta / amarillo.
 */
final class Palette {

    final int accentA;      // deck A / acento primario
    final int accentB;      // deck B / acento secundario
    final int highlight;    // acento para botones activos
    final int surface;      // fondo principal, grafito neutro
    final int surfaceAlt;   // tarjetas, un tono por encima
    final int text;         // texto principal
    final int muted;        // texto secundario con contraste alto
    final int line;         // bordes / separadores muy sutiles
    final int onAccent;     // texto legible sobre el acento
    final boolean dynamic;  // true si los acentos vienen del wallpaper

    private Palette(int accentA, int accentB, int highlight, int surface,
                    int surfaceAlt, int text, int muted, int line,
                    int onAccent, boolean dynamic) {
        this.accentA = accentA;
        this.accentB = accentB;
        this.highlight = highlight;
        this.surface = surface;
        this.surfaceAlt = surfaceAlt;
        this.text = text;
        this.muted = muted;
        this.line = line;
        this.onAccent = onAccent;
        this.dynamic = dynamic;
    }

    int accent(String deckId) {
        return "A".equals(deckId) ? accentA : accentB;
    }

    static Palette of(Context ctx) {
        int a1 = 0xFF00D4FF;   // azul eléctrico (Convx)
        int a2 = 0xFF00FF9D;   // verde neón (Lune)
        int hi = 0xFF00D4FF;   // mismo que acento principal
        boolean dynamic = false;

        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Resources r = ctx.getResources();
                Resources.Theme t = ctx.getTheme();
                a1 = r.getColor(android.R.color.system_accent1_400, t);
                a2 = r.getColor(android.R.color.system_accent2_400, t);
                hi = r.getColor(android.R.color.system_accent1_300, t);
                dynamic = true;
            } catch (Exception ignored) {
                // Fabricantes con skin propio pueden no exponer system_*.
            }
        }

        int surface = 0xFF0A0A0F;      // casi negro, OLED-friendly (Convx/Lune)
        int surfaceAlt = 0xFF141419;   // tarjeta semi-transparente
        int text = 0xFFE8E8E8;
        int muted = 0xFF6B6B6B;
        int line = 0xFF252530;
        int onAccent = contrastOn(hi);
        return new Palette(a1, a2, hi, surface, surfaceAlt, text, muted, line,
                onAccent, dynamic);
    }

    /** Negro o blanco, según el acento, para que el texto activo siempre se lea. */
    private static int contrastOn(int color) {
        double r = channel(Color.red(color));
        double g = channel(Color.green(color));
        double b = channel(Color.blue(color));
        double luminance = 0.2126 * r + 0.7152 * g + 0.0722 * b;
        return luminance > 0.45 ? 0xFF0B0B0C : 0xFFFFFFFF;
    }

    private static double channel(int value) {
        double c = value / 255.0;
        return c <= 0.03928 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
