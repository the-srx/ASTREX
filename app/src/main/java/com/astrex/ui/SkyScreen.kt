package com.astrex.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrex.astro.ConstellationDetails
import com.astrex.astro.DetailRow
import com.astrex.astro.DetailsBuilder
import com.astrex.astro.Landscape
import com.astrex.astro.ObjectDetails
import com.astrex.astro.Selection
import com.astrex.astro.SkyCompute
import com.astrex.astro.SkySnapshot
import com.astrex.astro.VisibilityInfo
import com.astrex.data.SkyCatalog
import com.astrex.sensor.Basis
import com.astrex.sensor.OrientationTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.roundToInt

/** Colours for the screen; in night mode everything is red so night vision is kept. */
private class Pal(val night: Boolean) {
    val text = if (night) Color(0xFFFF6A58) else Color.White
    val body = if (night) Color(0xFFE0584A) else Color(0xFFE6ECFF)
    val dim = if (night) Color(0xFFA8473D) else Color(0xFF8FA0CC)
    val accent = if (night) Color(0xFFD9503F) else Color(0xFF7FA6FF)
    val warn = if (night) Color(0xFFD9503F) else Color(0xFFFFC857)
    val card = if (night) Color(0xF01E0906) else Color(0xF2101426)
    val btn = if (night) Color(0xFF4A120D) else Color(0xFF2B3A7A)
    val btnOn = if (night) Color(0xFF8A2118) else Color(0xFF4F6BE0)
    val btnText = if (night) Color(0xFFFF8272) else Color.White
    val good = if (night) Color(0xFFE05545) else Color(0xFF4CAF50)
    val mid = if (night) Color(0xFFB8422F) else Color(0xFFFFB300)
    val bad = if (night) Color(0xFF8A2E22) else Color(0xFFFF7043)
    val none = if (night) Color(0xFF6A2A22) else Color(0xFF9E9E9E)
}

