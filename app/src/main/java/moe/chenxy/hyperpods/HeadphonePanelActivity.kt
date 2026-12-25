package moe.chenxy.hyperpods

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowInsets
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import moe.chenxy.hyperpods.ui.AppTheme
import moe.chenxy.hyperpods.ui.components.*
import moe.chenxy.hyperpods.utils.*
import moe.chenxy.hyperpods.utils.data.*
import java.util.function.Consumer

class HeadphonePanelActivity : ComponentActivity() {
    private var blurListener: Consumer<Boolean>? = null
    private var enterAnimator: ValueAnimator? = null
    private var exitAnimator: ValueAnimator? = null
    private var closing = false
    private var enterStarted = false
    private var animatingWindow = false
    private var currentAlpha = 0f
    private var currentDim = 0f
    private var currentBackgroundBlur = 0
    private var currentBlurBehind = 0
    private var targetDim = 0.22f
    private var targetBackgroundBlur = 0
    private var targetBlurBehind = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setFinishOnTouchOutside(false)
        val metrics = windowManager.currentWindowMetrics
        val insets = metrics.windowInsets.getInsetsIgnoringVisibility(
            WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
        val density = resources.displayMetrics.density
        val size = HeadphonePanelLayout.size(
            metrics.bounds.width() - insets.left - insets.right,
            metrics.bounds.height() - insets.top - insets.bottom, density)
        window.setGravity(Gravity.CENTER)
        window.setLayout((size.widthDp * density).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
        window.decorView.clipToOutline = true
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND or
            WindowManager.LayoutParams.FLAG_DIM_BEHIND or
            WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH)
        window.clearFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL)
        val listener = Consumer<Boolean> { enabled -> applyGlass(enabled) }
        blurListener = listener
        windowManager.addCrossWindowBlurEnabledListener(mainExecutor, listener)
        applyGlass(windowManager.isCrossWindowBlurEnabled)
        setContent { AppTheme(colorMode = 2) { Panel(this, size.maxHeightDp) } }
        window.decorView.post { playEnter() }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                requestClose()
            }
        })
    }

    private fun applyGlass(enabled: Boolean) {
        if (closing) return
        val density = resources.displayMetrics.density
        window.setBackgroundDrawable(GradientDrawable().apply {
            cornerRadius = 40 * density
            setColor(if (enabled) Color.argb(105, 112, 112, 112) else Color.rgb(66, 66, 66))
            setStroke(density.toInt().coerceAtLeast(1), Color.argb(66, 255, 255, 255))
        })
        targetBackgroundBlur = if (enabled) (72 * density).toInt() else 0
        targetBlurBehind = if (enabled) (24 * density).toInt() else 0
        targetDim = if (enabled) .22f else .48f
        if (!enterStarted) {
            setWindowParams(0f, 0f, 0, 0)
        } else if (!animatingWindow) {
            setWindowParams(1f, targetDim, targetBackgroundBlur, targetBlurBehind)
        }
        Log.i("PODS-Panel", if (enabled) "Native window blur enabled" else
            "Cross-window blur unavailable; using readable opaque panel")
    }

    private fun setWindowParams(alpha: Float, dim: Float, backgroundBlur: Int, behindBlur: Int) {
        val nextAlpha = alpha.coerceIn(0f, 1f)
        val nextDim = dim.coerceIn(0f, 1f)
        val nextBackgroundBlur = backgroundBlur.coerceAtLeast(0)
        val nextBehindBlur = behindBlur.coerceAtLeast(0)
        runCatching {
            window.setBackgroundBlurRadius(nextBackgroundBlur)
            val attrs = window.attributes
            attrs.alpha = nextAlpha
            attrs.dimAmount = nextDim
            attrs.blurBehindRadius = nextBehindBlur
            val decor = window.decorView
            if (decor.isAttachedToWindow) {
                windowManager.updateViewLayout(decor, attrs)
            } else {
                window.attributes = attrs
            }
            currentAlpha = nextAlpha
            currentDim = nextDim
            currentBackgroundBlur = nextBackgroundBlur
            currentBlurBehind = nextBehindBlur
        }.onFailure {
            Log.w("PODS-Panel", "Unable to update panel window appearance", it)
        }
    }

    private fun playEnter() {
        if (closing || enterStarted || isFinishing || isDestroyed) return
        enterStarted = true
        animatingWindow = true
        setWindowParams(0f, 0f, 0, 0)
        val decor = window.decorView
        decor.scaleX = 0.92f
        decor.scaleY = 0.92f
        decor.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(ENTER_DURATION_MS)
            .setInterpolator(DecelerateInterpolator(1.6f))
            .start()

        val enter = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ENTER_DURATION_MS
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { animation ->
                val t = animation.animatedValue as Float
                setWindowParams(t, targetDim * t, (targetBackgroundBlur * t).toInt(),
                    (targetBlurBehind * t).toInt())
            }
            var cancelled = false
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationCancel(animation: Animator) {
                    cancelled = true
                }

                override fun onAnimationEnd(animation: Animator) {
                    if (enterAnimator === animation) enterAnimator = null
                    animatingWindow = false
                    if (!cancelled && !isFinishing && !isDestroyed && !closing) {
                        setWindowParams(1f, targetDim, targetBackgroundBlur, targetBlurBehind)
                    }
                }
            })
        }
        enterAnimator = enter
        enter.start()
    }

    internal fun requestClose() {
        if (closing || isFinishing || isDestroyed) return
        closing = true
        enterAnimator?.cancel()
        enterAnimator = null
        exitAnimator?.cancel()
        val startAlpha = currentAlpha
        val startDim = currentDim
        val startBackgroundBlur = currentBackgroundBlur
        val startBlurBehind = currentBlurBehind
        animatingWindow = true
        window.decorView.animate()
            .scaleX(0.94f)
            .scaleY(0.94f)
            .setDuration(EXIT_DURATION_MS)
            .setInterpolator(DecelerateInterpolator(1.8f))
            .withEndAction { finishNow() }
            .start()

        val fade = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = EXIT_DURATION_MS
            interpolator = DecelerateInterpolator(1.8f)
            addUpdateListener { animation ->
                if (isFinishing || isDestroyed) return@addUpdateListener
                val t = animation.animatedValue as Float
                val remaining = 1f - t
                setWindowParams(startAlpha * remaining, startDim * remaining,
                    (startBackgroundBlur * remaining).toInt(),
                    (startBlurBehind * remaining).toInt())
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    if (exitAnimator === animation) exitAnimator = null
                    animatingWindow = false
                    if (!isFinishing && !isDestroyed) finishNow()
                }
            })
        }
        exitAnimator = fade
        fade.start()
    }

    internal fun openMain() {
        if (closing || isFinishing || isDestroyed) return
        requestClose()
        Handler(Looper.getMainLooper()).postDelayed({
            runCatching {
                applicationContext.startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
            }.onFailure {
                Log.w("PODS-Panel", "Unable to open main settings", it)
            }
        }, 240L)
    }

    private fun finishNow() {
        closing = true
        if (isFinishing || isDestroyed) return
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_OUTSIDE) {
            requestClose()
            return true
        }
        if (event.action == MotionEvent.ACTION_DOWN) {
            val decor = window.decorView
            if (event.x < 0 || event.y < 0 || event.x >= decor.width || event.y >= decor.height) {
                requestClose()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) finishNow()
    }

    override fun onDestroy() {
        enterAnimator?.cancel()
        enterAnimator = null
        exitAnimator?.cancel()
        exitAnimator = null
        animatingWindow = false
        blurListener?.let(windowManager::removeCrossWindowBlurEnabledListener)
        blurListener = null
        super.onDestroy()
    }

    private companion object {
        private const val ENTER_DURATION_MS = 220L
        private const val EXIT_DURATION_MS = 180L
    }
}

