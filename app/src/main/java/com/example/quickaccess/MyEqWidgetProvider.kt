package com.example.quickaccess

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.audio.AudioEngineController

class MyEqWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    for (widgetId in appWidgetIds) {
      updateSingleWidget(context, appWidgetManager, widgetId)
    }
  }

  override fun onReceive(context: Context, intent: Intent) {
    super.onReceive(context, intent)
    val controller = AudioEngineController.getInstance(context)
    when (intent.action) {
      ACTION_WIDGET_TOGGLE_POWER -> {
        controller.toggleMaster()
        updateAllWidgets(context)
      }
      ACTION_WIDGET_NEXT_PRESET -> {
        controller.cycleNextPreset()
        updateAllWidgets(context)
      }
      ACTION_WIDGET_TOGGLE_BOOST -> {
        controller.toggleQuickBoost()
        updateAllWidgets(context)
      }
    }
  }

  companion object {
    const val ACTION_WIDGET_TOGGLE_POWER = "com.example.widget.TOGGLE_POWER"
    const val ACTION_WIDGET_NEXT_PRESET = "com.example.widget.NEXT_PRESET"
    const val ACTION_WIDGET_TOGGLE_BOOST = "com.example.widget.TOGGLE_BOOST"

    fun updateAllWidgets(context: Context) {
      val manager = AppWidgetManager.getInstance(context)
      val component = ComponentName(context, MyEqWidgetProvider::class.java)
      val ids = manager.getAppWidgetIds(component)
      for (id in ids) {
        updateSingleWidget(context, manager, id)
      }
    }

    private fun updateSingleWidget(
      context: Context,
      manager: AppWidgetManager,
      widgetId: Int,
    ) {
      val state = AudioEngineController.getInstance(context).state.value
      val views = RemoteViews(context.packageName, R.layout.widget_myeq)

      val boostPct = ((state.volumeBoostMb / 1500f) * 100).toInt().coerceIn(0, 133)
      views.setTextViewText(R.id.widget_preset_name, state.activePresetName)
      views.setTextViewText(R.id.widget_device, state.connectedDevice.displayName)
      views.setTextViewText(R.id.widget_boost_badge, "Boost +$boostPct%")

      if (state.masterEnabled) {
        views.setTextViewText(R.id.widget_btn_power, "ON")
        views.setInt(R.id.widget_btn_power, "setBackgroundResource", R.drawable.widget_pill_active)
        views.setTextColor(R.id.widget_btn_power, Color.parseColor("#091018"))
      } else {
        views.setTextViewText(R.id.widget_btn_power, "OFF")
        views.setInt(R.id.widget_btn_power, "setBackgroundResource", R.drawable.widget_pill_inactive)
        views.setTextColor(R.id.widget_btn_power, Color.parseColor("#E8EEF8"))
      }

      if (boostPct > 0) {
        views.setTextViewText(R.id.widget_btn_boost, "+$boostPct%")
      } else {
        views.setTextViewText(R.id.widget_btn_boost, "+Boost")
      }

      val openAppIntent =
        PendingIntent.getActivity(
          context,
          100,
          Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      views.setOnClickPendingIntent(R.id.widget_header, openAppIntent)

      views.setOnClickPendingIntent(
        R.id.widget_btn_power,
        broadcastIntent(context, ACTION_WIDGET_TOGGLE_POWER, 101),
      )
      views.setOnClickPendingIntent(
        R.id.widget_btn_preset,
        broadcastIntent(context, ACTION_WIDGET_NEXT_PRESET, 102),
      )
      views.setOnClickPendingIntent(
        R.id.widget_btn_boost,
        broadcastIntent(context, ACTION_WIDGET_TOGGLE_BOOST, 103),
      )

      manager.updateAppWidget(widgetId, views)
    }

    private fun broadcastIntent(
      context: Context,
      action: String,
      requestCode: Int,
    ): PendingIntent {
      val intent = Intent(context, MyEqWidgetProvider::class.java).setAction(action)
      return PendingIntent.getBroadcast(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
    }
  }
}
