package com.example.core.command

enum class CommandCategory(
    val titleAr: String,
    val titleEn: String,
) {
    APP_LAUNCH("تشغيل التطبيقات", "App Launch"),
    VOLUME("التحكم بالصوت", "Volume Control"),
    FLASHLIGHT("التحكم بالإضاءة", "Flashlight"),
    NAVIGATION("التنقل داخل الهاتف", "Navigation"),
    VOICE_TO_TEXT("تحويل الصوت إلى نص", "Voice to Text"),
    TEXT_ACTION("إدارة النصوص", "Text Actions"),
    DEVICE_STATUS("حالة الهاتف", "Device Status"),
    ASSISTANT_CONTROL("إدارة المساعد", "Assistant Control"),
}

enum class AssistantVisualState {
    READY,
    LISTENING,
    PROCESSING,
    UNDERSTOOD,
    EXECUTING,
    SUCCESS,
    ERROR,
}

enum class CommandExecutionStatus {
    EXECUTED,
    FAILED,
    NEEDS_CONFIRMATION,
    UNRECOGNIZED,
    INFO,
}

sealed interface CommandIntent {
    val category: CommandCategory
    val requiresConfirmation: Boolean get() = false

    data class OpenApp(val appQuery: String, val canonicalKey: String? = null) : CommandIntent {
        override val category = CommandCategory.APP_LAUNCH
    }

    data class CloseApp(val appQuery: String) : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object FlashlightOn : CommandIntent {
        override val category = CommandCategory.FLASHLIGHT
    }

    data object FlashlightOff : CommandIntent {
        override val category = CommandCategory.FLASHLIGHT
    }

    data object VolumeUp : CommandIntent {
        override val category = CommandCategory.VOLUME
    }

    data object VolumeDown : CommandIntent {
        override val category = CommandCategory.VOLUME
    }

    data object VolumeMute : CommandIntent {
        override val category = CommandCategory.VOLUME
    }

    data object GoHome : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object OpenRecents : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object OpenNotifications : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object LockScreen : CommandIntent {
        override val category = CommandCategory.NAVIGATION
        override val requiresConfirmation: Boolean = true
    }

    data object OpenSettings : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object OpenWifiSettings : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object OpenBluetoothSettings : CommandIntent {
        override val category = CommandCategory.NAVIGATION
    }

    data object OpenCamera : CommandIntent {
        override val category = CommandCategory.APP_LAUNCH
    }

    data object BatteryStatus : CommandIntent {
        override val category = CommandCategory.DEVICE_STATUS
    }

    data object CurrentTime : CommandIntent {
        override val category = CommandCategory.DEVICE_STATUS
    }

    data object StartDictation : CommandIntent {
        override val category = CommandCategory.VOICE_TO_TEXT
    }

    data object StopDictation : CommandIntent {
        override val category = CommandCategory.VOICE_TO_TEXT
    }

    data object SaveText : CommandIntent {
        override val category = CommandCategory.TEXT_ACTION
    }

    data object CopyText : CommandIntent {
        override val category = CommandCategory.TEXT_ACTION
    }

    data class DictateText(val text: String) : CommandIntent {
        override val category = CommandCategory.TEXT_ACTION
    }

    data object HideAssistant : CommandIntent {
        override val category = CommandCategory.ASSISTANT_CONTROL
    }

    data class Unknown(val rawText: String) : CommandIntent {
        override val category = CommandCategory.ASSISTANT_CONTROL
    }
}

data class CommandExecutionResult(
    val intent: CommandIntent,
    val understoodLabel: String,
    val message: String,
    val status: CommandExecutionStatus,
    val shouldSpeak: Boolean = true,
)

data class SupportedCommandEntry(
    val id: String,
    val category: CommandCategory,
    val titleAr: String,
    val titleEn: String,
    val sampleAr: String,
    val sampleEn: String,
    val noteAr: String? = null,
    val noteEn: String? = null,
)
