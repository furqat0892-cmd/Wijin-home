package uz.qoriqchi.pro

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.Connection

// =====================================================================
// O'zbekistonga xos qo'ng'iroq xavfi: 78 va boshqa soxtalashtirilgan raqamlar
// =====================================================================

object CallRisk {
    const val NONE = 0
    const val MEDIUM = 2
    const val HIGH = 3

    class Result(val level: Int, val kind: String, val reasons: List<String>)

    private const val KEY_T = "risky_call_t"
    private const val KEY_N = "risky_call_n"

    private fun prefs(c: Context) = c.getSharedPreferences("qp", Context.MODE_PRIVATE)

    fun hasContactsAccess(c: Context): Boolean =
        c.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Raqam telefon kontaktlarida bormi (ruxsat bo'lmasa false). */
    fun inContacts(c: Context, number: String): Boolean {
        if (number.isBlank() || !hasContactsAccess(c)) return false
        return try {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            val cur = c.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup._ID), null, null, null)
            if (cur == null) {
                false
            } else {
                val has = cur.count > 0
                cur.close()
                has
            }
        } catch (e: Exception) {
            false
        }
    }

    /** O'zbekiston milliy 9 xonali raqami (masalan 781501234), aks holda null. */
    fun national(raw: String): String? {
        val d = raw.filter { it.isDigit() }
        return when {
            d.length == 12 && d.startsWith("998") -> d.substring(3)
            d.length == 9 -> d
            d.length == 10 && (d.startsWith("8") || d.startsWith("0")) -> d.substring(1)
            else -> null
        }
    }

    fun assess(c: Context, raw: String, verifyFailed: Boolean): Result {
        val digits = raw.filter { it.isDigit() }
        if (digits.isEmpty()) {
            return Result(MEDIUM, "hidden", listOf(tr(c, "Raqam yashirin", "Номер скрыт", "The number is hidden")))
        }
        // 6 xonagacha: xizmat raqamlari
        if (digits.length <= 6) return Result(NONE, "short", emptyList())
        if (inContacts(c, raw)) return Result(NONE, "contact", emptyList())

        val reasons = ArrayList<String>()
        var level = NONE
        var kind = ""
        val nat = national(raw)

        if (verifyFailed) {
            level = HIGH
            kind = "spoof"
            reasons.add(
                tr(
                    c,
                    "Raqam haqiqiyligi tekshiruvidan o'tmadi: soxtalashtirilgan bo'lishi mumkin",
                    "Номер не прошёл проверку подлинности: возможна подмена",
                    "The number failed authenticity verification: it may be spoofed"
                )
            )
        }
        if (nat != null && nat.startsWith("78")) {
            level = HIGH
            if (kind.isEmpty()) kind = "78"
            reasons.add(
                tr(
                    c,
                    "78 bilan boshlanadigan va kontaktlaringizda yo'q raqam. Firibgarlar shu raqamlarni ko'p soxtalashtiradi (podmena)",
                    "Номер на 78 не из ваших контактов. Мошенники часто подменяют такие номера",
                    "A number starting with 78 that is not in your contacts. Scammers often spoof such numbers"
                )
            )
        } else if (nat == null && raw.trim().startsWith("+") && !digits.startsWith("998")) {
            level = maxOf(level, MEDIUM)
            if (kind.isEmpty()) kind = "foreign"
            reasons.add(
                tr(
                    c,
                    "Chet el raqami. Ko'p firibgarliklar chet eldan, O'zbekiston raqamini taqlid qilib qilinadi",
                    "Иностранный номер. Большинство мошенничеств идёт из-за рубежа",
                    "A foreign number. Most fraud calls come from abroad"
                )
            )
        }
        if (level > NONE && !hasContactsAccess(c)) {
            reasons.add(
                tr(
                    c,
                    "Kontaktlarga ruxsat berilmagani uchun tanish raqam ekani tekshirilmadi",
                    "Нет доступа к контактам, поэтому не проверено, знакомый ли это номер",
                    "Contacts access is off, so it was not checked whether you know this number"
                )
            )
        }
        return Result(level, kind, reasons)
    }

    fun mark(c: Context, number: String) {
        prefs(c).edit().putLong(KEY_T, System.currentTimeMillis()).putString(KEY_N, number).apply()
    }

    /** Oxirgi xavfli qo'ng'iroqdan necha daqiqa o'tdi. Oyna ichida bo'lmasa null. */
    fun minutesSince(c: Context, windowMin: Int): Int? {
        val t = prefs(c).getLong(KEY_T, 0L)
        if (t == 0L) return null
        val m = ((System.currentTimeMillis() - t) / 60000L).toInt()
        return if (m in 0..windowMin) m else null
    }

    fun mode(c: Context): String = prefs(c).getString("call_mode", "warn") ?: "warn"
}

// =====================================================================
// Umumiy ogohlantirish bildirishnomasi
// =====================================================================

