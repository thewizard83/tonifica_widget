package it.tonifica.widget

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import io.flutter.embedding.engine.plugins.FlutterPlugin
import io.flutter.embedding.engine.plugins.activity.ActivityAware
import io.flutter.embedding.engine.plugins.activity.ActivityPluginBinding
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.PluginRegistry

class TonificaWidgetPlugin : FlutterPlugin, MethodChannel.MethodCallHandler, ActivityAware,
    PluginRegistry.RequestPermissionsResultListener {

    private lateinit var channel: MethodChannel
    private lateinit var context: Context
    private var activity: Activity? = null
    private var binding: ActivityPluginBinding? = null
    private val pendenti = mutableMapOf<Int, MethodChannel.Result>()

    override fun onAttachedToEngine(b: FlutterPlugin.FlutterPluginBinding) {
        context = b.applicationContext
        channel = MethodChannel(b.binaryMessenger, "tonifica_widget")
        channel.setMethodCallHandler(this)
    }

    override fun onDetachedFromEngine(b: FlutterPlugin.FlutterPluginBinding) {
        channel.setMethodCallHandler(null)
    }

    override fun onMethodCall(call: MethodCall, result: MethodChannel.Result) {
        when (call.method) {
            "aggiorna" -> {
                context.getSharedPreferences(TonificaWidgetProvider.PREFS, Context.MODE_PRIVATE)
                    .edit().putString(TonificaWidgetProvider.CHIAVE, call.argument<String>("json") ?: "{}").apply()
                TonificaWidgetProvider.aggiornaTutti(context)
                result.success(true)
            }
            "notifica" -> {
                Promemoria.mostra(context, call.argument<Int>("id") ?: 1, call.argument<String>("titolo") ?: "Tonifica", call.argument<String>("testo") ?: "")
                result.success(true)
            }
            "programmaPromemoria" -> {
                Promemoria.programma(context, call.argument<String>("json") ?: "[]")
                result.success(Promemoria.esatti(context))
            }
            "promemoriaProgrammati" -> result.success(Promemoria.salvati(context))
            "allarmiEsatti" -> result.success(Promemoria.esatti(context))
            "apriPermessoAllarmi" ->
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) result.success(false)
                else {
                    val i = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    result.success(try { (activity ?: context).startActivity(i); true } catch (_: Exception) { false })
                }
            "notificheAbilitate" -> result.success(NotificationManagerCompat.from(context).areNotificationsEnabled())
            "richiediPermessoNotifiche" ->
                if (Build.VERSION.SDK_INT < 33) result.success(NotificationManagerCompat.from(context).areNotificationsEnabled())
                else chiedi(Manifest.permission.POST_NOTIFICATIONS, 4711, result)
            "richiediPermessoPassi" ->
                if (Build.VERSION.SDK_INT < 29) result.success(true)
                else chiedi(Manifest.permission.ACTIVITY_RECOGNITION, 4712, result)
            "passiTotali" -> leggiPassi(result)
            "aggiungiAllaHome" -> {
                val m = AppWidgetManager.getInstance(context)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && m.isRequestPinAppWidgetSupported) {
                    result.success(m.requestPinAppWidget(ComponentName(context, TonificaWidgetProvider::class.java), null, null))
                } else result.success(false)
            }
            else -> result.notImplemented()
        }
    }

    private fun chiedi(permesso: String, codice: Int, result: MethodChannel.Result) {
        if (ContextCompat.checkSelfPermission(context, permesso) == PackageManager.PERMISSION_GRANTED) {
            result.success(true); return
        }
        val a = activity ?: run { result.success(false); return }
        pendenti[codice] = result
        ActivityCompat.requestPermissions(a, arrayOf(permesso), codice)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray): Boolean {
        val r = pendenti.remove(requestCode) ?: return false
        r.success(grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED)
        return true
    }

    /** Legge il contatore passi cumulativo (TYPE_STEP_COUNTER). */
    private fun leggiPassi(result: MethodChannel.Result) {
        if (Build.VERSION.SDK_INT >= 29 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED
        ) { result.success(-1); return }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensore = sm.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: run { result.success(-1); return }
        var risposto = false
        val handler = Handler(Looper.getMainLooper())
        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                if (risposto) return
                risposto = true
                sm.unregisterListener(this)
                result.success(e.values[0].toInt())
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        sm.registerListener(listener, sensore, SensorManager.SENSOR_DELAY_NORMAL)
        handler.postDelayed({
            if (!risposto) {
                risposto = true
                sm.unregisterListener(listener)
                result.success(-1)
            }
        }, 4000)
    }

    override fun onAttachedToActivity(b: ActivityPluginBinding) {
        activity = b.activity; binding = b; b.addRequestPermissionsResultListener(this)
    }
    override fun onDetachedFromActivityForConfigChanges() = onDetachedFromActivity()
    override fun onReattachedToActivityForConfigChanges(b: ActivityPluginBinding) = onAttachedToActivity(b)
    override fun onDetachedFromActivity() {
        binding?.removeRequestPermissionsResultListener(this); binding = null; activity = null
    }

}
