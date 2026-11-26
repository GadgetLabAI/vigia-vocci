package ai.gadgetlab.vigia

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Screen() }
    }
}

// --- Marca GadgetLab: naranja, tinta y blanco; pizarra en vez de negro ---

private data class Palette(
    val bg: Color, val card: Color, val field: Color, val chip: Color, val line: Color,
    val text: Color, val muted: Color, val orange: Color, val onOrange: Color,
)

private val Light = Palette(
    bg = Color(0xFFF1F4F3), card = Color(0xFFFFFFFF), field = Color(0xFFE9EDEB), chip = Color(0xFFFFFFFF),
    line = Color(0xFFDEE3E1), text = Color(0xFF111313), muted = Color(0xFF5B6361),
    orange = Color(0xFFE1561B), onOrange = Color(0xFF111313),
)
private val Dark = Palette(
    bg = Color(0xFF161A19), card = Color(0xFF1F2524), field = Color(0xFF161A19), chip = Color(0xFF323A38),
    line = Color(0xFF2E3634), text = Color(0xFFF1F4F3), muted = Color(0xFF9BA5A2),
    orange = Color(0xFFF0672B), onOrange = Color(0xFF111313),
)

private val Body = FontFamily(
    Font(R.font.bricolage_regular, FontWeight.Normal),
    Font(R.font.bricolage_semibold, FontWeight.SemiBold),
)
private val Condensed = FontFamily(Font(R.font.bricolage_condensed_extrabold, FontWeight.ExtraBold))

private fun body(size: Int, color: Color, bold: Boolean = false) = TextStyle(
    fontFamily = Body, fontSize = size.sp, lineHeight = (size * 1.35f).sp, color = color,
    fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal,
)

private object Perms {
    fun listener(ctx: Context) = NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    fun notify(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    fun overlay(ctx: Context) = Settings.canDrawOverlays(ctx)
    fun vocciInstalled(ctx: Context) = try {
        ctx.packageManager.getPackageInfo(Vocci.PACKAGE, 0); true
    } catch (_: PackageManager.NameNotFoundException) { false }
}

@Composable
private fun Screen() {
    val ctx = LocalContext.current
    val p = if (isSystemInDarkTheme()) Dark else Light
    val prefs = remember { Prefs(ctx) }
    val state by Guard.state.collectAsStateWithLifecycle()

    var listenerOn by remember { mutableStateOf(Perms.listener(ctx)) }
    var notifyOn by remember { mutableStateOf(Perms.notify(ctx)) }
    var overlayOn by remember { mutableStateOf(Perms.overlay(ctx)) }
    var vocciOn by remember { mutableStateOf(Perms.vocciInstalled(ctx)) }
    var unknown by remember { mutableStateOf(prefs.unknownTitle) }
    LifecycleResumeEffect(Unit) {
        overlayOn = Perms.overlay(ctx)
        listenerOn = Perms.listener(ctx); notifyOn = Perms.notify(ctx); vocciOn = Perms.vocciInstalled(ctx)
        unknown = prefs.unknownTitle
        onPauseOrDispose { }
    }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        notifyOn = Perms.notify(ctx)
    }

    var enabled by remember { mutableStateOf(prefs.enabled) }
    var interval by remember { mutableIntStateOf(prefs.intervalSec) }
    var grace by remember { mutableIntStateOf(prefs.graceSec) }
    var watch by remember { mutableStateOf(prefs.alertNotification) }

    val since = state.recordingSince
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(since) {
        while (since != null) { now = System.currentTimeMillis(); delay(500) }
    }