/** Azimuth and altitude (degrees) of the direction the camera looks at. */
private fun azAlt(b: Basis): Pair<Float, Float> {
    val alt = Math.toDegrees(asin(b.fwd[2].toDouble().coerceIn(-1.0, 1.0)))
    val az = (Math.toDegrees(atan2(b.fwd[0].toDouble(), b.fwd[1].toDouble())) + 360.0) % 360.0
    return az.toFloat() to alt.toFloat()
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy  HH:mm:ss")

@Composable
fun SkyScreen(
    catalog: SkyCatalog,
    assets: SkyAssets,
    settings: SkySettings,
    latDeg: Double,
    lonDeg: Double,
    hasFix: Boolean,
    tracker: OrientationTracker
) {
    val ctx = LocalContext.current
    val density = LocalDensity.current.density
    val renderer = remember(catalog, assets, density) { SkyRenderer(catalog, assets, density) }
    val pal = Pal(settings.night)
    val zone = remember { ZoneId.systemDefault() }

    var snapshot by remember { mutableStateOf<SkySnapshot?>(null) }
    var liveBasis by remember { mutableStateOf(Basis.default()) }
    var live by remember { mutableStateOf(tracker.isAvailable) }
    var fov by remember { mutableFloatStateOf(70f) }
    var manualAz by remember { mutableFloatStateOf(180f) }
    var manualAlt by remember { mutableFloatStateOf(45f) }
    var lowAccuracy by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Selection?>(null) }
    var details by remember { mutableStateOf<ObjectDetails?>(null) }
    var imageTick by remember { mutableIntStateOf(0) }

    // ---- simulated clock
    var simMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isLive by remember { mutableStateOf(true) }
    var speed by remember { mutableDoubleStateOf(1.0) }
    var reverse by remember { mutableStateOf(false) }
    var jump by remember { mutableIntStateOf(0) }
    var timeOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    fun jumpTo(ms: Long) { simMs = ms; isLive = false; jump++ }
    fun shift(unit: ChronoUnit, amount: Long) {
        jumpTo(Instant.ofEpochMilli(simMs).atZone(zone).plus(amount, unit).toInstant().toEpochMilli())
    }

    LaunchedEffect(Unit) {
        var last = System.nanoTime()
        while (true) {
            delay(50)
            val now = System.nanoTime()
            val dtMs = (now - last) / 1_000_000L
            last = now
            if (isLive) {
                simMs = System.currentTimeMillis()
            } else if (speed != 0.0) {
                simMs += (dtMs * speed * (if (reverse) -1.0 else 1.0)).toLong()
            }
        }
    }

    // Recompute the sky when the simulated time has moved by 4 s, or right after a jump in time.
    LaunchedEffect(catalog, latDeg, lonDeg) {
        tracker.setLocation(latDeg, lonDeg)
        var lastSim = Long.MIN_VALUE
        var seenJump = -1
        while (true) {
            val t = simMs
            if (abs(t - lastSim) >= 4_000L || seenJump != jump) {
                seenJump = jump
                snapshot = withContext(Dispatchers.Default) {
                    val s = SkyCompute.compute(catalog, latDeg, lonDeg, t)
                    assets.updateSprites(s.bodies)
                    s
                }
                lastSim = t
            }
            delay(100)
        }
    }

    // Keep the info card up to date while an object is selected.
    LaunchedEffect(selection, snapshot) {
        val sel = selection
        details = if (sel == null) {
            null
        } else {
            withContext(Dispatchers.Default) {
                DetailsBuilder.build(sel, catalog, latDeg, lonDeg, snapshot?.epochMs ?: simMs)
            }
        }
    }

    DisposableEffect(tracker, assets) {
        tracker.onBasis = { liveBasis = it }
        tracker.onAccuracy = { lowAccuracy = it < SensorManager.SENSOR_STATUS_ACCURACY_MEDIUM }
        assets.onImageReady = { imageTick++ }
        onDispose { tracker.onBasis = null; tracker.onAccuracy = null; assets.onImageReady = null }
    }

    val hudText by remember {
        derivedStateOf {
            val b = if (live) liveBasis else Basis.fromAzAlt(manualAz, manualAlt)
            val (az, alt) = azAlt(b)
            val snap = snapshot
            var con = ""
            if (snap != null) {
                val ci = catalog.nearestConstellation(snap.conVec, b.fwd[0], b.fwd[1], b.fwd[2], 0.5f)
                if (ci >= 0) con = catalog.constellations[ci].displayName
            }
            val first = "Az ${az.roundToInt() % 360}\u00B0   Alt ${alt.roundToInt()}\u00B0   FOV ${fov.roundToInt()}\u00B0"
            if (con.isNotEmpty()) "$first\n$con" else first
        }
    }
    val timeText by remember { derivedStateOf { TIME_FORMAT.format(Instant.ofEpochMilli(simMs).atZone(zone)) } }
    val clockMode by remember {
        derivedStateOf {
            when {
                isLive -> "LIVE"
                speed == 0.0 -> "PAUSED"
                else -> (if (reverse) "\u25C0 " else "\u25B6 ") + (if (speed >= 1.0) "x${speed.roundToInt()}" else "x$speed")
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color(0xFF05070F))) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(renderer) {
                    detectTapGestures { offset ->
                        selection = renderer.hitTest(offset.x, offset.y)
                        if (selection != null) { menuOpen = false; timeOpen = false }
                    }
                }
                .pointerInput(live) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        fov = (fov / zoom).coerceIn(8f, 120f)
                        if (!live) {
                            val degPerPx = fov / size.width
                            manualAz = ((manualAz - pan.x * degPerPx) % 360f + 360f) % 360f
                            manualAlt = (manualAlt + pan.y * degPerPx).coerceIn(-89f, 89f)
                        }
                    }
                }
        ) {
            val snap = snapshot ?: return@Canvas
            val b = if (live) liveBasis else Basis.fromAzAlt(manualAz, manualAlt)
            val opts = settings.options()
            @Suppress("UNUSED_VARIABLE")
            val tick = imageTick          // read so the sky is redrawn when a new picture is ready
            drawIntoCanvas { c ->
                renderer.draw(c.nativeCanvas, size.width, size.height, b, fov, snap, selection, opts)
            }
        }

        // ---- top-left: where you are looking
        Column(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(12.dp)) {
            Text(hudText, color = pal.text, fontSize = 13.sp)
            if (!hasFix) Text("Waiting for GPS, using a default location", color = pal.warn, fontSize = 12.sp)
            if (live && lowAccuracy) Text("Compass needs calibration: wave the phone in a figure 8", color = pal.warn, fontSize = 12.sp)
        }

        // ---- top-right: clock
        Column(
            Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(8.dp),
            horizontalAlignment = Alignment.End
        ) {
            Button(
                onClick = { timeOpen = !timeOpen; if (timeOpen) menuOpen = false },
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp),
                colors = ButtonDefaults.buttonColors(containerColor = pal.btn, contentColor = pal.btnText)
            ) { Text("$timeText   $clockMode", fontSize = 12.sp, maxLines = 1) }
            if (timeOpen) {
                Spacer(Modifier.height(6.dp))
                TimePanel(
                    pal = pal, isLive = isLive, speed = speed, reverse = reverse,
                    onShift = { unit, n -> shift(unit, n) },
                    onNow = { isLive = true; speed = 1.0; reverse = false; jump++ },
                    onSpeed = { s -> isLive = false; speed = s },
                    onReverse = { isLive = false; reverse = !reverse },
                    onPickDate = {
                        val z = Instant.ofEpochMilli(simMs).atZone(zone)
                        DatePickerDialog(ctx, { _, y, m, d ->
                            jumpTo(z.withYear(y).withMonth(m + 1).withDayOfMonth(1).plusDays((d - 1).toLong()).toInstant().toEpochMilli())
                        }, z.year, z.monthValue - 1, z.dayOfMonth).show()
                    },
                    onPickTime = {
                        val z = Instant.ofEpochMilli(simMs).atZone(zone)
                        TimePickerDialog(ctx, { _, h, m ->
                            jumpTo(z.withHour(h).withMinute(m).withSecond(0).toInstant().toEpochMilli())
                        }, z.hour, z.minute, true).show()
                    }
                )
            }
        }

        // ---- bottom: details card, then the two small corner buttons
        Column(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 54.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            details?.let { d -> DetailsCard(d, pal, catalog, assets) { selection = null } }
        }

        Row(
            Modifier.align(Alignment.BottomCenter).navigationBarsPadding().fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Button(
                onClick = {
                    if (live) {
                        val (az, alt) = azAlt(liveBasis)
                        manualAz = az; manualAlt = alt; live = false
                    } else if (tracker.isAvailable) {
                        live = true
                    }
                },
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(34.dp),
                colors = ButtonDefaults.buttonColors(containerColor = pal.btn, contentColor = pal.btnText)
            ) { Text(if (live) "Live" else "Planetarium", fontSize = 12.sp) }

            Column(horizontalAlignment = Alignment.End) {
                if (menuOpen) {
                    MenuPanel(settings, pal)
                    Spacer(Modifier.height(6.dp))
                }
                Button(
                    onClick = { menuOpen = !menuOpen; if (menuOpen) timeOpen = false },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(34.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = if (menuOpen) pal.btnOn else pal.btn, contentColor = pal.btnText)
                ) { Text(if (menuOpen) "Close menu" else "Menu", fontSize = 12.sp) }
            }
        }
    }
}

