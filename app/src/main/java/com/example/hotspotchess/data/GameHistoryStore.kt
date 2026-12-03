package com.example.hotspotchess.data

import android.content.Context
import com.example.hotspotchess.core.AnalysisResult
import com.example.hotspotchess.core.Pgn
import org.json.JSONArray
import org.json.JSONObject

data class SavedEval(
    val depth: Int,
    val whiteCp: Int?,
    val whiteMate: Int?,
    val terminalWinnerWhite: Boolean?,
    val bestMoveUci: String,
    val pvUci: List<String>
) {
    fun toAnalysisResult(): AnalysisResult = AnalysisResult(
        depth = depth,
        whiteCp = whiteCp,
        whiteMate = whiteMate,
        terminalWinnerWhite = terminalWinnerWhite,
        bestMoveUci = bestMoveUci,
        pvUci = pvUci
    )

    companion object {
        fun fromAnalysisResult(r: AnalysisResult): SavedEval = SavedEval(
            depth = r.depth,
            whiteCp = r.whiteCp,
            whiteMate = r.whiteMate,
            terminalWinnerWhite = r.terminalWinnerWhite,
            bestMoveUci = r.bestMoveUci,
            pvUci = r.pvUci
        )
    }
}

data class SavedGame(
    val id: Long,
    val timestamp: Long,
    val opponent: String,
    val youWhite: Boolean,
    val result: String,
    val uciMoves: List<String>,
    val sanMoves: List<String>,
    val baseTimeMs: Long,
    val analysis: List<SavedEval>? = null
) {
    fun toPgn(): String {
        val whiteName = if (youWhite) "You" else opponent
        val blackName = if (youWhite) opponent else "You"
        return Pgn.export(whiteName, blackName, result, sanMoves, timestamp, baseTimeMs)
    }
}

/** Stores completed games locally in SharedPreferences so history persists across sessions. */
object GameHistoryStore {
    private const val PREFS = "hotspot_chess_history"
    private const val KEY_GAMES = "games"
    private const val MAX_GAMES = 100

    fun load(ctx: Context): List<SavedGame> {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_GAMES, null)
            ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            val out = ArrayList<SavedGame>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                out.add(
                    SavedGame(
                        id = obj.optLong("id", i.toLong()),
                        timestamp = obj.optLong("timestamp", 0L),
                        opponent = obj.optString("opponent", "Friend"),
                        youWhite = obj.optBoolean("youWhite", true),
                        result = obj.optString("result", "Game over"),
                        uciMoves = readStringList(obj.optJSONArray("uciMoves")),
                        sanMoves = readStringList(obj.optJSONArray("sanMoves")),
                        baseTimeMs = obj.optLong("baseTimeMs", 5 * 60 * 1000L),
                        analysis = readEvalList(obj.optJSONArray("analysis"))
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(ctx: Context, entry: SavedGame) {
        val updated = ArrayList<SavedGame>()
        updated.add(entry)
        updated.addAll(load(ctx).filter { it.id != entry.id }.take(MAX_GAMES - 1))
        write(ctx, updated)
    }

    fun updateAnalysis(ctx: Context, id: Long, analysis: List<SavedEval>) {
        val games = load(ctx).map { if (it.id == id) it.copy(analysis = analysis) else it }
        write(ctx, games)
    }

    fun delete(ctx: Context, id: Long) {
        write(ctx, load(ctx).filter { it.id != id })
    }

    fun clear(ctx: Context) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_GAMES).apply()
    }

    private fun write(ctx: Context, games: List<SavedGame>) {
        val arr = JSONArray()
        for (g in games) {
            val obj = JSONObject().apply {
                put("id", g.id)
                put("timestamp", g.timestamp)
                put("opponent", g.opponent)
                put("youWhite", g.youWhite)
                put("result", g.result)
                put("uciMoves", JSONArray(g.uciMoves))
                put("sanMoves", JSONArray(g.sanMoves))
                put("baseTimeMs", g.baseTimeMs)
                g.analysis?.let { evals ->
                    val evalArr = JSONArray()
                    for (e in evals) {
                        evalArr.put(JSONObject().apply {
                            put("depth", e.depth)
                            if (e.whiteCp != null) put("cp", e.whiteCp)
                            if (e.whiteMate != null) put("mate", e.whiteMate)
                            if (e.terminalWinnerWhite != null) put("term", e.terminalWinnerWhite)
                            put("best", e.bestMoveUci)
                            put("pv", JSONArray(e.pvUci))
                        })
                    }
                    put("analysis", evalArr)
                }
            }
            arr.put(obj)
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_GAMES, arr.toString())
            .apply()
    }

    private fun readStringList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        val out = ArrayList<String>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.optString(i, "")
            if (item.isNotEmpty()) out.add(item)
        }
        return out
    }

    private fun readEvalList(arr: JSONArray?): List<SavedEval>? {
        if (arr == null) return null
        val out = ArrayList<SavedEval>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: return null
            out.add(
                SavedEval(
                    depth = obj.optInt("depth", 0),
                    whiteCp = if (obj.has("cp")) obj.optInt("cp") else null,
                    whiteMate = if (obj.has("mate")) obj.optInt("mate") else null,
                    terminalWinnerWhite = if (obj.has("term")) obj.optBoolean("term") else null,
                    bestMoveUci = obj.optString("best", ""),
                    pvUci = readStringList(obj.optJSONArray("pv"))
                )
            )
        }
        return out
    }
}
