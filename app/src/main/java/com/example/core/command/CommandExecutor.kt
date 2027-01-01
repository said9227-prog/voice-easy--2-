package com.example.core.command

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.provider.MediaStore
import android.provider.Settings
import com.example.domain.model.AppLanguage
import com.example.service.AssistantAccessibilityService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Executes parsed [CommandIntent] actions strictly within Android's allowed permissions.
 * Reports OS restrictions honestly instead of pretending unsupported toggles succeeded.
 */
class CommandExecutor(private val context: Context) {

    fun execute(
        intent: CommandIntent,
        language: AppLanguage,
        callbacks: AssistantActionCallbacks,
    ): CommandExecutionResult {
        val ar = language == AppLanguage.ARABIC
        return when (intent) {
            is CommandIntent.OpenCamera -> openCamera(ar, intent)
            is CommandIntent.OpenApp -> launchAppByName(intent, ar)
            is CommandIntent.CloseApp -> openAppInfoForClose(intent, ar)

            CommandIntent.FlashlightOn -> setFlashlight(true, ar, intent)
            CommandIntent.FlashlightOff -> setFlashlight(false, ar, intent)
            CommandIntent.VolumeUp -> adjustVolume(AudioManager.ADJUST_RAISE, ar, intent)
            CommandIntent.VolumeDown -> adjustVolume(AudioManager.ADJUST_LOWER, ar, intent)
            CommandIntent.VolumeMute -> adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE, ar, intent)
            CommandIntent.GoHome -> goHome(
                intent,
                label = if (ar) "الشاشة الرئيسية" else "Go Home",
                overrideMsg = if (ar) "تمت العودة إلى الشاشة الرئيسية." else "Returned to Home screen.",
            )

            CommandIntent.OpenRecents -> performAccessibilityAction(
                intent,
                label = if (ar) "التطبيقات الأخيرة" else "Recent Apps",
                ar = ar,
            ) { it.openRecents() }

            CommandIntent.OpenNotifications -> performAccessibilityAction(
                intent,
                label = if (ar) "لوحة الإشعارات" else "Notifications",
                ar = ar,
            ) { it.openNotifications() }

            CommandIntent.LockScreen -> performAccessibilityAction(
                intent,
                label = if (ar) "قفل الشاشة" else "Lock Screen",
                ar = ar,
            ) { it.lockScreen() }

            CommandIntent.OpenSettings -> launchSystemIntent(
                Intent(Settings.ACTION_SETTINGS),
                intent,
                if (ar) "الإعدادات" else "Settings",
                ar,
            )

            CommandIntent.OpenWifiSettings -> {
                val wifiIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                } else {
                    Intent(Settings.ACTION_WIFI_SETTINGS)
                }
                launchSystemIntent(wifiIntent, intent, if (ar) "إعدادات Wi-Fi" else "Wi-Fi Settings", ar)
            }

            CommandIntent.OpenBluetoothSettings -> launchSystemIntent(
                Intent(Settings.ACTION_BLUETOOTH_SETTINGS),
                intent,
                if (ar) "إعدادات البلوتوث" else "Bluetooth Settings",
                ar,
            )

