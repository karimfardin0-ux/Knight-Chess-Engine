#pragma once
#include <string>
#include <chrono>
#include <iostream>

// Single-owner transport. All calls are serialized by the activity's executor.
class Stockfish {
    std::string path, pending;
#ifdef _WIN32
    void *process=nullptr,*reader=nullptr,*writer=nullptr;
#else
    int pid=-1,fd=-1;
#endif
    using Clock=std::chrono::steady_clock;
    Clock::time_point deadline;
    void start();
    void writeLine(const std::string& line);
    std::string readLine();
    void close() noexcept;
    int low=0,high=0;
public:
    Stockfish();
    ~Stockfish(){close();}
    Stockfish(const Stockfish&)=delete;
    Stockfish& operator=(const Stockfish&)=delete;
    void configure(const std::string& executable);
    void search(const std::string& position,int rating,int depth,int pv,std::ostream& output);
};
