package ks.dev.applocker.app

import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun LockScreen(
    title: String,
    subtitle: String,
    appIcon: ImageBitmap?,
    kind: Kind,
    pinLen: Int,
    question: String?,
    fingerprint: Boolean,
    onFingerprint: () -> Unit,
    verify: (String) -> Boolean,
    verifyAnswer: (String) -> Boolean,
    onSuccess: () -> Unit,
    onForgotSuccess: () -> Unit
) {
    var forgot by remember { mutableStateOf(false) }
    val scroll = rememberScrollState()

    LaunchedEffect(Unit) {
        if (fingerprint) {
            delay(350)
            onFingerprint()
        }
    }

    Backdrop {
        Column(
            Modifier.fillMaxSize()
                .then(if (kind == Kind.PATTERN && !forgot) Modifier else Modifier.verticalScroll(scroll))
                .padding(horizontal = 28.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            LockBadge {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon, contentDescription = null,
                        modifier = Modifier.size(50.dp).clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(title, color = TextHi, fontSize = 22.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(
                subtitle, color = TextLo, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(26.dp))

            AnimatedContent(
                targetState = forgot,
                transitionSpec = {
                    (fadeIn(tween(250)) + slideInVertically { it / 8 }) togetherWith fadeOut(tween(150))
                },
                label = "lockmode"
            ) { isForgot ->
                if (!isForgot) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CredentialEntry(kind, pinLen, verify, onSuccess)
                        Spacer(Modifier.height(18.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (fingerprint) {
                                TextButton(onClick = onFingerprint) { Text("Use fingerprint", color = Accent) }
                            }
                            if (question != null) {
                                TextButton(onClick = { forgot = true }) { Text("Forgot password?", color = TextLo) }
                            }
                        }
                    }
                } else {
                    ForgotPanel(question ?: "", verifyAnswer, onForgotSuccess) { forgot = false }
                }
            }
        }
    }
}

@Composable
fun ForgotPanel(question: String, verifyAnswer: (String) -> Boolean, onSuccess: () -> Unit, onBack: () -> Unit) {
    var answer by remember { mutableStateOf("") }
    var err by remember { mutableStateOf(false) }
    val shake = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    fun submit() {
        if (verifyAnswer(answer)) {
            onSuccess()
        } else {
            err = true
            scope.launch { shake.shakeIt() }
        }
    }

    Column(
        Modifier.offset { IntOffset(shake.value.roundToInt(), 0) },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("Security question", color = Accent, fontWeight = FontWeight.SemiBold)
        Text(
            question, color = TextHi, textAlign = TextAlign.Center,
            modifier = Modifier.padding(vertical = 10.dp)
        )
        OutlinedTextField(
            value = answer,
            onValueChange = { answer = it; err = false },
            singleLine = true,
            isError = err,
            label = { Text("Your answer") },
            colors = fieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        if (err) {
            Text("That is not the answer saved for this phone.", color = Bad, fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "A correct answer unlocks and removes your current password. You can then set a new one.",
            color = TextLo, fontSize = 12.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(14.dp))
        PrimaryButton("Unlock and remove password") { submit() }
        TextButton(onClick = onBack) { Text("Back", color = TextLo) }
    }
}

class LockActivity : FragmentActivity() {

    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_GUARD = "guard"
    }

    /** What this lock screen is for. Replaced whenever a new lock request arrives. */
    private data class Req(val pkg: String, val guard: Boolean)

    private val req = mutableStateOf(Req("", false))
    private var succeeded = false
    private var bioActive = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        readIntent(intent)

        if (!Store.hasCredential(this)) {
            LockState.unlocked = req.value.pkg
            succeeded = true
            finish()
            return
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { goHome() }
        })

        setContent {
            AppLockerTheme {
                val r = req.value
                key(r) { Content(r) }
            }
        }
    }

    /** A second app was opened while this screen existed: show the lock for the NEW app. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
    }

    private fun readIntent(i: Intent?) {
        req.value = Req(
            i?.getStringExtra(EXTRA_PKG) ?: "",
            i?.getBooleanExtra(EXTRA_GUARD, false) ?: false
        )
    }

    @Composable
    private fun Content(r: Req) {
        val ctx = this
        val info: Pair<String, ImageBitmap>? = remember(r) {
            if (r.guard) null else try {
                val ai = packageManager.getApplicationInfo(r.pkg, 0)
                Pair(
                    packageManager.getApplicationLabel(ai).toString(),
                    packageManager.getApplicationIcon(ai).toBitmap(160, 160).asImageBitmap()
                )
            } catch (e: Exception) {
                null
            }
        }
        val label = info?.first ?: "this app"
        val kind = remember { Store.kind(ctx) }
        val pinLen = remember { Store.pinLength(ctx) }
        val question = remember { Store.question(ctx) }
        val fp = remember { Store.fingerprintEnabled(ctx) && Bio.available(ctx) }

        LockScreen(
            title = if (r.guard) "App Locker is protected" else label,
            subtitle = if (r.guard) "Enter your password to continue" else "Locked by App Locker",
            appIcon = info?.second,
            kind = kind,
            pinLen = pinLen,
            question = question,
            fingerprint = fp,
            onFingerprint = {
                bioActive = true
                Bio.prompt(ctx, "Unlock " + label) {
                    bioActive = false
                    succeed(r)
                }
            },
            verify = { Store.verify(ctx, it) },
            verifyAnswer = { Store.checkAnswer(ctx, it) },
            onSuccess = { succeed(r) },
            onForgotSuccess = {
                Store.clearCredential(ctx)
                succeed(r)
            }
        )
    }

    private fun succeed(r: Req) {
        succeeded = true
        LockState.unlocked = r.pkg
        if (r.guard) {
            // The owner proved the password on Settings / the uninstall dialog.
            LockState.guardOkUntil = SystemClock.elapsedRealtime() + 90_000L
            // A device admin app cannot be uninstalled, so release it for the uninstall to go through.
            if (r.pkg in INSTALLER_PACKAGES) Sys.removeAdmin(this)
        }
        finish()
        overridePendingTransition(0, android.R.anim.fade_out)
    }

    override fun onResume() {
        super.onResume()
        bioActive = false
    }

    /** Leaving the lock screen (Home, Recents, another app) ends it, so it can never reappear later. */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing && !bioActive) finish()
    }

    override fun onDestroy() {
        super.onDestroy()
        // Closed without unlocking: make sure the app underneath is not left exposed.
        if (!succeeded && !isChangingConfigurations) LockerService.instance?.recheck()
    }

    private fun goHome() {
        val h = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(h)
        finish()
    }
}