            CommandIntent.BatteryStatus -> readBatteryStatus(ar, intent)
            CommandIntent.CurrentTime -> readCurrentTime(ar, intent)
            CommandIntent.StartDictation -> {
                callbacks.onStartDictation()
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "تحويل الصوت إلى نص" else "Start Dictation",
                    message = if (ar) "تم فتح وضع تحويل الكلام إلى نص." else "Opened Voice-to-Text dictation.",
                    status = CommandExecutionStatus.EXECUTED,
                )
            }

            CommandIntent.StopDictation -> {
                callbacks.onStopDictation()
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "إيقاف التسجيل" else "Stop Dictation",
                    message = if (ar) "تم إيقاف التسجيل." else "Recording stopped.",
                    status = CommandExecutionStatus.EXECUTED,
                )
            }

            CommandIntent.SaveText -> {
                callbacks.onSaveCurrentText()
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "حفظ النص" else "Save Text",
                    message = if (ar) "تم حفظ النص الحالي في السجل." else "Current text saved to history.",
                    status = CommandExecutionStatus.EXECUTED,
                )
            }

            CommandIntent.CopyText -> {
                val copied = callbacks.onCopyCurrentText()
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "نسخ النص" else "Copy Text",
                    message = if (copied) {
                        if (ar) "تم نسخ النص إلى الحافظة." else "Text copied to clipboard."
                    } else {
                        if (ar) "لا يوجد نص لنسخه حالياً." else "There is no text to copy right now."
                    },
                    status = if (copied) CommandExecutionStatus.EXECUTED else CommandExecutionStatus.INFO,
                )
            }

            is CommandIntent.DictateText -> {
                callbacks.onAppendDictatedText(intent.text)
                val cb = context.getSystemService(ClipboardManager::class.java)
                cb?.setPrimaryClip(ClipData.newPlainText("ALAWNI VOICE", intent.text))
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "إضافة ونسخ نص" else "Write & Copy Text",
                    message = if (ar) "تمت إضافة النص إلى المحرر ونسخه للحافظة." else "Text added to editor and copied to clipboard.",
                    status = CommandExecutionStatus.EXECUTED,
                )
            }

            CommandIntent.HideAssistant -> {
                callbacks.onHideOverlay()
                CommandExecutionResult(
                    intent = intent,
                    understoodLabel = if (ar) "إخفاء المساعد" else "Hide Assistant",
                    message = if (ar) "تم إخفاء النافذة العائمة. يمكنك إظهارها من الإشعار الدائم." else "Floating bubble hidden. Restore it from the persistent notification.",
                    status = CommandExecutionStatus.EXECUTED,
                )
            }

            is CommandIntent.Unknown -> CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "أمر غير مفهوم" else "Unrecognized command",
                message = if (ar) {
                    "لم أفهم الأمر \"${intent.rawText}\". راجع مركز الأوامر للصيغ المدعومة."
                } else {
                    "I didn't understand \"${intent.rawText}\". Check Command Center for supported phrases."
                },
                status = CommandExecutionStatus.UNRECOGNIZED,
            )
        }
    }

    /**
     * Android does not expose force-stop to ordinary third-party apps. Resolve the requested
     * launcher app and open its system-owned App Info page so the user can explicitly confirm
     * Force stop. Never report a force-stop as completed when the OS did not perform it.
     */
    private fun openAppInfoForClose(
        intent: CommandIntent.CloseApp,
        ar: Boolean,
    ): CommandExecutionResult {
        val pm = context.packageManager
        val query = CommandParser.normalize(intent.appQuery)
        val canonical = CommandParser.resolveCanonicalAppKey(query)
        val aliases = (canonical?.let { CommandParser.APP_ALIASES[it].orEmpty() }.orEmpty() + query)
            .map(CommandParser::normalize)
            .filter { it.isNotBlank() }
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val match = pm.queryIntentActivities(launcher, 0).firstOrNull { info ->
            val label = CommandParser.normalize(info.loadLabel(pm).toString())
            val pkg = info.activityInfo.packageName.lowercase(Locale.ROOT)
            aliases.any { alias ->
                label == alias || label.replace(" ", "") == alias.replace(" ", "") ||
                    (alias.length >= 3 && (label.contains(alias) || pkg.contains(alias.replace(" ", ""))))
            }
        } ?: return CommandExecutionResult(
            intent = intent,
            understoodLabel = if (ar) "إغلاق ${intent.appQuery}" else "Close ${intent.appQuery}",
            message = if (ar) "لم أجد التطبيق «${intent.appQuery}» ضمن التطبيقات القابلة للتشغيل." else "Could not find launchable app «${intent.appQuery}».",
            status = CommandExecutionStatus.FAILED,
        )

        val appName = match.loadLabel(pm).toString()
        val accessibility = com.example.service.AssistantAccessibilityService.instance
            ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "إغلاق $appName" else "Close $appName",
                message = if (ar) "لتنفيذ الإغلاق التلقائي فعّل خدمة الوصول الخاصة بـ Voice Easy من إعدادات إمكانية الوصول، ثم أعد الأمر." else "Enable Voice Easy Accessibility in Android Accessibility settings, then repeat the close command.",
                status = CommandExecutionStatus.FAILED,
            )
        return if (accessibility.requestForceStop(match.activityInfo.packageName, appName)) {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "إغلاق $appName" else "Close $appName",
                message = if (ar) "جارٍ إغلاق $appName عبر شاشة Android وتأكيد فرض الإيقاف تلقائياً." else "Completing Android's Force stop confirmation for $appName.",
                status = CommandExecutionStatus.EXECUTED,
            )
        } else {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "إغلاق $appName" else "Close $appName",
                message = if (ar) "تعذر فتح شاشة فرض الإيقاف." else "Could not open the Force stop screen.",
                status = CommandExecutionStatus.FAILED,
            )
        }
    }

    private fun openCamera(ar: Boolean, intent: CommandIntent): CommandExecutionResult {
        val camIntent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(camIntent)
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "فتح الكاميرا" else "Open Camera",
                message = if (ar) "تم فتح الكاميرا." else "Camera opened.",
                status = CommandExecutionStatus.EXECUTED,
            )
        } catch (_: Exception) {
            launchSystemIntent(
                Intent(MediaStore.ACTION_IMAGE_CAPTURE),
                intent,
                if (ar) "فتح الكاميرا" else "Open Camera",
                ar,
            )
        }
    }

    private fun launchAppByName(intent: CommandIntent.OpenApp, ar: Boolean): CommandExecutionResult {
        val pm = context.packageManager

        // 1. Direct known-package lookup (works accurately even when app labels are English & speech is Arabic)
        val knownPackages = intent.canonicalKey?.let { CommandParser.KNOWN_PACKAGES[it] }.orEmpty()
        for (pkg in knownPackages) {
            val launch = pm.getLaunchIntentForPackage(pkg)
            if (launch != null) {
                return try {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    context.startActivity(launch)
                    val appName = runCatching {
                        val ai = pm.getApplicationInfo(pkg, 0)
                        pm.getApplicationLabel(ai).toString()
                    }.getOrDefault(intent.appQuery)
                    CommandExecutionResult(
                        intent = intent,
                        understoodLabel = if (ar) "فتح $appName" else "Open $appName",
                        message = if (ar) "تم فتح $appName." else "Opened $appName.",
                        status = CommandExecutionStatus.EXECUTED,
                    )
                } catch (_: Exception) {
                    continue
                }
            }
        }

        // 2. Fallback to PackageManager launcher scan with exact, alias, contains & fuzzy Levenshtein match
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = pm.queryIntentActivities(mainIntent, 0)
        val queryNorm = CommandParser.normalize(intent.appQuery)
        val queryCompact = queryNorm.replace(" ", "")
        val aliases = (intent.canonicalKey?.let { CommandParser.APP_ALIASES[it].orEmpty() }.orEmpty() + queryNorm)
            .map { CommandParser.normalize(it) }
            .filter { it.isNotEmpty() }
            .distinct()

        val match = activities.firstOrNull { ri ->
            val labelNorm = CommandParser.normalize(ri.loadLabel(pm).toString())
            val labelCompact = labelNorm.replace(" ", "")
            aliases.any { a -> labelNorm == a || labelCompact == a.replace(" ", "") }
        } ?: activities.firstOrNull { ri ->
            val labelNorm = CommandParser.normalize(ri.loadLabel(pm).toString())
            val labelCompact = labelNorm.replace(" ", "")
            val pkgNorm = ri.activityInfo.packageName.lowercase(Locale.ROOT)
            aliases.any { a ->
                val ac = a.replace(" ", "")
                a.length >= 2 && (labelNorm.contains(a) || labelCompact.contains(ac) || pkgNorm.contains(ac))
            }
        } ?: if (queryCompact.length >= 4) {
            activities.minByOrNull { ri ->
                val labelCompact = CommandParser.normalize(ri.loadLabel(pm).toString()).replace(" ", "")
                CommandParser.levenshtein(queryCompact, labelCompact)
            }?.takeIf { ri ->
                val labelCompact = CommandParser.normalize(ri.loadLabel(pm).toString()).replace(" ", "")
                CommandParser.levenshtein(queryCompact, labelCompact) <= 2
            }
        } else {
            null
        }

        if (match == null) {
            return CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "تشغيل ${intent.appQuery}" else "Open ${intent.appQuery}",
                message = if (ar) {
                    "لم يتم العثور على تطبيق مطابق لـ \"${intent.appQuery}\" على هذا الجهاز."
                } else {
                    "No installed app matched \"${intent.appQuery}\"."
                },
                status = CommandExecutionStatus.FAILED,
            )
        }

        val launch = pm.getLaunchIntentForPackage(match.activityInfo.packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = match.loadLabel(pm).toString(),
                message = if (ar) "تعذر تشغيل التطبيق." else "Unable to launch app.",
                status = CommandExecutionStatus.FAILED,
            )

        return try {
            context.startActivity(launch)
            val appName = match.loadLabel(pm).toString()
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "فتح $appName" else "Open $appName",
                message = if (ar) "تم فتح $appName." else "Opened $appName.",
                status = CommandExecutionStatus.EXECUTED,
            )
        } catch (e: Exception) {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = intent.appQuery,
                message = e.message ?: if (ar) "تعذر فتح التطبيق." else "Failed to open app.",
                status = CommandExecutionStatus.FAILED,
            )
        }
    }

    private fun setFlashlight(enabled: Boolean, ar: Boolean, intent: CommandIntent): CommandExecutionResult {
        val cm = context.getSystemService(CameraManager::class.java)
            ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "الفلاش" else "Flashlight",
                message = if (ar) "خدمة الكاميرا غير متوفرة." else "CameraManager unavailable.",
                status = CommandExecutionStatus.FAILED,
            )
        return try {
            val camId = cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            } ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "الفلاش" else "Flashlight",
                message = if (ar) "هذا الجهاز لا يحتوي على فلاش." else "No flashlight unit found.",
                status = CommandExecutionStatus.FAILED,
            )
            cm.setTorchMode(camId, enabled)
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) {
                    if (enabled) "تشغيل الفلاش" else "إيقاف الفلاش"
                } else {
                    if (enabled) "Flashlight On" else "Flashlight Off"
                },
                message = if (ar) {
                    if (enabled) "تم تشغيل الفلاش." else "تم إيقاف الفلاش."
                } else {
                    if (enabled) "Flashlight turned on." else "Flashlight turned off."
                },
                status = CommandExecutionStatus.EXECUTED,
            )
        } catch (e: Exception) {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "الفلاش" else "Flashlight",
                message = e.message ?: if (ar) "تعذر التحكم في الفلاش." else "Could not toggle flashlight.",
                status = CommandExecutionStatus.FAILED,
            )
        }
    }

    private fun adjustVolume(direction: Int, ar: Boolean, intent: CommandIntent): CommandExecutionResult {
        val am = context.getSystemService(AudioManager::class.java)
            ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "الصوت" else "Volume",
                message = if (ar) "تعذر الوصول إلى التحكم بالصوت." else "AudioManager unavailable.",
                status = CommandExecutionStatus.FAILED,
            )
        return try {
            am.adjustStreamVolume(AudioManager.STREAM_MUSIC, direction, AudioManager.FLAG_SHOW_UI)
            val msg = when (direction) {
                AudioManager.ADJUST_RAISE -> if (ar) "تم رفع الصوت." else "Volume increased."
                AudioManager.ADJUST_LOWER -> if (ar) "تم خفض الصوت." else "Volume decreased."
                else -> if (ar) "تم تبديل كتم الصوت." else "Mute toggled."
            }
            CommandExecutionResult(
                intent = intent,
                understoodLabel = msg,
                message = msg,
                status = CommandExecutionStatus.EXECUTED,
            )
        } catch (e: Exception) {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = if (ar) "الصوت" else "Volume",
                message = e.message ?: if (ar) "فشل تعديل الصوت." else "Failed to adjust volume.",
                status = CommandExecutionStatus.FAILED,
            )
        }
    }

    private fun goHome(intent: CommandIntent, label: String, overrideMsg: String): CommandExecutionResult {
        val home = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            context.startActivity(home)
            CommandExecutionResult(intent, label, overrideMsg, CommandExecutionStatus.EXECUTED)
        } catch (e: Exception) {
            CommandExecutionResult(intent, label, e.message ?: "Failed", CommandExecutionStatus.FAILED)
        }
    }

    private fun performAccessibilityAction(
        intent: CommandIntent,
        label: String,
        ar: Boolean,
        action: (AssistantAccessibilityService) -> Boolean,
    ): CommandExecutionResult {
        val svc = AssistantAccessibilityService.instance
            ?: return CommandExecutionResult(
                intent = intent,
                understoodLabel = label,
                message = if (ar) {
                    "يتطلب هذا الأمر تفعيل خدمة إمكانية الوصول الاختيارية لـ ALAWNI VOICE من الإعدادات."
                } else {
                    "Enable the optional ALAWNI VOICE Accessibility service in Settings to run this command."
                },
                status = CommandExecutionStatus.FAILED,
            )
        val ok = action(svc)
        return CommandExecutionResult(
            intent = intent,
            understoodLabel = label,
            message = if (ok) {
                if (ar) "تم تنفيذ $label." else "Executed $label."
            } else {
                if (ar) "لم يتمكن النظام من تنفيذ $label." else "System declined $label."
            },
            status = if (ok) CommandExecutionStatus.EXECUTED else CommandExecutionStatus.FAILED,
        )
    }

    private fun launchSystemIntent(
        target: Intent,
        intent: CommandIntent,
        label: String,
        ar: Boolean,
    ): CommandExecutionResult {
        return try {
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(target)
            CommandExecutionResult(
                intent = intent,
                understoodLabel = label,
                message = if (ar) "تم فتح $label." else "Opened $label.",
                status = CommandExecutionStatus.EXECUTED,
            )
        } catch (e: Exception) {
            CommandExecutionResult(
                intent = intent,
                understoodLabel = label,
                message = e.message ?: if (ar) "تعذر فتح $label." else "Could not open $label.",
                status = CommandExecutionStatus.FAILED,
            )
        }
    }

    private fun readBatteryStatus(ar: Boolean, intent: CommandIntent): CommandExecutionResult {
        val bm = context.getSystemService(BatteryManager::class.java)
        val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        val charging = bm?.isCharging == true
        val msg = if (pct in 0..100) {
            if (ar) {
                val state = if (charging) "جارٍ الشحن" else "غير موصول بالشاحن"
                "نسبة البطارية $pct% ($state)."
            } else {
                val state = if (charging) "charging" else "not charging"
                "Battery level is $pct% ($state)."
            }
        } else {
            if (ar) "تعذر قراءة حالة البطارية." else "Could not read battery status."
        }
        return CommandExecutionResult(
            intent = intent,
            understoodLabel = if (ar) "حالة البطارية" else "Battery Status",
            message = msg,
            status = if (pct >= 0) CommandExecutionStatus.EXECUTED else CommandExecutionStatus.FAILED,
        )
    }

    private fun readCurrentTime(ar: Boolean, intent: CommandIntent): CommandExecutionResult {
        val locale = if (ar) Locale.forLanguageTag("ar") else Locale.US
        val time = SimpleDateFormat("hh:mm a", locale).format(Date())
        return CommandExecutionResult(
            intent = intent,
            understoodLabel = if (ar) "الوقت الحالي" else "Current Time",
            message = if (ar) "الساعة الآن $time." else "It is currently $time.",
            status = CommandExecutionStatus.EXECUTED,
        )
    }
}

interface AssistantActionCallbacks {
    fun onStartDictation()
    fun onStopDictation()
    fun onSaveCurrentText()
    fun onCopyCurrentText(): Boolean
    fun onAppendDictatedText(text: String)
    fun onHideOverlay()
}
