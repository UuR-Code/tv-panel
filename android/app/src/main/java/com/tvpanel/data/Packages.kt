package com.tvpanel.data

import com.tvpanel.adb.AdbClient

data class Pkg(val name: String, val disabled: Boolean)

/** TV'deki paketleri okur, kapatır, açar. Arka plan iş parçacığından çağrılmalı. */
class Packages(private val adb: AdbClient, private val journal: Journal) {
    fun list(): List<Pkg> {
        val disabled = names("pm list packages -d").toSet()
        return names("pm list packages").sorted().map { Pkg(it, it in disabled) }
    }

    /** Ana ekran paketleri. Okunamazsa kapatma yapılmaz. */
    fun homePackages(): Set<String> {
        val output = adb.shell("cmd package query-activities -a android.intent.action.MAIN -c android.intent.category.HOME")
        return Regex("packageName=(\\S+)").findAll(output).map { it.groupValues[1] }.toSet()
    }

    /** LtvLauncher ana ekran olabiliyorsa, kapatılması gereken diğer ana ekranları döner. */
    fun homeCandidates(): List<String> {
        val homes = homePackages()
        check(LTV in homes) { "LtvLauncher TV'de kurulu değil. Önce APK'sını kurun." }
        val skip = setOf(LTV, "com.android.tv.settings", "android")
        val output = adb.shell("cmd package resolve-activity -a android.intent.action.MAIN -c android.intent.category.HOME")
        val current = Regex("packageName=(\\S+)").find(output)?.groupValues?.get(1)
        return if (current != null && current !in skip) listOf(current) else homes.filter { it !in skip }
    }

    fun disableHome(name: String): Boolean {
        check(LTV in homePackages() && name != LTV) { "LtvLauncher hazır değil, işlem yapılmadı." }
        val done = SAFE_NAME.matches(name) && apply(name, true)
        if (done) {
            journal.add(Entry(System.currentTimeMillis(), adb.ip, true, name))
            adb.shell("input keyevent 3")
        }
        return done
    }

    /** Kapatılmış bilinen eski ana ekranları açar; açılanları döner. */
    fun restoreHome(): List<String> {
        val disabled = names("pm list packages -d")
        return STOCK_HOMES.filter { it in disabled && apply(it, false) }
    }

    /** Başarılı olan paket sayısını döner. */
    fun setDisabled(packages: List<String>, disable: Boolean): Int {
        val homes = if (disable) homePackages() else emptySet()
        check(!disable || homes.isNotEmpty()) { "Ana ekran paketi belirlenemedi, güvenlik için kapatma yapılmadı." }
        val batch = System.currentTimeMillis()
        val ip = adb.ip
        return packages.count { name ->
            val allowed = SAFE_NAME.matches(name) && (!disable || (name !in homes && !Presets.isProtected(name)))
            val done = allowed && apply(name, disable)
            if (done) journal.add(Entry(batch, ip, disable, name))
            done
        }
    }

    /** Son işlemi tersine çevirir; geri alınan paket sayısını döner. */
    fun undoLast(): Int = journal.lastBatch(adb.ip).count { entry ->
        val done = apply(entry.pkg, !entry.disabled)
        if (done) journal.remove(entry)
        done
    }

    fun lastBatch(): List<Entry> = journal.lastBatch(adb.ip)

    private fun apply(name: String, disable: Boolean): Boolean {
        val output = adb.shell(if (disable) "pm disable-user --user 0 $name" else "pm enable $name")
        return output.contains(if (disable) "new state: disabled" else "new state: enabled")
    }

    private fun names(command: String) = adb.shell(command).lines()
        .filter { it.startsWith("package:") }
        .map { it.removePrefix("package:").trim() }

    private companion object {
        val SAFE_NAME = Regex("[A-Za-z0-9_.]+")
        const val LTV = "com.leanbitlab.ltvL"
        val STOCK_HOMES = listOf(
            "com.google.android.leanbacklauncher", "com.google.android.tvlauncher", "com.google.android.apps.tv.launcherx",
        )
    }
}