object UzAlert {
    private const val PI = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun show(c: Context, id: Int, title: String, text: String, score: Int, eventTitle: String, action: Notification.Action? = null) {
        Notifier.channels(c)
        val open = PendingIntent.getActivity(
            c, id,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PI
        )
        val first = text.lineSequence().firstOrNull() ?: text
        val nb = Notification.Builder(c, Notifier.CH_ALERT)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(first)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setContentIntent(open)
            .setAutoCancel(true)
        if (action != null) nb.addAction(action)
        val nt = nb.build()
        c.getSystemService(NotificationManager::class.java).notify(id, nt)
        Store.add(c, eventTitle, first, score)
    }
}

// =====================================================================
// «Qo'ng'iroqdan keyin»: xavfli qo'ng'iroqdan so'ng kod, ilova yoki APK kelsa, xavf keskin oshadi
// =====================================================================

object PostCall {
    const val WINDOW_MIN = 30

    private val codeRe = Regex("(?<!\\d)\\d{4,8}(?!\\d)")
    private val codeWords = listOf("kod", "code", "код", "parol", "пароль", "tasdiq", "confirm", "otp", "pin")

    private fun gist(c: Context): String = tr(
        c,
        "Bank, Markaziy bank, operator yoki prokuratura xodimi kod, karta ma'lumoti yoki ilova o'rnatishni so'ramaydi. Qo'ng'iroqni tugating va bankning rasmiy raqamiga o'zingiz qo'ng'iroq qiling.",
        "Сотрудник банка, Центробанка, оператора или прокуратуры не просит коды, данные карты или установку приложений. Завершите звонок и сами позвоните на официальный номер банка.",
        "A bank, central bank, operator or prosecutor never asks for codes, card data or app installs. End the call and phone the bank's official number yourself."
    )

    fun looksLikeCode(text: String): Boolean {
        val low = text.lowercase()
        return codeRe.containsMatchIn(text) && codeWords.any { low.contains(it) }
    }

    /** Xavfli qo'ng'iroqdan keyin tasdiq kodi kelsa true (ogohlantirish chiqdi). */
    fun onCode(c: Context, who: String): Boolean {
        val m = CallRisk.minutesSince(c, WINDOW_MIN) ?: return false
        UzAlert.show(
            c, 8101,
            tr(c, "🚨 TASDIQ KODI KELDI. Hech kimga aytmang!", "🚨 ПРИШЁЛ КОД. Никому не называйте!", "🚨 A CODE ARRIVED. Tell no one!"),
            tr(
                c,
                "$m daqiqa oldin shubhali raqamdan qo'ng'iroq bo'lgan edi, endi $who dan kod keldi. Kodni qo'ng'iroq qilgan odamga aytsangiz, hisobingiz yoki Telegram'ingiz o'g'irlanadi.\n",
                "$m мин. назад был подозрительный звонок, теперь пришёл код от $who. Если назвать код позвонившему, у вас украдут счёт или Telegram.\n",
                "A suspicious call came $m min ago and now a code arrived from $who. If you read it out to the caller, your account or Telegram will be stolen.\n"
            ) + gist(c),
            95,
            tr(c, "Qo'ng'iroqdan keyin kod keldi", "После звонка пришёл код", "Code arrived after a call")
        )
        return true
    }

    /** Xavfli qo'ng'iroqdan keyin yangi ilova o'rnatilsa. */
    fun onInstall(c: Context, label: String) {
        val m = CallRisk.minutesSince(c, WINDOW_MIN) ?: return
        UzAlert.show(
            c, 8102,
            tr(c, "🚨 Qo'ng'iroqdan keyin ilova o'rnatildi", "🚨 После звонка установлено приложение", "🚨 An app was installed after a call"),
            tr(
                c,
                "$m daqiqa oldin shubhali raqamdan qo'ng'iroq bo'lgan edi, endi «$label» o'rnatildi. Agar buni qo'ng'iroq qilgan odam aytgan bo'lsa, ilovani darhol o'chiring.\n",
                "$m мин. назад был подозрительный звонок, теперь установлено «$label». Если это велел позвонивший, немедленно удалите приложение.\n",
                "A suspicious call came $m min ago and now \"$label\" was installed. If the caller told you to, remove it immediately.\n"
            ) + gist(c),
            90,
            tr(c, "Qo'ng'iroqdan keyin ilova o'rnatildi: $label", "После звонка установлено: $label", "Installed after a call: $label")
        )
    }

    /** Xavfli qo'ng'iroqdan keyin yangi APK fayl yuklansa. */
    fun onApkFile(c: Context, name: String) {
        val m = CallRisk.minutesSince(c, WINDOW_MIN) ?: return
        UzAlert.show(
            c, 8103,
            tr(c, "🚨 Qo'ng'iroqdan keyin APK yuklandi", "🚨 После звонка скачан APK", "🚨 An APK was downloaded after a call"),
            tr(
                c,
                "$m daqiqa oldin shubhali raqamdan qo'ng'iroq bo'lgan edi, endi «$name» fayli yuklandi. Uni O'RNATMANG.\n",
                "$m мин. назад был подозрительный звонок, теперь скачан файл «$name». НЕ устанавливайте его.\n",
                "A suspicious call came $m min ago and now the file \"$name\" was downloaded. Do NOT install it.\n"
            ) + gist(c),
            90,
            tr(c, "Qo'ng'iroqdan keyin APK: $name", "APK после звонка: $name", "APK after a call: $name")
        )
    }
}

