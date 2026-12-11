package ks.dev.applocker.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

class MainActivity : FragmentActivity() {
    private val authed = mutableStateOf(false)
    private val hasCred = mutableStateOf(false)
    private val tick = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        hasCred.value = Store.hasCredential(this)
        authed.value = LockState.mainAuthed
        setContent {
            AppLockerTheme {
                val phase = when {
                    !hasCred.value -> 0
                    !authed.value -> 1
                    else -> 2
                }
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = { fadeIn(tween(350)) togetherWith fadeOut(tween(250)) },
                    label = "phase"
                ) { p ->
                    when (p) {
                        0 -> Onboarding(
                            this@MainActivity, tick.intValue,
                            if (Store.wasOnboarded(this@MainActivity)) 1 else 0
                        ) {
                            hasCred.value = true
                            authed.value = true
                            LockState.mainAuthed = true
                        }
                        1 -> Gate(
                            this@MainActivity,
                            onOk = { authed.value = true; LockState.mainAuthed = true },
                            onForgot = { hasCred.value = false }
                        )
                        else -> Home(this@MainActivity, tick.intValue) {
                            hasCred.value = false
                            authed.value = false
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (hasCred.value && !Store.hasCredential(this)) hasCred.value = false
        authed.value = LockState.mainAuthed
    }

    override fun onResume() {
        super.onResume()
        tick.intValue = tick.intValue + 1
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && SystemClock.elapsedRealtime() > LockState.graceUntil) {
            LockState.mainAuthed = false
        }
    }
}

// ---------- Gate (App Locker locks itself) ----------

@Composable
fun Gate(act: FragmentActivity, onOk: () -> Unit, onForgot: () -> Unit) {
    val kind = remember { Store.kind(act) }
    val pinLen = remember { Store.pinLength(act) }
    val question = remember { Store.question(act) }
    val fp = remember { Store.fingerprintEnabled(act) && Bio.available(act) }
    LockScreen(
        title = "Welcome back",
        subtitle = "Unlock App Locker to manage your locked apps",
        appIcon = null,
        kind = kind,
        pinLen = pinLen,
        question = question,
        fingerprint = fp,
        onFingerprint = { Bio.prompt(act, "Unlock App Locker") { onOk() } },
        verify = { Store.verify(act, it) },
        verifyAnswer = { Store.checkAnswer(act, it) },
        onSuccess = onOk,
        onForgotSuccess = {
            Store.clearCredential(act)
            onForgot()
        }
    )
}

// ---------- Onboarding ----------

@Composable
fun StepDots(current: Int, total: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
        repeat(total) { i ->
            val w by animateDpAsState(if (i == current) 26.dp else 8.dp, label = "w")
            val c by animateColorAsState(if (i <= current) Accent else Idle, label = "c")
            Box(Modifier.height(8.dp).width(w).clip(CircleShape).background(c))
        }
    }
}

@Composable
fun Onboarding(act: FragmentActivity, tick: Int, startStep: Int, onFinished: () -> Unit) {
    var step by remember { mutableIntStateOf(startStep) }
    var kind by remember { mutableStateOf(Kind.PIN) }
    var pending by remember { mutableStateOf("") }
    var pendingKind by remember { mutableStateOf(Kind.PIN) }

    Backdrop {
        Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp)) {
            StepDots(step, 4)
            Spacer(Modifier.height(16.dp))
            AnimatedContent(
                targetState = step,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                        (slideOutHorizontally(tween(250)) { -it / 3 } + fadeOut(tween(200)))
                },
                label = "steps"
            ) { s ->
                val scroll = rememberScrollState()
                val flat = s == 1 && kind == Kind.PATTERN
                Column(
                    Modifier.fillMaxSize().then(if (flat) Modifier else Modifier.verticalScroll(scroll)),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    when (s) {
                        0 -> {
                            Spacer(Modifier.height(56.dp))
                            LockBadge()
                            Spacer(Modifier.height(28.dp))
                            Text("App Locker", color = TextHi, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Lock any app with a PIN, password, pattern or fingerprint. App Locker also protects itself, so it cannot be opened or uninstalled without your password.",
                                color = TextLo, textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(36.dp))
                            PrimaryButton("Get started") { step = 1 }
                            Spacer(Modifier.height(28.dp))
                            BrandFooter()
                            Spacer(Modifier.height(8.dp))
                        }
                        1 -> {
                            Text("Choose how to unlock", color = TextHi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("You will use this for every locked app.", color = TextLo)
                            Spacer(Modifier.height(18.dp))
                            KindChips(kind) { kind = it }
                            Spacer(Modifier.height(24.dp))
                            CredentialSetup(kind) { secret ->
                                pending = secret
                                pendingKind = kind
                                step = 2
                            }
                        }
                        2 -> {
                            Text("Security question", color = TextHi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text(
                                "If you ever forget your password, answering this unlocks and removes it so you can set a new one.",
                                color = TextLo
                            )
                            Spacer(Modifier.height(16.dp))
                            QuestionSetup("Save and continue") { q, a ->
                                Store.setCredential(act, pendingKind, pending)
                                Store.setQuestion(act, q, a)
                                step = 3
                            }
                        }
                        else -> {
                            Text("Turn on protection", color = TextHi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                            Text("Enable the two required items so locks can appear.", color = TextLo)
                            Spacer(Modifier.height(16.dp))
                            PermissionsPanel(act, tick)
                            Spacer(Modifier.height(20.dp))
                            PrimaryButton("Finish") { onFinished() }
                            Spacer(Modifier.height(8.dp))
                        }
                    }
                }
            }
        }
    }
}

// ---------- Home: one glass backdrop, floating glass tab bar ----------

@Composable
fun Home(act: FragmentActivity, tick: Int, onPasswordRemoved: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    var sub by remember { mutableStateOf("") }

    BackHandler(enabled = tab != 0 || sub.isNotEmpty()) {
        if (sub.isNotEmpty()) sub = "" else tab = 0
    }

    Backdrop {
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
            label = "tabs"
        ) { t ->
            if (t == 0) {
                AppsScreen(act, tick) { tab = 1 }
            } else {
                SettingsScreen(act, tick, sub, { sub = it }, onPasswordRemoved)
            }
        }
        AnimatedVisibility(
            visible = sub.isEmpty(),
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = fadeIn(tween(200)) + slideInVertically(tween(260)) { it },
            exit = fadeOut(tween(150)) + slideOutVertically(tween(200)) { it }
        ) {
            GlassNavBar(tab) { tab = it }
        }
    }
}

