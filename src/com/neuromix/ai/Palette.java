package com.neuromix.ai;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.os.Build;

/**
 * Consola grafito con Material You ligero: las superficies son fijas y solo los
 * acentos (decks, estados activos y tarjetas de modo) salen del wallpaper.
 * En API < 31 se usan azul y ámbar.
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
        int[] monetTiles = null;

        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Resources r = ctx.getResources();
                Resources.Theme t = ctx.getTheme();
                int a = r.getColor(android.R.color.system_accent1_400, t);
                int b = r.getColor(android.R.color.system_accent3_400, t);
                int h = r.getColor(android.R.color.system_accent1_300, t);
                // Tonos 500/700: el texto blanco de las tarjetas sigue legible.
                monetTiles = new int[]{
                        r.getColor(android.R.color.system_accent3_500, t),
                        r.getColor(android.R.color.system_accent3_700, t),
                        r.getColor(android.R.color.system_accent1_500, t),
                        r.getColor(android.R.color.system_accent1_700, t),
                        r.getColor(android.R.color.system_accent2_500, t),
                        r.getColor(android.R.color.system_accent2_700, t)};
                accentA = a;
                accentB = b;
                highlight = h;
            } catch (Exception ignored) {
                // Fabricantes con skin propio pueden no exponer system_*.
                monetTiles = null;
            }
        }

        int surface = 0xFF121212;
        int surfaceAlt = 0xFF1A1A1A;
        int text = 0xFFF2F2F2;
        int muted = 0xFF9A989E;
        int line = 0xFF3A383D;
        Palette p = new Palette(accentA, accentB, highlight, surface, surfaceAlt, text,
                muted, line, contrastOn(highlight));
        if (monetTiles != null) {
            int[][] tiles = {p.starterTile, p.classicTile, p.automixTile};
            for (int i = 0; i < tiles.length; i++) {
                tiles[i][0] = monetTiles[i * 2];
                tiles[i][1] = monetTiles[i * 2 + 1];
            }
        }
        return p;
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
