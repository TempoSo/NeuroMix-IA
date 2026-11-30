package com.neuromix.ai;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;

/**
 * Plato propio: vinilo con surcos, arco de progreso y una carátula generada
 * en el dispositivo a partir del nombre de la pista. No se copian portadas.
 */
final class PlatterView extends View {

    private final Paint disc = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint groove = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint label = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint coverBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF coverRect = new RectF();

    private int accent = Color.CYAN;
    private int highlight = Color.YELLOW;
    private float rotation;
    private String letter = "A";
    private String coverText = "A";

    PlatterView(Context ctx) {
        super(ctx);
        disc.setColor(Color.rgb(14, 16, 20));
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(3f);
        groove.setStyle(Paint.Style.STROKE);
        groove.setStrokeWidth(1.5f);
        groove.setColor(Color.argb(38, 255, 255, 255));
        label.setColor(Color.rgb(26, 30, 38));
        dot.setStyle(Paint.Style.FILL);
        coverBorder.setStyle(Paint.Style.STROKE);
        coverBorder.setStrokeWidth(1.5f);
        coverBorder.setColor(Color.argb(120, 255, 255, 255));
        textPaint.setTextAlign(Paint.Align.CENTER);
        textPaint.setStyle(Paint.Style.FILL);
        textPaint.setFakeBoldText(true);
    }

    void setAccent(int color) {
        accent = color;
        ring.setColor(color);
        dot.setColor(color);
        textPaint.setColor(Color.WHITE);
        coverBorder.setColor(color);
        invalidate();
    }

    void setHighlight(int color) {
        highlight = color;
        invalidate();
    }

    void setLetter(String value) {
        letter = value == null || value.isEmpty() ? "?" : value.substring(0, 1).toUpperCase();
        // Se llama una sola vez al construir el deck; sin pista, el plato debe
        // mostrar la letra de SU deck (antes el B heredaba la A del campo inicial).
        coverText = letter;
        invalidate();
    }

    /** Iniciales del nombre de la pista, con fallback a la letra del deck. */
    void setCover(String name) {
        if (name == null || name.trim().isEmpty()) {
            coverText = letter;
        } else {
            String clean = name.replaceAll("\\.[^.]+$", "").trim();
            String[] words = clean.split("[\\s_\\-]+");
            StringBuilder sb = new StringBuilder();
            for (String w : words) {
                if (w.isEmpty()) continue;
                sb.append(Character.toUpperCase(w.charAt(0)));
                if (sb.length() == 2) break;
            }
            coverText = sb.length() == 0 ? letter : sb.substring(0, Math.min(2, sb.length()));
        }
        invalidate();
    }

    void setSpin(float degrees) {
        rotation = degrees % 360f;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float cx = w / 2f;
        float cy = h / 2f;
        float radius = Math.min(w, h) / 2f - 2f;
        if (radius <= 4f) return;

        canvas.drawCircle(cx, cy, radius, disc);
        canvas.drawCircle(cx, cy, radius - 1.5f, ring);

        canvas.drawCircle(cx, cy, radius * 0.78f, groove);
        canvas.drawCircle(cx, cy, radius * 0.68f, groove);
        canvas.drawCircle(cx, cy, radius * 0.58f, groove);

        // Arco de progreso sobre el borde.
        Paint arc = new Paint(Paint.ANTI_ALIAS_FLAG);
        arc.setStyle(Paint.Style.STROKE);
        arc.setStrokeWidth(Math.max(2f, radius * 0.06f));
        arc.setColor(highlight);
        arc.setStrokeCap(Paint.Cap.ROUND);
        RectF arcBox = new RectF(cx - radius + 3, cy - radius + 3,
                cx + radius - 3, cy + radius - 3);
        canvas.drawArc(arcBox, -90f, Math.max(2f, rotation * 0.25f), false, arc);

        float labelR = radius * 0.43f;
        float size = labelR * 1.55f;
        coverRect.set(cx - size / 2f, cy - size / 2f, cx + size / 2f, cy + size / 2f);
        int darkA = darken(accent, 0.45f);
        int darkB = darken(highlight, 0.40f);
        label.setShader(new LinearGradient(coverRect.left, coverRect.top,
                coverRect.right, coverRect.bottom, darkA, darkB, Shader.TileMode.CLAMP));
        float corner = size * 0.16f;
        canvas.drawRoundRect(coverRect, corner, corner, label);
        label.setShader(null);
        canvas.drawRoundRect(coverRect, corner, corner, coverBorder);

        textPaint.setTextSize(size * 0.40f);
        canvas.drawText(coverText, cx, cy + textPaint.getTextSize() * 0.35f, textPaint);

        double rad = Math.toRadians(rotation - 90f);
        float dx = (float) (Math.cos(rad) * radius * 0.86f);
        float dy = (float) (Math.sin(rad) * radius * 0.86f);
        canvas.drawCircle(cx + dx, cy + dy, Math.max(3f, radius * 0.05f), dot);
    }

    private static int darken(int color, float factor) {
        return Color.rgb(
                (int) (Color.red(color) * factor),
                (int) (Color.green(color) * factor),
                (int) (Color.blue(color) * factor));
    }
}
