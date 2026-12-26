#pragma once
#include "Board.h"
#include "Stockfish.h"
#include <iostream>
class UciConnector {
    enum class State { Cold, Ready, Searching, Closed };
    State state=State::Cold;
    Game game;
    int pv=5;
    Stockfish fish;
    int rating=0;
public:
    bool command(const std::string& line,std::ostream& out);
    void run(std::istream& input,std::ostream& output);
    void load(const std::string& pgn);
    std::string snapshot() const;
    std::string request(const std::string& line);
};