@Composable
fun GlassNavBar(selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(
        modifier.padding(horizontal = 40.dp, vertical = 18.dp).fillMaxWidth()
            .glass(RoundedCornerShape(32.dp), strength = 1.3f).padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NavItem("Apps", Icons.Filled.Lock, selected == 0, Modifier.weight(1f)) { onSelect(0) }
        NavItem("Settings", Icons.Filled.Settings, selected == 1, Modifier.weight(1f)) { onSelect(1) }
    }
}

@Composable
private fun NavItem(label: String, icon: ImageVector, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val bg by animateColorAsState(if (on) Color.White.copy(alpha = 0.22f) else Color.Transparent, label = "nav")
    val tint by animateColorAsState(if (on) Color.White else TextLo, label = "navTint")
    Row(
        modifier.height(46.dp).clip(RoundedCornerShape(26.dp)).background(bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, color = tint, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
    }
}

// ---------- Apps tab ----------

data class AppItem(val pkg: String, val label: String, val icon: ImageBitmap)

suspend fun loadApps(ctx: Context): List<AppItem> = withContext(Dispatchers.Default) {
    val pm = ctx.packageManager
    val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    pm.queryIntentActivities(main, 0)
        .filter { it.activityInfo.packageName != ctx.packageName }
        .distinctBy { it.activityInfo.packageName }
        .map { ri ->
            AppItem(
                ri.activityInfo.packageName,
                ri.loadLabel(pm).toString(),
                ri.loadIcon(pm).toBitmap(96, 96).asImageBitmap()
            )
        }
        .sortedBy { it.label.lowercase() }
}

@Composable
fun AppsScreen(act: FragmentActivity, tick: Int, onFinishSetup: () -> Unit) {
    var apps by remember { mutableStateOf<List<AppItem>?>(null) }
    var locked by remember { mutableStateOf(Store.lockedApps(act)) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { apps = loadApps(act) }
    val ready = remember(tick) { Perm.accessibilityOn(act) && Perm.overlayOn(act) }
    val fpOn = remember(tick) { Store.fingerprintEnabled(act) && Bio.available(act) }

    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Spacer(Modifier.height(22.dp))
        Text("App Locker", color = TextHi, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
        Row(Modifier.padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            BrandMark(16.dp)
            Spacer(Modifier.width(6.dp))
            Text("Owned by $BRAND_OWNER · Developed by $BRAND_DEV", color = TextLo, fontSize = 12.sp)
        }
        Spacer(Modifier.height(16.dp))

        val list = apps
        val total = list?.size ?: 0
        val lockedCount = list?.count { it.pkg in locked } ?: locked.size
        HeroCard(ready, lockedCount, total, fpOn, onFinishSetup)
        Spacer(Modifier.height(14.dp))
        GlassSegmented(listOf("All", "Locked", "Unlocked"), filter) { filter = it }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            placeholder = { Text("Search apps") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextLo) },
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        if (list == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Accent)
            }
        } else {
            val shown = remember(list, query, filter, locked) {
                list.filter { it.label.contains(query.trim(), ignoreCase = true) }
                    .filter {
                        when (filter) {
                            1 -> it.pkg in locked
                            2 -> it.pkg !in locked
                            else -> true
                        }
                    }
            }
            if (shown.isEmpty()) {
                GlassCard(Modifier.fillMaxWidth()) {
                    Text(
                        "No apps here yet",
                        color = TextLo, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp)
                    )
                }
            }
            LazyColumn(
                contentPadding = PaddingValues(bottom = 110.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(shown, key = { _, a -> a.pkg }) { i, app ->
                    AppRow(app, app.pkg in locked, i) { on ->
                        locked = if (on) locked + app.pkg else locked - app.pkg
                        Store.setLockedApps(act, locked)
                    }
                }
            }
        }
    }
}

