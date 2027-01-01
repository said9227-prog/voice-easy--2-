package com.example.service

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.speech.SpeechRecognizer
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.VoiceEasyApp
import com.example.core.command.AssistantActionCallbacks
import com.example.core.command.AssistantVisualState
import com.example.core.command.CommandExecutionStatus
import com.example.core.command.CommandIntent
import com.example.core.command.CommandParser
import com.example.core.command.VoiceCommandRecognizer
import com.example.data.preferences.UserPrefs
import com.example.domain.model.AppLanguage
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Single-instance Foreground Service powering the ALAWNI VOICE floating microphone bubble.
 *
 * Interaction model:
 * - Single tap on the floating mic bubble: immediately starts listening & executes the command
 *   (e.g. "إفتح الكاميرا", "إفتح الواتس اب", "شغل الفلاش", "ارفع الصوت").
 * - Tap while listening: cancels listening cleanly.
 * - Long-press (or keyboard button on the status pill): opens the quick text command panel.
 * - Drag: repositions bubble anywhere and remembers position in DataStore.
 *
 * Uses lightweight native Android Views (no Compose runtime in background service) for low RAM
 * and smooth 60fps RMS voice halo animation on mid-range Android 12+ devices.
 */
class FloatingAssistantService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var windowManager: WindowManager? = null

    private var bubbleRoot: FrameLayout? = null
    private var bubblePulseRing: View? = null
    private var bubbleCore: FrameLayout? = null
    private var bubbleBg: GradientDrawable? = null
    private var pulseBg: GradientDrawable? = null
    private var bubbleParams: WindowManager.LayoutParams? = null

    private var pillView: LinearLayout? = null
    private var pillDot: View? = null
    private var pillText: TextView? = null
    private var pillSubText: TextView? = null
    private var pillActionsRow: LinearLayout? = null
    private var pillConfirmRow: LinearLayout? = null
    private var pillParams: WindowManager.LayoutParams? = null

    private var panelView: View? = null
    private var panelStatusText: TextView? = null
    private var panelLastCmdText: TextView? = null
    private var panelInput: EditText? = null

    private var voiceRecognizer: VoiceCommandRecognizer? = null
    private var didTryActivityFallback: Boolean = false
    private var pendingConfirmIntent: CommandIntent? = null
    private var pendingConfirmRawText: String? = null

    private var currentPrefs = UserPrefs()
    private var isBubbleVisible = true
    private var isPanelExpanded = false
    private var timeoutJob: Job? = null
    private var speechDetected = false
    private var lastSpeechAtMs = 0L
    private var listenStartedAtMs = 0L
    private var autoStopRequested = false
    private var commandDispatchedForSession = false
    private var partialDispatchJob: Job? = null
    private var latestPartialText: String = ""
    private var statusResetJob: Job? = null
    private var pulseAnimJob: Job? = null
    private var visualState: AssistantVisualState = AssistantVisualState.READY
    private var lastStatusMessage: String = ""

    private val longPressRunnable = Runnable {
        if (!isPanelExpanded) {
            hapticPulse(45L)
            stopListeningInternal(resetUi = false)
            expandPanel()
        }
    }

    override fun onCreate() {
        super.onCreate()
        isRunning = true
        _runningFlow.value = true
        windowManager = getSystemService(WindowManager::class.java)
        createNotificationChannel()
        startInForeground(includeMicrophone = false)

        VoiceCommandActivity.callback = object : VoiceCommandActivity.Callback {
            override fun onVoiceReady() {
                setVisualState(
                    AssistantVisualState.LISTENING,
                    if (isArabic()) "تحدث الآن..." else "Listening...",
                    subText = if (isArabic()) "مثال: إفتح الكاميرا • إفتح الواتس اب" else "Try: Open camera • Open WhatsApp",
                    showPill = true,
                    showListeningActions = true,
                )
                startIdlePulse()
            }

            override fun onVoiceRms(level: Float) {
                animatePulseRing(level)
            }

            override fun onVoicePartial(text: String) {
                setVisualState(
                    AssistantVisualState.LISTENING,
                    text,
                    subText = if (isArabic()) "تم التعرف على الكلام..." else "Recognizing command...",
                    showPill = true,
                    showListeningActions = true,
                )
                scheduleFastAppCommand(text)
            }

            override fun onVoiceCandidates(candidates: List<String>) {
                if (!commandDispatchedForSession) handleRecognizedCandidates(candidates)
            }

            override fun onVoiceError(message: String) {
                stopIdlePulse()
                setVisualState(
                    AssistantVisualState.ERROR,
                    message,
                    showPill = true,
                )
            }
        }

        val container = (application as VoiceEasyApp).container
        serviceScope.launch {
            container.preferencesRepository.preferences.collectLatest { prefs ->
                currentPrefs = prefs
                applyBubbleAppearance()
                updateNotification()
            }
        }

        if (Settings.canDrawOverlays(this)) {
            showBubble()
        } else {
            isBubbleVisible = false
            _bubbleVisibleFlow.value = false
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (Settings.canDrawOverlays(this)) {
                    showBubble()
                }
            }

            ACTION_TOGGLE_BUBBLE -> {
                if (isBubbleVisible) hideBubble() else showBubble()
            }

            ACTION_HIDE_BUBBLE -> hideBubble()

            ACTION_LISTEN -> {
                if (Settings.canDrawOverlays(this) && !isBubbleVisible) {
                    showBubble()
                }
                startVoiceCommandListening()
            }

            ACTION_STOP_LISTEN -> {
                stopListeningInternal(resetUi = true)
            }

            ACTION_STOP_SERVICE -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        updateNotification()
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        mainHandler.removeCallbacks(longPressRunnable)
        timeoutJob?.cancel()
        statusResetJob?.cancel()
        pulseAnimJob?.cancel()
        VoiceCommandActivity.callback = null
        VoiceCommandActivity.activeInstance?.cancelFromService()
        voiceRecognizer?.destroy()
        voiceRecognizer = null
        removePanel()
        removeStatusPill()
        removeBubble()
        serviceScope.cancel()
        isRunning = false
        _runningFlow.value = false
        _bubbleVisibleFlow.value = false
        super.onDestroy()
    }

    private fun isArabic(): Boolean = currentPrefs.appLanguage == AppLanguage.ARABIC

    private fun hasMicPermission(): Boolean =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun startInForeground(includeMicrophone: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (includeMicrophone && hasMicPermission()) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            try {
                startForeground(NOTIFICATION_ID, notification, type)
            } catch (_: Exception) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startVoiceCommandListening() {
        removePanel()
        pendingConfirmIntent = null
        pendingConfirmRawText = null
        didTryActivityFallback = false
        hapticPulse(28L)

        // If mic permission is missing, launch transparent permission trampoline right away
        if (!hasMicPermission()) {
            setVisualState(
                AssistantVisualState.LISTENING,
                if (isArabic()) "يرجى السماح باستخدام الميكروفون..." else "Allow microphone access...",
                showPill = true,
            )
            VoiceCommandActivity.launch(this, currentPrefs.appLanguage)
            return
        }

        // Safely promote foreground type to include MICROPHONE on API 34+ when permitted
        startInForeground(includeMicrophone = true)

        setVisualState(
            AssistantVisualState.LISTENING,
            if (isArabic()) "أسمعك الآن..." else "Listening...",
            subText = if (isArabic()) "مثال: إفتح الكاميرا • إفتح الواتس اب" else "Try: Open camera • Open WhatsApp",
            showPill = true,
            showListeningActions = true,
        )
        speechDetected = false
        lastSpeechAtMs = 0L
        listenStartedAtMs = SystemClock.elapsedRealtime()
        autoStopRequested = false
        commandDispatchedForSession = false
        latestPartialText = ""
        partialDispatchJob?.cancel()
        startIdlePulse()
        scheduleListenTimeout()

        val recognizer = voiceRecognizer ?: VoiceCommandRecognizer(
            context = this,
            listener = object : VoiceCommandRecognizer.Listener {
                override fun onReadyForSpeech() {
                    setVisualState(
                        AssistantVisualState.LISTENING,
                        if (isArabic()) "تحدث الآن..." else "Speak now...",
                        subText = if (isArabic()) "مثال: إفتح الكاميرا • إفتح الواتس اب" else "Try: Open camera • Open WhatsApp",
                        showPill = true,
                        showListeningActions = true,
                    )
                }

                override fun onRmsLevel(normalized: Float) {
                    animatePulseRing(normalized)
                    // The recorder's visual RMS has a silence floor of 0.08.
                    if (normalized >= 0.16f) {
                        speechDetected = true
                        lastSpeechAtMs = SystemClock.elapsedRealtime()
                    }
                }

                override fun onPartialResult(text: String) {
                    setVisualState(
                        AssistantVisualState.LISTENING,
                        text,
                        subText = if (isArabic()) "تم التعرف على الكلام..." else "Recognizing command...",
                        showPill = true,
                        showListeningActions = true,
                    )
                    scheduleFastAppCommand(text)
                }

                override fun onResults(candidates: List<String>) {
                    if (commandDispatchedForSession) return
                    timeoutJob?.cancel()
                    partialDispatchJob?.cancel()
                    stopIdlePulse()
                    handleRecognizedCandidates(candidates)
                }

                override fun onError(errorCode: Int, messageAr: String, messageEn: String) {
                    if (commandDispatchedForSession) return
                    timeoutJob?.cancel()
                    partialDispatchJob?.cancel()
                    stopIdlePulse()

                    // Seamless single fallback to foreground translucent VoiceCommandActivity
                    // when Android 12–16 blocks background SpeechRecognizer access from a Service
                    val shouldFallbackToActivity = !didTryActivityFallback && (
                        errorCode == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ||
                            errorCode == SpeechRecognizer.ERROR_CLIENT ||
                            errorCode == SpeechRecognizer.ERROR_AUDIO
                        )
                    if (shouldFallbackToActivity) {
                        didTryActivityFallback = true
                        VoiceCommandActivity.launch(this@FloatingAssistantService, currentPrefs.appLanguage)
                        return
                    }

                    setVisualState(
                        AssistantVisualState.ERROR,
                        if (isArabic()) messageAr else messageEn,
                        showPill = true,
                    )
                }
            },
        ).also { voiceRecognizer = it }

        recognizer.startListening(currentPrefs.appLanguage)
    }

    /**
     * Dispatch app open/close commands as soon as a stable partial transcript contains a
     * complete actionable phrase. This avoids waiting for the recognizer's long end-of-speech
     * timeout while still ignoring incomplete fragments such as "افتح".
     */
    private fun scheduleFastAppCommand(text: String) {
        if (commandDispatchedForSession || text.isBlank()) return
        latestPartialText = text
        partialDispatchJob?.cancel()
        partialDispatchJob = serviceScope.launch {
            delay(220L)
            if (commandDispatchedForSession || latestPartialText != text) return@launch
            val parsed = findCustomAppCommand(text) ?: CommandParser.parse(text)
            if (parsed !is CommandIntent.OpenApp && parsed !is CommandIntent.CloseApp) return@launch

            commandDispatchedForSession = true
            timeoutJob?.cancel()
            stopIdlePulse()
            voiceRecognizer?.cancel()
            VoiceCommandActivity.activeInstance?.cancelFromService()
            handleRecognizedCandidates(listOf(text))
        }
    }

    private fun stopListeningInternal(resetUi: Boolean) {
        partialDispatchJob?.cancel()
        timeoutJob?.cancel()
        stopIdlePulse()
        voiceRecognizer?.cancel()
        VoiceCommandActivity.activeInstance?.cancelFromService()
        if (resetUi) {
            setVisualState(
                AssistantVisualState.READY,
                if (isArabic()) "جاهز" else "Ready",
                showPill = false,
            )
        }
    }

    private fun handleRecognizedCandidates(candidates: List<String>) {
        val (bestText, parsedFromParser) = CommandParser.parseBest(candidates)
        val parsed = findCustomAppCommand(bestText) ?: parsedFromParser
        if (bestText.isBlank()) {
            setVisualState(
                AssistantVisualState.ERROR,
                if (isArabic()) "لم أسمع شيئاً، اضغط وتحدث." else "Nothing heard. Tap and speak.",
                showPill = true,
            )
            return
        }

        setVisualState(
            AssistantVisualState.PROCESSING,
            bestText,
            subText = if (isArabic()) "جارٍ فهم الأمر..." else "Understanding...",
            showPill = true,
        )
        executeParsedCommand(rawText = bestText, parsed = parsed, confirmed = false)
    }

    private fun executeTextCommand(text: String) {
        val parsed = findCustomAppCommand(text) ?: CommandParser.parse(text)
        executeParsedCommand(rawText = text, parsed = parsed, confirmed = false)
    }

    /** Exact, user-defined phrases take precedence over built-in command parsing. */
    private fun findCustomAppCommand(rawText: String): CommandIntent? {
        val phrase = CommandParser.normalize(rawText)
        if (phrase.isBlank()) return null
        val prefs = getSharedPreferences("custom_app_voice_commands", Context.MODE_PRIVATE)
        for ((key, value) in prefs.all) {
            val savedPhrase = value as? String ?: continue
            if (CommandParser.normalize(savedPhrase) != phrase) continue
            val split = key.split(":", limit = 2)
            if (split.size != 2) continue
            val packageName = split[1]
            val appName = runCatching {
                val app = packageManager.getApplicationInfo(packageName, 0)
                packageManager.getApplicationLabel(app).toString()
            }.getOrNull() ?: continue
            return when (split[0]) {
                "open" -> CommandIntent.OpenApp(appName)
                "close" -> CommandIntent.CloseApp(appName)
                else -> null
            }
        }
        return null
    }

    private fun executeParsedCommand(
        rawText: String,
        parsed: CommandIntent,
        confirmed: Boolean,
    ) {
        val container = (application as VoiceEasyApp).container
        val ar = isArabic()

        if (parsed.requiresConfirmation && !confirmed) {
            pendingConfirmIntent = parsed
            pendingConfirmRawText = rawText
            val msg = if (ar) "تأكيد تنفيذ: $rawText؟" else "Confirm action: $rawText?"
            setVisualState(
                AssistantVisualState.UNDERSTOOD,
                msg,
                subText = if (ar) "أمر حساس" else "Sensitive command",
                showPill = true,
                showConfirmActions = true,
            )
            serviceScope.launch {
                container.commandLogRepository.log(
                    rawUtterance = rawText,
                    understoodAction = if (ar) "بانتظار التأكيد" else "Needs confirmation",
                    category = parsed.category.name,
                    status = CommandExecutionStatus.NEEDS_CONFIRMATION.name,
                    resultMessage = msg,
                )
            }
            return
        }

        pendingConfirmIntent = null
        pendingConfirmRawText = null
        setVisualState(
            AssistantVisualState.EXECUTING,
            rawText,
            subText = if (ar) "جارٍ التنفيذ..." else "Executing...",
            showPill = true,
        )

        val result = container.commandExecutor.execute(
            intent = parsed,
            language = currentPrefs.appLanguage,
            callbacks = object : AssistantActionCallbacks {
                override fun onStartDictation() {
                    container.assistantEvents.tryEmit(AssistantEvent.StartListening)
                    openMainApp()
                }

                override fun onStopDictation() {
                    container.assistantEvents.tryEmit(AssistantEvent.StopListening)
                }

                override fun onSaveCurrentText() {
                    container.assistantEvents.tryEmit(AssistantEvent.SaveCurrentText)
                }

                override fun onCopyCurrentText(): Boolean {
                    container.assistantEvents.tryEmit(AssistantEvent.CopyCurrentText)
                    return true
                }

                override fun onAppendDictatedText(text: String) {
                    container.assistantEvents.tryEmit(AssistantEvent.AppendText(text))
                }

                override fun onHideOverlay() {
                    hideBubble()
                }
            },
        )

        val state = if (result.status == CommandExecutionStatus.EXECUTED) {
            AssistantVisualState.SUCCESS
        } else {
            AssistantVisualState.ERROR
        }

        if (state == AssistantVisualState.SUCCESS) {
            hapticPulse(22L)
        }

        setVisualState(
            state = state,
            message = result.message,
            subText = if (state == AssistantVisualState.SUCCESS) "«$rawText»" else result.understoodLabel,
            showPill = true,
        )
        panelLastCmdText?.text = "${result.understoodLabel}: ${result.message}"

        if (currentPrefs.voiceFeedbackTts && result.shouldSpeak) {
            container.speakOffline(result.message, currentPrefs.appLanguage)
        }

        serviceScope.launch {
            container.commandLogRepository.log(
                rawUtterance = rawText,
                understoodAction = result.understoodLabel,
                category = result.intent.category.name,
                status = result.status.name,
                resultMessage = result.message,
            )
        }
    }

    private fun openMainApp() {
        removePanel()
        startActivity(
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
        )
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "ALAWNI VOICE Assistant",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent status & quick controls for ALAWNI VOICE floating assistant"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(): Notification {
        val ar = isArabic()
        val stateLabel = when (visualState) {
            AssistantVisualState.READY -> if (ar) "اضغط على الدائرة العائمة للتحدث" else "Tap floating bubble to speak"
            AssistantVisualState.LISTENING -> if (ar) "الحالة: يستمع الآن..." else "Status: Listening..."
            AssistantVisualState.PROCESSING -> if (ar) "الحالة: يفهم الأمر..." else "Status: Understanding..."
            AssistantVisualState.UNDERSTOOD -> if (ar) "الحالة: تم فهم الأمر" else "Status: Command understood"
            AssistantVisualState.EXECUTING -> if (ar) "الحالة: ينفذ الأمر..." else "Status: Executing..."
            AssistantVisualState.SUCCESS -> if (ar) "الحالة: تم التنفيذ" else "Status: Done"
            AssistantVisualState.ERROR -> if (ar) "الحالة: تعذر التنفيذ" else "Status: Error"
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val listenPi = actionPendingIntent(ACTION_LISTEN, 1)
        val stopListenPi = actionPendingIntent(ACTION_STOP_LISTEN, 2)
        val togglePi = actionPendingIntent(ACTION_TOGGLE_BUBBLE, 3)

        val toggleLabel = if (isBubbleVisible) {
            if (ar) "إخفاء" else "Hide"
        } else {
            if (ar) "إظهار" else "Show"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("ALAWNI VOICE")
            .setContentText(if (lastStatusMessage.isNotBlank()) lastStatusMessage else stateLabel)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (ar) "استماع" else "Listen", listenPi)
            .addAction(0, if (ar) "إيقاف" else "Stop", stopListenPi)
            .addAction(0, toggleLabel, togglePi)
            .build()
    }

    private fun actionPendingIntent(action: String, code: Int): PendingIntent {
        val intent = Intent(this, FloatingAssistantService::class.java).apply {
            this.action = action
        }
        return PendingIntent.getService(
            this,
            code,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, buildNotification())
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun showBubble() {
        if (!Settings.canDrawOverlays(this)) return
        if (bubbleRoot != null) {
            bubbleRoot?.visibility = View.VISIBLE
            isBubbleVisible = true
            _bubbleVisibleFlow.value = true
            updateNotification()
            return
        }

        val coreSizePx = dp(currentPrefs.overlaySizeDp)
        val haloPadPx = dp(12)
        val outerSizePx = coreSizePx + haloPadPx * 2

        val pBg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_PRIMARY_PULSE)
        }
        pulseBg = pBg

        val pulseRing = View(this).apply {
            background = pBg
            alpha = 0f
            scaleX = 0.85f
            scaleY = 0.85f
        }
        bubblePulseRing = pulseRing

        val bg = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(COLOR_PRIMARY)
            setStroke(dp(2), Color.WHITE)
        }
        bubbleBg = bg

        val icon = ImageView(this).apply {
            setImageResource(android.R.drawable.ic_btn_speak_now)
            setColorFilter(Color.WHITE)
            val pad = dp(13)
            setPadding(pad, pad, pad, pad)
        }

        val core = FrameLayout(this).apply {
            background = bg
            elevation = dp(8).toFloat()
            addView(
                icon,
                FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ),
            )
            contentDescription = "ALAWNI VOICE"
        }
        bubbleCore = core

        val root = FrameLayout(this).apply {
            alpha = currentPrefs.overlayOpacity
            clipChildren = false
            clipToPadding = false
            addView(
                pulseRing,
                FrameLayout.LayoutParams(coreSizePx, coreSizePx, Gravity.CENTER),
            )
            addView(
                core,
                FrameLayout.LayoutParams(coreSizePx, coreSizePx, Gravity.CENTER),
            )
        }

        val overlayType = overlayWindowType()
        val params = WindowManager.LayoutParams(
            outerSizePx,
            outerSizePx,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = currentPrefs.overlayLastX
            y = currentPrefs.overlayLastY
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false
        var longPressed = false

        val localLongPress = Runnable {
            if (!moved) {
                longPressed = true
                longPressRunnable.run()
            }
        }

        root.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    longPressed = false
                    mainHandler.removeCallbacks(localLongPress)
                    mainHandler.postDelayed(localLongPress, 480L)
                    core.animate().scaleX(0.92f).scaleY(0.92f).setDuration(90L).start()
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) {
                        moved = true
                        mainHandler.removeCallbacks(localLongPress)
                    }
                    params.x = initialX + dx
                    params.y = (initialY + dy).coerceAtLeast(0)
                    try {
                        windowManager?.updateViewLayout(root, params)
                        repositionStatusPill()
                    } catch (_: Exception) {
                    }
                    true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    mainHandler.removeCallbacks(localLongPress)
                    core.animate().scaleX(1f).scaleY(1f).setDuration(120L).start()
                    if (event.actionMasked == MotionEvent.ACTION_UP && !longPressed) {
                        if (!moved) {
                            if (visualState == AssistantVisualState.LISTENING) {
                                hapticPulse(20L)
                                stopListeningInternal(resetUi = true)
                            } else {
                                startVoiceCommandListening()
                            }
                        } else {
                            val container = (application as VoiceEasyApp).container
                            serviceScope.launch {
                                container.preferencesRepository.setOverlayPosition(params.x, params.y)
                            }
                        }
                    }
                    true
                }

                else -> false
            }
        }

        bubbleParams = params
        bubbleRoot = root
        try {
            windowManager?.addView(root, params)
            isBubbleVisible = true
            _bubbleVisibleFlow.value = true
            updateNotification()
        } catch (_: Exception) {
            bubbleRoot = null
            isBubbleVisible = false
            _bubbleVisibleFlow.value = false
        }
    }

    private fun hideBubble() {
        stopListeningInternal(resetUi = false)
        removePanel()
        removeStatusPill()
        bubbleRoot?.visibility = View.GONE
        isBubbleVisible = false
        _bubbleVisibleFlow.value = false
        updateNotification()
    }

    private fun removeBubble() {
        bubbleRoot?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
        bubbleRoot = null
        bubbleCore = null
        bubblePulseRing = null
    }

    private fun applyBubbleAppearance() {
        val root = bubbleRoot ?: return
        val core = bubbleCore ?: return
        val pulse = bubblePulseRing ?: return
        val params = bubbleParams ?: return
        val coreSizePx = dp(currentPrefs.overlaySizeDp)
        val outerSizePx = coreSizePx + dp(24)

        params.width = outerSizePx
        params.height = outerSizePx
        core.layoutParams = FrameLayout.LayoutParams(coreSizePx, coreSizePx, Gravity.CENTER)
        pulse.layoutParams = FrameLayout.LayoutParams(coreSizePx, coreSizePx, Gravity.CENTER)
        root.alpha = currentPrefs.overlayOpacity
        try {
            windowManager?.updateViewLayout(root, params)
        } catch (_: Exception) {
        }
    }

    private fun startIdlePulse() {
        pulseAnimJob?.cancel()
        bubblePulseRing?.visibility = View.VISIBLE
        pulseAnimJob = serviceScope.launch {
            while (visualState == AssistantVisualState.LISTENING) {
                bubblePulseRing?.animate()
                    ?.alpha(0.45f)
                    ?.scaleX(1.32f)
                    ?.scaleY(1.32f)
                    ?.setDuration(600L)
                    ?.start()
                delay(620L)
                bubblePulseRing?.animate()
                    ?.alpha(0.18f)
                    ?.scaleX(1.04f)
                    ?.scaleY(1.04f)
                    ?.setDuration(550L)
                    ?.start()
                delay(570L)
            }
        }
    }

    private fun animatePulseRing(normalizedRms: Float) {
        if (visualState != AssistantVisualState.LISTENING) return
        val ring = bubblePulseRing ?: return
        val targetScale = 1.02f + normalizedRms * 0.48f
        val targetAlpha = 0.25f + normalizedRms * 0.50f
        ring.scaleX = targetScale
        ring.scaleY = targetScale
        ring.alpha = targetAlpha
    }

    private fun stopIdlePulse() {
        pulseAnimJob?.cancel()
        pulseAnimJob = null
        bubblePulseRing?.animate()
            ?.alpha(0f)
            ?.scaleX(0.85f)
            ?.scaleY(0.85f)
            ?.setDuration(180L)
            ?.start()
    }

    private fun showOrUpdateStatusPill(
        state: AssistantVisualState,
        primary: String,
        subText: String? = null,
        showListeningActions: Boolean = false,
        showConfirmActions: Boolean = false,
    ) {
        if (!Settings.canDrawOverlays(this)) return
        val ar = isArabic()
        val accentColor = colorForState(state)

        if (pillView == null) {
            val cardBg = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#FAFFFFFF"))
                setStroke(dp(1), Color.parseColor("#CBD5E1"))
            }

            val root = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = cardBg
                val padH = dp(14)
                val padV = dp(10)
                setPadding(padH, padV, padH, padV)
                elevation = dp(10).toFloat()
                layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            }

            val topRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val dot = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(accentColor)
                }
                layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply {
                    marginEnd = dp(8)
                }
            }
            pillDot = dot

            val textCol = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val mainTv = TextView(this).apply {
                setTextColor(Color.parseColor("#0F172A"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
                typeface = Typeface.DEFAULT_BOLD
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
            }
            pillText = mainTv

            val subTv = TextView(this).apply {
                setTextColor(Color.parseColor("#64748B"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            pillSubText = subTv

            textCol.addView(mainTv)
            textCol.addView(subTv)

            val actionsRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }

            val keyboardBtn = TextView(this).apply {
                text = "⌨"
                setTextColor(Color.parseColor("#334155"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                contentDescription = if (ar) "كتابة أمر" else "Type command"
                setOnClickListener {
                    stopListeningInternal(resetUi = false)
                    removeStatusPill()
                    expandPanel()
                }
            }
            val cancelBtn = TextView(this).apply {
                text = "✕"
                setTextColor(Color.parseColor("#DC2626"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(dp(8), dp(4), dp(6), dp(4))
                contentDescription = if (ar) "إلغاء" else "Cancel"
                setOnClickListener {
                    stopListeningInternal(resetUi = true)
                }
            }
            actionsRow.addView(keyboardBtn)
            actionsRow.addView(cancelBtn)
            pillActionsRow = actionsRow

            topRow.addView(dot)
            topRow.addView(textCol)
            topRow.addView(actionsRow)

            val confirmRow = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, dp(8), 0, 0)
                visibility = View.GONE
            }
            val confirmBtn = Button(this).apply {
                text = if (ar) "تأكيد" else "Confirm"
                setOnClickListener {
                    val intent = pendingConfirmIntent
                    val raw = pendingConfirmRawText
                    if (intent != null && raw != null) {
                        executeParsedCommand(raw, intent, confirmed = true)
                    }
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            val dismissBtn = Button(this).apply {
                text = if (ar) "إلغاء" else "Cancel"
                setOnClickListener {
                    pendingConfirmIntent = null
                    pendingConfirmRawText = null
                    setVisualState(AssistantVisualState.READY, if (ar) "تم الإلغاء" else "Cancelled", showPill = false)
                }
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            confirmRow.addView(confirmBtn)
            confirmRow.addView(dismissBtn)
            pillConfirmRow = confirmRow

            root.addView(topRow)
            root.addView(confirmRow)

            val maxWidthPx = (resources.displayMetrics.widthPixels * 0.88f).toInt().coerceAtMost(dp(330))
            val params = WindowManager.LayoutParams(
                maxWidthPx,
                WindowManager.LayoutParams.WRAP_CONTENT,
                overlayWindowType(),
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = computePillY()
            }

            pillParams = params
            pillView = root
            try {
                windowManager?.addView(root, params)
            } catch (_: Exception) {
                pillView = null
                return
            }
        }

        (pillDot?.background as? GradientDrawable)?.setColor(accentColor)
        pillText?.text = primary
        if (subText.isNullOrBlank()) {
            pillSubText?.visibility = View.GONE
        } else {
            pillSubText?.text = subText
            pillSubText?.visibility = View.VISIBLE
        }
        pillActionsRow?.visibility = if (showListeningActions) View.VISIBLE else View.GONE
        pillConfirmRow?.visibility = if (showConfirmActions) View.VISIBLE else View.GONE
        repositionStatusPill()
    }

    private fun computePillY(): Int {
        val screenH = resources.displayMetrics.heightPixels
        val bParams = bubbleParams
        if (bParams == null) return dp(72)
        val bubbleCenterY = bParams.y + bParams.height / 2
        return if (bubbleCenterY > screenH / 2) {
            (bParams.y - dp(86)).coerceAtLeast(dp(44))
        } else {
            (bParams.y + bParams.height + dp(10)).coerceAtMost(screenH - dp(140))
        }
    }

    private fun repositionStatusPill() {
        val v = pillView ?: return
        val p = pillParams ?: return
        p.y = computePillY()
        try {
            windowManager?.updateViewLayout(v, p)
        } catch (_: Exception) {
        }
    }

    private fun removeStatusPill() {
        pillView?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
        pillView = null
        pillDot = null
        pillText = null
        pillSubText = null
        pillActionsRow = null
        pillConfirmRow = null
        pillParams = null
    }

    private fun expandPanel() {
        if (!Settings.canDrawOverlays(this)) return
        removePanel()

        val ar = isArabic()
        val panelBg = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(20).toFloat()
            setColor(Color.WHITE)
            setStroke(dp(1), Color.parseColor("#CBD5E1"))
        }

        val containerView = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = panelBg
            val pad = dp(14)
            setPadding(pad, pad, pad, pad)
            elevation = dp(12).toFloat()
            layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
        }

        val headerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = "ALAWNI VOICE"
            setTextColor(COLOR_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(this).apply {
            text = "✕"
            setTextColor(Color.parseColor("#475569"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { removePanel() }
        }
        headerRow.addView(title)
        headerRow.addView(closeBtn)

        val statusTv = TextView(this).apply {
            text = if (lastStatusMessage.isNotBlank()) lastStatusMessage else if (ar) "اضغط استماع أو اكتب أمراً" else "Tap Listen or type a command"
            setTextColor(Color.parseColor("#334155"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(4), 0, dp(8))
        }
        panelStatusText = statusTv

        val inputEt = EditText(this).apply {
            hint = if (ar) "مثال: إفتح الكاميرا • إفتح الواتس اب" else "e.g. Open camera • Open WhatsApp"
            setTextColor(Color.parseColor("#0F172A"))
            setHintTextColor(Color.parseColor("#94A3B8"))
            inputType = InputType.TYPE_CLASS_TEXT
            setSingleLine(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#F1F5F9"))
            }
        }
        panelInput = inputEt

        val btnRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(8), 0, dp(4))
        }

        val runBtn = Button(this).apply {
            text = if (ar) "تنفيذ" else "Run"
            setOnClickListener {
                val cmd = inputEt.text.toString().trim()
                if (cmd.isNotEmpty()) {
                    executeTextCommand(cmd)
                    inputEt.setText("")
                }
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val listenBtn = Button(this).apply {
            text = if (ar) "استماع" else "Listen"
            setOnClickListener {
                removePanel()
                startVoiceCommandListening()
            }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        btnRow.addView(runBtn)
        btnRow.addView(listenBtn)

        val utilRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
        }
        val openAppBtn = Button(this).apply {
            text = if (ar) "فتح التطبيق" else "Open App"
            setOnClickListener { openMainApp() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val hideBtn = Button(this).apply {
            text = if (ar) "إخفاء الدائرة" else "Hide Bubble"
            setOnClickListener { hideBubble() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val installedAppsBtn = Button(this).apply {
            text = if (ar) "قائمة التطبيقات" else "Apps"
            setOnClickListener { showInstalledApps() }
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.15f)
        }
        utilRow.addView(openAppBtn)
        utilRow.addView(installedAppsBtn)
        utilRow.addView(hideBtn)

        val lastTv = TextView(this).apply {
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(4), 0, 0)
        }
        panelLastCmdText = lastTv

        containerView.addView(headerRow)
        containerView.addView(statusTv)
        containerView.addView(inputEt)
        containerView.addView(btnRow)
        containerView.addView(utilRow)
        containerView.addView(lastTv)

        val widthPx = (resources.displayMetrics.widthPixels * 0.86f).toInt().coerceAtMost(dp(340))
        val params = WindowManager.LayoutParams(
            widthPx,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.CENTER
        }

        panelView = containerView
        try {
            windowManager?.addView(containerView, params)
            isPanelExpanded = true
        } catch (_: Exception) {
            panelView = null
            isPanelExpanded = false
        }
    }

    /**
     * Shows user-launchable apps visible under Android package-visibility rules.
     * The MAIN/LAUNCHER manifest query avoids the broad QUERY_ALL_PACKAGES permission.
     */
    @SuppressLint("QueryPermissionsNeeded")
    private fun showInstalledApps() {
        if (!Settings.canDrawOverlays(this)) return
        removePanel()
        val ar = isArabic()
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#CBD5E1"))
            }
            setPadding(dp(12), dp(12), dp(12), dp(12))
            elevation = dp(14).toFloat()
        }
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(this).apply {
            text = if (ar) "تطبيقات الهاتف" else "Phone apps"
            setTextColor(COLOR_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val back = Button(this).apply {
            text = if (ar) "رجوع" else "Back"
            setOnClickListener { expandPanel() }
        }
        header.addView(title)
        header.addView(back)
        val hint = TextView(this).apply {
            text = if (ar) "اختر التطبيق لتشغيله. زر «إغلاق» يفتح صفحة معلومات التطبيق؛ أكمل الإيقاف من Android." else "Choose an app to launch. Close opens Android app info; confirm Force stop there."
            setTextColor(Color.parseColor("#475569"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(3), 0, dp(8))
        }
        val search = EditText(this).apply {
            this.hint = if (ar) "ابحث عن تطبيق..." else "Search apps..."
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#F1F5F9"))
            }
        }
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply {
            isFillViewport = false
            addView(list)
        }
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val installedApps = packageManager.queryIntentActivities(launcherIntent, 0)
            .distinctBy { it.activityInfo.packageName }
            .sortedBy { it.loadLabel(packageManager).toString().lowercase(java.util.Locale.ROOT) }
        fun renderApps(query: String) {
            list.removeAllViews()
            val q = CommandParser.normalize(query)
            val matches = installedApps.filter { info ->
                val label = info.loadLabel(packageManager).toString()
                q.isBlank() || CommandParser.normalize(label).contains(q) ||
                    info.activityInfo.packageName.lowercase(java.util.Locale.ROOT).contains(q.replace(" ", ""))
            }
            if (matches.isEmpty()) {
                list.addView(TextView(this).apply {
                    text = if (ar) "لا توجد تطبيقات مطابقة." else "No matching apps."
                    setTextColor(Color.DKGRAY)
                    setPadding(dp(8), dp(18), dp(8), dp(18))
                })
                return
            }
            for (appInfo in matches) {
                val appName = appInfo.loadLabel(packageManager).toString()
                val packageName = appInfo.activityInfo.packageName
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(4), dp(5), dp(4), dp(5))
                }
                val icon = ImageView(this).apply {
                    setImageDrawable(appInfo.loadIcon(packageManager))
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                row.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))
                val name = TextView(this).apply {
                    text = "$appName\n$packageName"
                    setTextColor(Color.parseColor("#0F172A"))
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    maxLines = 2
                    ellipsize = TextUtils.TruncateAt.END
                    setPadding(dp(8), 0, dp(4), 0)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
                row.addView(name)
                val launchButton = Button(this).apply {
                    text = if (ar) "فتح" else "Open"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setOnClickListener {
                        val launch = packageManager.getLaunchIntentForPackage(packageName)
                        if (launch == null) {
                            setVisualState(AssistantVisualState.ERROR, if (ar) "لا يوجد مدخل تشغيل لهذا التطبيق." else "This app has no launch activity.", showPill = true)
                        } else {
                            runCatching {
                                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                startActivity(launch)
                                setVisualState(AssistantVisualState.SUCCESS, if (ar) "تم فتح $appName." else "Opened $appName.", showPill = true)
                            }.onFailure {
                                setVisualState(AssistantVisualState.ERROR, it.message ?: if (ar) "تعذر فتح التطبيق." else "Could not open app.", showPill = true)
                            }
                            removePanel()
                        }
                    }
                }
                val closeButton = Button(this).apply {
                    text = if (ar) "إغلاق" else "Close"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setOnClickListener {
                        // Android does not let ordinary apps force-stop another package.
                        // Hand off to the system App Info page for the user's confirmation.
                        runCatching {
                            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                            removePanel()
                        }.onFailure {
                            setVisualState(AssistantVisualState.ERROR, it.message ?: if (ar) "تعذر فتح معلومات التطبيق." else "Could not open app info.", showPill = true)
                        }
                    }
                }
                val commandsButton = Button(this).apply {
                    text = if (ar) "أوامر" else "Commands"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f)
                    setOnClickListener { showCustomAppCommandEditor(appName, packageName) }
                }
                row.addView(launchButton)
                row.addView(closeButton)
                row.addView(commandsButton)
                list.addView(row)
                list.addView(View(this).apply {
                    setBackgroundColor(Color.parseColor("#E2E8F0"))
                    layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1))
                })
            }
            title.text = if (ar) "تطبيقات الهاتف (${matches.size})" else "Phone apps (${matches.size})"
        }
        renderApps("")
        search.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = renderApps(s?.toString().orEmpty())
            override fun afterTextChanged(s: Editable?) = Unit
        })
        root.addView(header)
        root.addView(hint)
        root.addView(search)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        val widthPx = (resources.displayMetrics.widthPixels * 0.92f).toInt().coerceAtMost(dp(380))
        val heightPx = (resources.displayMetrics.heightPixels * 0.78f).toInt()
        val params = WindowManager.LayoutParams(widthPx, heightPx, overlayWindowType(), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.CENTER }
        panelView = root
        try {
            windowManager?.addView(root, params)
            isPanelExpanded = true
        } catch (_: Exception) {
            panelView = null
            isPanelExpanded = false
        }
    }
    /** Overlay editor for assigning independent voice phrases to launch and close an app. */
    private fun showCustomAppCommandEditor(appName: String, packageName: String) {
        if (!Settings.canDrawOverlays(this)) return
        removePanel()
        val ar = isArabic()
        val saved = getSharedPreferences("custom_app_voice_commands", Context.MODE_PRIVATE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (ar) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = GradientDrawable().apply {
                cornerRadius = dp(20).toFloat()
                setColor(Color.WHITE)
                setStroke(dp(1), Color.parseColor("#CBD5E1"))
            }
            setPadding(dp(16), dp(16), dp(16), dp(16))
            elevation = dp(16).toFloat()
        }
        val title = TextView(this).apply {
            text = if (ar) "أوامر صوتية مخصصة: $appName" else "Custom voice commands: $appName"
            setTextColor(COLOR_PRIMARY)
            typeface = Typeface.DEFAULT_BOLD
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        }
        val help = TextView(this).apply {
            text = if (ar) "اكتب العبارة التي ستقولها للمساعد لكل عملية. تُحفظ على الهاتف وتعمل دون إنترنت." else "Enter the exact phrase you will say for each action. Saved on this phone and works offline."
            setTextColor(Color.parseColor("#475569"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(0, dp(8), 0, dp(12))
        }
        val openLabel = TextView(this).apply {
            text = if (ar) "أمر تشغيل التطبيق" else "Launch command"
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        }
        val openInput = EditText(this).apply {
            hint = if (ar) "مثال: افتح محادثاتي" else "Example: start my messages"
            setSingleLine(true)
            setText(saved.getString("open:$packageName", "").orEmpty())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        val closeLabel = TextView(this).apply {
            text = if (ar) "أمر الإغلاق" else "Close command"
            setTextColor(Color.parseColor("#0F172A"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(10), 0, 0)
        }
        val closeInput = EditText(this).apply {
            hint = if (ar) "مثال: أوقف محادثاتي" else "Example: stop my messages"
            setSingleLine(true)
            setText(saved.getString("close:$packageName", "").orEmpty())
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        }
        val buttons = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        }
        val saveButton = Button(this).apply {
            text = if (ar) "حفظ الأوامر" else "Save commands"
            setOnClickListener {
                val openPhrase = openInput.text.toString().trim()
                val closePhrase = closeInput.text.toString().trim()
                if (openPhrase.isBlank() && closePhrase.isBlank()) {
                    setVisualState(AssistantVisualState.ERROR, if (ar) "اكتب أمراً واحداً على الأقل." else "Enter at least one command.", showPill = true)
                    return@setOnClickListener
                }
                val editor = saved.edit()
                if (openPhrase.isBlank()) editor.remove("open:$packageName") else editor.putString("open:$packageName", openPhrase)
                if (closePhrase.isBlank()) editor.remove("close:$packageName") else editor.putString("close:$packageName", closePhrase)
                editor.apply()
                setVisualState(AssistantVisualState.SUCCESS, if (ar) "تم حفظ أوامر $appName." else "Saved commands for $appName.", showPill = true)
                showInstalledApps()
            }
        }
        val cancelButton = Button(this).apply {
            text = if (ar) "إلغاء" else "Cancel"
            setOnClickListener { showInstalledApps() }
        }
        buttons.addView(saveButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        buttons.addView(cancelButton, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(title)
        root.addView(help)
        root.addView(openLabel)
        root.addView(openInput)
        root.addView(closeLabel)
        root.addView(closeInput)
        root.addView(buttons)
        val widthPx = (resources.displayMetrics.widthPixels * 0.90f).toInt().coerceAtMost(dp(380))
        val params = WindowManager.LayoutParams(widthPx, WindowManager.LayoutParams.WRAP_CONTENT, overlayWindowType(), WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL, PixelFormat.TRANSLUCENT).apply { gravity = Gravity.CENTER }
        panelView = root
        try {
            windowManager?.addView(root, params)
            isPanelExpanded = true
        } catch (_: Exception) {
            panelView = null
            isPanelExpanded = false
        }
    }

    private fun removePanel() {
        panelView?.let { v ->
            try {
                windowManager?.removeView(v)
            } catch (_: Exception) {
            }
        }
        panelView = null
        panelStatusText = null
        panelLastCmdText = null
        panelInput = null
        isPanelExpanded = false
    }

    private fun setVisualState(
        state: AssistantVisualState,
        message: String,
        subText: String? = null,
        showPill: Boolean = false,
        showListeningActions: Boolean = false,
        showConfirmActions: Boolean = false,
    ) {
        visualState = state
        lastStatusMessage = message
        val color = colorForState(state)
        bubbleBg?.setColor(color)
        pulseBg?.setColor(color)
        panelStatusText?.text = message

        if (showPill) {
            showOrUpdateStatusPill(
                state = state,
                primary = message,
                subText = subText,
                showListeningActions = showListeningActions,
                showConfirmActions = showConfirmActions,
            )
        } else {
            removeStatusPill()
        }
        updateNotification()

        statusResetJob?.cancel()
        if (state == AssistantVisualState.SUCCESS || state == AssistantVisualState.ERROR) {
            val hideDelay = if (state == AssistantVisualState.SUCCESS) 2400L else 3600L
            statusResetJob = serviceScope.launch {
                delay(hideDelay)
                if (visualState == state) {
                    visualState = AssistantVisualState.READY
                    lastStatusMessage = ""
                    bubbleBg?.setColor(COLOR_PRIMARY)
                    pulseBg?.setColor(COLOR_PRIMARY)
                    removeStatusPill()
                    updateNotification()
                }
            }
        }
    }

    private fun colorForState(state: AssistantVisualState): Int = when (state) {
        AssistantVisualState.READY -> COLOR_PRIMARY
        AssistantVisualState.LISTENING -> COLOR_LISTENING
        AssistantVisualState.PROCESSING, AssistantVisualState.EXECUTING -> COLOR_WORKING
        AssistantVisualState.UNDERSTOOD -> COLOR_INFO
        AssistantVisualState.SUCCESS -> COLOR_SUCCESS
        AssistantVisualState.ERROR -> COLOR_ERROR
    }

    /**
     * Finalize TinyASR after a pause; do not cancel and discard the recognized audio.
     * A grace period allows natural pauses between words.
     */
    private fun scheduleListenTimeout() {
        timeoutJob?.cancel()
        timeoutJob = serviceScope.launch {
            while (visualState == AssistantVisualState.LISTENING && !autoStopRequested) {
                delay(150L)
                val now = SystemClock.elapsedRealtime()
                val elapsed = now - listenStartedAtMs
                val silence = if (speechDetected) now - lastSpeechAtMs else Long.MAX_VALUE

                if (speechDetected && silence >= 1_350L) {
                    autoStopRequested = true
                    stopIdlePulse()
                    setVisualState(
                        AssistantVisualState.PROCESSING,
                        if (isArabic()) "تم التقاط الأمر، جارٍ إنهاء التعرف..." else "Speech captured, finalizing...",
                        showPill = true,
                    )
                    voiceRecognizer?.stopListening()
                    break
                }

                if (elapsed >= currentPrefs.listenTimeoutSeconds * 1000L) {
                    autoStopRequested = true
                    stopIdlePulse()
                    if (speechDetected) {
                        setVisualState(
                            AssistantVisualState.PROCESSING,
                            if (isArabic()) "جارٍ إنهاء الأمر..." else "Finalizing command...",
                            showPill = true,
                        )
                        voiceRecognizer?.stopListening()
                    } else {
                        stopListeningInternal(resetUi = false)
                        setVisualState(
                            AssistantVisualState.READY,
                            if (isArabic()) "لم أسمع صوتاً. اضغط وتحدث مجدداً." else "No speech detected. Tap and try again.",
                            showPill = false,
                        )
                    }
                    break
                }
            }
        }
    }

    private fun overlayWindowType(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
    } else {
        @Suppress("DEPRECATION")
        WindowManager.LayoutParams.TYPE_PHONE
    }

    private fun hapticPulse(durationMs: Long) {
        if (!currentPrefs.hapticFeedback) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(VibratorManager::class.java)
                vm?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE),
                )
            } else {
                @Suppress("DEPRECATION")
                val v = getSystemService(Vibrator::class.java)
                v?.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
            }
        } catch (_: Exception) {
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        resources.displayMetrics,
    ).toInt()

    sealed interface AssistantEvent {
        data object StartListening : AssistantEvent
        data object StopListening : AssistantEvent
        data object SaveCurrentText : AssistantEvent
        data object CopyCurrentText : AssistantEvent
        data class AppendText(val text: String) : AssistantEvent
    }

    companion object {
        private val COLOR_PRIMARY = Color.parseColor("#0F6F6D")
        private val COLOR_PRIMARY_PULSE = Color.parseColor("#550F6F6D")
        private val COLOR_LISTENING = Color.parseColor("#DC2626")
        private val COLOR_WORKING = Color.parseColor("#D97706")
        private val COLOR_INFO = Color.parseColor("#0284C7")
        private val COLOR_SUCCESS = Color.parseColor("#059669")
        private val COLOR_ERROR = Color.parseColor("#B91C1C")

        const val CHANNEL_ID = "alawni_voice_assistant"
        const val NOTIFICATION_ID = 4107
        const val ACTION_START = "com.voiceeasy.app.action.START_ASSISTANT"
        const val ACTION_STOP_SERVICE = "com.voiceeasy.app.action.STOP_ASSISTANT"
        const val ACTION_TOGGLE_BUBBLE = "com.voiceeasy.app.action.TOGGLE_BUBBLE"
        const val ACTION_HIDE_BUBBLE = "com.voiceeasy.app.action.HIDE_BUBBLE"
        const val ACTION_LISTEN = "com.voiceeasy.app.action.LISTEN"
        const val ACTION_STOP_LISTEN = "com.voiceeasy.app.action.STOP_LISTEN"

        @Volatile
        var isRunning: Boolean = false
            private set

        private val _runningFlow = MutableStateFlow(false)
        val runningFlow: StateFlow<Boolean> = _runningFlow.asStateFlow()

        private val _bubbleVisibleFlow = MutableStateFlow(false)
        val bubbleVisibleFlow: StateFlow<Boolean> = _bubbleVisibleFlow.asStateFlow()

        fun startService(context: Context, action: String = ACTION_START) {
            val intent = Intent(context, FloatingAssistantService::class.java).apply {
                this.action = action
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stopService(context: Context) {
            context.stopService(Intent(context, FloatingAssistantService::class.java))
        }
    }
}
