package dev.knight

import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

class StockfishTest {
    private val rows="""info depth 2 seldepth 4 multipv 1 score cp 35 nodes 204 nps 2000 pv e2e4 e7e5
info depth 2 seldepth 4 multipv 2 score cp -175 nodes 204 pv b2b4
info depth 3 seldepth 6 multipv 1 score cp 56 nodes 440 pv e2e4
bestmove b2b4 ponder d7d5"""
    @Test fun nativeRespectsBestmove(){
        val p=Strength.profile(1700,5).copy(mistake=0.0,temperature=0.01)
        assertEquals("b2b4",Strength.pick("info string knight native 1320 3190\n"+rows,listOf("e2e4","b2b4"),p).move)
    }
    @Test fun beginnerUsesCompleteIteration(){
        val p=Strength.profile(400,5).copy(mistake=1.0)
        val move=Strength.pick("info string knight sample 1320 3190\n"+rows,listOf("e2e4","b2b4"),p,Random(9))
        assertEquals(Line("b2b4",-175,2),move)
    }
    @Test fun beginnerCurve(){
        val low=Strength.profile(400,5)
        val high=Strength.profile(1300,5)
        assertTrue(low.temperature>high.temperature && low.count>high.count && low.depth<high.depth)
        assertEquals(1320,Strength.profile(1320,4).elo)
    }
    @Test(expected=IllegalArgumentException::class) fun rejectsIllegalBestmove(){
        Strength.pick("info string knight native 1320 3190\n"+rows,listOf("g1f3"),Strength.profile(1800,5))
    }
}
