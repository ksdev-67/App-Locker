package ks.dev.applocker.app

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import android.util.Base64
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

const val APP_NAME = "App Locker"

enum class Kind { PIN, PASSWORD, PATTERN }

/** System screens that confirm an uninstall or an update. */
val INSTALLER_PACKAGES = setOf(
    "com.google.android.packageinstaller",
    "com.android.packageinstaller",
    "com.samsung.android.packageinstaller",
    "com.miui.packageinstaller"
)

object LockState {
    @Volatile var unlocked: String? = null
    @Volatile var graceUntil: Long = 0L
    /** Set when the owner just entered the password on a guarded system screen. */
    @Volatile var guardOkUntil: Long = 0L
    @Volatile var mainAuthed: Boolean = false
}

object Store {
    private fun sp(c: Context): SharedPreferences =
        c.applicationContext.getSharedPreferences("applocker_store", Context.MODE_PRIVATE)

    private fun hash(secret: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(secret.toCharArray(), salt, 12000, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private fun enc(b: ByteArray): String = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun dec(s: String): ByteArray = Base64.decode(s, Base64.NO_WRAP)
    private fun norm(s: String): String = s.trim().lowercase(Locale.ROOT)

    private fun put(e: SharedPreferences.Editor, prefix: String, input: String): SharedPreferences.Editor {
        val salt = ByteArray(16)
        SecureRandom().nextBytes(salt)
        return e.putString(prefix + "_salt", enc(salt)).putString(prefix + "_hash", enc(hash(input, salt)))
    }

    private fun check(c: Context, prefix: String, input: String): Boolean {
        val p = sp(c)
        val salt = p.getString(prefix + "_salt", null) ?: return false
        val h = p.getString(prefix + "_hash", null) ?: return false
        return MessageDigest.isEqual(hash(input, dec(salt)), dec(h))
    }

    fun hasCredential(c: Context): Boolean = sp(c).getString("cred_hash", null) != null
    fun wasOnboarded(c: Context): Boolean = sp(c).getBoolean("onboarded", false)
    fun kind(c: Context): Kind =
        try { Kind.valueOf(sp(c).getString("cred_kind", "PIN") ?: "PIN") } catch (e: Exception) { Kind.PIN }
    fun pinLength(c: Context): Int = sp(c).getInt("pin_len", 4)

    fun setCredential(c: Context, kind: Kind, secret: String) {
        put(sp(c).edit(), "cred", secret)
            .putString("cred_kind", kind.name)
            .putInt("pin_len", if (kind == Kind.PIN) secret.length else 0)
            .putBoolean("onboarded", true)
            .apply()
    }

    fun verify(c: Context, secret: String): Boolean = check(c, "cred", secret)

    fun clearCredential(c: Context) {
        sp(c).edit().remove("cred_hash").remove("cred_salt").apply()
    }

    fun question(c: Context): String? = sp(c).getString("sec_q", null)

    fun setQuestion(c: Context, q: String, answer: String) {
        put(sp(c).edit().putString("sec_q", q.trim()), "sec", norm(answer)).apply()
    }

    fun checkAnswer(c: Context, answer: String): Boolean = check(c, "sec", norm(answer))

    fun fingerprintEnabled(c: Context): Boolean = sp(c).getBoolean("fp", true)
    fun setFingerprint(c: Context, on: Boolean) { sp(c).edit().putBoolean("fp", on).apply() }

    fun protectSelf(c: Context): Boolean = sp(c).getBoolean("protect_self", true)
    fun setProtectSelf(c: Context, on: Boolean) { sp(c).edit().putBoolean("protect_self", on).apply() }

    fun lockedApps(c: Context): Set<String> = HashSet(sp(c).getStringSet("locked", emptySet()) ?: emptySet())
    fun setLockedApps(c: Context, s: Set<String>) { sp(c).edit().putStringSet("locked", HashSet(s)).apply() }
    fun isLocked(c: Context, pkg: String): Boolean =
        hasCredential(c) && (sp(c).getStringSet("locked", emptySet())?.contains(pkg) == true)
}

object Perm {
    fun accessibilityOn(c: Context): Boolean {
        val enabled = Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
        val me = ComponentName(c, LockerService::class.java)
        return enabled.split(':').any { ComponentName.unflattenFromString(it) == me }
    }

    fun overlayOn(c: Context): Boolean = Settings.canDrawOverlays(c)

    fun adminOn(c: Context): Boolean {
        val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(c, AdminReceiver::class.java))
    }
}

object Sys {
    private fun go(c: Context, i: Intent) {
        LockState.graceUntil = SystemClock.elapsedRealtime() + 120_000L
        try { c.startActivity(i) } catch (e: Exception) { }
    }

