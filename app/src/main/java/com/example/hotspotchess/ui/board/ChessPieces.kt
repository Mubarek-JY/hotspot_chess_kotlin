package com.example.hotspotchess.ui.board

import android.content.Context
import android.graphics.drawable.Drawable
import androidx.core.content.ContextCompat
import com.example.hotspotchess.R
import com.example.hotspotchess.core.BISHOP
import com.example.hotspotchess.core.KING
import com.example.hotspotchess.core.KNIGHT
import com.example.hotspotchess.core.PAWN
import com.example.hotspotchess.core.QUEEN
import com.example.hotspotchess.core.ROOK
import kotlin.math.abs

/** Maps piece codes (+1..+6 white, -1..-6 black) to crisp Lichess-style vector drawables. */
object ChessPieces {
    fun drawableRes(piece: Int): Int? = when {
        piece > 0 -> when (piece) {
            PAWN -> R.drawable.piece_wp
            KNIGHT -> R.drawable.piece_wn
            BISHOP -> R.drawable.piece_wb
            ROOK -> R.drawable.piece_wr
            QUEEN -> R.drawable.piece_wq
            KING -> R.drawable.piece_wk
            else -> null
        }
        piece < 0 -> when (abs(piece)) {
            PAWN -> R.drawable.piece_bp
            KNIGHT -> R.drawable.piece_bn
            BISHOP -> R.drawable.piece_bb
            ROOK -> R.drawable.piece_br
            QUEEN -> R.drawable.piece_bq
            KING -> R.drawable.piece_bk
            else -> null
        }
        else -> null
    }

    fun loadAll(context: Context): Map<Int, Drawable> {
        val codes = intArrayOf(PAWN, KNIGHT, BISHOP, ROOK, QUEEN, KING, -PAWN, -KNIGHT, -BISHOP, -ROOK, -QUEEN, -KING)
        val map = HashMap<Int, Drawable>(codes.size)
        for (code in codes) {
            val resId = drawableRes(code) ?: continue
            ContextCompat.getDrawable(context, resId)?.mutate()?.let { map[code] = it }
        }
        return map
    }
}