    Column(
        Modifier.fillMaxSize().background(p.bg).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cabecera
        Column(Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
            Text(
                stringResource(R.string.app_name).uppercase(),
                style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 28.sp, color = p.text),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.by_gadgetlab), style = body(13, p.muted))
                Spacer(Modifier.width(5.dp))
                Box(Modifier.size(6.dp).clip(RoundedCornerShape(2.dp)).background(p.orange))
            }
        }

        // Estado
        val recording = since != null
        Card(p, highlight = recording) {
            when {
                !listenerOn -> StatusText(p, stringResource(R.string.status_setup), stringResource(R.string.status_setup_sub), null)
                !enabled -> StatusText(p, stringResource(R.string.status_paused), stringResource(R.string.status_paused_sub), null)
                recording -> {
                    StatusText(
                        p, stringResource(R.string.status_recording),
                        stringResource(if (state.muted) R.string.status_muted_sub else R.string.status_recording_sub),
                        Fmt.clock(now - since!!), dot = p.orange, pulse = true,
                    )
                    if (!state.muted) {
                        Spacer(Modifier.height(12.dp))
                        Button(p, stringResource(R.string.mute_now), primary = true) { Guard.mute(ctx) }
                    }
                }
                else -> StatusText(p, stringResource(R.string.status_watching), stringResource(R.string.status_watching_sub), null, dot = p.text)
            }
            if (listenerOn && !recording) {
                Spacer(Modifier.height(10.dp))
                val last = prefs.lastStart
                Text(
                    if (last > 0) stringResource(
                        R.string.last_recording,
                        DateUtils.getRelativeTimeSpanString(last, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString().lowercase(),
                        Fmt.words(ctx, prefs.lastDurationSec * 1000),
                    ) else stringResource(R.string.last_none),
                    style = body(13, p.muted),
                )
            }
        }

        // Puesta en marcha (solo si falta algo)
        if (!listenerOn || !notifyOn || !overlayOn || !vocciOn) {
            Card(p) {
                Label(p, stringResource(R.string.setup_title))
                if (!vocciOn) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.setup_vocci_missing), style = body(14, p.orange, bold = true))
                }
                Spacer(Modifier.height(10.dp))
                Step(
                    p, "1", stringResource(R.string.setup_access),
                    stringResource(R.string.setup_access_sub, stringResource(R.string.app_name)),
                    done = listenerOn, action = stringResource(R.string.open),
                ) { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                if (!listenerOn) {
                    Spacer(Modifier.height(10.dp))
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.field).padding(12.dp)) {
                        Text(stringResource(R.string.setup_restricted), style = body(13, p.text, bold = true))
                        Spacer(Modifier.height(3.dp))
                        Text(stringResource(R.string.setup_restricted_sub), style = body(13, p.muted))
                        Spacer(Modifier.height(10.dp))
                        Button(p, stringResource(R.string.app_info)) {
                            ctx.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Step(
                    p, "2", stringResource(R.string.setup_notify), stringResource(R.string.setup_notify_sub),
                    done = notifyOn, action = stringResource(R.string.allow),
                ) {
                    if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
                Spacer(Modifier.height(12.dp))
                Step(
                    p, "3", stringResource(R.string.setup_overlay), stringResource(R.string.setup_overlay_sub),
                    done = overlayOn, action = stringResource(R.string.open),
                ) {
                    ctx.startActivity(
                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", ctx.packageName, null))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            }
        }

        // Ajustes
        Card(p) {
            SwitchRow(p, stringResource(R.string.settings_enabled), null, enabled) {
                enabled = it; prefs.enabled = it
                if (it) VocciListener.current?.evaluate() else Guard.onStopped(ctx)
            }
            Divider(p)
            Label(p, stringResource(R.string.settings_interval))
            Spacer(Modifier.height(8.dp))
            Choice(
                p, listOf(15 to R.string.opt_15s, 30 to R.string.opt_30s, 60 to R.string.opt_1min, 120 to R.string.opt_2min), interval,
            ) { interval = it; prefs.intervalSec = it }
            Spacer(Modifier.height(16.dp))
            Label(p, stringResource(R.string.settings_grace))
            Spacer(Modifier.height(8.dp))
            Choice(
                p, listOf(0 to R.string.opt_same, 30 to R.string.opt_30s, 60 to R.string.opt_1min, 120 to R.string.opt_2min), grace,
            ) { grace = it; prefs.graceSec = it }
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.settings_grace_hint), style = body(13, p.muted))
            Divider(p)
            SwitchRow(p, stringResource(R.string.settings_watch), stringResource(R.string.settings_watch_sub), watch) {
                watch = it; prefs.alertNotification = it
            }
            Spacer(Modifier.height(14.dp))
            Button(p, stringResource(R.string.test_vibration)) { Guard.vibrate(ctx) }
        }

        // Aviso de texto desconocido de Vocci
        unknown?.let {
            Card(p) { Text(stringResource(R.string.unknown_title, it), style = body(13, p.muted)) }
        }

        // Privacidad y límites
        Column(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(p, stringResource(R.string.privacy_title))
            Text(stringResource(R.string.privacy_body), style = body(13, p.muted))
            Text(stringResource(R.string.limits_body), style = body(13, p.muted))
            Text(stringResource(R.string.unofficial, BuildConfig.VERSION_NAME), style = body(12, p.muted))
        }
    }
}

