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
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.Dispatchers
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

// ---------- Home ----------

@Composable
fun Home(act: FragmentActivity, tick: Int, onPasswordRemoved: () -> Unit) {
    var screen by remember { mutableStateOf("apps") }
    AnimatedContent(
        targetState = screen,
        transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) },
        label = "nav"
    ) { s ->
        if (s == "apps") {
            AppsScreen(act, tick) { screen = "settings" }
        } else {
            SettingsScreen(act, tick, onBack = { screen = "apps" }, onPasswordRemoved = onPasswordRemoved)
        }
    }
}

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
fun AppsScreen(act: FragmentActivity, tick: Int, onSettings: () -> Unit) {
    var apps by remember { mutableStateOf<List<AppItem>?>(null) }
    var locked by remember { mutableStateOf(Store.lockedApps(act)) }
    var query by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { apps = loadApps(act) }
    val ready = remember(tick) { Perm.accessibilityOn(act) && Perm.overlayOn(act) }

    Backdrop {
        Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("App Locker", color = TextHi, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                    AnimatedContent(targetState = locked.size, label = "count") { n ->
                        Text(
                            if (n == 1) "1 app locked" else "$n apps locked",
                            color = TextLo, fontSize = 14.sp
                        )
                    }
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Settings", tint = TextHi)
                }
            }
            StatusCard(ready, onSettings)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("Search apps", color = TextLo) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextLo) },
                colors = fieldColors(),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            val list = apps
            if (list == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = Accent)
                }
            } else {
                val shown = remember(list, query) { list.filter { it.label.contains(query.trim(), ignoreCase = true) } }
                LazyColumn(
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(shown, key = { it.pkg }) { app ->
                        AppRow(app, app.pkg in locked) { on ->
                            locked = if (on) locked + app.pkg else locked - app.pkg
                            Store.setLockedApps(act, locked)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StatusCard(ready: Boolean, onFix: () -> Unit) {
    val c by animateColorAsState(if (ready) Good else Warn, label = "status")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(c.copy(alpha = 0.12f))
            .border(1.dp, c.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(enabled = !ready, onClick = onFix).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(if (ready) Icons.Filled.Check else Icons.Filled.Warning, contentDescription = null, tint = c)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(
                if (ready) "Protection is active" else "Finish setup to start locking",
                color = TextHi, fontWeight = FontWeight.SemiBold
            )
            Text(
                if (ready) "Locked apps and App Locker itself are protected" else "Tap to enable the required permissions",
                color = TextLo, fontSize = 12.sp
            )
        }
    }
}

@Composable
fun AppRow(app: AppItem, locked: Boolean, onToggle: (Boolean) -> Unit) {
    val visible = remember { MutableTransitionState(false).apply { targetState = true } }
    AnimatedVisibility(
        visibleState = visible,
        enter = fadeIn(tween(250)) + slideInVertically(tween(250)) { it / 4 }
    ) {
        val border by animateColorAsState(if (locked) Accent else Color.Transparent, label = "border")
        val bg by animateColorAsState(if (locked) PanelHi else Panel, label = "bg")
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(bg)
                .border(1.dp, border, RoundedCornerShape(16.dp))
                .clickable { onToggle(!locked) }
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(44.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    app.label, color = TextHi, fontWeight = FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (locked) "Locked" else "Unlocked",
                    color = if (locked) Accent else TextLo, fontSize = 12.sp
                )
            }
            Switch(
                checked = locked,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White, checkedTrackColor = Accent,
                    uncheckedThumbColor = TextLo, uncheckedTrackColor = Idle, uncheckedBorderColor = Idle
                )
            )
        }
    }
}

// ---------- Settings ----------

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
        modifier = Modifier.padding(top = 14.dp, start = 4.dp)
    )
}

@Composable
fun SettingRow(title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel)
            .clickable { onClick() }.padding(14.dp)
    ) {
        Text(title, color = if (danger) Bad else TextHi, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = TextLo, fontSize = 12.sp)
    }
}

@Composable
fun SwitchRow(title: String, desc: String, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextHi, fontWeight = FontWeight.SemiBold)
            Text(desc, color = TextLo, fontSize = 12.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White, checkedTrackColor = Accent,
                uncheckedThumbColor = TextLo, uncheckedTrackColor = Idle, uncheckedBorderColor = Idle
            )
        )
    }
}

@Composable
fun PermRow(title: String, desc: String, ok: Boolean, action: String?, onAction: () -> Unit) {
    val c by animateColorAsState(if (ok) Good else Warn, label = "perm")
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Panel).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.size(36.dp).background(c.copy(alpha = 0.18f), CircleShape), contentAlignment = Alignment.Center) {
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
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Warn.copy(alpha = 0.10f))
            .border(1.dp, Warn.copy(alpha = 0.4f), RoundedCornerShape(16.dp)).padding(14.dp)
    ) {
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
    val bio = remember { Bio.available(act) }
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
        SwitchRow(
            "Fingerprint unlock",
            if (bio) "Unlock faster with your fingerprint. Optional." else "No fingerprint sensor or no fingerprint enrolled.",
            checked = fp && bio,
            enabled = bio
        ) {
            fp = it
            Store.setFingerprint(act, it)
        }
    }
}

@Composable
fun SettingsScreen(act: FragmentActivity, tick: Int, onBack: () -> Unit, onPasswordRemoved: () -> Unit) {
    var sub by remember { mutableStateOf("") }
    var protect by remember { mutableStateOf(Store.protectSelf(act)) }
    var ck by remember { mutableStateOf(Store.kind(act)) }
    var confirmRemove by remember { mutableStateOf(false) }
    var confirmUnlockAll by remember { mutableStateOf(false) }

    BackHandler { if (sub.isNotEmpty()) sub = "" else onBack() }

    Backdrop {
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
                    Header("Change lock method") { sub = "" }
                    Spacer(Modifier.height(12.dp))
                    KindChips(ck) { ck = it }
                    Spacer(Modifier.height(22.dp))
                    CredentialSetup(ck) { secret ->
                        Store.setCredential(act, ck, secret)
                        Toast.makeText(act, "Lock method updated", Toast.LENGTH_SHORT).show()
                        sub = ""
                    }
                }
                "question" -> Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(scroll)) {
                    Header("Security question") { sub = "" }
                    Spacer(Modifier.height(12.dp))
                    QuestionSetup("Save question") { q, a ->
                        Store.setQuestion(act, q, a)
                        Toast.makeText(act, "Security question saved", Toast.LENGTH_SHORT).show()
                        sub = ""
                    }
                }
                else -> Column(
                    Modifier.fillMaxSize().verticalScroll(scroll).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Header("Settings", onBack)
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
                    SettingRow("Lock method", "Change your PIN, password or pattern") { sub = "change" }
                    SettingRow("Security question", "Used to unlock and remove a forgotten password") { sub = "question" }
                    SectionTitle("Apps")
                    SettingRow("Unlock all apps", "Turn the lock off for every app") { confirmUnlockAll = true }
                    SectionTitle("Danger zone")
                    SettingRow(
                        "Remove password",
                        "Nothing stays locked until you create a new password",
                        danger = true
                    ) { confirmRemove = true }
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "App Locker 1.0. Your password and answer are stored only on this phone, as salted hashes.",
                        color = TextLo, fontSize = 12.sp, textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false },
            containerColor = Panel, titleContentColor = TextHi, textContentColor = TextLo,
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
            containerColor = Panel, titleContentColor = TextHi, textContentColor = TextLo,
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
}
