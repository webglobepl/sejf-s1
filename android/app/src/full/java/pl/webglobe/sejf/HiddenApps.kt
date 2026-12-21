package pl.webglobe.sejf

import android.app.Activity
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.core.content.edit
import androidx.core.graphics.drawable.toBitmap
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class SejfAdmin : DeviceAdminReceiver() {
    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        setUp(context)
        context.getSystemService(DevicePolicyManager::class.java).setProfileEnabled(component(context))
    }

    companion object {
        fun component(context: Context) = ComponentName(context, SejfAdmin::class.java)

        fun setUp(context: Context) {
        val dpm = context.getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isProfileOwnerApp(context.packageName)) return
        val admin = component(context)
        dpm.setProfileName(admin, "Sejf")
        val pm = context.packageManager
        val own = context.packageName
        listOf(".MainActivity", ".LauncherCalculator", ".LauncherNotes", ".LauncherWeather", ".LauncherClock", ".Share").forEach {
            pm.setComponentEnabledSetting(ComponentName(own, own + it), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
        pm.setComponentEnabledSetting(
            ComponentName(context, ProfileCommandActivity::class.java),
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
            PackageManager.DONT_KILL_APP,
        )
        dpm.clearCrossProfileIntentFilters(admin)
        dpm.addCrossProfileIntentFilter(
            admin,
            IntentFilter(HiddenApps.ACTION).apply { addCategory(Intent.CATEGORY_DEFAULT) },
            DevicePolicyManager.FLAG_PARENT_CAN_ACCESS_MANAGED or DevicePolicyManager.FLAG_MANAGED_CAN_ACCESS_PARENT,
        )
        }
    }
}

class ProfileSetupReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            runCatching { SejfAdmin.setUp(context) }.onFailure { android.util.Log.w("Sejf", "profile setup failed", it) }
        }
    }
}

class ProfileCommandActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        runCatching { handle(intent) }
        finish()
    }

    private fun handle(intent: Intent) {
        val dpm = getSystemService(DevicePolicyManager::class.java)
        if (!dpm.isProfileOwnerApp(packageName)) return
        val admin = SejfAdmin.component(this)
        val prefs = getSharedPreferences("profile", MODE_PRIVATE)
        val managed = prefs.getStringSet("managed", emptySet())!!.toMutableSet()
        val pkg = intent.getStringExtra(HiddenApps.EXTRA_PACKAGE)
        when (intent.getStringExtra(HiddenApps.EXTRA_COMMAND)) {
            HiddenApps.HIDE -> if (pkg != null) {
                if (!installed(pkg)) {
                    val system = runCatching {
                        packageManager.getApplicationInfo(pkg, PackageManager.MATCH_UNINSTALLED_PACKAGES).flags and ApplicationInfo.FLAG_SYSTEM != 0
                    }.getOrDefault(false)
                    if (system) dpm.enableSystemApp(admin, pkg) else dpm.installExistingPackage(admin, pkg)
                }
                dpm.setApplicationHidden(admin, pkg, true)
                managed += pkg
            }
            HiddenApps.OPEN -> if (pkg != null && pkg in managed) {
                dpm.setApplicationHidden(admin, pkg, false)
                packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            HiddenApps.HIDE_ALL -> managed.forEach { dpm.setApplicationHidden(admin, it, true) }
            HiddenApps.RESTORE -> if (pkg != null) {
                dpm.setApplicationHidden(admin, pkg, false)
                managed -= pkg
            }
            HiddenApps.WIPE -> {
                dpm.wipeData(0)
                return
            }
        }
        prefs.edit { putStringSet("managed", managed) }
    }

    private fun installed(pkg: String) = runCatching { packageManager.getApplicationInfo(pkg, 0); true }.getOrDefault(false)
}

object HiddenApps {
    const val ACTION = "pl.webglobe.sejf.PROFILE_COMMAND"
    const val EXTRA_COMMAND = "command"
    const val EXTRA_PACKAGE = "package"
    const val HIDE = "hide"
    const val OPEN = "open"
    const val HIDE_ALL = "hide_all"
    const val RESTORE = "restore"
    const val WIPE = "wipe"

    class App(val pkg: String, val label: String, val icon: Bitmap?, val system: Boolean = false)

