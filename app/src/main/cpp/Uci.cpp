#include "Uci.h"
#include <sstream>
#include <algorithm>
#include <cmath>
#include <chrono>
#include <limits>
using namespace std;
bool UciConnector::command(const string& line,ostream& out){
    if(state==State::Closed)return false;
    if(line.size()>65536)throw invalid_argument("Command too long");
    istringstream in(line);
    string cmd,t;
    if(!(in>>cmd))return true;
    if(cmd=="quit"){state=State::Closed;return false;}
    if(cmd=="uci"){
        out<<"id name Knight Stockfish bridge\nid author Knight project\noption name MultiPV type spin default 5 min 1 max 32\nuciok\n";
        state=State::Ready;
    }else if(state!=State::Ready)throw logic_error("Send uci first");
    else if(cmd=="isready")out<<"readyok\n";
    else if(cmd=="ucinewgame")game=Game{};
    else if(cmd=="rating"){
        int requested;
        if(!(in>>requested)||requested<400||requested>4000)throw invalid_argument("Invalid rating");
        rating=requested;
    }else if(cmd=="setoption"){
        int n;
        if(!(in>>t)||t!="name"||!(in>>t)||t!="MultiPV"||!(in>>t)||t!="value"||!(in>>n)||n<1||n>32)
            throw invalid_argument("Expected MultiPV value 1..32");
        pv=n;
    }else if(cmd=="position"){
        Game next;
        in>>t;
        if(t=="fen"){
            string f;
            for(int i=0;i<6;i++){if(!(in>>t))throw invalid_argument("Incomplete FEN");f+=t+" ";}
            next.board=Board::parse(f);next.keys={next.board.key()};next.initial=next.board.fen();
        }else if(t!="startpos")throw invalid_argument("Invalid position");
        if(in>>t){
            if(t!="moves")throw invalid_argument("Expected moves");
            while(in>>t)next.play(t);
        }
        game=std::move(next);
    }else if(cmd=="san"){
        if(!(in>>t))throw invalid_argument("Missing move");
        auto moves=game.board.legal();
        for(auto m:moves)if(m.uci()==t){out<<game.board.san(m,moves);return true;}
        throw invalid_argument("Illegal suggestion");
    }else if(cmd=="play"){
        if(!(in>>t))throw invalid_argument("Missing move");
        game.play(t);
    }else if(cmd=="go"){
        int depth;
        if(!(in>>t>>depth)||t!="depth"||depth<1||depth>5)throw invalid_argument("Expected depth 1..5");
        state=State::Searching;
        try{
            string pos="position fen "+game.initial;
            if(!game.moves.empty())pos+=" moves";
            for(const auto& move:game.moves)pos+=" "+move;
            fish.search(pos,rating,depth,pv,out);
        }catch(...){state=State::Ready;throw;}
        state=State::Ready;
    }else if(cmd=="state")out<<snapshot()<<'\n';
    else throw invalid_argument("Unknown command");
    return true;
}
void UciConnector::load(const string& data){
    if(state!=State::Ready)throw logic_error("Engine unavailable");
    game=Game::pgn(data);
}
string UciConnector::snapshot() const {
    ostringstream out;
    out<<game.board.s<<'|'<<game.board.fen()<<'|'<<game.status()<<'|'<<game.initial<<'|';
    for(auto m:game.board.legal())out<<m.uci()<<' ';
    out<<'|';
    for(auto& m:game.moves)out<<m<<' ';
    out<<'|';
    for(auto& m:game.names)out<<m<<' ';
    return out.str();
}
string UciConnector::request(const string& line){
    ostringstream out;
    if(line.rfind("pgn ",0)==0)load(line.substr(4));
    else if(line.find_first_of("\r\n")!=string::npos)throw invalid_argument("One command per request");
    else if(line.rfind("executable ",0)==0)fish.configure(line.substr(11));
    else command(line,out);
    return out.str();
}
void UciConnector::run(istream& in,ostream& out){
    vector<char> buffer(65538);
    while(out.good()){
        if(!in.getline(buffer.data(),static_cast<streamsize>(buffer.size()))){
            if(in.bad()||in.eof())break;
            in.clear();
            in.ignore(numeric_limits<streamsize>::max(),'\n');
            out<<"info string error Command too long\n"<<flush;
            continue;
        }
        try{if(!command(buffer.data(),out))break;}
        catch(const exception& e){out<<"info string error "<<e.what()<<'\n';}
        out.flush();
    }
}
