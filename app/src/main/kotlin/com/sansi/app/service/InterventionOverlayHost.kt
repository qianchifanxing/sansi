package com.sansi.app.service

import android.animation.ValueAnimator
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.ActionMode
import android.view.Gravity
import android.view.KeyEvent
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.sansi.app.data.ChallengeType
import com.sansi.app.data.DreamFitMode
import com.sansi.app.data.DreamOrientation
import com.sansi.app.data.DreamTone
import com.sansi.app.data.GuardSettings
import com.sansi.app.data.ThemeMode
import com.sansi.app.domain.GuardState
import com.sansi.app.ui.intervention.formatDuration
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt

/**
 * Pure native Android View overlay (zero Compose-in-Service crash risk),
 * styled strictly to the Zen Dual-Theme & Visual-Brake specification.
 */
class InterventionOverlayHost(
    private val context: Context,
    private val onGiveUp: () -> Unit,
    private val onContinueOpen: () -> Unit,
    private val onError: (String) -> Unit = {},
) {
    private data class NativeZenColors(
        val bg: Int,
        val border: Int,
        val fg: Int,
        val muted: Int,
        val primaryBg: Int,
        val primaryFg: Int,
    )

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var containerView: FrameLayout? = null
    private var cycleAnimator: ValueAnimator? = null
    private var breathingRunnable: Runnable? = null

    fun render(
        state: GuardState,
        settings: GuardSettings,
        dreamBitmap: Bitmap? = null,
    ) {
        if (state !is GuardState.Intercepting) {
            dismiss()
            return
        }
        stopBreathing()
        val colors = resolveColors(settings.themeMode)
        val root = ensureContainer(colors) ?: return
        root.setBackgroundColor(colors.bg)
        root.removeAllViews()
        root.addView(buildVisualBrakeView(state, settings, dreamBitmap, colors))
    }

    fun dismiss() {
        stopBreathing()
        val container = containerView ?: return
        containerView = null
        runCatching { windowManager.removeViewImmediate(container) }
    }

    private fun resolveColors(themeMode: ThemeMode): NativeZenColors {
        val isDark = when (themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> {
                val mask = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
                mask == Configuration.UI_MODE_NIGHT_YES
            }
        }
        return if (isDark) {
            NativeZenColors(
                bg = Color.parseColor("#000000"),
                border = Color.parseColor("#262626"),
                fg = Color.parseColor("#FFFFFF"),
                muted = Color.parseColor("#8E8E93"),
                primaryBg = Color.parseColor("#FFFFFF"),
                primaryFg = Color.parseColor("#000000"),
            )
        } else {
            NativeZenColors(
                bg = Color.parseColor("#FFFFFF"),
                border = Color.parseColor("#E5E5E5"),
                fg = Color.parseColor("#111111"),
                muted = Color.parseColor("#737373"),
                primaryBg = Color.parseColor("#111111"),
                primaryFg = Color.parseColor("#FFFFFF"),
            )
        }
    }

    private fun ensureContainer(colors: NativeZenColors): FrameLayout? {
        containerView?.let { return it }

        val container = object : FrameLayout(context) {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                    onGiveUp()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            setBackgroundColor(colors.bg)
            isFocusableInTouchMode = true
            requestFocus()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH,
            PixelFormat.OPAQUE,
        ).apply {
            gravity = Gravity.CENTER
            @Suppress("DEPRECATION")
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        }

        return runCatching {
            windowManager.addView(container, params)
            containerView = container
            container
        }.onFailure { err ->
            onError("Overlay addView failed: ${err.javaClass.simpleName}: ${err.message}")
        }.getOrNull()
    }

    private fun buildVisualBrakeView(
        state: GuardState.Intercepting,
        settings: GuardSettings,
        dreamBitmap: Bitmap?,
        colors: NativeZenColors,
    ): View {
        val exhausted = state.remainingDailySec <= 0 || state.nextSessionSec <= 0
        val effectiveBitmap = if (settings.inspirationEnabled && settings.hasInspirationImage && dreamBitmap != null && !dreamBitmap.isRecycled) {
            dreamBitmap
        } else {
            null
        }
        val trimmedMotto = if (settings.inspirationEnabled) settings.inspirationMotto.trim() else ""
        val hasImage = effectiveBitmap != null
        val hasMottoOnly = !hasImage && trimmedMotto.isNotEmpty()

        val scrollView = ScrollView(context).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            setBackgroundColor(colors.bg)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        val vPad = if (hasImage) dp(24) else dp(36)
        val layout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(colors.bg)
            setPadding(dp(28), vPad, dp(28), vPad)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        // 顶部极简小标 "三思"
        layout.addView(
            TextView(context).apply {
                text = "三思"
                textSize = 12f
                setTextColor(colors.muted)
                typeface = Typeface.SANS_SERIF
                letterSpacing = 0.22f
                gravity = Gravity.CENTER
            },
        )

        if (!hasImage) {
            layout.addView(spacer(12))

            // 衬线体大标题
            val titleStr = when {
                exhausted -> "今日额度已满"
                state.challengeType == ChallengeType.BREATH_10S -> "深呼吸"
                state.challengeType == ChallengeType.TYPING -> "清醒确认"
                else -> "三思而后行"
            }
            layout.addView(
                TextView(context).apply {
                    text = titleStr
                    textSize = 26f
                    setTextColor(colors.fg)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    letterSpacing = 0.04f
                    gravity = Gravity.CENTER
                },
            )
            layout.addView(spacer(8))
        } else {
            layout.addView(spacer(6))
        }

        // 副标题：应用名与今日额度
        val subtitleStr = if (hasImage && exhausted) {
            "${state.appName} · 今日额度已满（${formatDuration(state.usedTodaySec)} / ${formatDuration(state.dailyLimitSec)}）"
        } else {
            "${state.appName} · 已用 ${formatDuration(state.usedTodaySec)} / ${formatDuration(state.dailyLimitSec)}"
        }
        layout.addView(
            TextView(context).apply {
                text = subtitleStr
                textSize = 13f
                setTextColor(colors.muted)
                typeface = Typeface.SANS_SERIF
                letterSpacing = 0.07f
                gravity = Gravity.CENTER
            },
        )

        if (hasImage && effectiveBitmap != null) {
            layout.addView(spacer(16))
            layout.addView(buildNativeDreamMatFrame(effectiveBitmap, trimmedMotto, settings, colors))
        } else if (hasMottoOnly) {
            layout.addView(spacer(20))
            layout.addView(buildNativeMottoQuoteBlock(trimmedMotto, colors))
        }

        layout.addView(spacer(if (hasImage) 18 else if (hasMottoOnly) 22 else 30))

        // 视觉刹车底部低对比度纯文字继续链接（由上方挑战模块控制解锁）
        val continueLink = TextView(context).apply {
            textSize = 12f
            setTextColor(colors.muted)
            typeface = Typeface.SANS_SERIF
            letterSpacing = 0.07f
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(8), dp(12), dp(8))
            isEnabled = false
            alpha = 0.45f
            setOnClickListener {
                if (isEnabled) onContinueOpen()
            }
        }

        if (exhausted || state.challengeType == ChallengeType.CONFIRM_ONLY) {
            layout.addView(buildSummaryGridBox(state, exhausted, colors))
            if (exhausted) {
                continueLink.text = "今日额度已耗尽，明日再见"
                continueLink.isEnabled = false
                continueLink.alpha = 0.45f
            } else {
                continueLink.text = "继续打开 (${formatDuration(state.nextSessionSec)})"
                continueLink.isEnabled = true
                continueLink.alpha = 1f
            }
        } else if (state.challengeType == ChallengeType.BREATH_10S) {
            val circleDp = when {
                hasImage -> 82
                hasMottoOnly -> 156
                else -> 200
            }
            val countSp = when {
                hasImage -> 20f
                hasMottoOnly -> 28f
                else -> 34f
            }
            buildBreathingChallenge(
                parent = layout,
                totalSec = state.breathDurationSec.coerceAtLeast(5),
                nextSessionSec = state.nextSessionSec,
                colors = colors,
                continueLink = continueLink,
                circleDp = circleDp,
                countSp = countSp,
                compact = hasImage,
            )
        } else {
            buildTypingChallenge(
                parent = layout,
                prompt = state.challengePrompt,
                nextSessionSec = state.nextSessionSec,
                colors = colors,
                continueLink = continueLink,
            )
        }

        layout.addView(spacer(if (hasImage) 20 else if (hasMottoOnly) 26 else 34))

        // 视觉刹车原则：高对比度实心圆角胶囊主按钮
        val primaryBtn = TextView(context).apply {
            text = "放下手机 · 返回桌面"
            textSize = 15f
            setTextColor(colors.primaryFg)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.06f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                setColor(colors.primaryBg)
                cornerRadius = dp(999).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48),
            )
            setOnClickListener { onGiveUp() }
        }
        layout.addView(primaryBtn)
        layout.addView(spacer(if (hasImage) 12 else 16))
        layout.addView(continueLink)

        scrollView.addView(layout)
        return scrollView
    }

    private fun buildNativeMottoQuoteBlock(
        motto: String,
        colors: NativeZenColors,
    ): View {
        return LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            addView(
                View(context).apply {
                    setBackgroundColor(colors.border)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1),
                    )
                },
            )
            addView(
                TextView(context).apply {
                    text = "“$motto”"
                    textSize = 18f
                    setTextColor(colors.fg)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    letterSpacing = 0.05f
                    setLineSpacing(dp(6).toFloat(), 1f)
                    gravity = Gravity.CENTER
                    setPadding(dp(12), dp(14), dp(12), dp(14))
                },
            )
            addView(
                View(context).apply {
                    setBackgroundColor(colors.border)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(1),
                    )
                },
            )
        }
    }

    private fun buildNativeDreamMatFrame(
        bitmap: Bitmap,
        motto: String,
        settings: GuardSettings,
        colors: NativeZenColors,
    ): View {
        val fitMode = settings.inspirationFitMode
        val dreamOrientation = settings.inspirationOrientation

        val screenWidthPx = context.resources.displayMetrics.widthPixels
        val maxContentWidthPx = (screenWidthPx - dp(56)).coerceAtLeast(dp(200))

        val outerWidthPx: Int
        val photoLayoutParams: LinearLayout.LayoutParams

        if (fitMode == DreamFitMode.CONTAIN) {
            val maxInnerW = minOf(maxContentWidthPx - dp(20), dp(290)).coerceAtLeast(dp(120))
            val maxInnerH = dp(220)
            val ratio = bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()
            var innerW = maxInnerW
            var innerH = (innerW / ratio).roundToInt().coerceAtLeast(1)
            if (innerH > maxInnerH) {
                innerH = maxInnerH
                innerW = (innerH * ratio).roundToInt().coerceAtLeast(1)
            }
            outerWidthPx = if (motto.isNotEmpty()) {
                maxOf(innerW + dp(20), minOf(dp(196), maxContentWidthPx))
            } else {
                innerW + dp(20)
            }
            photoLayoutParams = LinearLayout.LayoutParams(innerW, innerH)
        } else {
            when (dreamOrientation) {
                DreamOrientation.PORTRAIT -> {
                    outerWidthPx = minOf(dp(196), maxContentWidthPx)
                    photoLayoutParams = LinearLayout.LayoutParams(dp(162), dp(216))
                }
                DreamOrientation.SQUARE -> {
                    outerWidthPx = minOf(dp(216), maxContentWidthPx)
                    photoLayoutParams = LinearLayout.LayoutParams(dp(192), dp(192))
                }
                DreamOrientation.LANDSCAPE -> {
                    outerWidthPx = LinearLayout.LayoutParams.MATCH_PARENT
                    val innerW = (maxContentWidthPx - dp(20)).coerceAtLeast(dp(160))
                    val innerH = (innerW * 9f / 16f).roundToInt()
                    photoLayoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        innerH,
                    )
                }
            }
        }

        val matBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(colors.bg)
                setStroke(dp(1), colors.border)
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                outerWidthPx,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val photoView = NativeDreamPhotoView(
            context = context,
            bitmap = bitmap,
            fitMode = fitMode,
            focalYPercent = settings.inspirationFocalY,
            tone = settings.inspirationTone,
            borderColor = colors.border,
            cornerRadiusPx = dp(10).toFloat(),
            borderWidthPx = dp(1).coerceAtLeast(1).toFloat(),
        ).apply {
            layoutParams = photoLayoutParams
        }
        matBox.addView(photoView)

        if (motto.isNotEmpty()) {
            matBox.addView(
                TextView(context).apply {
                    text = motto
                    textSize = 15f
                    setTextColor(colors.fg)
                    typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
                    letterSpacing = 0.05f
                    setLineSpacing(dp(5).toFloat(), 1f)
                    gravity = Gravity.CENTER
                    setPadding(dp(6), dp(12), dp(6), dp(4))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT,
                    )
                },
            )
        }

        return matBox
    }

    private fun buildSummaryGridBox(
        state: GuardState.Intercepting,
        exhausted: Boolean,
        colors: NativeZenColors,
    ): View {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            background = GradientDrawable().apply {
                setColor(colors.bg)
                setStroke(dp(1), colors.border)
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        fun makeCell(label: String, value: String): View {
            return LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(18), dp(14), dp(18), dp(14))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(
                    TextView(context).apply {
                        text = label
                        textSize = 11f
                        setTextColor(colors.muted)
                        letterSpacing = 0.08f
                    },
                )
                addView(spacer(4))
                addView(
                    TextView(context).apply {
                        text = value
                        textSize = 15f
                        setTextColor(colors.fg)
                        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    },
                )
            }
        }

        box.addView(makeCell("今日已拦截", "${state.interceptCountToday} 次"))
        box.addView(
            View(context).apply {
                setBackgroundColor(colors.border)
                layoutParams = LinearLayout.LayoutParams(dp(1), LinearLayout.LayoutParams.MATCH_PARENT)
            },
        )
        box.addView(
            makeCell(
                "本次可放行",
                if (exhausted) "0 秒" else formatDuration(state.nextSessionSec),
            ),
        )
        return box
    }

    private fun buildBreathingChallenge(
        parent: LinearLayout,
        totalSec: Int,
        nextSessionSec: Int,
        colors: NativeZenColors,
        continueLink: TextView,
        circleDp: Int = 200,
        countSp: Float = 34f,
        compact: Boolean = false,
    ) {
        val boxSize = dp(circleDp)
        val circleContainer = FrameLayout(context).apply {
            layoutParams = LinearLayout.LayoutParams(boxSize, boxSize)
        }

        val solidCircleView = PureBreathingCircleView(
            context = context,
            solidCircleColor = colors.primaryBg,
        ).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }

        val countText = TextView(context).apply {
            text = "$totalSec"
            textSize = countSp
            setTextColor(colors.primaryFg)
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            letterSpacing = 0.04f
            gravity = Gravity.CENTER
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
        }
        circleContainer.addView(solidCircleView)
        circleContainer.addView(countText)
        parent.addView(circleContainer)
        parent.addView(spacer(if (compact) 10 else 16))

        val phaseView = TextView(context).apply {
            text = "吸气"
            textSize = if (compact) 12f else 14f
            setTextColor(colors.muted)
            letterSpacing = 0.16f
            gravity = Gravity.CENTER
        }
        parent.addView(phaseView)

        // Pure inverted solid circle breathing smoothly (4s inhale -> 2s hold -> 4s exhale)
        cycleAnimator = ValueAnimator.ofFloat(0f, 10f).apply {
            duration = 10_000L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val breathFactor = when {
                    t < 4f -> 0.5f * (1f - cos((t / 4f) * PI.toFloat()))
                    t < 6f -> 1f
                    else -> {
                        val u = (t - 6f) / 4f
                        0.5f * (1f + cos(u * PI.toFloat()))
                    }
                }
                solidCircleView.breathRatio = breathFactor
                phaseView.text = when {
                    t < 4f -> "吸气"
                    t < 6f -> "屏息"
                    else -> "呼气"
                }
            }
            start()
        }

        var left = totalSec
        val runnable = object : Runnable {
            override fun run() {
                if (containerView == null) return
                countText.text = "$left"

                if (left <= 0) {
                    stopBreathing()
                    solidCircleView.breathRatio = 0.5f
                    phaseView.text = "呼吸完成"
                    continueLink.text = "继续打开 (${formatDuration(nextSessionSec)})"
                    continueLink.isEnabled = true
                    continueLink.alpha = 1f
                    return
                }

                continueLink.text = "继续打开 (${left}s)"
                continueLink.isEnabled = false
                continueLink.alpha = 0.45f

                left -= 1
                mainHandler.postDelayed(this, 1_000L)
            }
        }
        breathingRunnable = runnable
        mainHandler.post(runnable)
    }

    private fun buildTypingChallenge(
        parent: LinearLayout,
        prompt: String,
        nextSessionSec: Int,
        colors: NativeZenColors,
        continueLink: TextView,
    ) {
        val promptBox = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(15), dp(18), dp(15))
            background = GradientDrawable().apply {
                setColor(colors.bg)
                setStroke(dp(1), colors.border)
                cornerRadius = dp(18).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            addView(
                TextView(context).apply {
                    text = "输入以下文字"
                    textSize = 11f
                    setTextColor(colors.muted)
                    letterSpacing = 0.08f
                },
            )
            addView(spacer(6))
            addView(
                TextView(context).apply {
                    text = prompt
                    textSize = 15f
                    setTextColor(colors.fg)
                    typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
                    letterSpacing = 0.05f
                },
            )
        }
        parent.addView(promptBox)
        parent.addView(spacer(12))

        val pasteTip = TextView(context).apply {
            text = "已禁用粘贴，请逐字手动输入"
            textSize = 12f
            setTextColor(colors.muted)
            letterSpacing = 0.07f
            visibility = View.GONE
        }

        continueLink.text = "输入完成后继续"
        continueLink.isEnabled = false
        continueLink.alpha = 0.45f

        var lastText = ""
        val editText = EditText(context).apply {
            hint = "手动输入..."
            setHintTextColor(colors.muted)
            setTextColor(colors.fg)
            textSize = 14f
            letterSpacing = 0.05f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable().apply {
                setColor(colors.bg)
                setStroke(dp(1), colors.border)
                cornerRadius = dp(12).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?) = false
                override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?) = false
                override fun onDestroyActionMode(mode: ActionMode?) = Unit
            }
            isLongClickable = false
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    val next = s?.toString().orEmpty()
                    if (next.length - lastText.length > 5) {
                        pasteTip.visibility = View.VISIBLE
                        setText(lastText)
                        setSelection(lastText.length)
                        return
                    }
                    pasteTip.visibility = View.GONE
                    lastText = next
                    val matched = next.trim() == prompt.trim()
                    continueLink.isEnabled = matched
                    continueLink.alpha = if (matched) 1f else 0.45f
                    continueLink.text = if (matched) {
                        "继续打开 (${formatDuration(nextSessionSec)})"
                    } else {
                        "输入完成后继续"
                    }
                }
            })
        }
        parent.addView(editText)
        parent.addView(spacer(6))
        parent.addView(pasteTip)
    }

    private fun stopBreathing() {
        breathingRunnable?.let { mainHandler.removeCallbacks(it) }
        breathingRunnable = null
        cycleAnimator?.cancel()
        cycleAnimator = null
    }

    private fun spacer(heightDp: Int): View {
        return View(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(heightDp),
            )
        }
    }

    private fun dp(value: Int): Int {
        return (value * context.resources.displayMetrics.density).toInt()
    }

    private class PureBreathingCircleView(
        context: Context,
        solidCircleColor: Int,
    ) : View(context) {

        private val solidCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = solidCircleColor
        }

        var breathRatio: Float = 0f
            set(value) {
                field = value.coerceIn(0f, 1f)
                invalidate()
            }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val maxRadius = (minOf(width, height) / 2f) * 0.92f
            val minRadius = maxRadius * 0.68f
            val radius = minRadius + (maxRadius - minRadius) * breathRatio
            canvas.drawCircle(cx, cy, radius, solidCirclePaint)
        }
    }

    private class NativeDreamPhotoView(
        context: Context,
        private val bitmap: Bitmap,
        private val fitMode: DreamFitMode,
        private val focalYPercent: Int,
        tone: DreamTone,
        borderColor: Int,
        private val cornerRadiusPx: Float,
        private val borderWidthPx: Float,
    ) : View(context) {

        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = when (tone) {
                DreamTone.VIVID -> null
                DreamTone.MUTED -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.68f) })
                DreamTone.MONO -> ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            }
        }

        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = borderWidthPx
            color = borderColor
        }

        private val clipPath = Path()
        private val dstRect = RectF()
        private val borderRect = RectF()
        private val srcRect = Rect()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (bitmap.isRecycled || width <= 0 || height <= 0) return

            val dstW = width.toFloat()
            val dstH = height.toFloat()
            dstRect.set(0f, 0f, dstW, dstH)

            clipPath.reset()
            clipPath.addRoundRect(dstRect, cornerRadiusPx, cornerRadiusPx, Path.Direction.CW)

            val saveCount = canvas.save()
            canvas.clipPath(clipPath)

            if (fitMode == DreamFitMode.CONTAIN) {
                srcRect.set(0, 0, bitmap.width, bitmap.height)
            } else {
                val srcW = bitmap.width.toFloat()
                val srcH = bitmap.height.toFloat()
                val scale = maxOf(dstW / srcW, dstH / srcH)
                val cropW = (dstW / scale).coerceAtMost(srcW)
                val cropH = (dstH / scale).coerceAtMost(srcH)
                val srcX = ((srcW - cropW) * 0.5f).roundToInt().coerceAtLeast(0)
                val fy = focalYPercent.coerceIn(0, 100) / 100f
                val srcY = ((srcH - cropH) * fy).roundToInt().coerceAtLeast(0)
                val right = (srcX + cropW.roundToInt()).coerceAtMost(bitmap.width)
                val bottom = (srcY + cropH.roundToInt()).coerceAtMost(bitmap.height)
                srcRect.set(srcX, srcY, right, bottom)
            }

            canvas.drawBitmap(bitmap, srcRect, dstRect, imagePaint)
            canvas.restoreToCount(saveCount)

            val inset = borderWidthPx * 0.5f
            borderRect.set(inset, inset, dstW - inset, dstH - inset)
            canvas.drawRoundRect(borderRect, cornerRadiusPx, cornerRadiusPx, borderPaint)
        }
    }
}
