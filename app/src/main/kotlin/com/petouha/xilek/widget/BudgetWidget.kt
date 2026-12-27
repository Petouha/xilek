package com.petouha.xilek.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.widget.RemoteViews
import androidx.compose.ui.graphics.toArgb
import com.petouha.diode.DarkColors
import com.petouha.diode.DiodeColors
import com.petouha.diode.DotFont
import com.petouha.diode.LightColors
import com.petouha.diode.money.Money
import com.petouha.xilek.MainActivity
import com.petouha.xilek.R
import com.petouha.xilek.XilekApp
import com.petouha.xilek.budget.Budget
import com.petouha.xilek.budget.totals
import com.petouha.xilek.ui.AppLanguage
import com.petouha.xilek.ui.inSentence
import com.petouha.xilek.ui.spoken

/**
 * What is left to spend, on the home screen, and a "+" that opens the add sheet.
 * It does not count the days: nothing redraws it at midnight, so the count would be wrong by morning.
 */
class BudgetWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        manager.updateAppWidget(ids, views(context, (context.applicationContext as XilekApp).store.budget))
    }

    companion object {
        private fun component(context: Context) = ComponentName(context, BudgetWidget::class.java)

        fun refresh(context: Context, budget: Budget) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(component(context))
            if (ids.isNotEmpty()) manager.updateAppWidget(ids, views(context, budget))
        }

        fun canBeAdded(context: Context) = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

        /** Android asks the user whether they want to place the widget. */
        fun offer(context: Context) {
            AppWidgetManager.getInstance(context).requestPinAppWidget(component(context), null, null)
        }
    }
}

private fun views(app: Context, budget: Budget) = RemoteViews(app.packageName, R.layout.widget).apply {
    val context = app.createConfigurationContext(AppLanguage.configuration())
    val month = budget.month
    val totals = month?.totals(budget.categories)
    val over = totals != null && totals.over > 0
    val uncovered = totals != null && totals.uncovered > 0
    val amount = if (totals == null) 0 else if (over) totals.over else if (uncovered) totals.unspent else totals.left
    val figure = if (month == null) context.getString(R.string.app_name) else Money.digits(amount)
    val note = when {
        month == null -> context.getString(R.string.widget_start)
        over -> context.getString(R.string.widget_over, month.name.inSentence())
        uncovered -> context.getString(R.string.widget_uncovered, Money.format(totals.reserved))
        else -> context.getString(R.string.widget_left, month.nextPay.spoken())
    }
    setImageViewBitmap(R.id.figure, dots(figure, context.resources.displayMetrics.density * 5))
    setContentDescription(R.id.figure, if (month == null) figure else Money.format(amount))
    setTextViewText(R.id.note, note)
    // The home screen would read this one in the phone's language.
    setContentDescription(R.id.add, context.getString(R.string.add))

    // The widget follows the phone's theme, which picks between the two values itself.
    setBoth(R.id.root, "setBackgroundTintList") { it.card }
    setInk(R.id.figure, "setColorFilter") { if (over) it.signalText else it.text }
    setInk(R.id.note, "setTextColor") { it.textMuted }
    setBoth(R.id.add, "setBackgroundTintList") { it.signal }
    setInk(R.id.add, "setColorFilter") { it.onSignal }

    setOnClickPendingIntent(R.id.root, open(app, Intent.ACTION_MAIN))
    setOnClickPendingIntent(R.id.add, open(app, MainActivity.ACTION_ADD))
}

private fun RemoteViews.setInk(id: Int, method: String, color: (DiodeColors) -> androidx.compose.ui.graphics.Color) =
    setColorInt(id, method, color(LightColors).toArgb(), color(DarkColors).toArgb())

private fun RemoteViews.setBoth(id: Int, method: String, color: (DiodeColors) -> androidx.compose.ui.graphics.Color) =
    setColorStateList(id, method, ColorStateList.valueOf(color(LightColors).toArgb()), ColorStateList.valueOf(color(DarkColors).toArgb()))

private fun open(context: Context, action: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** A widget cannot show a Compose component: the dots are drawn into an image, in white, then tinted. */
private fun dots(text: String, pitch: Float): Bitmap {
    val grid = DotFont.grid(text)
    val bitmap = Bitmap.createBitmap((grid[0].size * pitch).toInt().coerceAtLeast(1), (grid.size * pitch).toInt(), Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    grid.forEachIndexed { row, cells ->
        cells.forEachIndexed { column, lit -> if (lit) canvas.drawCircle((column + 0.5f) * pitch, (row + 0.5f) * pitch, pitch * 0.47f, paint) }
    }
    return bitmap
}