// ====================================================================== small pieces

@Composable
private fun SmallButton(text: String, pal: Pal, modifier: Modifier = Modifier, active: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
        modifier = modifier.height(34.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (active) pal.btnOn else pal.btn, contentColor = pal.btnText)
    ) { Text(text, fontSize = 12.sp, maxLines = 1) }
}

@Composable
private fun TimePanel(
    pal: Pal, isLive: Boolean, speed: Double, reverse: Boolean,
    onShift: (ChronoUnit, Long) -> Unit, onNow: () -> Unit, onSpeed: (Double) -> Unit,
    onReverse: () -> Unit, onPickDate: () -> Unit, onPickTime: () -> Unit
) {
    Card(
        modifier = Modifier.width(320.dp).pointerInput(Unit) { detectTapGestures { } },
        colors = CardDefaults.cardColors(containerColor = pal.card),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.padding(10.dp)) {
            Text("Travel in time", color = pal.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallButton("-1y", pal, Modifier.weight(1f)) { onShift(ChronoUnit.YEARS, -1) }
                SmallButton("-1mo", pal, Modifier.weight(1f)) { onShift(ChronoUnit.MONTHS, -1) }
                SmallButton("-1d", pal, Modifier.weight(1f)) { onShift(ChronoUnit.DAYS, -1) }
                SmallButton("-1h", pal, Modifier.weight(1f)) { onShift(ChronoUnit.HOURS, -1) }
                SmallButton("-10m", pal, Modifier.weight(1f)) { onShift(ChronoUnit.MINUTES, -10) }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallButton("+10m", pal, Modifier.weight(1f)) { onShift(ChronoUnit.MINUTES, 10) }
                SmallButton("+1h", pal, Modifier.weight(1f)) { onShift(ChronoUnit.HOURS, 1) }
                SmallButton("+1d", pal, Modifier.weight(1f)) { onShift(ChronoUnit.DAYS, 1) }
                SmallButton("+1mo", pal, Modifier.weight(1f)) { onShift(ChronoUnit.MONTHS, 1) }
                SmallButton("+1y", pal, Modifier.weight(1f)) { onShift(ChronoUnit.YEARS, 1) }
            }
            Spacer(Modifier.height(8.dp))
            Text("Speed (sky time per real second)", color = pal.dim, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallButton("Pause", pal, Modifier.weight(1.3f), active = !isLive && speed == 0.0) { onSpeed(0.0) }
                SmallButton("x1", pal, Modifier.weight(1f), active = !isLive && speed == 1.0) { onSpeed(1.0) }
                SmallButton("1 min", pal, Modifier.weight(1.2f), active = !isLive && speed == 60.0) { onSpeed(60.0) }
                SmallButton("1 hour", pal, Modifier.weight(1.2f), active = !isLive && speed == 3600.0) { onSpeed(3600.0) }
                SmallButton("1 day", pal, Modifier.weight(1.2f), active = !isLive && speed == 86400.0) { onSpeed(86400.0) }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                SmallButton("Set date", pal, Modifier.weight(1f), onClick = onPickDate)
                SmallButton("Set time", pal, Modifier.weight(1f), onClick = onPickTime)
                SmallButton(if (reverse) "Reversed" else "Reverse", pal, Modifier.weight(1f), active = reverse, onClick = onReverse)
                SmallButton("Now", pal, Modifier.weight(1f), active = isLive, onClick = onNow)
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, key: String, settings: SkySettings, pal: Pal) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = pal.body, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = settings.get(key),
            onCheckedChange = { settings.set(key, it) },
            colors = SwitchDefaults.colors(
                checkedThumbColor = pal.text, checkedTrackColor = pal.btnOn,
                uncheckedThumbColor = pal.dim, uncheckedTrackColor = pal.btn
            )
        )
    }
}

