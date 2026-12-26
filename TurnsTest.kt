package dev.knight

import org.junit.Assert.*
import org.junit.Test

class TurnsTest {
    @Test fun helperOnlyMovesMySideAndWaitsForOpponent(){
        for(mine in listOf(true,false)){
            val t=Turns(Mode.ASSIST,mine)
            assertTrue(t.automatic(mine))
            assertFalse(t.automatic(!mine))
            assertFalse(t.automatic(mine,over=true))
            assertFalse(t.automatic(mine,paused=true))
        }
    }
    @Test fun versusAndLocal(){
        for(white in listOf(true,false)){
            val t=Turns(Mode.VERSUS,white)
            assertFalse(t.automatic(white))
            assertTrue(t.automatic(!white))
            assertFalse(Turns(Mode.LOCAL,true).automatic(white))
        }
    }
    @Test fun pairedUndoAndOpeningPause(){
        for(t in listOf(Turns(Mode.ASSIST,true),Turns(Mode.VERSUS,false))){
            assertEquals(2,t.undoCount(false,3))
            assertEquals(1,t.undoCount(false,1))
            assertEquals(0,t.undoCount(true,0))
            assertFalse(t.automatic(true,paused=true))
        }
        assertEquals(1,Turns(Mode.LOCAL,false).undoCount(true,4))
    }
}