@Composable
fun HeroCard(ready: Boolean, locked: Int, total: Int, fingerprint: Boolean, onFix: () -> Unit) {
    val tone by animateColorAsState(if (ready) Good else Warn, label = "tone")
    val lockedAnim by animateIntAsState(locked, tween(600), label = "lockedCount")
    GlassCard(Modifier.fillMaxWidth(), RoundedCornerShape(28.dp), strength = 1.2f) {
        Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            ProgressRing(if (total == 0) 0f else locked.toFloat() / total, Modifier.size(84.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$lockedAnim", color = TextHi, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("locked", color = TextLo, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).background(tone, CircleShape))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (ready) "Protection active" else "Setup needed",
                        color = TextHi, fontWeight = FontWeight.SemiBold, fontSize = 17.sp
                    )
                }
                Text(
                    if (ready) "$locked of $total apps are locked" else "Enable the required permissions to start locking",
                    color = TextLo, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp)
                )
                Spacer(Modifier.height(10.dp))
                if (ready) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Fingerprint", fingerprint)
                        Pill("Self-lock", true)
                    }
                } else {
                    SmallGlassButton("Finish setup", onFix)
                }
            }
        }
    }
}

@Composable
fun ProgressRing(fraction: Float, modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val f by animateFloatAsState(fraction, tween(700), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 9.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(
                Color.White.copy(alpha = 0.14f), 0f, 360f, false,
                Offset(inset, inset), arcSize, style = Stroke(stroke)
            )
            if (f > 0.001f) {
                drawArc(
                    Brush.sweepGradient(listOf(Cyan, Accent, Violet, Cyan)), -90f, 360f * f, false,
                    Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round)
                )
            }
        }
        content()
    }
}

