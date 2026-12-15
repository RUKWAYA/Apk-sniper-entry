package com.example.util

import android.content.Context
import android.util.Log

/**
 * Records fatal uncaught exceptions synchronously before process exit so that if the app
 * crashes on a specific user device, the next launch can display a safe diagnostic &
 * recovery view instead of silently crash-looping without logs.
 */
object StartupCrashGuard {
    private const val TAG = "StartupCrashGuard"
    private const val PREFS_NAME = "sniper_entry_crash_guard"
    private const val KEY_LAST_CRASH = "last_uncaught_crash"

    @Volatile
    private var installed = false

    fun install(context: Context) {
        if (installed) return
        synchronized(this) {
            if (installed) return
            val appContext = context.applicationContext
            val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching {
                    saveCrash(appContext, thread.name, throwable)
                }
                if (previousHandler != null) {
                    previousHandler.uncaughtException(thread, throwable)
                } else {
                    android.os.Process.killProcess(android.os.Process.myPid())
                }
            }
            installed = true
        }
    }

    fun formatThrowable(threadName: String, throwable: Throwable): String {
        val trace = Log.getStackTraceString(throwable).take(3500)
        return "Thread: $threadName\n${throwable::class.java.name}: ${throwable.message.orEmpty()}\n\n$trace".trim()
    }

    fun saveCrash(context: Context, threadName: String, throwable: Throwable) {
        val text = formatThrowable(threadName, throwable)
        runCatching {
            context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_LAST_CRASH, text)
                .commit()
        }
    }

    fun consumeLastCrash(context: Context): String? {
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return null
        val saved = prefs.getString(KEY_LAST_CRASH, null)?.takeIf { it.isNotBlank() }
        if (saved != null) {
            prefs.edit().remove(KEY_LAST_CRASH).apply()
        }
        return saved
    }

    fun clearLocalCaches(context: Context) {
        val appContext = context.applicationContext
        runCatching { appContext.deleteDatabase("igicwacoinfx_gold_cache.db") }
        runCatching {
            appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .clear()
                .commit()
        }
    }
}