    private fun prefs(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    private fun icons(context: Context) = File(context.noBackupFilesDir, "hidden-icons")

    fun hasProfile(context: Context): Boolean {
        return context.getSystemService(CrossProfileApps::class.java).targetUserProfiles.isNotEmpty()
    }

    fun canCreateProfile(context: Context): Boolean =
        context.getSystemService(DevicePolicyManager::class.java)
            .isProvisioningAllowed(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)

    fun provisioningIntent(context: Context): Intent =
        Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE)
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME, SejfAdmin.component(context))
            .putExtra(DevicePolicyManager.EXTRA_PROVISIONING_SKIP_ENCRYPTION, true)
            .apply { if (android.os.Build.VERSION.SDK_INT >= 33) putExtra(DevicePolicyManager.EXTRA_PROVISIONING_ALLOW_OFFLINE, true) }

    fun setPending(context: Context, app: App?) {
        if (app == null) {
            prefs(context).edit { remove("pending_hide") }
            return
        }
        savePng(context, app)
        prefs(context).edit {
            putString("pending_hide", JSONObject().put("pkg", app.pkg).put("label", app.label).put("system", app.system).toString())
        }
    }

    fun pending(context: Context): App? {
        val json = prefs(context).getString("pending_hide", null) ?: return null
        val item = JSONObject(json)
        val pkg = item.getString("pkg")
        return App(pkg, item.getString("label"), File(icons(context), "$pkg.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }, item.optBoolean("system"))
    }

    private fun savePng(context: Context, app: App) {
        icons(context).mkdirs()
        app.icon?.let { icon -> File(icons(context), "${app.pkg}.png").outputStream().use { icon.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    fun candidates(context: Context): List<App> {
        val pm = context.packageManager
        val hidden = list(context).map { it.pkg }.toSet()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val visible = pm.queryIntentActivities(launcher, 0).map { it.activityInfo.applicationInfo }
        val turnedOff = pm.queryIntentActivities(launcher, PackageManager.MATCH_DISABLED_COMPONENTS)
            .map { it.activityInfo.applicationInfo }
            .filter { pm.getApplicationEnabledSetting(it.packageName) == PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER }
        return (visible + turnedOff)
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName && it.packageName !in hidden }
            .map { App(it.packageName, pm.getApplicationLabel(it).toString(), pm.getApplicationIcon(it).toBitmap(96, 96), it.flags and ApplicationInfo.FLAG_SYSTEM != 0) }
            .sortedBy { it.label.lowercase() }
    }

    fun list(context: Context): List<App> {
        val array = JSONArray(prefs(context).getString("hidden_apps", "[]"))
        return (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            val pkg = item.getString("pkg")
            App(pkg, item.getString("label"), File(icons(context), "$pkg.png").takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path) }, item.optBoolean("system"))
        }
    }

    private fun save(context: Context, apps: List<App>) {
        val array = JSONArray()
        apps.forEach { array.put(JSONObject().put("pkg", it.pkg).put("label", it.label).put("system", it.system)) }
        prefs(context).edit { putString("hidden_apps", array.toString()) }
    }

    private fun send(activity: Activity, command: String, pkg: String? = null): Boolean = runCatching {
        activity.startActivity(
            Intent(ACTION).addCategory(Intent.CATEGORY_DEFAULT)
                .putExtra(EXTRA_COMMAND, command)
                .apply { if (pkg != null) putExtra(EXTRA_PACKAGE, pkg) },
        )
    }.isSuccess

    fun hide(activity: Activity, app: App): Boolean {
        if (!send(activity, HIDE, app.pkg)) return false
        savePng(activity, app)
        save(activity, list(activity).filter { it.pkg != app.pkg } + app)
        return true
    }

    fun open(activity: Activity, app: App) = send(activity, OPEN, app.pkg)

    fun hideAll(activity: Activity) {
        if (hasProfile(activity) && list(activity).isNotEmpty()) send(activity, HIDE_ALL)
    }

    fun restore(activity: Activity, app: App) {
        send(activity, RESTORE, app.pkg)
        File(icons(activity), "${app.pkg}.png").delete()
        save(activity, list(activity).filter { it.pkg != app.pkg })
    }

    fun wipeProfile(activity: Activity) {
        if (hasProfile(activity)) send(activity, WIPE)
    }

    fun removeOriginal(activity: Activity, app: App) {
        val uri = android.net.Uri.parse("package:" + app.pkg)
        activity.startActivity(
            if (app.system) Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)
            else Intent(Intent.ACTION_DELETE, uri),
        )
    }
}