@Composable
fun Pill(text: String, on: Boolean) {
    val c = if (on) Good else TextLo
    Text(
        text, color = c, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.glass(RoundedCornerShape(12.dp), tint = c, strength = 0.7f)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    )
}

@Composable
fun SmallGlassButton(text: String, onClick: () -> Unit) {
    Text(
        text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
        modifier = Modifier.glass(RoundedCornerShape(14.dp), tint = Warn, strength = 1.6f)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 8.dp)
    )
}

@Composable
fun GlassSegmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    BoxWithConstraints(
        modifier.fillMaxWidth().height(46.dp).glass(RoundedCornerShape(23.dp), strength = 0.8f).padding(4.dp)
    ) {
        val segW = maxWidth / options.size
        val x by animateDpAsState(
            segW * selected, spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMediumLow), label = "seg"
        )
        Box(
            Modifier.offset(x = x).width(segW).fillMaxHeight().clip(RoundedCornerShape(19.dp))
                .background(Brush.linearGradient(listOf(Accent.copy(alpha = 0.85f), Violet.copy(alpha = 0.85f))))
        )
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, o ->
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(i) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        o, color = if (i == selected) Color.White else TextLo,
                        fontWeight = FontWeight.SemiBold, fontSize = 13.sp
                    )
                }
            }
        }
    }
}

@Composable
fun glassSwitchColors() = SwitchDefaults.colors(
    checkedThumbColor = Color.White, checkedTrackColor = Accent, checkedBorderColor = Accent,
    uncheckedThumbColor = TextLo, uncheckedTrackColor = Color.White.copy(alpha = 0.12f),
    uncheckedBorderColor = Hairline
)

@Composable
fun AppRow(app: AppItem, locked: Boolean, index: Int, onToggle: (Boolean) -> Unit) {
    val visible = remember { MutableTransitionState(false) }
    LaunchedEffect(Unit) {
        if (index < 10) delay(index * 40L)
        visible.targetState = true
    }
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(280)) + slideInVertically(tween(280)) { it / 3 }
    ) {
        val tint by animateColorAsState(if (locked) Accent else Color.White, label = "rowTint")
        Row(
            Modifier.fillMaxWidth()
                .glass(RoundedCornerShape(22.dp), tint = tint, strength = if (locked) 1.3f else 0.85f)
                .clickable { onToggle(!locked) }
                .padding(horizontal = 14.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.10f))
                    .border(1.dp, Hairline, RoundedCornerShape(14.dp))
                    .padding(4.dp)
            ) {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    app.label, color = TextHi, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (locked) "Locked" else "Open",
                    color = if (locked) Accent else TextLo, fontSize = 12.sp
                )
            }
            Switch(checked = locked, onCheckedChange = onToggle, colors = glassSwitchColors())
        }
    }
}

// ---------- Settings tab ----------

@Composable
fun Header(title: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = TextHi)
        }
        Text(title, color = TextHi, fontSize = 22.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text.uppercase(), color = Accent, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp, modifier = Modifier.padding(top = 14.dp, start = 4.dp)
    )
}

@Composable
fun SettingRow(title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .glass(RoundedCornerShape(20.dp), tint = if (danger) Bad else Color.White)
            .clickable { onClick() }.padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (danger) Bad else TextHi, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = TextLo, fontSize = 12.sp)
        }
        Text("›", color = TextLo, fontSize = 22.sp)
    }
}

@Composable
fun SwitchRow(title: String, desc: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextHi, fontWeight = FontWeight.SemiBold)
            Text(desc, color = TextLo, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onChange, enabled = enabled, colors = glassSwitchColors())
    }
}