@Composable
private fun MenuTitle(text: String, pal: Pal) {
    Text(text, color = pal.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 8.dp, bottom = 2.dp))
}

@Composable
private fun MenuPanel(settings: SkySettings, pal: Pal) {
    Card(
        modifier = Modifier.width(290.dp).heightIn(max = 430.dp).pointerInput(Unit) { detectTapGestures { } },
        colors = CardDefaults.cardColors(containerColor = pal.card),
        shape = RoundedCornerShape(14.dp)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp)) {
            MenuTitle("CONSTELLATIONS", pal)
            SwitchRow("Lines", "conLines", settings, pal)
            SwitchRow("Names", "conNames", settings, pal)
            SwitchRow("Artwork", "conArt", settings, pal)
            MenuTitle("LABELS", pal)
            SwitchRow("Star names", "starNames", settings, pal)
            SwitchRow("Sun, Moon and planet names", "planetNames", settings, pal)
            SwitchRow("Cardinal points (N E S W)", "cardinal", settings, pal)
            MenuTitle("GRIDS AND LINES", pal)
            SwitchRow("Azimuth grid", "azGrid", settings, pal)
            SwitchRow("Equatorial grid", "eqGrid", settings, pal)
            SwitchRow("Celestial equator", "celEq", settings, pal)
            SwitchRow("Ecliptic (path of the Sun)", "ecliptic", settings, pal)
            MenuTitle("SKY", pal)
            SwitchRow("Milky Way", "milkyWay", settings, pal)
            SwitchRow("Atmosphere (day sky, twilight)", "atmosphere", settings, pal)
            SwitchRow("Enlarge Sun, Moon and planets", "enlarge", settings, pal)
            MenuTitle("LANDSCAPE", pal)
            SwitchRow("Show landscape", "landscape", settings, pal)
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 0..2) SmallButton(Landscape.STYLE_NAMES[i], pal, Modifier.weight(1f), active = settings.landscapeStyle == i) { settings.chooseLandscape(i) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (i in 3..4) SmallButton(Landscape.STYLE_NAMES[i], pal, Modifier.weight(1f), active = settings.landscapeStyle == i) { settings.chooseLandscape(i) }
                Spacer(Modifier.weight(1f))
            }
            MenuTitle("DISPLAY", pal)
            SwitchRow("Night mode (red)", "night", settings, pal)
        }
    }
}

// ====================================================================== details card

