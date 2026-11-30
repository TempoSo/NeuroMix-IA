package com.neuromix.ai;

import android.content.Context;
import android.graphics.Color;

/**
 * Paleta fija de consola DJ: grafito neutro, azul para la acción y un color por
 * deck. No depende del wallpaper, así la interfaz se lee igual en todo móvil.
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
    final int stage = 0xFF302E31;     // fondo de la consola (zona de platos)
    final int header = 0xFF121212;    // cabecera y bandas oscuras
    final int control = 0xFF232124;   // relleno de botones físicos
    final int outline = 0xFF0C0C0D;   // contorno de botones y platos
    final int rim = 0xFF55535A;       // aro claro de platos y controles
    // Degradados de las tarjetas de modo: {inicio, fin}
    final int[] starterTile = {0xFF2BD4A7, 0xFF1596A8};
    final int[] classicTile = {0xFF6AA8FF, 0xFF3B6FE0};
    final int[] automixTile = {0xFFA98BFF, 0xFF6D4FD6};

    private Palette(int accentA, int accentB, int highlight, int surface,
                    int surfaceAlt, int text, int muted, int line,
                    int onAccent) {
        this.accentA = accentA;
        this.accentB = accentB;
        this.highlight = highlight;
        this.surface = surface;
        this.surfaceAlt = surfaceAlt;
        this.text = text;
        this.muted = muted;
        this.line = line;
        this.onAccent = onAccent;
    }

    int accent(String deckId) {
        return "A".equals(deckId) ? accentA : accentB;
    }

    static Palette of(Context ctx) {
        int accentA = 0xFF5296F7;   // deck 1: azul
        int accentB = 0xFFFF9F43;   // deck 2: ámbar
        int highlight = 0xFF5296F7; // acción / estado activo
        int surface = 0xFF121212;
        int surfaceAlt = 0xFF1A1A1A;
        int text = 0xFFF2F2F2;
        int muted = 0xFF9A989E;
        int line = 0xFF3A383D;
        return new Palette(accentA, accentB, highlight, surface, surfaceAlt, text, muted,
                line, contrastOn(highlight));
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
