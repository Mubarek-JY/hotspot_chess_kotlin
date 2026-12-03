package com.example.hotspotchess.ui.theme

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.data.AppSettings
import com.example.hotspotchess.data.ThemeMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Theme colors and shared UI factories for the in-code View hierarchy. */
data class Palette(
    val dark: Boolean,
    val bg: Int,
    val surface: Int,
    val surfaceAlt: Int,
    val border: Int,
    val textPrimary: Int,
    val textSecondary: Int,
    val textMuted: Int,
    val primaryBtnBg: Int,
    val primaryBtnText: Int,
    val accentBg: Int,
    val accentText: Int,
    val chipBg: Int,
    val chipSelectedBg: Int,
    val chipSelectedBorder: Int,
    val clockActiveBg: Int,
    val clockActiveText: Int,
    val clockInactiveBg: Int,
    val clockInactiveText: Int,
    val chatMineBg: Int,
    val chatOtherBg: Int
)

object AppTheme {
    fun isDark(context: Context, settings: AppSettings): Boolean = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM ->
            (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
    }

    fun palette(context: Context, settings: AppSettings): Palette {
        val dark = isDark(context, settings)
        return if (dark) {
            Palette(
                dark = true,
                bg = 0xFF121212.toInt(),
                surface = 0xFF1E1E1E.toInt(),
                surfaceAlt = 0xFF262626.toInt(),
                border = 0xFF3A3A3A.toInt(),
                textPrimary = 0xFFEEEEEE.toInt(),
                textSecondary = 0xFFCCCCCC.toInt(),
                textMuted = 0xFF888888.toInt(),
                primaryBtnBg = 0xFF4D4D4D.toInt(),
                primaryBtnText = 0xFFEEEEEE.toInt(),
                accentBg = 0xFF4F7A38.toInt(),
                accentText = Color.WHITE,
                chipBg = 0xFF242424.toInt(),
                chipSelectedBg = 0xFF3A5A2B.toInt(),
                chipSelectedBorder = 0xFF81B64C.toInt(),
                clockActiveBg = 0xFF4D4D4D.toInt(),
                clockActiveText = 0xFFEEEEEE.toInt(),
                clockInactiveBg = 0xFF262626.toInt(),
                clockInactiveText = 0xFF8E8E8E.toInt(),
                chatMineBg = 0xFF2E4A24.toInt(),
                chatOtherBg = 0xFF2A2A2A.toInt()
            )
        } else {
            Palette(
                dark = false,
                bg = 0xFFF5F5F5.toInt(),
                surface = 0xFFFFFFFF.toInt(),
                surfaceAlt = 0xFFEAEAEA.toInt(),
                border = 0xFFD0D0D0.toInt(),
                textPrimary = 0xFF1A1A1A.toInt(),
                textSecondary = 0xFF444444.toInt(),
                textMuted = 0xFF777777.toInt(),
                primaryBtnBg = 0xFF2F2F2F.toInt(),
                primaryBtnText = Color.WHITE,
                accentBg = 0xFF4F7A38.toInt(),
                accentText = Color.WHITE,
                chipBg = 0xFFFFFFFF.toInt(),
                chipSelectedBg = 0xFFE3F0D8.toInt(),
                chipSelectedBorder = 0xFF4F7A38.toInt(),
                clockActiveBg = 0xFF222222.toInt(),
                clockActiveText = Color.WHITE,
                clockInactiveBg = 0xFFE0E0E0.toInt(),
                clockInactiveText = 0xFF555555.toInt(),
                chatMineBg = 0xFFDCEFD2.toInt(),
                chatOtherBg = 0xFFE6E6E6.toInt()
            )
        }
    }