@Composable
private fun Panel(activity: HeadphonePanelActivity, maxHeightDp: Float) {
    var info by remember { mutableStateOf<AACPManager.Companion.AirPodsInformation?>(null) }
    var name by remember { mutableStateOf<String?>(null) }
    var battery by remember { mutableStateOf(BatteryParams()) }
    var retainedCaseBattery by remember { mutableStateOf<Int?>(null) }
    var diagnostics by remember { mutableStateOf<Bundle?>(null) }
    var values by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var hostPending by remember { mutableStateOf(false) }
    var modeState by remember { mutableStateOf(PanelModeState()) }
    var request by remember { mutableIntStateOf(0) }
    DisposableEffect(activity) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (!HyperPodsBroadcasts.isTrusted(context, this, HyperPodsBroadcasts.BLUETOOTH)) return
                when (intent.action) {
                    HyperPodsAction.ACTION_PODS_CONNECTED -> {
                        info = HyperPodsBroadcasts.readParcelable(
                            intent, "device_info", AACPManager.Companion.AirPodsInformation::class.java)
                        name = intent.getStringExtra("device_name")
                    }
                    HyperPodsAction.ACTION_PODS_DISCONNECTED -> activity.requestClose()
                    HyperPodsAction.ACTION_PODS_BATTERY_CHANGED -> {
                        HyperPodsBroadcasts.readParcelable(intent, "status", BatteryParams::class.java)?.let { battery = it }
                        retainedCaseBattery = CaseBatteryRetention.readExtra(intent)
                    }
                    HyperPodsAction.ACTION_PODS_DIAGNOSTICS -> {
                        diagnostics = intent.getBundleExtra("diagnostics")
                        modeState = modeState.report(diagnostics?.getInt("noise_mode_reported", 0) ?: 0)
                    }
                    HyperPodsAction.ACTION_PODS_SETTINGS_STATE -> {
                        val bundle = intent.getBundleExtra("settings") ?: return
                        values = bundle.keySet().filter { it in PodsSettings.identifiers }.associateWith { bundle.getInt(it) }
                        val waiting = intent.getStringArrayListExtra("pending").orEmpty() +
                            intent.getStringArrayListExtra("unconfirmed").orEmpty()
                        hostPending = PodsSettings.NOISE_MODE in waiting
                    }
                    HyperPodsAction.ACTION_PODS_SETTING_RESULT -> {
                        if (intent.getStringExtra("key") == PodsSettings.NOISE_MODE &&
                            !intent.getBooleanExtra("pending", false)) {
                            if (!intent.getBooleanExtra("success", false)) modeState = modeState.fail()
                        }
                    }
                }
            }
        }
        activity.registerReceiver(receiver, IntentFilter().apply {
            listOf(HyperPodsAction.ACTION_PODS_CONNECTED, HyperPodsAction.ACTION_PODS_DISCONNECTED,
                HyperPodsAction.ACTION_PODS_BATTERY_CHANGED,
                HyperPodsAction.ACTION_PODS_DIAGNOSTICS, HyperPodsAction.ACTION_PODS_SETTINGS_STATE,
                HyperPodsAction.ACTION_PODS_SETTING_RESULT).forEach(::addAction)
        }, Context.RECEIVER_EXPORTED)
        HyperPodsBroadcasts.send(activity, Intent(HyperPodsAction.ACTION_PODS_UI_INIT), HyperPodsBroadcasts.BLUETOOTH)
        onDispose { activity.unregisterReceiver(receiver) }
    }
    LaunchedEffect(request) {
        if (request > 0) {
            delay(6500)
            if (modeState.requested != null) modeState = modeState.fail()
        }
    }
    val model = info?.modelNumber?.let(AirPodsModels::getModelByModelNumber)
    HeadphonePanelContent(
        activity = activity,
        name = info?.name?.takeIf { it.isNotBlank() } ?: name,
        battery = battery,
        retainedCaseBattery = retainedCaseBattery,
        model = model,
        diagnostics = diagnostics,
        modeState = modeState,
        hostPending = hostPending,
        allowedModes = if (PodsSettings.supports(PodsSettings.NOISE_MODE, model))
            PodsSettings.allowedNoiseModes(model, values) else emptySet(),
        maxHeightDp = maxHeightDp,
        connected = info != null,
        onMode = { mode ->
            modeState = modeState.select(mode)
            request++
            HyperPodsBroadcasts.send(activity, Intent(HyperPodsAction.ACTION_ANC_SELECT)
                .putExtra("status", mode), HyperPodsBroadcasts.BLUETOOTH)
        },
        onMore = activity::openMain,
        onClose = activity::requestClose,
    )
}
