package dev.knight
import org.junit.Assert.*
import org.junit.Test

class TurnsTest {
    private val p=Position("","fen w","Playing","fen w",listOf("e2e4"),emptyList(),emptyList())
    private val hint=Suggestion("e2e4","e4",20)
    @Test fun onlyMySideReceivesSuggestions(){
        for(white in listOf(true,false)){
            val position=p.copy(fen=if(white)"fen w" else "fen b")
            val mine=MoveHelper(white)
            val theirs=MoveHelper(!white)
            assertTrue(mine.shouldAnalyze(position))
            assertFalse(theirs.shouldAnalyze(position))
            assertFalse(theirs.canApply(position,hint,listOf(hint)))
            assertTrue(mine.canApply(position,hint,listOf(hint)))
            assertFalse(mine.canApply(position,hint,emptyList()))
            assertFalse(mine.shouldAnalyze(position.copy(status="Stalemate")))
        }
    }
    @Test fun opponentTurnDoesNotEvenStartEngine(){
        Engine().use { engine ->
            assertTrue(engine.suggestions(p,Strength.profile(1500,4),MoveHelper(false)).isEmpty())
        }
    }
    @Test fun undoOnePly(){
        val game=p.copy(moves=listOf("e2e4","e7e5"))
        assertEquals("position fen fen w moves e2e4",MoveHelper(true).undo(game))
    }
}
