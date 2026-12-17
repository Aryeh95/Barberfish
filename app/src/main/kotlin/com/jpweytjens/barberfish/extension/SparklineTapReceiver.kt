package com.jpweytjens.barberfish.extension

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.jpweytjens.barberfish.datatype.shared.lookaheadStops
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

class SparklineTapReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION = "com.jpweytjens.barberfish.SPARKLINE_TAP"
        const val EXTRA_SURFACE = "surface"
        const val SURFACE_HUD = "hud"
        const val SURFACE_FIELD = "field"
        // Pair<tapTimestamp, nextLookahead>, one per surface, since the HUD strip and the
        // Profile field keep separate lookaheads: each announces only its own taps. Timestamp is
        // always unique (ms), preventing MutableStateFlow deduplication.
        val hudTapSignal = MutableStateFlow(0L to 10)
        val fieldTapSignal = MutableStateFlow(0L to 10)

        // Views render every second, and each getBroadcast is a call into the system for a token
        // that never changes, so each (surface, requestCode) builds its intent once.
        private val tapIntents = ConcurrentHashMap<Pair<String, Int>, PendingIntent>()

        /** The tap intent for [surface]; [requestCode] keeps the HUD's layouts apart. */
        fun tapIntent(context: Context, surface: String, requestCode: Int): PendingIntent =
            tapIntents.getOrPut(surface to requestCode) {
                val intent =
                    Intent(context, SparklineTapReceiver::class.java).apply {
                        action = ACTION
                        putExtra(EXTRA_SURFACE, surface)
                    }
                PendingIntent.getBroadcast(
                    context,
                    requestCode,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
    }

    override fun onReceive(context: Context, intent: Intent) {
        val isField = intent.getStringExtra(EXTRA_SURFACE) == SURFACE_FIELD
        val result = goAsync()
        val job = Job()
        CoroutineScope(Dispatchers.IO + job).launch {
            try {
                withTimeout(5_000L) {
                    if (isField) {
                        val cfg = context.streamFieldSparklineConfig().first()
                        val next = nextLookahead(cfg.lookahead, cfg.lookaheadStops())
                        fieldTapSignal.value = System.currentTimeMillis() to next
                        context.saveFieldSparklineConfig(cfg.copy(lookahead = next))
                    } else {
                        // Writes to the HUD the active profile shows: its own while Custom.
                        context.updateActiveHUDConfig { config ->
                            val strip = config.strip
                            val next = nextLookahead(strip.lookahead, strip.lookaheadStops())
                            hudTapSignal.value = System.currentTimeMillis() to next
                            config.copy(strip = config.strip.copy(lookahead = next))
                        }
                    }
                }
            } finally {
                result.finish()
                job.cancel()
            }
        }
    }
}

// A stored value that is not a stop has index -1, so it restarts the cycle at the first one.
// [stops] are the rider's own (Barberfish+) or the built-in options.
internal fun nextLookahead(current: Int, stops: List<Int> = LOOKAHEAD_OPTIONS): Int =
    stops[(stops.indexOf(current) + 1) % stops.size]
