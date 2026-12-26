package dev.knight

import kotlin.math.*
import kotlin.random.Random

data class Line(val move:String,val cp:Int,val depth:Int)
data class Profile(val depth:Int,val mistake:Double,val temperature:Double,val count:Int,val elo:Int=1200)

object Strength {
    fun profile(elo:Int,cap:Int):Profile {
        val level=elo.coerceIn(400,4000)
        val t=(level.coerceAtMost(1300)-400)/900.0
        val depth=if(level>1300)cap else min(cap,1+(4*t).roundToInt())
        return Profile(depth.coerceIn(1,5),0.42*(1-t).pow(1.6)+0.015,
            22+145*(1-t).pow(1.4),20-(15*t).roundToInt(),level)
    }

    private val info=Regex("""^info depth (\d+)\b.*?\bmultipv (\d+) score (cp|mate) (-?\d+)\b.*? pv ([a-h][1-8][a-h][1-8][qrbn]?)\b""")
    private val bestMove=Regex("""(?m)^bestmove ([a-h][1-8][a-h][1-8][qrbn]?)\b""")
    fun parse(raw:String,expected:Int=0):List<Line> {
        val byDepth=mutableMapOf<Int,MutableMap<Int,Line>>()
        for(row in raw.lineSequence()){
            if("lowerbound" in row || "upperbound" in row)continue
            val (d,index,type,score,m)=(info.find(row)?:continue).destructured
            val v=score.toInt()
            val cp=if(type=="mate") (if(v>0)1 else -1)*(30000-abs(v)) else v
            byDepth.getOrPut(d.toInt()){mutableMapOf()}[index.toInt()]=Line(m,cp,d.toInt())
        }
        val complete=byDepth.filterValues { lines ->
            (1..expected).all { it in lines } && lines.values.distinctBy { it.move }.size>=expected
        }
        val last=complete.keys.maxOrNull()?:return emptyList()
        return complete.getValue(last).values.distinctBy { it.move }.sortedByDescending { it.cp }
    }

    fun pick(raw:String,legal:List<String>,p:Profile,rng:Random=Random.Default):Line {
        val best=bestMove.find(raw)?.groupValues?.get(1)
        require(best!=null && best in legal){"Stockfish returned no legal bestmove"}
        val native=raw.startsWith("info string knight native ")
        require(native||raw.startsWith("info string knight sample ")){"Missing strength mode"}
        if(!native){
            val pool=parse(raw,min(p.count,legal.size)).filter{it.move in legal}
            if(pool.isNotEmpty())return choose(pool,p,rng)
        }
        // A limited-strength bestmove can differ from the highest-scored PV.
        val lines=parse(raw)
        return lines.firstOrNull{it.move==best}?:Line(best,0,lines.firstOrNull()?.depth?:0)
    }
    fun choose(lines:List<Line>,p:Profile,rng:Random=Random.Default):Line {
        require(lines.isNotEmpty())
        val best=lines.maxBy { it.cp }
        val mistakes=lines.filter { best.cp-it.cp>=120 }
        val pool=mistakes.filter { best.cp-it.cp<=650 }.ifEmpty{mistakes}
        if(pool.isNotEmpty() && rng.nextDouble()<p.mistake) return pool.random(rng)
        val weights=lines.map { exp((it.cp-best.cp)/p.temperature) }
        var draw=rng.nextDouble()*weights.sum()
        for(i in lines.indices){
            draw-=weights[i]
            if(draw<0)return lines[i]
        }
        return best
    }
}
