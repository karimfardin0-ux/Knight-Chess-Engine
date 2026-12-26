#include "Uci.h"
#include <stdexcept>
#include <iostream>
using namespace std;
int main(){
    UciConnector u;
    u.request("uci");
    u.request("position startpos moves e2e4");
    u.request("setoption name MultiPV value 5");
    for(int elo:{1300,1320,2200,400}){
        u.request("rating "+to_string(elo));
        auto text=u.request("go depth 2");
        bool native=elo>=1320;
        if(text.find(native?"knight native 1320":"knight sample 1320")==string::npos ||
           (!native && text.find("multipv 5 ")==string::npos))
            throw runtime_error("Unexpected UCI strength or MultiPV response: "+text);
        auto i=text.find("bestmove ");
        if(i==string::npos)throw runtime_error("No Stockfish bestmove");
        Game g;g.play("e2e4");
        g.play(text.substr(i+9,4));
        cout<<elo<<" "<<g.names.back()<<endl;
    }
}
