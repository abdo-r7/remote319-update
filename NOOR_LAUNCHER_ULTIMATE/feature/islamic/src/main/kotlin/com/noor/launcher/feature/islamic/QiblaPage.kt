package com.noor.launcher.feature.islamic

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.Surface
import android.view.View
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.noor.launcher.core.common.text.Numerals
import com.noor.launcher.core.designsystem.component.EmptyState
import com.noor.launcher.core.designsystem.component.NoorPrimaryButton
import com.noor.launcher.core.designsystem.component.glass
import com.noor.launcher.core.designsystem.icon.NoorIcons
import com.noor.launcher.core.designsystem.theme.Noor
import com.noor.launcher.core.designsystem.theme.NoorShapes
import com.noor.launcher.core.designsystem.theme.NoorSpacing
import com.noor.launcher.core.islamic.Qibla
import com.noor.launcher.core.islamic.qibla.CompassAccuracy
import com.noor.launcher.core.islamic.qibla.HeadingSmoother
import com.noor.launcher.core.islamic.qibla.QiblaAlignment
import com.noor.launcher.core.model.NumeralStyle
import com.noor.launcher.core.model.PrayerLocation
import com.noor.launcher.core.ui.LocalAppearance
import com.noor.launcher.core.ui.displayName
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun QiblaPage(
    onBack: () -> Unit,
    onOpenSettings: (String) -> Unit,
    viewModel: IslamicViewModel = hiltViewModel(),
    previewHeading: Float? = null,
) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    IslamicPageScaffold(stringResource(R.string.qibla_title), onBack) {
        val s = settings ?: return@IslamicPageScaffold LoadingBlock()
        val location = s.prayer.location
        if (location == null) {
            EmptyState(
                title = stringResource(R.string.hub_location_title),
                message = stringResource(R.string.hub_location_message),
                icon = NoorIcons.Qibla,
                modifier = Modifier.fillMaxWidth(),
                action = {
                    NoorPrimaryButton(stringResource(R.string.hub_set_location), { onOpenSettings(IslamicSettingsLinks.LOCATION) }, icon = NoorIcons.Location)
                },
            )
        } else {
            QiblaContent(location, previewHeading)
        }
    }
}

@Composable
private fun QiblaContent(location: PrayerLocation, previewHeading: Float?) {
    val bearing = remember(location) { Qibla.bearing(location.latitude, location.longitude) }
    val distance = remember(location) { Qibla.distanceKm(location.latitude, location.longitude) }
    // A fixed reading instead of the sensors: screenshots, which have no compass to read.
    val compass = if (previewHeading != null) {
        remember(previewHeading) { CompassState().apply { heading = previewHeading; hasReading = true } }
    } else {
        rememberCompass(location)
    }
    val numerals = LocalAppearance.current.numerals
    val view = LocalView.current
    val haptics = hapticsOn()
    var aligned by remember { mutableStateOf(false) }
    if (compass != null) {
        LaunchedEffect(compass, bearing) {
            val alignment = QiblaAlignment()
            snapshotFlow { compass.heading.toDouble() to compass.hasReading }.collect { (heading, has) ->
                if (!has) return@collect
                if (alignment.update(heading, bearing)) view.confirm(haptics)
                aligned = alignment.aligned
            }
        }
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(NoorSpacing.md))
        if (compass == null) {
            Text(
                stringResource(R.string.qibla_no_sensor_title),
                style = Noor.type.titleSmall,
                color = Noor.colors.textPrimary,
            )
            Text(
                stringResource(R.string.qibla_no_sensor_message, degrees(bearing, numerals)),
                style = Noor.type.bodySmall,
                color = Noor.colors.textSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = NoorSpacing.xxl, vertical = NoorSpacing.sm),
            )
        }
        BoxWithConstraints(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val size = min(maxWidth * 0.86f, 340.dp)
            CompassDial(
                heading = { compass?.heading ?: 0f },
                bearing = bearing,
                aligned = aligned,
                modifier = Modifier.size(size),
            )
        }
        Spacer(Modifier.height(NoorSpacing.lg))
        if (compass != null) {
            Guidance(compass, bearing, aligned, numerals)
        }
        Spacer(Modifier.height(NoorSpacing.lg))
        InfoCard(location, bearing, distance, numerals)
        Spacer(Modifier.height(NoorSpacing.xxxl))
    }
}

