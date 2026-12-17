package com.nothingxpert.hooks

import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage

class PlugWakeHooks : BaseHook() {
    override val tag = "PlugWake"

    override fun install(lpparam: XC_LoadPackage.LoadPackageParam) {
        if (lpparam.packageName != ANDROID_PKG) return

        // Read the preference off the hooked thread: the hook below runs with the
        // PowerManagerService lock held and a binder call there can deadlock.
        Thread { refreshFromPrefs() }.start()

        safeHook("PowerManagerService.shouldWakeUpWhenPluggedOrUnpluggedLocked") {
            XposedHelpers.findAndHookMethod(
                POWER_MANAGER_SERVICE_CLASS,
                lpparam.classLoader,
                "shouldWakeUpWhenPluggedOrUnpluggedLocked",
                Boolean::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                Boolean::class.javaPrimitiveType,
                object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        if (preventWake) {
                            param.result = false
                        }
                    }
                }
            )
        }
    }

    companion object {
        const val PREF_NO_WAKE_ON_PLUG = "pref_no_wake_on_plug"

        // system_server cannot read the module preferences file (SELinux) and the
        // settings provider is unreachable while the user is locked, so the last known
        // value is kept on disk and loaded at boot; a background refresh updates it.
        private val cacheFile = java.io.File("/data/system/nothingxpert_plug_wake")

        @Volatile private var preventWake = loadCached()

        fun refreshFromPrefs() {
            val value = BaseHook.getPreferenceBoolean(PREF_NO_WAKE_ON_PLUG, preventWake)
            preventWake = value
            saveCached(value)
        }

        private fun loadCached(): Boolean = try {
            cacheFile.readText().trim().toBoolean()
        } catch (_: Throwable) {
            false
        }

        private fun saveCached(value: Boolean) {
            try {
                cacheFile.writeText(value.toString())
            } catch (_: Throwable) {
            }
        }

        private const val ANDROID_PKG = "android"
        private const val POWER_MANAGER_SERVICE_CLASS = "com.android.server.power.PowerManagerService"
    }
}
