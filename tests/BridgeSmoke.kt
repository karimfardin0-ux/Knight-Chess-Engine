package dev.knight

fun main() {
    Engine().use { e ->
        val start=e.update("position startpos")
        check(start.legal.size==20 && start.white && start.names.isEmpty())
        val p=e.update("play e2e4")
        check(!p.white && p.names.single()=="e4")
        check(e.suggestions(p,Strength.profile(1400,3),MoveHelper(true)).isEmpty())
        val hints=e.suggestions(p,Strength.profile(1400,3),MoveHelper(false))
        check(e.update("")==p && hints.size in 1..3)
        val line=hints.first()
        val q=e.update("play "+line.move)
        check(q.names.last()==line.san)
        check(q.white && q.moves.last()==line.move && line.move in p.legal)
        check(e.update(q.restore())==q)
        check(runCatching { e.update("pgn 1. e5") }.isFailure)
        check(e.update("")==q)
        val mate=e.update("pgn 1.f3 e5 2.g4 Qh4#")
        check(mate.over && mate.status=="Black wins by mate")
        val promotion=e.update("pgn [FEN \"7k/P7/8/8/8/8/8/4K3 w - - 0 1\"]\n*")
        check(promotion.legal.count{it.startsWith("a7a8")}==4)
        check(e.update("play a7a8n").over)
        println("JNI passed. Engine replied with "+line)
    }
}