// =====================================================================
// Qo'ng'iroq qalqoni
// =====================================================================

class CallShield : CallScreeningService() {

    override fun onScreenCall(callDetails: Call.Details) {
        val b = CallScreeningService.CallResponse.Builder()
        try {
            val num = callDetails.handle?.schemeSpecificPart ?: ""
            val incoming = if (Build.VERSION.SDK_INT >= 29) {
                callDetails.callDirection == Call.Details.DIRECTION_INCOMING
            } else {
                true
            }
            if (incoming) {
                val sp = getSharedPreferences("qp", Context.MODE_PRIVATE)
                val inDb = num.isNotEmpty() && Blocklist.hasPhone(this, num)
                val failed = Build.VERSION.SDK_INT >= 30 &&
                    callDetails.callerNumberVerificationStatus == Connection.VERIFICATION_STATUS_FAILED
                val risk = if (inDb) {
                    CallRisk.Result(
                        CallRisk.HIGH, "db",
                        listOf(tr(this, "Raqam firibgarlikda ko'rilgan (xavf bazasi)", "Номер замечен в мошенничестве (база угроз)", "This number was seen in scams (threat database)"))
                    )
                } else {
                    CallRisk.assess(this, num, failed)
                }

                if (risk.level >= CallRisk.MEDIUM) CallRisk.mark(this, num)

                var action = 0 // 0 ogohlantirish, 1 ovozsiz, 2 rad etish
                if (inDb && sp.getBoolean("call_reject", false)) action = 2
                if (risk.level >= CallRisk.HIGH && !inDb) {
                    action = when (CallRisk.mode(this)) {
                        "reject" -> 2
                        "silence" -> 1
                        else -> 0
                    }
                }
                if (risk.level >= CallRisk.MEDIUM) alert(num, risk, action)

                if (action == 2) {
                    b.setDisallowCall(true).setRejectCall(true).setSkipNotification(true)
                } else if (action == 1 && Build.VERSION.SDK_INT >= 29) {
                    b.setSilenceCall(true)
                }
            }
        } catch (e: Exception) {
            // xatolikda qo'ng'iroqqa aralashmaymiz
        }
        respondToCall(callDetails, b.build())
    }

    private fun alert(num: String, risk: CallRisk.Result, action: Int) {
        val shown = if (num.isBlank()) tr(this, "yashirin raqam", "скрытый номер", "hidden number") else num
        val acted = when (action) {
            2 -> tr(this, "Qo'ng'iroq avtomatik rad etildi.", "Звонок отклонён автоматически.", "The call was rejected automatically.")
            1 -> tr(this, "Qo'ng'iroq ovozsiz qilindi.", "Звонок переведён в беззвучный режим.", "The call was silenced.")
            else -> ""
        }
        val high = risk.level >= CallRisk.HIGH
        val title = if (high) {
            tr(this, "⚠️ Xavfli qo'ng'iroq: $shown", "⚠️ Опасный звонок: $shown", "⚠️ Risky call: $shown")
        } else {
            tr(this, "Ehtiyot bo'ling: $shown", "Осторожно: $shown", "Be careful: $shown")
        }
        val body = StringBuilder()
        for (r in risk.reasons) body.append("• ").append(r).append('\n')
        body.append(
            tr(
                this,
                "Bank, Markaziy bank, operator, prokuratura yoki «xavfsizlik xizmati» nomidan gapirsa, ishonmang. Kod, karta ma'lumoti va parolni aytmang, ilova o'rnatmang, AnyDesk ochmang. Gumon bo'lsa, qo'ng'iroqni tugatib, bankning rasmiy raqamiga o'zingiz qo'ng'iroq qiling.",
                "Если звонящий представляется банком, Центробанком, оператором, прокуратурой или «службой безопасности», не верьте. Не называйте коды, данные карты и пароли, не ставьте приложения, не открывайте AnyDesk. При сомнении завершите звонок и сами позвоните на официальный номер банка.",
                "If the caller claims to be a bank, central bank, operator, prosecutor or \"security service\", do not trust them. Never share codes, card data or passwords, install apps or open AnyDesk. If in doubt, hang up and call the bank's official number yourself."
            )
        )
        if (acted.isNotEmpty()) body.append('\n').append(acted)
        UzAlert.show(
            this, (System.currentTimeMillis() % 100000L).toInt() + 7000, title, body.toString(),
            if (high) 80 else 55,
            tr(this, "Xavfli qo'ng'iroq: $shown", "Опасный звонок: $shown", "Risky call: $shown")
        )
    }
}