@Composable
fun PermRow(title: String, desc: String, ok: Boolean, action: String?, onAction: () -> Unit) {
    val c by animateColorAsState(if (ok) Good else Warn, label = "perm")
    Row(
        Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(38.dp).background(c.copy(alpha = 0.2f), CircleShape)
                .border(1.dp, c.copy(alpha = 0.5f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                if (ok) Icons.Filled.Check else Icons.Filled.Warning,
                contentDescription = null, tint = c, modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = TextHi, fontWeight = FontWeight.SemiBold)
            Text(desc, color = TextLo, fontSize = 12.sp)
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            TextButton(onClick = onAction) { Text(action, color = Accent, fontWeight = FontWeight.SemiBold) }
        }
    }
}

@Composable
fun HintCard(text: String, button: String, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().glass(RoundedCornerShape(20.dp), tint = Warn).padding(14.dp)) {
        Text(text, color = TextHi, fontSize = 13.sp)
        TextButton(onClick = onClick) { Text(button, color = Warn, fontWeight = FontWeight.SemiBold) }
    }
}

@Composable
fun PermissionsPanel(act: FragmentActivity, tick: Int) {
    var bump by remember { mutableIntStateOf(0) }
    val acc = remember(tick, bump) { Perm.accessibilityOn(act) }
    val ovl = remember(tick, bump) { Perm.overlayOn(act) }
    val adm = remember(tick, bump) { Perm.adminOn(act) }
    val bio = remember(tick, bump) { Bio.available(act) }
    val enroll = remember(tick, bump) { Bio.needsEnroll(act) }
    val why = remember(tick, bump) { Bio.reason(act) }
    var fp by remember { mutableStateOf(Store.fingerprintEnabled(act)) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermRow(
            "Accessibility service",
            "Lets App Locker notice when a locked app opens. Required.",
            acc, if (acc) null else "Enable"
        ) { Sys.openAccessibility(act) }
        AnimatedVisibility(visible = !acc) {
            HintCard(
                "Toggle greyed out? Open App info, tap the three dots, choose Allow restricted settings, then try again.",
                "Open App info"
            ) { Sys.openAppInfo(act) }
        }
        PermRow(
            "Display over other apps",
            "Lets the lock screen appear on top of apps. Required.",
            ovl, if (ovl) null else "Allow"
        ) { Sys.openOverlay(act) }
        PermRow(
            "Uninstall protection",
            "Device admin: App Locker cannot be uninstalled until the password is entered. Recommended.",
            adm, if (adm) "Turn off" else "Activate"
        ) {
            if (adm) {
                Sys.removeAdmin(act)
                bump = bump + 1
            } else {
                Sys.requestAdmin(act)
            }
        }
        PermRow(
            "Fingerprint",
            if (bio) "Sensor ready. Unlock apps with your finger." else why,
            bio,
            if (bio) "Test" else if (enroll) "Add" else null
        ) {
            if (bio) {
                Bio.prompt(act, "Test fingerprint") {
                    Toast.makeText(act, "Fingerprint works", Toast.LENGTH_SHORT).show()
                }
            } else {
                Bio.openEnroll(act)
            }
        }
        SwitchRow(
            "Use fingerprint to unlock",
            "Optional. Your password always works too.",
            checked = fp && bio,
            enabled = bio
        ) {
            fp = it
            Store.setFingerprint(act, it)
        }
    }
}