@Composable
private fun Guidance(compass: CompassState, bearing: Double, aligned: Boolean, numerals: NumeralStyle) {
    val turn by remember(compass, bearing) { derivedStateOf { Qibla.delta(compass.heading.toDouble(), bearing).roundToInt() } }
    val text = when {
        !compass.hasReading -> ""
        aligned -> stringResource(R.string.qibla_aligned)
        turn > 0 -> stringResource(R.string.qibla_turn_right, Numerals.format(turn, numerals))
        else -> stringResource(R.string.qibla_turn_left, Numerals.format(abs(turn), numerals))
    }
    val color by animateColorAsState(if (aligned) Noor.colors.islamic else Noor.colors.textPrimary, Noor.motion.standard(), label = "qibla-text")
    Text(
        text,
        style = Noor.type.title,
        color = color,
        modifier = Modifier.heightIn(min = 32.dp).semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (compass.accuracy.needsCalibration) {
        Notice(stringResource(R.string.qibla_calibrate))
    } else if (compass.tilted) {
        Notice(stringResource(R.string.qibla_hold_flat))
    }
}

@Composable
private fun Notice(text: String) {
    Row(
        Modifier
            .padding(horizontal = NoorSpacing.lg, vertical = NoorSpacing.sm)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large, islamicTint = true)
            .padding(NoorSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NoorIcons.Compass, null, tint = Noor.colors.islamic, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(NoorSpacing.md))
        Text(text, style = Noor.type.bodySmall, color = Noor.colors.textPrimary)
    }
}

