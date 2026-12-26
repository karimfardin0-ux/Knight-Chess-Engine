package dev.knight

data class Suggestion(val move:String,val san:String,val score:Int?)
data class MoveHelper(val myWhite:Boolean){
    fun shouldAnalyze(p:Position)=!p.over && p.white==myWhite
    fun canApply(p:Position,s:Suggestion,shown:List<Suggestion>)=
        shouldAnalyze(p) && s in shown && s.move in p.legal
    fun undo(p:Position)=p.restore((p.moves.size-1).coerceAtLeast(0))
}