@Composable
private fun DetailsCard(d: ObjectDetails, pal: Pal, catalog: SkyCatalog, assets: SkyAssets, onClose: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp).heightIn(max = 400.dp)
            .pointerInput(Unit) { detectTapGestures { } },
        colors = CardDefaults.cardColors(containerColor = pal.card),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    Text(d.title, color = pal.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text(d.subtitle, color = pal.dim, fontSize = 13.sp)
                }
                TextButton(onClick = onClose) { Text("Close", color = pal.dim) }
            }
            if (d.conIndex >= 0) ConstellationImages(d.conIndex, pal, catalog, assets)
            d.visibility?.let { VisibilityBlock(it, pal) }
            Spacer(Modifier.height(10.dp))
            Text(d.summary, color = pal.body, fontSize = 14.sp, lineHeight = 20.sp)
            Spacer(Modifier.height(12.dp))
            SectionTitle("Details", pal)
            d.rows.forEach { InfoRow(it, pal) }
            if (d.facts.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                SectionTitle("Facts", pal)
                d.facts.forEach { InfoRow(it, pal) }
            }
            if (d.conIndex >= 0) {
                Text(
                    "Artwork and constellation figures: Stellarium sky culture data (Free Art License / CC BY-SA).",
                    color = pal.dim, fontSize = 10.sp, modifier = Modifier.padding(top = 10.dp)
                )
            }
        }
    }
}

@Composable
private fun ConstellationImages(ci: Int, pal: Pal, catalog: SkyCatalog, assets: SkyAssets) {
    val con = catalog.constellations[ci]
    val art by produceState<ImageBitmap?>(null, con.abbr) {
        value = withContext(Dispatchers.IO) { assets.artFull(con.abbr)?.asImageBitmap() }
    }
    val chart = remember(ci) { ConstellationDetails.chart(catalog, con) }
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color.Black),
            contentAlignment = Alignment.Center
        ) {
            val a = art
            if (a != null) {
                Image(
                    bitmap = a, contentDescription = "${con.latin} illustration", modifier = Modifier.fillMaxSize(),
                    colorFilter = if (pal.night) ColorFilter.tint(Color(0xFFFF4A3A), BlendMode.Modulate) else null
                )
            } else {
                Text("No picture", color = pal.dim, fontSize = 12.sp)
            }
        }
        Box(Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(Color(0xFF05070F))) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val r = size.minDimension / 2f * 0.78f
                val lineColor = if (pal.night) Color(0xFF8A2E22) else Color(0xFF6F8FD8)
                val starColor = if (pal.night) Color(0xFFFF8272) else Color.White
                for (k in chart.segA.indices) {
                    val a = chart.segA[k]
                    val b = chart.segB[k]
                    drawLine(
                        lineColor, Offset(cx + chart.x[a] * r, cy - chart.y[a] * r),
                        Offset(cx + chart.x[b] * r, cy - chart.y[b] * r), strokeWidth = 2f
                    )
                }
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 11f * density
                    color = if (pal.night) 0xFFE0584A.toInt() else 0xFFC8D4FF.toInt()
                }
                for (k in chart.x.indices) {
                    val px = cx + chart.x[k] * r
                    val py = cy - chart.y[k] * r
                    drawCircle(starColor, (4.4f - 0.5f * chart.mag[k]).coerceIn(1.6f, 8f) * density / 2f, Offset(px, py))
                    if (chart.label[k].isNotEmpty()) {
                        drawIntoCanvas { c -> c.nativeCanvas.drawText(chart.label[k], px + 6f * density, py - 4f * density, paint) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, pal: Pal) {
    Text(text, color = pal.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 4.dp))
}

@Composable
private fun InfoRow(r: DetailRow, pal: Pal) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(r.label, color = pal.dim, fontSize = 13.sp, modifier = Modifier.weight(0.42f))
        Text(r.value, color = pal.text, fontSize = 13.sp, modifier = Modifier.weight(0.58f))
    }
}

@Composable
private fun VisibilityBlock(v: VisibilityInfo, pal: Pal) {
    val color = when {
        v.score >= 0.66f -> pal.good
        v.score >= 0.33f -> pal.mid
        v.score > 0f -> pal.bad
        else -> pal.none
    }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Text("Visibility now", color = pal.dim, fontSize = 12.sp)
        Text(v.headline, color = color, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Color(0x33FFFFFF))) {
            Box(Modifier.fillMaxWidth(v.score.coerceIn(0.02f, 1f)).fillMaxHeight().background(color))
        }
        Spacer(Modifier.height(8.dp))
        v.factors.forEach { InfoRow(it, pal) }
        Text(v.note, color = pal.dim, fontSize = 11.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 4.dp))
    }
}
