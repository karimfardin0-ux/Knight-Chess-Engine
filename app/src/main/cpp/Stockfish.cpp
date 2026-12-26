#include "Stockfish.h"
#include <cstdlib>
#include <stdexcept>
#include <sstream>
#include <algorithm>
#include <thread>
#ifdef _WIN32
#define NOMINMAX
#include <windows.h>
#else
#include <unistd.h>
#include <poll.h>
#include <sys/wait.h>
#include <sys/socket.h>
#include <cerrno>
#include <signal.h>
#endif
using namespace std;
static void ensure(bool ok,const char* msg){if(!ok)throw runtime_error(msg);}
Stockfish::Stockfish(){
#ifndef __ANDROID__
    if(auto e=getenv("KNIGHT_STOCKFISH"))path=e;
#endif
}
void Stockfish::configure(const string& executable){
    ensure(!executable.empty(),"Missing Stockfish path");
    close();path=executable;
}
void Stockfish::close() noexcept{
#ifdef _WIN32
    if(writer)CloseHandle(writer);
    if(reader)CloseHandle(reader);
    if(process){
        if(WaitForSingleObject(process,250)==WAIT_TIMEOUT)TerminateProcess(process,1);
        CloseHandle(process);
    }
    reader=writer=process=nullptr;
#else
    if(fd>=0)::close(fd);
    fd=-1;
    if(pid>0){
        int status;
        for(int n=0;n<25;n++){
            int r=waitpid(pid,&status,WNOHANG);
            if(r==pid||(r<0&&errno==ECHILD)){pid=-1;break;}
            this_thread::sleep_for(chrono::milliseconds(10));
        }
        if(pid>0){
            kill(pid,SIGKILL);
            while(waitpid(pid,&status,0)<0&&errno==EINTR){}
            pid=-1;
        }
    }
#endif
    pending.clear();low=high=0;
}
void Stockfish::start(){
    if(low>0)return;
    ensure(!path.empty(),"Configure Stockfish first (KNIGHT_STOCKFISH on desktop)");
#ifdef _WIN32
    SECURITY_ATTRIBUTES a{sizeof(a),nullptr,TRUE};
    HANDLE in=nullptr,out=nullptr;
    ensure(CreatePipe(&in,&writer,&a,0),"Stockfish input pipe");
    if(!CreatePipe(&reader,&out,&a,0)){CloseHandle(in);throw runtime_error("Stockfish output pipe");}
    SetHandleInformation(reader,HANDLE_FLAG_INHERIT,0);
    SetHandleInformation(writer,HANDLE_FLAG_INHERIT,0);
    STARTUPINFOA si{};si.cb=sizeof(si);si.dwFlags=STARTF_USESTDHANDLES;
    si.hStdInput=in;si.hStdOutput=si.hStdError=out;
    PROCESS_INFORMATION pi{};
    string cmd="\""+path+"\"";
    bool ok=CreateProcessA(path.c_str(),cmd.data(),nullptr,nullptr,TRUE,CREATE_NO_WINDOW,nullptr,nullptr,&si,&pi);
    CloseHandle(in);CloseHandle(out);
    ensure(ok,"Cannot launch Stockfish");
    CloseHandle(pi.hThread);process=pi.hProcess;
#else
    int pair[2];
    ensure(socketpair(AF_UNIX,SOCK_STREAM|SOCK_CLOEXEC,0,pair)==0,"Stockfish socketpair");
    const char* exe=path.c_str();
    char* const argv[]={const_cast<char*>(exe),nullptr};
    pid=fork();
    if(pid==0){
        ::close(pair[0]);
        if(dup2(pair[1],0)<0||dup2(pair[1],1)<0||dup2(pair[1],2)<0)_exit(126);
        if(pair[1]>2)::close(pair[1]);
        execv(exe,argv);
        _exit(127);
    }
    ::close(pair[1]);fd=pair[0];
    ensure(pid>0,"Cannot launch Stockfish");
#endif
    writeLine("uci");
    bool named=false,limit=false,multi=false;
    while(true){
        auto s=readLine();
        if(s=="uciok")break;
        if(s.rfind("id name Stockfish",0)==0)named=true;
        if(s.rfind("option name UCI_LimitStrength ",0)==0)limit=true;
        if(s.rfind("option name MultiPV ",0)==0)multi=true;
        if(s.rfind("option name UCI_Elo ",0)==0){
            istringstream tokens(s);
            string t;
            while(tokens>>t){
                if(t=="min")tokens>>low;
                if(t=="max")tokens>>high;
            }
        }
    }
    ensure(named&&limit&&multi&&low>0&&high>=low,"Stockfish strength options missing");
    writeLine("setoption name Threads value 1");
    writeLine("setoption name Hash value 16");
    writeLine("setoption name Skill Level value 20");
}
void Stockfish::writeLine(const string& line){
    string bytes=line+"\n";
    for(size_t offset=0;offset<bytes.size();){
        ensure(Clock::now()<deadline,"Stockfish write timeout");
#ifdef _WIN32
        DWORD n=0;
        ensure(WriteFile(writer,bytes.data()+offset,DWORD(bytes.size()-offset),&n,nullptr)&&n,"Stockfish write failed");
#else
        auto n=send(fd,bytes.data()+offset,bytes.size()-offset,MSG_NOSIGNAL|MSG_DONTWAIT);
        if(n<0&&(errno==EAGAIN||errno==EINTR)){
            pollfd item{fd,POLLOUT,0};poll(&item,1,50);continue;
        }
        ensure(n>0,"Stockfish write failed");
#endif
        offset+=n;
    }
}
string Stockfish::readLine(){
    for(;;){
        ensure(Clock::now()<deadline,"Stockfish response timeout");
        auto e=pending.find('\n');
        if(e!=string::npos){
            string s=pending.substr(0,e);pending.erase(0,e+1);
            if(!s.empty()&&s.back()=='\r')s.pop_back();
            return s;
        }
        ensure(pending.size()<65536,"Oversized Stockfish response");
        char buf[8192];
#ifdef _WIN32
        DWORD available=0,n=0;
        ensure(PeekNamedPipe(reader,nullptr,0,nullptr,&available,nullptr),"Stockfish exited");
        if(!available){this_thread::sleep_for(chrono::milliseconds(2));continue;}
        ensure(ReadFile(reader,buf,sizeof(buf),&n,nullptr)&&n,"Stockfish read failed");
#else
        pollfd item{fd,POLLIN,0};
        int r=poll(&item,1,100);
        if(!r||(r<0&&errno==EINTR))continue;
        ensure(r>0,"Stockfish poll failed");
        auto n=recv(fd,buf,sizeof(buf),0);
        if(n<0&&errno==EINTR)continue;
        ensure(n>0,"Stockfish exited. Check ABI, executable and networks");
#endif
        pending.append(buf,n);
    }
}
void Stockfish::search(const string& position,int rating,int depth,int pv,ostream& output){
    try{
        deadline=Clock::now()+chrono::seconds(20);
        start();
        bool native=rating>=low;
        writeLine(string("setoption name UCI_LimitStrength value ")+(native?"true":"false"));
        if(native)writeLine("setoption name UCI_Elo value "+to_string(min(high,rating)));
        writeLine("setoption name MultiPV value "+to_string(native?3:pv));
        // Keep earlier high-strength analysis out of shallow beginner searches.
        writeLine("ucinewgame");
        writeLine("isready");
        while(readLine()!="readyok"){}
        writeLine(position);
        output<<"info string knight "<<(native?"native":"sample")<<" "<<low<<" "<<high<<"\n";
        // Native play leaves move choice and skill depth to Stockfish.
        writeLine(native?"go movetime "+to_string(300+depth*260):"go depth "+to_string(depth)+" movetime 1800");
        for(;;){
            auto line=readLine();
            if(line.rfind("info depth ",0)==0)output<<line<<"\n";
            if(line.rfind("bestmove ",0)==0){output<<line<<"\n";break;}
        }
    }catch(...){close();throw;}
}