@Composable
private fun Card(p: Palette, highlight: Boolean = false, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card)
            .border(if (highlight) 1.5.dp else 1.dp, if (highlight) p.orange else p.line, RoundedCornerShape(18.dp))
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun StatusText(p: Palette, title: String, sub: String, clock: String?, dot: Color? = null, pulse: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dot != null) {
            val alpha = if (pulse) {
                val t = rememberInfiniteTransition(label = "rec")
                val a by t.animateFloat(1f, 0.25f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "rec")
                a
            } else 1f
            Box(Modifier.size(11.dp).alpha(alpha).clip(CircleShape).background(dot))
            Spacer(Modifier.width(9.dp))
        }
        Text(
            title.uppercase(),
            style = TextStyle(fontFamily = Condensed, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 26.sp, color = p.text),
            modifier = Modifier.weight(1f),
        )
        if (clock != null) {
            Text(
                clock,
                style = TextStyle(
                    fontFamily = Condensed, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp, lineHeight = 34.sp,
                    color = p.orange, fontFeatureSettings = "tnum",
                ),
            )
        }
    }
    Spacer(Modifier.height(5.dp))
    Text(sub, style = body(14, p.muted))
}

@Composable
private fun Label(p: Palette, text: String) {
    Text(text, style = body(14, p.text, bold = true))
}

@Composable
private fun Divider(p: Palette) {
    Box(Modifier.padding(vertical = 14.dp).fillMaxWidth().height(1.dp).background(p.line))
}

@Composable
private fun Step(p: Palette, n: String, title: String, sub: String, done: Boolean, action: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (done) p.chip else p.orange),
            contentAlignment = Alignment.Center,
        ) { Text(if (done) "✓" else n, style = body(13, if (done) p.text else p.onOrange, bold = true)) }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = body(14, p.text, bold = true))
            Text(sub, style = body(13, p.muted))
        }
        Spacer(Modifier.width(10.dp))
        if (done) Text(stringResource(R.string.done), style = body(13, p.muted))
        else Button(p, action, primary = true, wide = false, onClick = onClick)
    }
}

@Composable
private fun Button(p: Palette, text: String, primary: Boolean = false, wide: Boolean = true, onClick: () -> Unit) {
    Box(
        (if (wide) Modifier.fillMaxWidth() else Modifier)
            .clip(RoundedCornerShape(12.dp))
            .background(if (primary) p.orange else p.chip)
            .then(if (primary) Modifier else Modifier.border(1.dp, p.line, RoundedCornerShape(12.dp)))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = body(14, if (primary) p.onOrange else p.text, bold = true)) }
}

@Composable
private fun SwitchRow(p: Palette, title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = body(15, p.text, bold = true))
            if (sub != null) Text(sub, style = body(13, p.muted))
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = p.orange, checkedThumbColor = Color.White, checkedBorderColor = p.orange,
                uncheckedTrackColor = p.field, uncheckedThumbColor = p.muted, uncheckedBorderColor = p.line,
            ),
        )
    }
}

@Composable
private fun Choice(p: Palette, options: List<Pair<Int, Int>>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(p.field)
            .border(1.dp, p.line, RoundedCornerShape(12.dp)).padding(3.dp),
    ) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(9.dp))
                    .background(if (on) p.orange else Color.Transparent)
                    .selectable(selected = on, role = Role.RadioButton, onClick = { onSelect(value) })
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(label), style = body(13, if (on) p.onOrange else p.text, bold = on)) }
        }
    }
}
