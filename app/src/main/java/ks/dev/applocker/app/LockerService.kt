package ks.dev.applocker.app

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager

class LockerService : AccessibilityService() {

    private var lastLaunchPkg = ""
    private var lastLaunchAt = 0L
    private var lastScanAt = 0L
    private var imeCache: Set<String> = emptySet()
    private var imeCachedAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (pkg == packageName) return
        if (!Store.hasCredential(this)) return

        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> onWindowChanged(pkg)
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> if (pkg in GUARD_PKGS) maybeGuard(pkg)
        }
    }

    override fun onInterrupt() {}

    private fun onWindowChanged(pkg: String) {
        if (pkg in IGNORED_PKGS || pkg in imePackages()) return

        // Moving to a different app ends the previous unlock.
        val open = LockState.unlocked
        if (open != null && open != pkg) LockState.unlocked = null
        if (LockState.unlocked == pkg) return

        if (Store.isLocked(this, pkg)) {
            launchLock(pkg, false)
            return
        }
        if (pkg in GUARD_PKGS) maybeGuard(pkg)
    }

    /** Asks for the password when Settings / the uninstall dialog is showing App Locker. */
    private fun maybeGuard(pkg: String) {
        if (!Store.protectSelf(this)) return
        if (LockState.unlocked == pkg) return
        val now = SystemClock.elapsedRealtime()
        // App Locker opened this system screen itself a moment ago.
        if (now < LockState.graceUntil) return
        if (now - lastScanAt < 300) return
        lastScanAt = now

        val root = rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        if (mentionsApp(root)) launchLock(pkg, true)
    }

    private fun mentionsApp(root: AccessibilityNodeInfo): Boolean {
        val stack = ArrayList<AccessibilityNodeInfo>()
        stack.add(root)
        var seen = 0
        while (stack.isNotEmpty() && seen < 500) {
            val n = stack.removeAt(stack.size - 1)
            seen++
            val t = n.text?.toString()
            val d = n.contentDescription?.toString()
            if ((t != null && t.contains(APP_NAME, ignoreCase = true)) ||
                (d != null && d.contains(APP_NAME, ignoreCase = true))
            ) return true
            for (i in 0 until n.childCount) {
                val c = n.getChild(i)
                if (c != null) stack.add(c)
            }
        }
        return false
    }

    private fun launchLock(pkg: String, guard: Boolean) {
        val now = SystemClock.elapsedRealtime()
        if (pkg == lastLaunchPkg && now - lastLaunchAt < 700) return
        lastLaunchPkg = pkg
        lastLaunchAt = now
        val i = Intent(this, LockActivity::class.java)
            .putExtra(LockActivity.EXTRA_PKG, pkg)
            .putExtra(LockActivity.EXTRA_GUARD, guard)
            .addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
        try { startActivity(i) } catch (e: Exception) { }
    }

    private fun imePackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        if (now - imeCachedAt < 30_000L && imeCache.isNotEmpty()) return imeCache
        imeCache = try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.enabledInputMethodList.map { it.packageName }.toSet()
        } catch (e: Exception) {
            emptySet()
        }
        imeCachedAt = now
        return imeCache
    }

    companion object {
        private val IGNORED_PKGS = setOf(
            "com.android.systemui",
            "android",
            "com.google.android.permissioncontroller",
            "com.android.permissioncontroller"
        )
        private val GUARD_PKGS = setOf(
            "com.android.settings",
            "com.google.android.packageinstaller",
            "com.android.packageinstaller",
            "com.samsung.android.packageinstaller",
            "com.miui.packageinstaller"
        )
    }
}
