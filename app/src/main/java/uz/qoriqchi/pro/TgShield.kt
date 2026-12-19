package uz.qoriqchi.pro

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri

// =====================================================================
// Telegram qalqoni: akkauntni egallab olishdan himoya
// =====================================================================

object TgShield {
    val PKGS = setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")

    val STEP_KEYS = listOf("tg_2fa", "tg_dev", "tg_code")

    private val loginWords = listOf(
        "new login", "detected a login", "новый вход", "обнаружили вход", "yangi kirish"
    )
    private val codeWords = listOf("login code", "код для входа", "kirish kodi")

    private const val PI = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    private fun prefs(c: Context) = c.getSharedPreferences("qp", Context.MODE_PRIVATE)

    fun stepsDone(c: Context): Int = STEP_KEYS.count { prefs(c).getBoolean(it, false) }

    fun trustedName(c: Context): String = prefs(c).getString("tg_trusted_name", "") ?: ""

    fun trustedNumber(c: Context): String = prefs(c).getString("tg_trusted_num", "") ?: ""

    fun setTrusted(c: Context, name: String, number: String) {
        prefs(c).edit().putString("tg_trusted_name", name).putString("tg_trusted_num", number).apply()
    }

    /** Telegram bildirishnomasi tanildi va ogohlantirish chiqdi bo'lsa true. */
    fun onNotification(c: Context, text: String): Boolean {
        val low = text.lowercase()
        if (loginWords.any { low.contains(it) }) {
            newLogin(c)
            return true
        }
        if (codeWords.any { low.contains(it) }) {
            val now = System.currentTimeMillis()
            if (now - prefs(c).getLong("tg_code_t", 0L) < 10L * 60 * 1000) return true
            prefs(c).edit().putLong("tg_code_t", now).apply()
            UzAlert.show(
                c, 8201,
                tr(c, "Telegram kirish kodi keldi", "Пришёл код входа в Telegram", "A Telegram login code arrived"),
                tr(
                    c,
                    "Kimdir akkauntingizga kirmoqda. Bu siz bo'lsangiz, e'tibor bermang. Siz emas bo'lsangiz, kodni HECH KIMGA bermang (hatto «Telegram xodimi»ga ham) va ikki bosqichli parolni yoqing.",
                    "Кто-то входит в ваш аккаунт. Если это вы, ничего не делайте. Если нет, НИКОМУ не называйте код (даже «сотруднику Telegram») и включите двухэтапную проверку.",
                    "Someone is signing in to your account. If it is you, ignore this. If not, tell the code to NO ONE (not even \"Telegram staff\") and turn on two-step verification."
                ),
                50,
                tr(c, "Telegram kirish kodi keldi", "Пришёл код входа Telegram", "Telegram login code arrived")
            )
            return true
        }
        return false
    }

    private fun newLogin(c: Context) {
        val num = trustedNumber(c)
        var action: Notification.Action? = null
        if (num.isNotBlank()) {
            val body = tr(
                c,
                "Diqqat: Telegram akkauntimga yangi qurilmadan kirildi. Iltimos, menga qo'ng'iroq qiling.",
                "Внимание: в мой Telegram вошли с нового устройства. Пожалуйста, позвоните мне.",
                "Warning: my Telegram was signed in from a new device. Please call me."
            )
            val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(num)))
                .putExtra("sms_body", body)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val pi = PendingIntent.getActivity(c, 8202, sms, PI)
            @Suppress("DEPRECATION")
            action = Notification.Action.Builder(
                android.R.drawable.ic_dialog_email,
                tr(c, "Ishonchli odamga xabar", "Написать доверенному лицу", "Message trusted person"),
                pi
            ).build()
        }
        UzAlert.show(
            c, 8203,
            tr(c, "🚨 Telegramga yangi qurilmadan kirildi", "🚨 Вход в Telegram с нового устройства", "🚨 Telegram signed in on a new device"),
            tr(
                c,
                "Bu siz bo'lsangiz, e'tibor bermang. Siz EMAS bo'lsangiz, darhol: Telegram → Sozlamalar → Qurilmalar → «Boshqa barcha seanslarni tugatish». Keyin ikki bosqichli parolni yoqing. Kodni hech kimga aytmang.",
                "Если это вы, ничего не делайте. Если это НЕ вы, срочно: Telegram → Настройки → Устройства → «Завершить другие сеансы». Затем включите двухэтапную проверку. Никому не называйте коды.",
                "If this was you, ignore it. If NOT, act now: Telegram → Settings → Devices → \"Terminate all other sessions\". Then turn on two-step verification. Never share codes."
            ),
            85,
            tr(c, "Telegramga yangi qurilmadan kirildi", "Вход в Telegram с нового устройства", "Telegram signed in on a new device"),
            action
        )
    }
}
