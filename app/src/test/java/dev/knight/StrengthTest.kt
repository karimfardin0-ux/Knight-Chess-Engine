package dev.knight
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random
class StrengthTest {
    @Test fun cappedDepth(){
        assertEquals(1,Strength.profile(400,5).depth)
        assertEquals(3,Strength.profile(2200,3).depth)
        assertTrue(Strength.profile(600,5).mistake>Strength.profile(1800,5).mistake)
    }
    @Test fun latestDepthAndMate(){
        val lines=Strength.parse("""info depth 1 multipv 1 score cp 90 pv e2e4
info depth 2 multipv 1 score mate 2 nodes 400 pv a7a8q
info depth 2 multipv 2 score cp 120 pv d2d4
info depth 2 multipv 3 score mate -1 pv c2c3""")
        assertEquals(listOf("a7a8q","d2d4","c2c3"),lines.map{it.move})
        assertEquals("d2d4",Strength.choose(lines.take(2),Profile(2,1.0,1.0,2),Random(1)).move)
        assertEquals("a7a8q",Strength.choose(lines,Strength.profile(2200,5),Random(1)).move)
    }
    @Test fun startingPosition(){
        val p=Position.read("cells|fen w|Playing|start|a2a3 ||\n")
        assertTrue(p.white)
        assertTrue(p.moves.isEmpty())
        assertEquals(listOf("a2a3"),p.legal)
    }
    @Test fun blackStart(){
        val p=Position.read("cells|fen b|Playing|fen b - - 0 17||a7a6 e2e4 |a6 e4 ")
        assertEquals("17... a6 18. e4",p.history())
        assertEquals("position fen fen b - - 0 17 moves a7a6",p.restore(1))
    }
}
