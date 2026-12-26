#include "Uci.h"
#include <sstream>
#include <algorithm>
using namespace std;
static void expect(bool ok,const char* name){if(!ok)throw runtime_error(name);}
static int perft(const Board& b,int depth){
    if(!depth)return 1;
    int count=0;
    for(auto m:b.legal())count+=perft(b.after(m),depth-1);
    return count;
}
static bool has(const Board& b,string move){
    for(auto m:b.legal())if(m.uci()==move)return true;
    return false;
}
int main(){
    expect(perft(Board{},3)==8902,"start position perft");
    auto tricky=Board::parse("r3k2r/p1ppqpb1/bn2pnp1/3PN3/1p2P3/2N2Q1p/PPPBBPPP/R3K2R w KQkq - 0 1");
    expect(perft(tricky,2)==2039,"Kiwipete perft");
    auto game=Game::pgn("[Event \"Test\"]\n1.e4 {note} e5 2.Nf3 (2. Bc4 (2... b5)) Nc6 $1 3.Bb5 a6 4.Ba4 Nf6 5.O-O *");
    expect(game.board.s[6]=='K'&&game.board.s[5]=='R',"castle");
    expect(!has(Board::parse("4kr2/8/8/8/8/8/8/4K2R w K - 0 1"),"e1g1"),"through check");
    expect(!has(Board::parse("k3r3/8/8/3pP3/8/8/8/4K3 w - d6 0 2"),"e5d6"),"pinned en passant");
    auto ep=Game::pgn("1.e4 a6 2.e5 d5 3.exd6");
    expect(ep.board.s[35]=='.'&&ep.board.s[43]=='P',"en passant");
    auto promo=Game::pgn("[FEN \"7k/P7/8/8/8/8/8/4K3 w - - 0 1\"]\n1.a8=N");
    expect(promo.board.s[56]=='N',"underpromotion");
    expect(Game::pgn("1.f3 e5 2.g4 Qh4#").status()=="Black wins by mate","mate");
    expect(Game::pgn("1.Nf3 Nf6 2.Ng1 Ng8 3.Nf3 Nf6 4.Ng1 Ng8").status()=="Draw by repetition","repetition");
    UciConnector u;
    istringstream in("uci\nisready\nsetoption name MultiPV value 3\nposition startpos moves e2e4\ngo depth 2\n");
    ostringstream out;
    u.run(in,out);
    for(auto word:{"uciok","readyok","multipv 3","bestmove "})expect(out.str().find(word)!=string::npos,word);
    auto before=u.snapshot();
    try{u.request("position startpos moves e2e5");throw runtime_error("illegal move accepted");}catch(const invalid_argument&){}
    expect(before==u.snapshot(),"failed update changed board");
    cout<<"Native checks passed\n";
}
