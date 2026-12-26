package dev.knight

internal object Native {
    init { System.loadLibrary("knight") }
    external fun open():Long
    external fun send(handle:Long,command:String):String
    external fun close(handle:Long)
}
data class Position(val cells:String,val fen:String,val status:String,val start:String,
                    val legal:List<String>,val moves:List<String>,val names:List<String>) {
    val white get()=fen.split(" ")[1]=="w"
    val over get()=status!="Playing" && status!="Check"
    fun restore(n:Int=moves.size)="position fen $start moves "+moves.take(n).joinToString(" ")
    fun history():String {
        val f=start.split(" ")
        val offset=if(f[1]=="w")0 else 1
        return names.mapIndexed { i,m ->
            val num=f.last().toInt()+(i+offset)/2
            when {
                (i+offset)%2==0 -> "$num. $m"
                i==0 -> "$num... $m"
                else -> m
            }
        }.joinToString(" ")
    }
    companion object {
        fun read(s:String):Position {
            val f=s.trim().split('|')
            fun words(i:Int)=f[i].split(" ").filter { it.isNotBlank() }
            return Position(f[0],f[1],f[2],f[3],words(4),words(5),words(6))
        }
    }
}

// Confined to one worker. Closing is queued after the final search.
class Engine(private val executable:String?=null):AutoCloseable {
    private var handle=0L
    private fun send(cmd:String)=Native.send(handle,cmd)
    fun update(command:String):Position {
        if(handle==0L){
            handle=Native.open()
            executable?.let { send("executable "+it) }
            check(send("uci").contains("uciok"))
            check(send("isready").trim()=="readyok")
        }
        if(command.isNotEmpty())send(command)
        return Position.read(send("state"))
    }
    fun suggestions(pos:Position,profile:Profile,helper:MoveHelper):List<Suggestion>{
        if(!helper.shouldAnalyze(pos))return emptyList()
        send("rating "+profile.elo)
        send("setoption name MultiPV value "+profile.count)
        val raw=send("go depth "+profile.depth)
        val first=Strength.pick(raw,pos.legal,profile)
        val count=if(raw.startsWith("info string knight native "))3 else profile.count
        val scored=Strength.parse(raw,minOf(count,pos.legal.size)).ifEmpty { Strength.parse(raw) }
            .filter { it.move in pos.legal }
        return (listOf(first)+scored).distinctBy{it.move}.take(3).map { line ->
            Suggestion(line.move,send("san "+line.move),scored.find{it.move==line.move}?.cp)
        }
    }
    override fun close(){
        if(handle!=0L){ Native.close(handle);handle=0 }
    }
}
