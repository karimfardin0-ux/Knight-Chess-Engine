package dev.knight

enum class Mode { ASSIST, VERSUS, LOCAL }

data class Turns(val mode:Mode,val myWhite:Boolean) {
    fun automatic(white:Boolean,over:Boolean=false,paused:Boolean=false):Boolean {
        if(over || paused)return false
        return when(mode){
            Mode.ASSIST -> white==myWhite
            Mode.VERSUS -> white!=myWhite
            Mode.LOCAL -> false
        }
    }
    fun undoCount(white:Boolean,size:Int):Int =
        minOf(size,if(mode==Mode.LOCAL || automatic(white)) 1 else 2)
}
