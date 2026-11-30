// EV Supervision Lite — built by Kevin Vavelin, Codetics
// https://codetics.fr
// Copyright (c) 2026 Kevin Vavelin, Codetics
// SPDX-License-Identifier: LicenseRef-Codetics-Attribution-1.0

package fr.codetics.evapp.widget

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import fr.codetics.evapp.EvApp
import fr.codetics.evapp.MainActivity
import fr.codetics.evapp.R
import fr.codetics.evapp.app.Launch
import fr.codetics.evapp.core.Formatters
import fr.codetics.evapp.ui.theme.DarkColors
import fr.codetics.evapp.ui.theme.LightColors
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ChargingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = ChargingWidget()
}

class ChargingWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(SMALL, WIDE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshot = WidgetSnapshotStore(context).load() ?: ChargingSnapshot(ChargingSnapshot.Status.SignedOut)
        provideContent { GlanceTheme(colors = colors) { ChargingWidgetContent(snapshot) } }
    }

    companion object {
        private val colors = ColorProviders(light = LightColors, dark = DarkColors)
        val SMALL = DpSize(120.dp, 120.dp)
        val WIDE = DpSize(250.dp, 120.dp)
    }
}

/** Refreshes the charging state from the server, starting the app model if the process was cold. */
class RefreshChargingAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val model = (context.applicationContext as EvApp).model
        withContext(Dispatchers.Main) {
            model.bootstrap()
            model.awaitConnection(15.seconds)
            if (model.launch == Launch.Ready) model.charging.refresh()
            model.widgets.publish(model.principal, model.charging.active) { model.stations.station(it)?.name }
        }
    }
}

@Composable
private fun ChargingWidgetContent(snapshot: ChargingSnapshot) {
    val context = LocalContext.current
    val open =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                if (snapshot.status == ChargingSnapshot.Status.Charging && snapshot.transactionId != null) {
                    putExtra("transaction_id", snapshot.transactionId.toString())
                } else {
                    putExtra(MainActivity.EXTRA_OPEN_TAB, MainActivity.TAB_CHARGE)
                }
            }
    Column(
        modifier =
            GlanceModifier.fillMaxSize()
                .background(GlanceTheme.colors.widgetBackground)
                .cornerRadius(16.dp)
                .padding(12.dp)
                .clickable(actionStartActivity(open)),
    ) {
        when (snapshot.status) {
            ChargingSnapshot.Status.Charging -> Charging(snapshot)
            ChargingSnapshot.Status.Idle ->
                Message(R.drawable.sym_ev_station_fill, context.getString(R.string.widget_no_charge), context.getString(R.string.widget_tap_to_start))
            ChargingSnapshot.Status.SignedOut ->
                Message(R.drawable.sym_account_circle, context.getString(R.string.widget_sign_in), null)
        }
    }
}

@Composable
private fun ColumnScope.Charging(snapshot: ChargingSnapshot) {
    val context = LocalContext.current
    val wide = LocalSize.current.width >= ChargingWidget.WIDE.width
    Row(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxWidth()) {
        Image(
            provider = ImageProvider(R.drawable.sym_bolt_fill),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(16.dp),
        )
        Spacer(GlanceModifier.width(4.dp))
        Text(
            context.getString(R.string.charging),
            style = TextStyle(color = GlanceTheme.colors.primary, fontWeight = FontWeight.Bold, fontSize = 13.sp),
            modifier = GlanceModifier.defaultWeight(),
        )
        Image(
            provider = ImageProvider(R.drawable.sym_refresh),
            contentDescription = context.getString(R.string.widget_refresh),
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurfaceVariant),
            modifier = GlanceModifier.size(20.dp).clickable(actionRunCallback<RefreshChargingAction>()),
        )
    }
    if (wide) {
        Text(
            listOfNotNull(snapshot.stationName, snapshot.connectorId?.let { context.getString(R.string.widget_connector, it) }).joinToString(" · "),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
            maxLines = 1,
        )
    }
    Spacer(GlanceModifier.defaultWeight())
    Row(verticalAlignment = Alignment.Bottom, modifier = GlanceModifier.fillMaxWidth()) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                Formatters.energy(snapshot.energyKwh),
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = if (wide) 26.sp else 22.sp),
                maxLines = 1,
            )
            Text(
                Formatters.power(snapshot.powerKw),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            snapshot.startedAt?.let { Elapsed(it) }
            if (wide) {
                snapshot.price?.let {
                    Text(
                        Formatters.price(BigDecimal.valueOf(it), snapshot.currency),
                        style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 13.sp),
                    )
                }
            }
        }
    }
    snapshot.stateOfCharge?.let { soc ->
        Spacer(GlanceModifier.height(6.dp))
        LinearProgressIndicator(
            progress = soc / 100f,
            color = GlanceTheme.colors.primary,
            backgroundColor = GlanceTheme.colors.secondaryContainer,
            modifier = GlanceModifier.fillMaxWidth().height(6.dp),
        )
    }
    if (wide) {
        Spacer(GlanceModifier.height(4.dp))
        Text(
            context.getString(
                R.string.widget_updated_at,
                DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(snapshot.updatedAt.atZone(ZoneId.systemDefault())),
            ),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
        )
    }
}

/** A ticking chronometer: Glance has no timer text, so it embeds a platform Chronometer. */
@Composable
private fun Elapsed(startedAt: Instant) {
    val context = LocalContext.current
    val elapsed = (Instant.now().toEpochMilli() - startedAt.toEpochMilli()).coerceAtLeast(0)
    val views =
        RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
            setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime() - elapsed, null, true)
        }
    AndroidRemoteViews(views)
}

@Composable
private fun ColumnScope.Message(icon: Int, title: String, detail: String?) {
    Image(
        provider = ImageProvider(icon),
        contentDescription = null,
        colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
        modifier = GlanceModifier.size(28.dp),
    )
    Spacer(GlanceModifier.defaultWeight())
    Text(title, style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 15.sp), maxLines = 2)
    detail?.let { Text(it, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 2) }
}
