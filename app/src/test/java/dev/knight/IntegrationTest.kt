package dev.knight
import org.junit.Assume.assumeTrue
import org.junit.Test

class IntegrationTest {
    @Test fun realStockfishThroughJni(){
        assumeTrue(System.getenv("KNIGHT_STOCKFISH")!=null)
        main()
        Engine().use { e ->
            for(level in listOf(400,1300,1320,2200)){
                val start=e.update("position startpos moves e2e4")
                check(e.suggestions(start,Strength.profile(level,3),MoveHelper(true)).isEmpty())
                val hints=e.suggestions(start,Strength.profile(level,3),MoveHelper(false))
                check(e.update("")==start && hints.size in 1..3)
                val line=hints.first()
                val next=e.update("play "+line.move)
                check(next.names.last()==line.san)
                check(line.move in start.legal && next.moves.last()==line.move && next.white)
            }
        }
    }
}
