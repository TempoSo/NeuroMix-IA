package com.neuromix.ai;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Recibe las acciones de la notificación de reproducción (pausa / parar) y las
 * entrega a la {@link AudioSession} viva. Sin esto, la notificación necesitaría
 * un servicio en primer plano.
 */
public final class AudioRelay extends BroadcastReceiver {

    static final String ACTION = "com.neuromix.ai.TRANSPORT";
    static final String EXTRA_WHAT = "what";

    static AudioSession session;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || session == null) return;
        if (!ACTION.equals(intent.getAction())) return;
        session.handleAction(intent.getIntExtra(EXTRA_WHAT, 0));
    }
}