    @Suppress("DEPRECATION")
    fun applyWindowTheme(activity: Activity, p: Palette) {
        activity.window.decorView.setBackgroundColor(p.bg)
        activity.window.statusBarColor = p.bg
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val appearance = if (p.dark) 0 else WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            activity.window.insetsController?.setSystemBarsAppearance(
                appearance,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
            )
        } else {
            val flags = activity.window.decorView.systemUiVisibility
            activity.window.decorView.systemUiVisibility = if (p.dark) {
                flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv()
            } else {
                flags or View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
            }
        }
    }

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density).toInt()

    fun formatTimestamp(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(ts))
    }

    fun formatClock(ms: Long): String {
        val seconds = (ms + 999) / 1000
        return "%d:%02d".format(seconds / 60, seconds % 60)
    }

    fun label(ctx: Context, p: Palette, text: String, size: Float = 16f): TextView = TextView(ctx).apply {
        this.text = text
        textSize = size
        setTextColor(p.textPrimary)
        gravity = Gravity.CENTER
        setPadding(0, dp(ctx, 6), 0, dp(ctx, 6))
    }

    fun button(ctx: Context, p: Palette, text: String, onClick: () -> Unit): Button = Button(ctx).apply {
        this.text = text
        isAllCaps = true
        textSize = 14f
        setTextColor(p.primaryBtnText)
        minHeight = dp(ctx, 48)
        minimumHeight = dp(ctx, 48)
        stateListAnimator = null
        elevation = 0f
        background = GradientDrawable().apply {
            setColor(p.primaryBtnBg)
            cornerRadius = dp(ctx, 5).toFloat()
        }
        setOnClickListener { onClick() }
    }

    fun accentButton(ctx: Context, p: Palette, text: String, onClick: () -> Unit): Button =
        button(ctx, p, text, onClick).apply {
            setTextColor(p.accentText)
            background = GradientDrawable().apply {
                setColor(p.accentBg)
                cornerRadius = dp(ctx, 5).toFloat()
            }
        }

    fun secondaryButton(ctx: Context, p: Palette, text: String, onClick: () -> Unit): Button =
        button(ctx, p, text, onClick).apply {
            setTextColor(p.textSecondary)
            background = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                setStroke(dp(ctx, 1), p.border)
                cornerRadius = dp(ctx, 5).toFloat()
            }
        }

    fun chipButton(ctx: Context, p: Palette, text: String, selected: Boolean, onClick: () -> Unit): Button =
        Button(ctx).apply {
            this.text = text
            isAllCaps = false
            textSize = 13f
            setTypeface(null, if (selected) Typeface.BOLD else Typeface.NORMAL)
            setTextColor(if (selected) p.textPrimary else p.textSecondary)
            minHeight = dp(ctx, 40)
            minimumHeight = dp(ctx, 40)
            setPadding(dp(ctx, 8), dp(ctx, 6), dp(ctx, 8), dp(ctx, 6))
            stateListAnimator = null
            elevation = 0f
            background = GradientDrawable().apply {
                setColor(if (selected) p.chipSelectedBg else p.chipBg)
                setStroke(dp(ctx, if (selected) 2 else 1), if (selected) p.chipSelectedBorder else p.border)
                cornerRadius = dp(ctx, 6).toFloat()
            }
            setOnClickListener { onClick() }
        }

    fun actionButton(ctx: Context, p: Palette, text: String, onClick: () -> Unit): Button = Button(ctx).apply {
        this.text = text
        isAllCaps = true
        textSize = 11f
        setTextColor(p.textSecondary)
        minHeight = dp(ctx, 60)
        minimumHeight = dp(ctx, 60)
        stateListAnimator = null
        elevation = 0f
        background = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = dp(ctx, 4).toFloat()
        }
        setOnClickListener { onClick() }
    }

    fun toolbar(ctx: Context, p: Palette, title: String, icon: String, onIcon: () -> Unit): View =
        FrameLayout(ctx).apply {
            val iconView = TextView(ctx).apply {
                text = icon
                textSize = 26f
                gravity = Gravity.CENTER
                setTextColor(p.textSecondary)
                contentDescription = if (icon == "☰") "Open navigation" else "Back"
                setOnClickListener { onIcon() }
            }
            val titleView = TextView(ctx).apply {
                text = title
                textSize = 19f
                setTypeface(null, Typeface.BOLD)
                gravity = Gravity.CENTER
                setTextColor(p.textPrimary)
            }
            addView(titleView, FrameLayout.LayoutParams(MATCH_PARENT, dp(ctx, 50), Gravity.CENTER))
            addView(iconView, FrameLayout.LayoutParams(dp(ctx, 56), dp(ctx, 50), Gravity.START or Gravity.CENTER_VERTICAL))
        }

    fun card(ctx: Context, p: Palette, title: String?, content: View): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 16))
        background = GradientDrawable().apply {
            setColor(p.surface)
            setStroke(dp(ctx, 1), p.border)
            cornerRadius = dp(ctx, 8).toFloat()
        }
        if (!title.isNullOrEmpty()) {
            addView(TextView(ctx).apply {
                text = title
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.textMuted)
                setPadding(0, 0, 0, dp(ctx, 10))
            })
        }
        addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun clockPill(ctx: Context): TextView = TextView(ctx).apply {
        textSize = 18f
        typeface = Typeface.MONOSPACE
        setTypeface(Typeface.MONOSPACE, Typeface.BOLD)
        gravity = Gravity.CENTER
        setPadding(dp(ctx, 12), dp(ctx, 6), dp(ctx, 12), dp(ctx, 6))
        minWidth = dp(ctx, 84)
    }

    fun styleClockPill(ctx: Context, p: Palette, view: TextView, ms: Long, active: Boolean) {
        view.text = formatClock(ms)
        val lowTime = active && ms in 1..20_000L
        val bg = when {
            lowTime -> 0xFFC62828.toInt()
            active -> p.clockActiveBg
            else -> p.clockInactiveBg
        }
        val fg = when {
            lowTime -> Color.WHITE
            active -> p.clockActiveText
            else -> p.clockInactiveText
        }
        view.setTextColor(fg)
        view.background = GradientDrawable().apply {
            setColor(bg)
            cornerRadius = dp(ctx, 6).toFloat()
        }
    }

    fun playerBar(
        ctx: Context,
        p: Palette,
        name: String,
        clock: TextView,
        opponent: Boolean,
        onCapturedViewReady: ((TextView) -> Unit)? = null
    ): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(ctx, 4), dp(ctx, 3), dp(ctx, 4), dp(ctx, 3))
        if (opponent) {
            addView(TextView(ctx).apply {
                text = "♟"
                textSize = 21f
                gravity = Gravity.CENTER
                setTextColor(p.textSecondary)
                background = GradientDrawable().apply {
                    setColor(p.surfaceAlt)
                    cornerRadius = dp(ctx, 4).toFloat()
                }
            }, LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 34)).apply { rightMargin = dp(ctx, 9) })
        }
        val details = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            addView(TextView(ctx).apply {
                text = name
                textSize = 15f
                setTextColor(p.textSecondary)
            })
            if (!opponent && onCapturedViewReady != null) {
                val captures = TextView(ctx).apply {
                    textSize = 12f
                    setTextColor(p.textMuted)
                    setPadding(0, dp(ctx, 1), 0, 0)
                }
                onCapturedViewReady(captures)
                addView(captures)
            }
        }
        addView(details, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        addView(clock, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
    }

    fun scrollPage(ctx: Context, p: Palette, content: View): ScrollView = ScrollView(ctx).apply {
        setBackgroundColor(p.bg)
        isFillViewport = true
        addView(content, MATCH_PARENT, WRAP_CONTENT)
    }

    fun sheetContainer(ctx: Context, p: Palette): LinearLayout = LinearLayout(ctx).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(ctx, 18), dp(ctx, 10), dp(ctx, 18), dp(ctx, 18))
        background = GradientDrawable().apply {
            setColor(p.surface)
            val r = dp(ctx, 14).toFloat()
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }
        val handle = View(ctx).apply {
            background = GradientDrawable().apply {
                setColor(p.border)
                cornerRadius = dp(ctx, 2).toFloat()
            }
        }
        addView(handle, LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 4)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            bottomMargin = dp(ctx, 12)
        })
    }
}
