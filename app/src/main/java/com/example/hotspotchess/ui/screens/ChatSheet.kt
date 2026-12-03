package com.example.hotspotchess.ui.screens

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.hotspotchess.game.ChatMessage
import com.example.hotspotchess.game.GameSession
import com.example.hotspotchess.ui.theme.AppTheme
import com.example.hotspotchess.ui.theme.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Handle to an open in-game chat bottom sheet so incoming TCP messages append live. */
class ChatSheetHandle(
    private val dialog: Dialog,
    private val onRefresh: () -> Unit
) {
    fun isShowing(): Boolean = dialog.isShowing

    fun refresh() {
        if (dialog.isShowing) onRefresh()
    }

    fun dismiss() {
        if (dialog.isShowing) dialog.dismiss()
    }
}

/** Modal bottom sheet for real-time local Wi-Fi / hotspot chat between opponents. */
object ChatSheet {
    private val quickPhrases = listOf("Good luck!", "Nice move!", "Thanks!", "Good game!", "Rematch?")

    fun show(
        activity: Activity,
        p: Palette,
        session: GameSession,
        onSendMessage: (String) -> Unit,
        onDismissed: () -> Unit
    ): ChatSheetHandle {
        session.unreadChatCount = 0
        val dialog = Dialog(activity)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val sheet = AppTheme.sheetContainer(activity, p)

        val header = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, AppTheme.dp(activity, 8))
            addView(TextView(activity).apply {
                text = "Chat with Friend"
                textSize = 17f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.textPrimary)
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(TextView(activity).apply {
                text = "Close"
                textSize = 14f
                setTypeface(null, Typeface.BOLD)
                setTextColor(p.accentBg)
                setPadding(AppTheme.dp(activity, 10), AppTheme.dp(activity, 4), AppTheme.dp(activity, 4), AppTheme.dp(activity, 4))
                setOnClickListener { dialog.dismiss() }
            })
        }
        sheet.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val messageColumn = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(AppTheme.dp(activity, 2), AppTheme.dp(activity, 4), AppTheme.dp(activity, 2), AppTheme.dp(activity, 4))
        }
        val scroll = ScrollView(activity).apply {
            addView(messageColumn, MATCH_PARENT, WRAP_CONTENT)
        }

        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun buildBubble(msg: ChatMessage): View {
            val bubble = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 8), AppTheme.dp(activity, 12), AppTheme.dp(activity, 7))
                background = GradientDrawable().apply {
                    setColor(if (msg.fromMe) p.chatMineBg else p.chatOtherBg)
                    cornerRadius = AppTheme.dp(activity, 12).toFloat()
                }
                addView(TextView(activity).apply {
                    text = msg.text
                    textSize = 14.5f
                    setTextColor(p.textPrimary)
                })
                addView(TextView(activity).apply {
                    text = "${if (msg.fromMe) "You" else "Friend"} · ${timeFmt.format(Date(msg.timestampMs))}"
                    textSize = 11f
                    setTextColor(p.textMuted)
                    setPadding(0, AppTheme.dp(activity, 2), 0, 0)
                })
            }
            return LinearLayout(activity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = if (msg.fromMe) Gravity.END else Gravity.START
                setPadding(0, AppTheme.dp(activity, 3), 0, AppTheme.dp(activity, 3))
                val maxW = (activity.resources.displayMetrics.widthPixels * 0.72f).toInt()
                addView(bubble, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                    if (msg.fromMe) leftMargin = AppTheme.dp(activity, 48) else rightMargin = AppTheme.dp(activity, 48)
                })
                bubble.maxWidthCompat(maxW)
            }
        }

        fun refreshMessages() {
            session.unreadChatCount = 0
            messageColumn.removeAllViews()
            if (session.chatMessages.isEmpty()) {
                messageColumn.addView(AppTheme.label(activity, p, "Say hello to your opponent!\nMessages travel directly over local Wi-Fi.", 13f).apply {
                    setTextColor(p.textMuted)
                    setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 28), AppTheme.dp(activity, 12), AppTheme.dp(activity, 28))
                })
            } else {
                for (m in session.chatMessages) {
                    messageColumn.addView(buildBubble(m), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
                }
                scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
            }
        }

        val chatHeight = (activity.resources.displayMetrics.heightPixels * 0.36f).toInt()
        sheet.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, chatHeight))

        // Quick-reply chips
        val quickRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, AppTheme.dp(activity, 8), 0, AppTheme.dp(activity, 8))
        }
        for (phrase in quickPhrases) {
            quickRow.addView(AppTheme.chipButton(activity, p, phrase, selected = false) {
                onSendMessage(phrase)
                refreshMessages()
            }.apply {
                minHeight = AppTheme.dp(activity, 34)
                minimumHeight = AppTheme.dp(activity, 34)
                textSize = 12f
            }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
                rightMargin = AppTheme.dp(activity, 6)
            })
        }
        val quickScroll = HorizontalScrollView(activity).apply {
            isHorizontalScrollBarEnabled = false
            addView(quickRow)
        }
        sheet.addView(quickScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // Input + Send row
        val input = EditText(activity).apply {
            hint = "Type a message…"
            textSize = 15f
            setTextColor(p.textPrimary)
            setHintTextColor(p.textMuted)
            isSingleLine = true
            imeOptions = EditorInfo.IME_ACTION_SEND
            setPadding(AppTheme.dp(activity, 12), AppTheme.dp(activity, 10), AppTheme.dp(activity, 12), AppTheme.dp(activity, 10))
            background = GradientDrawable().apply {
                setColor(p.bg)
                setStroke(AppTheme.dp(activity, 1), p.border)
                cornerRadius = AppTheme.dp(activity, 8).toFloat()
            }
        }

        fun submitInput() {
            val txt = input.text.toString().trim()
            if (txt.isEmpty()) return
            input.setText("")
            onSendMessage(txt)
            refreshMessages()
        }

        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                submitInput()
                true
            } else {
                false
            }
        }

        val inputRow = LinearLayout(activity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(input, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply {
                rightMargin = AppTheme.dp(activity, 8)
            })
            addView(AppTheme.accentButton(activity, p, "Send") { submitInput() },
                LinearLayout.LayoutParams(AppTheme.dp(activity, 78), AppTheme.dp(activity, 44)))
        }
        sheet.addView(inputRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        refreshMessages()

        dialog.setContentView(sheet)
        dialog.setOnDismissListener { onDismissed() }
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        }
        dialog.show()

        return ChatSheetHandle(dialog, ::refreshMessages)
    }

    private fun LinearLayout.maxWidthCompat(maxPx: Int) {
        addOnLayoutChangeListener { _, left, _, right, _, _, _, _, _ ->
            if (right - left > maxPx) {
                layoutParams = layoutParams.apply { width = maxPx }
            }
        }
    }
}