@Composable
private fun InfoCard(location: PrayerLocation, bearing: Double, distance: Double, numerals: NumeralStyle) {
    Column(
        Modifier
            .padding(horizontal = NoorSpacing.lg)
            .fillMaxWidth()
            .glass(Noor.colors, NoorShapes.large)
            .padding(NoorSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(NoorSpacing.xs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            GlyphCircle(NoorIcons.Qibla, size = 36.dp)
            Spacer(Modifier.width(NoorSpacing.md))
            Column {
                Text(stringResource(R.string.qibla_bearing, degrees(bearing, numerals)), style = Noor.type.titleSmall, color = Noor.colors.textPrimary)
                Text(stringResource(R.string.qibla_distance, kilometres(distance, numerals)), style = Noor.type.bodySmall, color = Noor.colors.textSecondary)
            }
        }
        Text(
            stringResource(R.string.qibla_from, location.displayName()) + " · " + stringResource(R.string.qibla_true_north),
            style = Noor.type.caption,
            color = Noor.colors.textTertiary,
        )
    }
}

private fun degrees(value: Double, numerals: NumeralStyle): String = Numerals.format(value.roundToInt(), numerals)

private fun kilometres(value: Double, numerals: NumeralStyle): String {
    val grouped = String.format(Locale.ROOT, "%,d", value.roundToInt())
    return if (numerals == NumeralStyle.EASTERN_ARABIC) Numerals.format(grouped.replace(',', '٬'), numerals) else grouped
}

/**
 * The compass card turns against the phone's heading so north on it points to real north; the
 * Kaaba sits on the card at the Qibla bearing, so it lines up with the fixed pointer at the top
 * exactly when the phone faces the Qibla.
 */
@Composable
private fun CompassDial(heading: () -> Float, bearing: Double, aligned: Boolean, modifier: Modifier = Modifier) {
    val colors = Noor.colors
    val measurer = rememberTextMeasurer()
    val labelStyle = Noor.type.titleSmall
    val north = stringResource(R.string.qibla_north)
    val east = stringResource(R.string.qibla_east)
    val south = stringResource(R.string.qibla_south)
    val west = stringResource(R.string.qibla_west)
    val pointer by animateColorAsState(if (aligned) colors.islamic else colors.accentGlow, Noor.motion.standard(), label = "qibla-pointer")
    val ring by animateColorAsState(if (aligned) colors.islamic else colors.glassStrong, Noor.motion.standard(), label = "qibla-ring")
    Box(modifier.clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        // The rotating card.
        Canvas(Modifier.fillMaxSize().padding(14.dp).graphicsLayer { rotationZ = -heading() }) {
            val r = size.minDimension / 2
            val c = center
            drawCircle(colors.glass, radius = r)
            drawCircle(ring, radius = r, style = Stroke(width = 2.dp.toPx()))
            for (deg in 0 until 360 step 5) {
                val major = deg % 30 == 0
                val length = if (major) 12.dp.toPx() else 6.dp.toPx()
                val a = Math.toRadians(deg.toDouble())
                val outer = Offset(c.x + (r - 6.dp.toPx()) * sin(a).toFloat(), c.y - (r - 6.dp.toPx()) * cos(a).toFloat())
                val inner = Offset(c.x + (r - 6.dp.toPx() - length) * sin(a).toFloat(), c.y - (r - 6.dp.toPx() - length) * cos(a).toFloat())
                drawLine(
                    if (major) colors.textSecondary else colors.textTertiary,
                    inner,
                    outer,
                    strokeWidth = if (major) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round,
                )
            }
            // The way to the Kaaba: a line from the centre to a small Kaaba on the card.
            val b = Math.toRadians(bearing)
            val kaabaRadius = r - 66.dp.toPx()
            val k = Offset(c.x + kaabaRadius * sin(b).toFloat(), c.y - kaabaRadius * cos(b).toFloat())
            drawLine(colors.islamic.copy(alpha = 0.7f), c, k, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
            val cube = 22.dp.toPx()
            rotate(bearing.toFloat(), pivot = k) {
                drawRoundRect(colors.islamicDeep, Offset(k.x - cube / 2, k.y - cube / 2), Size(cube, cube), CornerRadius(3.dp.toPx()))
                drawRect(colors.islamic, Offset(k.x - cube / 2, k.y - cube / 2 + cube * 0.28f), Size(cube, cube * 0.14f))
            }
            drawCircle(colors.textPrimary, radius = 4.dp.toPx(), center = c)
        }
        // The cardinal letters move with the card but stay upright, so they read at any heading.
        // Only this small layer is redrawn as the heading changes; the card itself just turns.
        Canvas(Modifier.fillMaxSize().padding(14.dp)) {
            val r = size.minDimension / 2
            val c = center
            val turn = heading()
            listOf(0 to north, 90 to east, 180 to south, 270 to west).forEach { (deg, label) ->
                val a = Math.toRadians((deg - turn).toDouble())
                val layout = measurer.measure(label, labelStyle.copy(color = if (deg == 0) colors.danger else colors.textPrimary))
                val radius = r - 36.dp.toPx()
                val p = Offset(c.x + radius * sin(a).toFloat(), c.y - radius * cos(a).toFloat())
                drawText(layout, topLeft = Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
            }
        }
        // The fixed pointer: where the phone faces.
        Canvas(Modifier.fillMaxSize()) {
            val w = 18.dp.toPx()
            val h = 16.dp.toPx()
            val path = Path().apply {
                moveTo(center.x, 0f)
                lineTo(center.x + w / 2, h)
                lineTo(center.x - w / 2, h)
                close()
            }
            drawPath(path, pointer)
        }
    }
}

/** What the compass reads, updated by the sensors while the page is shown. */
@androidx.compose.runtime.Stable
private class CompassState {
    /** Degrees from true north, clockwise, smoothed. */
    var heading by mutableFloatStateOf(0f)
    var hasReading by mutableStateOf(false)
    var accuracy by mutableStateOf(CompassAccuracy.HIGH)

    /** Held far from flat: the heading is unreliable. */
    var tilted by mutableStateOf(false)
}

/**
 * Listens to the rotation-vector sensor (or the accelerometer and magnetometer where it is
 * missing) while shown; null on a phone without a magnetometer. The heading is corrected from
 * magnetic to true north with Android's model of the Earth's field at the prayer location.
 */
@Composable
private fun rememberCompass(location: PrayerLocation): CompassState? {
    val context = LocalContext.current
    val view = LocalView.current
    val sensors = remember { context.getSystemService(SensorManager::class.java) }
    val rotationSensor = remember(sensors) { sensors?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) }
    val accelerometer = remember(sensors) { sensors?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) }
    val magnetometer = remember(sensors) { sensors?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) }
    if (sensors == null || magnetometer == null || (rotationSensor == null && accelerometer == null)) return null
    val state = remember { CompassState() }
    val declination = remember(location) {
        GeomagneticField(location.latitude.toFloat(), location.longitude.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    // Only while the page is on screen: leaving the app stops the sensors at once.
    LifecycleStartEffect(sensors, declination) {
        val listener = CompassListener(state, view, declination, useRotationVector = rotationSensor != null)
        if (rotationSensor != null) {
            sensors.registerListener(listener, rotationSensor, SensorManager.SENSOR_DELAY_UI)
        } else {
            sensors.registerListener(listener, accelerometer, SensorManager.SENSOR_DELAY_UI)
        }
        // Also the magnetometer itself: its accuracy says when the compass needs calibrating.
        sensors.registerListener(listener, magnetometer, SensorManager.SENSOR_DELAY_UI)
        onStopOrDispose { sensors.unregisterListener(listener) }
    }
    return state
}

private class CompassListener(
    private val state: CompassState,
    private val view: View,
    private val declination: Float,
    private val useRotationVector: Boolean,
) : SensorEventListener {
    private val smoother = HeadingSmoother()
    private val matrix = FloatArray(9)
    private val remapped = FloatArray(9)
    private val orientation = FloatArray(3)
    private val gravity = FloatArray(3)
    private val field = FloatArray(3)
    private var haveGravity = false
    private var haveField = false

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(matrix, event.values)
                update()
            }
            Sensor.TYPE_ACCELEROMETER -> {
                for (i in 0..2) gravity[i] = if (haveGravity) gravity[i] + LOW_PASS * (event.values[i] - gravity[i]) else event.values[i]
                haveGravity = true
                if (!useRotationVector && haveField && SensorManager.getRotationMatrix(matrix, null, gravity, field)) update()
            }
            Sensor.TYPE_MAGNETIC_FIELD -> {
                state.accuracy = accuracyOf(event.accuracy)
                for (i in 0..2) field[i] = event.values[i]
                haveField = true
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
        if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) state.accuracy = accuracyOf(accuracy)
    }

    private fun update() {
        val (x, y) = when (view.display?.rotation ?: Surface.ROTATION_0) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(matrix, x, y, remapped)
        SensorManager.getOrientation(remapped, orientation)
        val magnetic = Math.toDegrees(orientation[0].toDouble())
        val trueHeading = ((magnetic + declination) % 360.0 + 360.0) % 360.0
        state.heading = smoother.add(trueHeading).toFloat()
        val pitch = Math.toDegrees(orientation[1].toDouble())
        val roll = Math.toDegrees(orientation[2].toDouble())
        state.tilted = abs(pitch) > TILT_LIMIT || abs(roll) > TILT_LIMIT
        state.hasReading = true
    }

    private fun accuracyOf(value: Int): CompassAccuracy = when (value) {
        SensorManager.SENSOR_STATUS_UNRELIABLE -> CompassAccuracy.UNRELIABLE
        SensorManager.SENSOR_STATUS_ACCURACY_LOW -> CompassAccuracy.LOW
        SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM -> CompassAccuracy.MEDIUM
        else -> CompassAccuracy.HIGH
    }

    private companion object {
        const val LOW_PASS = 0.2f
        const val TILT_LIMIT = 55.0
    }
}
