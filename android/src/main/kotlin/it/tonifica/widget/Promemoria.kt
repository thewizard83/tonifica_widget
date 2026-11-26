package it.tonifica.widget

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import org.json.JSONArray
import org.json.JSONObject

/**
 * Promemoria delle sedute con AlarmManager: esatti (setExactAndAllowWhileIdle)
 * se l'app può programmare sveglie esatte, altrimenti inexact
 * (setAndAllowWhileIdle). La lista è salvata per riprogrammarla dopo un
 * riavvio, un aggiornamento dell'app o quando cambia il permesso.
 */
object Promemoria {
    private const val PREFS = "tonifica_promemoria"
    private const val CHIAVE = "lista"
    const val CANALE = "tonifica"
    const val EXTRA_ID = "id"
    const val EXTRA_TITOLO = "titolo"
    const val EXTRA_TESTO = "testo"

    fun esatti(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    /** Sostituisce tutti i promemoria con quelli in [json] (array di {id, quando, titolo, testo}). */
    fun programma(context: Context, json: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val vecchi = leggi(prefs.getString(CHIAVE, "[]"))
        for (i in 0 until vecchi.length()) annulla(context, vecchi.getJSONObject(i).optInt("id"))
        prefs.edit().putString(CHIAVE, json).apply()
        riprogramma(context)
    }

    /** Riprogramma i promemoria salvati ancora nel futuro. */
    fun riprogramma(context: Context) {
        val lista = leggi(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHIAVE, "[]"))
        val adesso = System.currentTimeMillis()
        for (i in 0 until lista.length()) {
            val p = lista.getJSONObject(i)
            val quando = p.optLong("quando")
            if (quando > adesso) imposta(context, p, quando)
        }
    }

    fun salvati(context: Context): String =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(CHIAVE, "[]") ?: "[]"

    private fun leggi(s: String?): JSONArray = try { JSONArray(s ?: "[]") } catch (_: Exception) { JSONArray() }

    private fun intento(context: Context, id: Int, p: JSONObject? = null): PendingIntent {
        val i = Intent(context, PromemoriaReceiver::class.java).setAction("it.tonifica.widget.PROMEMORIA.$id")
        if (p != null) {
            i.putExtra(EXTRA_ID, id).putExtra(EXTRA_TITOLO, p.optString("titolo")).putExtra(EXTRA_TESTO, p.optString("testo"))
        }
        return PendingIntent.getBroadcast(context, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun imposta(context: Context, p: JSONObject, quando: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = intento(context, p.optInt("id"), p)
        try {
            if (esatti(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quando, pi)
        }
    }

    private fun annulla(context: Context, id: Int) {
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(intento(context, id))
    }

    fun mostra(context: Context, id: Int, titolo: String, testo: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            nm.createNotificationChannel(NotificationChannel(CANALE, context.getString(R.string.tonifica_canale), NotificationManager.IMPORTANCE_DEFAULT))
        }
        val pi = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, id, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val n = NotificationCompat.Builder(context, CANALE)
            .setSmallIcon(R.drawable.tonifica_notifica)
            .setColor(0xFF6B5BE6.toInt())
            .setContentTitle(titolo)
            .setContentText(testo)
            .setStyle(NotificationCompat.BigTextStyle().bigText(testo))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .apply { if (pi != null) setContentIntent(pi) }
            .build()
        try { NotificationManagerCompat.from(context).notify(id, n) } catch (_: SecurityException) {}
    }
}

/** Mostra il promemoria quando scatta la sveglia. */
class PromemoriaReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(Promemoria.EXTRA_ID, -1)
        if (id < 0) return
        Promemoria.mostra(context, id, intent.getStringExtra(Promemoria.EXTRA_TITOLO) ?: "Tonifica", intent.getStringExtra(Promemoria.EXTRA_TESTO) ?: "")
    }
}

/** Dopo riavvio, aggiornamento dell'app o cambio del permesso sveglie esatte. */
class PromemoriaAvvioReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED" -> Promemoria.riprogramma(context)
        }
    }
}
