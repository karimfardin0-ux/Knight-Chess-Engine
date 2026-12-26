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
                val (next,line)=e.reply(start,Strength.profile(level,3))
                check(line.move in start.legal && next.moves.last()==line.move && next.white)
            }
        }
    }
}