@Composable
fun SettingsScreen(
    act: FragmentActivity,
    tick: Int,
    sub: String,
    setSub: (String) -> Unit,
    onPasswordRemoved: () -> Unit
) {
    var protect by remember { mutableStateOf(Store.protectSelf(act)) }
    var ck by remember { mutableStateOf(Store.kind(act)) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmUnlockAll by remember { mutableStateOf(false) }
    var confirmUninstall by remember { mutableStateOf(false) }

    AnimatedContent(
        targetState = sub,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
        label = "settings"
    ) { s ->
        val scroll = rememberScrollState()
        when (s) {
            "change" -> Column(
                Modifier.fillMaxSize().padding(20.dp)
                    .then(if (ck == Kind.PATTERN) Modifier else Modifier.verticalScroll(scroll)),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Header("Change lock method") { setSub("") }
                Spacer(Modifier.height(12.dp))
                KindChips(ck) { ck = it }
                Spacer(Modifier.height(22.dp))
                CredentialSetup(ck) { secret ->
                    Store.setCredential(act, ck, secret)
                    Toast.makeText(act, "Lock method updated", Toast.LENGTH_SHORT).show()
                    setSub("")
                }
            }
            "question" -> Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(scroll)) {
                Header("Security question") { setSub("") }
                Spacer(Modifier.height(12.dp))
                QuestionSetup("Save question") { q, a ->
                    Store.setQuestion(act, q, a)
                    Toast.makeText(act, "Security question saved", Toast.LENGTH_SHORT).show()
                    setSub("")
                }
            }
            else -> Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Spacer(Modifier.height(12.dp))
                Text("Settings", color = TextHi, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                SectionTitle("Protection")
                PermissionsPanel(act, tick)
                SwitchRow(
                    "Guard Settings and uninstall screens",
                    "Ask for your password when Settings or the uninstall dialog shows App Locker",
                    protect
                ) {
                    protect = it
                    Store.setProtectSelf(act, it)
                }
                SectionTitle("Security")
                SettingRow("Lock method", "Change your PIN, password or pattern") { setSub("change") }
                SettingRow("Security question", "Used to unlock and remove a forgotten password") { setSub("question") }
                SectionTitle("Apps")
                SettingRow("Unlock all apps", "Turn the lock off for every app") { confirmUnlockAll = true }
                SectionTitle("Danger zone")
                SettingRow(
                    "Remove password",
                    "Nothing stays locked until you create a new password",
                    danger = true
                ) { confirmRemove = true }
                SettingRow(
                    "Uninstall App Locker",
                    "Turns off uninstall protection, then removes the app",
                    danger = true
                ) { confirmUninstall = true }
                SectionTitle("About")
                BrandCard()
                Spacer(Modifier.height(110.dp))
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = DialogBg, titleContentColor = TextHi, textContentColor = TextLo,
            title = { Text("Remove password?") },
            text = {
                Text("Your app selection is kept, but nothing is locked until you create a new password. Anyone holding this phone could open locked apps and uninstall App Locker.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRemove = false
                    Store.clearCredential(act)
                    LockState.mainAuthed = false
                    onPasswordRemoved()
                }) { Text("Remove", color = Bad) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("Cancel", color = TextLo) } }
        )
    }

    if (confirmUnlockAll) {
        AlertDialog(
            onDismissRequest = { confirmUnlockAll = false },
            containerColor = DialogBg, titleContentColor = TextHi, textContentColor = TextLo,
            title = { Text("Unlock all apps?") },
            text = { Text("Every app will be unlocked. Your password stays set.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUnlockAll = false
                    Store.setLockedApps(act, emptySet())
                    Toast.makeText(act, "All apps unlocked", Toast.LENGTH_SHORT).show()
                }) { Text("Unlock all", color = Accent) }
            },
            dismissButton = { TextButton(onClick = { confirmUnlockAll = false }) { Text("Cancel", color = TextLo) } }
        )
    }

    if (confirmUninstall) {
        AlertDialog(
            onDismissRequest = { confirmUninstall = false },
            containerColor = DialogBg, titleContentColor = TextHi, textContentColor = TextLo,
            title = { Text("Uninstall App Locker?") },
            text = { Text("Apps will stop being locked. Uninstall protection is switched off first, then Android asks you to confirm.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmUninstall = false
                    Sys.uninstallSelf(act)
                }) { Text("Uninstall", color = Bad) }
            },
            dismissButton = { TextButton(onClick = { confirmUninstall = false }) { Text("Cancel", color = TextLo) } }
        )
    }
}
