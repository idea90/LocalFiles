package io.github.idea90.localfiles.data

import android.content.Context
import android.content.SharedPreferences

class Prefs(ctx: Context) {
    private val p: SharedPreferences = ctx.getSharedPreferences("localfiles", Context.MODE_PRIVATE)

    var sort: SortMode
        get() = SortMode.entries.getOrNull(p.getInt("sort", 0)) ?: SortMode.Name
        set(v) = p.edit().putInt("sort", v.ordinal).apply()

    var showHidden: Boolean
        get() = p.getBoolean("hidden", false)
        set(v) = p.edit().putBoolean("hidden", v).apply()

    var grid: Boolean
        get() = p.getBoolean("grid", false)
        set(v) = p.edit().putBoolean("grid", v).apply()

    var wrap: Boolean
        get() = p.getBoolean("wrap", true)
        set(v) = p.edit().putBoolean("wrap", v).apply()

    var mono: Boolean
        get() = p.getBoolean("mono", false)
        set(v) = p.edit().putBoolean("mono", v).apply()

    var textSize: Int
        get() = p.getInt("text_size", 16)
        set(v) = p.edit().putInt("text_size", v).apply()

    var askedNotifications: Boolean
        get() = p.getBoolean("asked_notif", false)
        set(v) = p.edit().putBoolean("asked_notif", v).apply()

    /** "Root" or "Shizuku" once picked for system folders. */
    var shell: String?
        get() = p.getString("shell", null)
        set(v) = p.edit().putString("shell", v).apply()
}