    fun openAccessibility(c: Context) = go(c, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

    fun openOverlay(c: Context) =
        go(c, Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + c.packageName)))

    fun openAppInfo(c: Context) =
        go(c, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + c.packageName)))

    fun requestAdmin(c: Context) = go(
        c,
        Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(c, AdminReceiver::class.java))
            .putExtra(
                DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "Stops App Locker from being uninstalled without your password."
            )
    )

    fun removeAdmin(c: Context) {
        try {
            val dpm = c.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            dpm.removeActiveAdmin(ComponentName(c, AdminReceiver::class.java))
        } catch (e: Exception) { }
    }

    /** Turns off uninstall protection (a device admin cannot be uninstalled) and opens the uninstall dialog. */
    fun uninstallSelf(c: Context) {
        removeAdmin(c)
        val until = SystemClock.elapsedRealtime() + 120_000L
        LockState.graceUntil = until
        LockState.guardOkUntil = until
        try {
            c.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:" + c.packageName)))
        } catch (e: Exception) { }
    }
}

object Bio {
    // BIOMETRIC_WEAK also accepts "strong" sensors. Many phones (including budget Samsung
    // models) certify their fingerprint sensor as Weak, which BIOMETRIC_STRONG rejects.
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK

    private fun status(c: Context): Int = BiometricManager.from(c).canAuthenticate(AUTH)

    fun available(c: Context): Boolean = status(c) == BiometricManager.BIOMETRIC_SUCCESS

    fun needsEnroll(c: Context): Boolean = status(c) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED

    fun reason(c: Context): String = when (val s = status(c)) {
        BiometricManager.BIOMETRIC_SUCCESS -> "Ready"
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> "No fingerprint is saved on this phone yet."
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> "This phone does not report a fingerprint sensor."
        BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE -> "The sensor is busy right now. Try again in a moment."
        BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED -> "A security update is needed before biometrics work."
        BiometricManager.BIOMETRIC_ERROR_UNSUPPORTED -> "Biometrics are not supported on this Android version."
        else -> "Biometrics unavailable (code $s)."
    }

    /** Opens the phone's own "add fingerprint" screen. */
    fun openEnroll(c: Context) {
        LockState.graceUntil = SystemClock.elapsedRealtime() + 120_000L
        val tries = listOf(
            Intent(Settings.ACTION_BIOMETRIC_ENROLL).putExtra(Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, AUTH),
            Intent(Settings.ACTION_FINGERPRINT_ENROLL),
            Intent(Settings.ACTION_SECURITY_SETTINGS)
        )
        for (i in tries) {
            try {
                c.startActivity(i)
                return
            } catch (e: Exception) { }
        }
    }

    fun prompt(act: FragmentActivity, title: String, onOk: () -> Unit) {
        val cb = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle("Use your fingerprint")
            .setNegativeButtonText("Use password")
            .setAllowedAuthenticators(AUTH)
            .build()
        try {
            BiometricPrompt(act, ContextCompat.getMainExecutor(act), cb).authenticate(info)
        } catch (e: Exception) { }
    }
}
