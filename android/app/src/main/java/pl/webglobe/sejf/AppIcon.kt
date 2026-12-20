package pl.webglobe.sejf

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

enum class AppIcon(val alias: String, val label: Int, val icon: Int) {
    ORIGINAL(".MainActivity", R.string.icon_default, R.mipmap.ic_launcher),
    CALCULATOR(".LauncherCalculator", R.string.disguise_calculator, R.mipmap.ic_launcher_calculator),
    NOTES(".LauncherNotes", R.string.disguise_notes, R.mipmap.ic_launcher_notes),
    WEATHER(".LauncherWeather", R.string.disguise_weather, R.mipmap.ic_launcher_weather),
    CLOCK(".LauncherClock", R.string.disguise_clock, R.mipmap.ic_launcher_clock);

    companion object {
        private const val SHARE = ".Share"

        private fun component(context: Context, alias: String) = ComponentName(context.packageName, context.packageName + alias)

        private fun enabled(context: Context, alias: String, default: Boolean): Boolean =
            when (context.packageManager.getComponentEnabledSetting(component(context, alias))) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> false
                else -> default
            }

        fun current(context: Context): AppIcon =
            entries.firstOrNull { enabled(context, it.alias, it == ORIGINAL) } ?: ORIGINAL

        fun set(context: Context, choice: AppIcon) {
            val pm = context.packageManager
            fun state(alias: String, on: Boolean) = pm.setComponentEnabledSetting(
                component(context, alias),
                if (on) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP,
            )
            state(choice.alias, true)
            entries.filter { it != choice }.forEach { state(it.alias, false) }
            state(SHARE, choice == ORIGINAL)
        }
    }
}
