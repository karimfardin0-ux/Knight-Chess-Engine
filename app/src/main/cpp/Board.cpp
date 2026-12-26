#include "Board.h"
#include <algorithm>
#include <sstream>
#include <cmath>
using namespace std;
static string square(int n){ return string(1,char('a'+n%8))+char('1'+n/8); }
string Move::uci() const { return square(a)+square(b)+(promo?string(1,promo):""); }
static bool light(char p){return p>='A'&&p<='Z';}
static bool inside(int x,int y){return x>=0&&x<8&&y>=0&&y<8;}
static const int dx[]={1,-1,0,0,1,1,-1,-1,2,2,-2,-2,1,1,-1,-1};
static const int dy[]={0,0,1,-1,1,-1,1,-1,1,-1,1,-1,2,-2,2,-2};
bool Board::attacked(int q,bool w) const {
    for(int d=0;d<16;d++)for(int n=1;n<=7;n++){
        int x=q%8+n*dx[d],y=q/8+n*dy[d];
        if(!inside(x,y))break;
        char p=s[8*y+x];
        if(p=='.'){if(d>=8)break;continue;}
        if(light(p)!=w)break;
        int t=toupper(p);
        if(d>=8){if(t=='N')return true;break;}
        if(t=='Q'||t==(d<4?'R':'B')||(n==1&&(t=='K'||(t=='P'&&d>=4&&dy[d]==(w?-1:1)))))return true;
        break;
    }
    return false;
}
bool Board::check(bool w) const {return attacked((int)s.find(w?'K':'k'),!w);}
Board Board::after(Move m) const {
    Board r=*this;
    int a=m.a,b=m.b,t=toupper(s[a]),dir=white?8:-8;
    r.ep=-1;
    r.half=(t=='P'||s[b]!='.')?0:half+1;
    r.full+=!white;
    if(t=='P'){
        if(b==ep)r.s[b-dir]='.';
        if(abs(b-a)==16)r.ep=a+dir;
    }
    if(t=='K'){
        r.rights&=white?12:3;
        if(abs(a-b)==2){
            int rook=b>a?a+3:a-4;
            r.s[(a+b)/2]=s[rook];r.s[rook]='.';
        }
    }
    for(int i:{a,b}){
        if(i==7)r.rights&=~1;
        if(i==0)r.rights&=~2;
        if(i==63)r.rights&=~4;
        if(i==56)r.rights&=~8;
    }
    r.s[b]=m.promo?(white?char(toupper(m.promo)):m.promo):s[a];
    r.s[a]='.';r.white=!white;
    return r;
}
vector<Move> Board::legal() const {
    vector<Move> out;
    out.reserve(40);
    for(int a=0;a<64;a++){
        if(s[a]=='.'||light(s[a])!=white)continue;
        int t=toupper(s[a]),x=a%8,y=a/8;
        auto add=[&](int b){
            if(after({a,b}).check(white))return;
            if(t=='P'&&(b<8||b>=56)){
                for(char p:string("qrbn"))out.push_back({a,b,p});
            }else out.push_back({a,b});
        };
        if(t=='P'){
            int f=white?8:-8;
            if(s[a+f]=='.'){
                add(a+f);
                if(y==(white?1:6)&&s[a+2*f]=='.')add(a+2*f);
            }
            for(int i:{-1,1})if(x+i>=0&&x+i<8){
                int b=a+f+i;
                if(b==ep||(s[b]!='.'&&light(s[b])!=white))add(b);
            }
            continue;
        }
        if(t=='K'&&a==(white?4:60)&&!check(white)){
            for(int i:{1,-1}){
                int mask=(i==1?1:2)*(white?1:4);
                if((rights&mask)&&s[a+i]=='.'&&s[a+2*i]=='.'&&(i==1||s[a-3]=='.')&&
                   !after({a,a+i}).check(white))add(a+2*i);
            }
        }
        for(int d=t=='N'?8:t=='B'?4:0;d<(t=='N'?16:t=='R'?4:8);d++){
            for(int n=1;n<=7;n++){
                int X=x+n*dx[d],Y=y+n*dy[d];
                if(!inside(X,Y))break;
                int b=X+8*Y;
                if(s[b]!='.'&&light(s[b])==white)break;
                add(b);
                if(s[b]!='.'||t=='K'||t=='N')break;
            }
        }
    }
    return out;
}
string Board::san(Move m,const vector<Move>& list) const {
    string z;
    int a=m.a,b=m.b,t=toupper(s[a]);
    bool capture=s[b]!='.'||(t=='P'&&b==ep);
    if(t=='K'&&abs(a-b)==2)z=b>a?"O-O":"O-O-O";
    else{
        if(t!='P'){
            z+=char(t);
            bool other=false,file=false,rank=false;
            for(auto u:list)if(u.a!=a&&u.b==b&&s[u.a]==s[a]){
                other=true;file|=u.a%8==a%8;rank|=u.a/8==a/8;
            }
            if(other&&(!file||rank))z+=square(a)[0];
            if(file)z+=square(a)[1];
        }else if(capture)z+=square(a)[0];
        if(capture)z+='x';
        z+=square(b);
        if(m.promo){z+='=';z+=char(toupper(m.promo));}
    }
    auto r=after(m);
    if(r.check(r.white))z+=r.legal().empty()?"#":"+";
    return z;
}
string Board::fen() const {
    ostringstream o;
    for(int y=7;y>=0;y--){
        int n=0;
        for(int x=0;x<8;x++){
            char p=s[y*8+x];
            if(p=='.')n++;
            else{if(n)o<<n;n=0;o<<p;}
        }
        if(n)o<<n;
        if(y)o<<'/';
    }
    o<<(white?" w ":" b ");
    if(!rights)o<<'-';
    for(int i=0;i<4;i++)if(rights&(1<<i))o<<"KQkq"[i];
    o<<' '<<(ep<0?"-":square(ep))<<' '<<half<<' '<<full;
    return o.str();
}
static void requireRule(bool ok){if(!ok)throw invalid_argument("Invalid FEN");}
Board Board::parse(const string& fen){
    Board b;
    istringstream in(fen);
    string layout,side,c,e,extra;
    requireRule(bool(in>>layout>>side>>c>>e>>b.half>>b.full)&&!(in>>extra));
    requireRule(b.half>=0&&b.half<1000000&&b.full>0&&b.full<1000000&&(side=="w"||side=="b"));
    b.white=side=="w"; b.s.assign(64,'.');
    int x=0,y=7;
    for(char p:layout){
        if(p=='/'){requireRule(x==8&&y>0);--y;x=0;}
        else if(p>='1'&&p<='8')x+=p-'0';
        else{
            requireRule(x<8&&string("prnbqkPRNBQK").find(p)!=string::npos);
            requireRule((y!=0&&y!=7)||toupper(p)!='P');
            b.s[8*y+x++]=p;
        }
        requireRule(x<=8);
    }
    requireRule(!y&&x==8);
    for(char k:{'K','k'})requireRule(count(b.s.begin(),b.s.end(),k)==1);
    requireRule(!b.check(!b.white));
    b.rights=0;
    if(c!="-")for(char p:c){
        auto j=string("KQkq").find(p);
        requireRule(j<4);
        int base=j<2?0:56;
        requireRule(b.s[base+4]==(base?'k':'K')&&b.s[base+(j%2?0:7)]==(base?'r':'R'));
        b.rights|=1<<j;
    }
    if(e!="-"){
        requireRule(e.size()==2&&e[0]>='a'&&e[0]<='h'&&e[1]==(b.white?'6':'3'));
        b.ep=e[0]-'a'+8*(e[1]-'1');
        requireRule(b.s[b.ep]=='.'&&b.s[b.ep+(b.white?-8:8)]==(b.white?'p':'P'));
    }
    return b;
}
string Board::key() const {
    int target=-1;
    if(ep>=0)for(auto m:legal())if(m.b==ep&&toupper(s[m.a])=='P')target=ep;
    return s+char(white)+char(rights)+char(target+1);
}
bool Board::bare() const {
    int minor=0,color=-1;
    bool knight=false;
    for(int i=0;i<64;i++)switch(toupper(s[i])){
        case 'K':case '.':break;
        case 'N':knight=true;minor++;break;
        case 'B':{
            int c=(i%8+i/8)%2;
            if(color>=0&&color!=c)return false;
            color=c;minor++;break;
        }
        default:return false;
    }
    return minor<2||!knight;
}
string Game::status() const {
    bool check=board.check(board.white);
    if(board.legal().empty())return check?(board.white?"Black wins by mate":"White wins by mate"):"Stalemate";
    if(board.bare())return "Draw by material";
    if(board.half>=100)return "Draw by fifty moves";
    if(count(keys.begin(),keys.end(),keys.back())>=3)return "Draw by repetition";
    return check?"Check":"Playing";
}
static string clean(string s){
    replace(s.begin(),s.end(),'0','O');
    while(!s.empty()&&string("+#?!").find(s.back())!=string::npos)s.pop_back();
    return s;
}
void Game::play(string token,bool algebraic){
    auto list=board.legal();
    for(auto m:list)if(token==m.uci()||(algebraic&&clean(board.san(m,list))==clean(token))){
        moves.push_back(m.uci());names.push_back(board.san(m,list));
        board=board.after(m);keys.push_back(board.key());return;
    }
    string display=token.substr(0,30);
    for(char& ch:display)if(ch<32||ch>126)ch='?';
    throw invalid_argument("Illegal move at ply "+to_string(moves.size()+1)+": "+display);
}
Game Game::pgn(const string& data){
    if(data.size()>65536)throw invalid_argument("PGN too large");
    Game g;
    string body;
    int variation=0;
    for(size_t i=0;i<data.size();i++){
        char p=data[i];
        if(p=='{'||p==';'||p=='['){
            auto j=data.find(p=='{'?'}':p==';'?'\n':']',i+1);
            if(j==string::npos){if(p==';')break;throw invalid_argument("Unclosed PGN field");}
            if(p=='['&&!variation){
                string tag=data.substr(i+1,j-i-1);
                if(tag.rfind("FEN ",0)==0){
                    auto a=tag.find('"'),b=tag.rfind('"');
                    requireRule(a<b);
                    g.board=Board::parse(tag.substr(a+1,b-a-1));g.keys={g.board.key()};g.initial=g.board.fen();
                }
            }
            body+=' ';i=j;
        }else if(p=='('){variation++;body+=' ';}
        else if(p==')'){if(--variation<0)throw invalid_argument("Unexpected )");}
        else if(!variation)body+=p;
    }
    if(variation)throw invalid_argument("Unclosed variation");
    istringstream in(body);
    string t;
    while(in>>t){
        if(t=="e.p.")continue;
        t=t.substr(0,t.find('$'));
        auto dot=t.find_last_of('.');
        if(dot!=string::npos)t.erase(0,dot+1);
        if(t.empty())continue;
        if(t=="*"||t=="1-0"||t=="0-1"||t=="1/2-1/2")break;
        if(g.moves.size()>=600)throw invalid_argument("Maximum 600 plies");
        g.play(t,true);
    }
    if(g.moves.empty()&&g.board.fen()==Board().fen()&&body.find('*')==string::npos)
        throw invalid_argument("No PGN moves");
    return g;
}

