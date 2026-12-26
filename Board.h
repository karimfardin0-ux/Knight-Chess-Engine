#pragma once
#include <string>
#include <vector>
#include <stdexcept>
#include <cctype>
struct Move {
    int a,b;
    char promo=0;
    std::string uci() const;
};
struct Board {
    std::string s="RNBQKBNRPPPPPPPP................................pppppppprnbqkbnr";
    bool white=true;
    int rights=15, ep=-1, half=0, full=1;
    bool attacked(int q,bool byWhite) const;
    bool check(bool side) const;
    Board after(Move m) const;
    std::vector<Move> legal() const;
    std::string san(Move m,const std::vector<Move>& moves) const;
    std::string fen() const;
    std::string key() const;
    bool bare() const;
    static Board parse(const std::string& fen);
};
struct Game {
    Board board; std::string initial=board.fen();
    std::vector<std::string> moves, names, keys={board.key()};
    void play(std::string token,bool algebraic=false);
    std::string status() const;
    static Game pgn(const std::string& data);
};

