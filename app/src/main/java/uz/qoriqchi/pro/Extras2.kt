package uz.qoriqchi.pro

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build

/** Tilga qarab matn tanlash (Activity'dan tashqarida ishlatiladi). */
fun tr(c: Context, uz: String, ru: String, en: String): String =
    when (c.getSharedPreferences("qp", Context.MODE_PRIVATE).getString("lang", "uz")) {
        "ru" -> ru
        "en" -> en
        else -> uz
    }

/** Ishonchli (ignor qilingan) ilovalar ro'yxatini boshqarish. Ro'yxat Trust bilan bir xil joyda saqlanadi. */
object IgnoreList {
    fun remove(c: Context, pkg: String) {
        val p = c.getSharedPreferences("qp", Context.MODE_PRIVATE)
        val s = HashSet(p.getStringSet("trust", emptySet()) ?: emptySet())
        s.remove(pkg)
        p.edit().putStringSet("trust", s).apply()
    }
}

/** Bosh ekrandagi hisoblagichlar uchun (orqa oqimda chaqiring). */
object HomeStats {
    /** Telefon sozlamalaridagi muammolar soni. */
    fun vulnerabilities(ctx: Context): Int =
        PhoneHealth.run(ctx).checks.count { it.state == 1 || it.state == 2 }

    /** Do'kondan tashqari o'rnatilgan va sezgir ruxsati bor ilovalar soni. */
    fun privacy(ctx: Context): Int {
        val outside = Origin.list(ctx).filter { it.kind != 0 }.map { it.pkg }.toSet()
        if (outside.isEmpty()) return 0
        val audit = Scanner.permissionAudit(ctx)
        val hit = HashSet<String>()
        for ((_, apps) in audit) for ((_, pkg) in apps) if (pkg in outside) hit.add(pkg)
        return hit.size
    }
}

/** Telefon ishlab chiqaruvchilarining o'z ilovalari: o'rnatish manbasi bo'sh bo'lishi odatiy hol. */
object Vendor {
    private val prefixes = listOf(
        "com.xiaomi.", "com.miui.", "com.mi.", "com.android.", "com.google.android.", "com.samsung.", "com.sec.",
        "com.huawei.", "com.hihonor.", "com.oppo.", "com.coloros.", "com.heytap.", "com.oplus.", "com.vivo.",
        "com.bbk.", "com.realme.", "com.transsion."
    )

    fun isVendor(pkg: String): Boolean = prefixes.any { pkg.startsWith(it) }
}

/** Domen qachon ro'yxatdan o'tganini ochiq RDAP reestridan so'raydi. Faqat domen nomi yuboriladi. */
object DomainAge {
    private val second = setOf("co", "com", "org", "net", "gov", "edu", "ac")

    fun hostOf(input: String): String? {
        var s = input.trim().lowercase()
        s = s.substringAfter("://")
        s = s.substringBefore('/').substringBefore('?').substringBefore('#')
            .substringAfterLast('@').substringBefore(':')
        if (!s.contains('.') || s.any { it == ' ' }) return null
        if (s.all { it.isDigit() || it == '.' }) return null
        return s
    }

    fun registrable(host: String): String {
        val p = host.split('.').filter { it.isNotEmpty() }
        if (p.size <= 2) return host
        val tld = p.last()
        return if (tld.length == 2 && p[p.size - 2] in second) {
            p.takeLast(3).joinToString(".")
        } else {
            p.takeLast(2).joinToString(".")
        }
    }

    /** Ro'yxatdan o'tgan vaqt (millisekund) yoki null: aniqlab bo'lmadi. Orqa oqimda chaqiring. */
    fun registered(host: String): Long? {
        val d = registrable(host)
        var conn: java.net.HttpURLConnection? = null
        try {
            conn = java.net.URL("https://rdap.org/domain/$d").openConnection() as java.net.HttpURLConnection
            conn.connectTimeout = 6000
            conn.readTimeout = 8000
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("Accept", "application/rdap+json")
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val ev = org.json.JSONObject(body).optJSONArray("events") ?: return null
            for (i in 0 until ev.length()) {
                val o = ev.getJSONObject(i)
                if (o.optString("eventAction") == "registration") {
                    return java.time.OffsetDateTime.parse(o.optString("eventDate")).toInstant().toEpochMilli()
                }
            }
            return null
        } catch (e: Exception) {
            return null
        } finally {
            conn?.disconnect()
        }
    }
}
