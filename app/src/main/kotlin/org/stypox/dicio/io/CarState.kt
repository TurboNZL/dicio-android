package org.stypox.dicio.io

import android.app.Application
import android.content.Context
import androidx.car.app.connection.CarConnection

/** Whether the phone is currently projecting to Android Auto, used to mark chat items from the car. */
object CarState {
    @Volatile
    private var projecting = false

    @Volatile
    private var enabled = true

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences("dicio_car", Context.MODE_PRIVATE)

    /** Call once from [Application.onCreate] (main thread). */
    fun init(app: Application) {
        enabled = prefs(app).getBoolean("mark", true)
        CarConnection(app).type.observeForever {
            projecting = it == CarConnection.CONNECTION_TYPE_PROJECTION
        }
    }

    fun isMarkEnabled(context: Context): Boolean = prefs(context).getBoolean("mark", true)
    fun setMarkEnabled(context: Context, value: Boolean) {
        enabled = value
        prefs(context).edit().putBoolean("mark", value).apply()
    }

    /** True when a question asked right now should be marked as coming from Android Auto. */
    fun isMarking(): Boolean = enabled && projecting
}
