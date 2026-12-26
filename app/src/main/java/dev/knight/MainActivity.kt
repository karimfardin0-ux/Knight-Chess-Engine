package dev.knight

import android.app.*
import android.os.Bundle
import android.graphics.Color
import android.view.*
import android.widget.*
import java.util.concurrent.Executors

class MainActivity:Activity(){
    private lateinit var engine:Engine
    private val worker=Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("game",MODE_PRIVATE) }
    private var elo=1200
    private var cap=4
    private var helper=MoveHelper(true)
    @Volatile private var sequence=0
    private var busy=false
    private var hints=emptyList<Suggestion>()
    private lateinit var white:Button
    private lateinit var black:Button
    private lateinit var eloButton:Button
    private lateinit var play:Button
    private lateinit var status:TextView
    private lateinit var board:ChessBoard
    private lateinit var history:TextView
    private lateinit var strip:HorizontalScrollView
    private lateinit var candidates:LinearLayout
    private val mint=Color.rgb(146,229,193)
    private val dark=Color.rgb(15,27,32)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL}
    private fun label(s:String,size:Float,color:Int=Color.WHITE)=TextView(this).apply{
        text=s;textSize=size;setTextColor(color);setPadding(0,dp(5),0,dp(5))
    }
    private fun style(b:Button,on:Boolean){
        b.setTextColor(if(on)dark else Color.WHITE)
        b.background=android.graphics.drawable.GradientDrawable().apply{
            cornerRadius=dp(15).toFloat()
            setColor(if(on)mint else Color.rgb(40,55,62))
        }
    }
    private fun row(parent:LinearLayout)=LinearLayout(this).also{
        it.gravity=Gravity.CENTER_VERTICAL
        parent.addView(it,LinearLayout.LayoutParams(-1,-2))
    }
    private fun button(parent:LinearLayout,title:String,height:Int=46,action:()->Unit):Button{
        val b=Button(this).apply{
            text=title;textSize=14f;isAllCaps=false
            setPadding(dp(2),0,dp(2),0);minWidth=0;minimumWidth=0
            setOnClickListener{if(!busy)action()}
        }
        style(b,false)
        parent.addView(b,LinearLayout.LayoutParams(0,dp(height),1f).apply{setMargins(dp(2),dp(2),dp(2),dp(2))})
        return b
    }
    override fun onCreate(saved:Bundle?){
        super.onCreate(saved)
        engine=Engine(applicationInfo.nativeLibraryDir+"/libstockfish.so")
        elo=prefs.getInt("elo",1200);cap=prefs.getInt("cap",4)
        helper=MoveHelper(prefs.getBoolean("myWhite",true))
        val page=column()
        page.setBackgroundColor(dark)
        page.setOnApplyWindowInsetsListener { v,i ->
            v.setPadding(i.systemWindowInsetLeft+dp(10),i.systemWindowInsetTop+dp(4),i.systemWindowInsetRight+dp(10),i.systemWindowInsetBottom)
            i
        }
        val top=row(page)
        top.addView(label("My Side   ",16f,mint))
        white=button(top,"White"){select(true)}
        black=button(top,"Black"){select(false)}
        strip=HorizontalScrollView(this)
        history=label("",16f).apply{setSingleLine(true);setPadding(dp(6),dp(9),dp(6),dp(9))}
        strip.addView(history)
        page.addView(strip,LinearLayout.LayoutParams(-1,-2))
        val scroll=ScrollView(this)
        val root=column()
        scroll.addView(root)
        page.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        board=ChessBoard(this,::tap)
        orient(!helper.myWhite)
        root.addView(board,LinearLayout.LayoutParams(-1,-2))
        root.addView(label("MOVE HELPER    /    STOCKFISH 17.1",12f,mint))
        status=label("Loading…",16f)
        root.addView(status)
        candidates=row(root)
        play=button(row(root),"Play Suggested"){hints.firstOrNull()?.let{applyHint(it)}}
        play.visibility=View.GONE
        val quick=row(root)
        button(quick,"Undo"){board.pos?.let{if(it.moves.isNotEmpty())runCommand(helper.undo(it))}}
        button(quick,"Flip"){orient(!board.flipped)}
        eloButton=button(quick,"Elo $elo"){settings()}
        val more=row(root)
        button(more,"New game"){
            AlertDialog.Builder(this).setMessage("Start a new game?")
                .setPositiveButton("Start"){_,_->runCommand("ucinewgame")}.setNegativeButton("Cancel",null).show()
        }
        button(more,"Import PGN"){importGame()}
        button(more,"FEN"){
            val text=label(board.pos?.fen.orEmpty(),16f)
            text.setTextIsSelectable(true);text.setPadding(dp(20),dp(16),dp(20),dp(16))
            AlertDialog.Builder(this).setTitle("Current position").setView(text).setPositiveButton("Done",null).show()
        }
        button(row(root),"Settings"){settings()}
        root.setPadding(0,0,0,dp(20))
        setContentView(page)
        runCommand(prefs.getString("position","position startpos")!!)
    }
    private fun orient(flipped:Boolean){
        board.flipped=flipped;board.invalidate()
        style(white,helper.myWhite);style(black,!helper.myWhite)
        white.isSelected=helper.myWhite;black.isSelected=!helper.myWhite
    }
    private fun select(myWhite:Boolean){
        val changed=helper.myWhite!=myWhite
        helper=MoveHelper(myWhite)
        prefs.edit().putBoolean("myWhite",myWhite).apply()
        orient(!myWhite)
        if(changed)board.pos?.let{display(it)}
    }
    private fun clearHints(){
        hints=emptyList();candidates.removeAllViews()
        play.visibility=View.GONE;board.suggestion=null;board.invalidate()
    }
    private fun applyHint(h:Suggestion){
        val p=board.pos?:return
        if(helper.canApply(p,h,hints))runCommand("play "+h.move)
    }
    private fun display(p:Position){
        val ticket=++sequence
        clearHints()
        board.pos=p;board.selected="";board.invalidate()
        prefs.edit().putString("position",p.restore()).apply()
        history.text=p.history().ifBlank{"Move history"}
        strip.post { strip.fullScroll(View.FOCUS_RIGHT) }
        if(p.over){status.text=p.status;return}
        val policy=helper
        if(!policy.shouldAnalyze(p)){status.text="Enter opponent's move…";return}
        status.text="Finding suggestions…"
        val profile=Strength.profile(elo,cap)
        worker.execute {
            if(ticket!=sequence)return@execute
            try{
                val result=engine.suggestions(p,profile,policy)
                runOnUiThread {
                    if(ticket!=sequence || isDestroyed)return@runOnUiThread
                    hints=result
                    status.text="Suggested moves • "+(if(policy.myWhite)"White" else "Black")
                    board.suggestion=result.firstOrNull()?.move;board.invalidate()
                    result.forEachIndexed { i,h ->
                        val score=h.score?.let{v->
                            if(kotlin.math.abs(v)>29000)(if(v<0)"−M" else "M")+(30000-kotlin.math.abs(v))
                            else String.format(java.util.Locale.US,"%+.2f",v/100.0)
                        }.orEmpty()
                        val b=button(candidates,"#${i+1}  ${h.san}\n$score",58){applyHint(h)}
                        style(b,i==0)
                    }
                    play.visibility=View.VISIBLE
                    play.text="Play Suggested   •   "+result.first().san
                }
            }catch(e:Exception){runOnUiThread{
                if(ticket==sequence && !isDestroyed)status.text=e.message?:"Analysis unavailable"
            }}
        }
    }
    private fun runCommand(cmd:String){
        if(busy)return
        busy=true
        val ticket=++sequence
        clearHints()
        status.text="Updating…"
        worker.execute {
            try{
                val p=engine.update(cmd)
                runOnUiThread{if(!isDestroyed && ticket==sequence){busy=false;display(p)}}
            }catch(e:Exception){runOnUiThread{
                if(!isDestroyed && ticket==sequence){
                    busy=false
                    board.pos?.let{display(it)}
                    Toast.makeText(this,e.message?:"Invalid move",Toast.LENGTH_LONG).show()
                }
            }}
        }
    }
    private fun tap(square:String){
        val p=board.pos?:return
        if(busy||p.over)return
        val from=board.selected
        val options=if(from.isEmpty())emptyList() else p.legal.filter { it.startsWith(from+square) }
        when{
            options.size==1->runCommand("play "+options.first())
            options.size>1->AlertDialog.Builder(this).setTitle("Promote pawn")
                .setItems(arrayOf("Queen","Rook","Bishop","Knight")){_,i->
                    runCommand("play "+options.first{it.last()=="qrbn"[i]})
                }.show()
            else->{
                board.selected=if(from!=square&&p.legal.any{it.startsWith(square)})square else ""
                board.invalidate()
            }
        }
    }
    private fun settings(){
        val box=column()
        box.setPadding(dp(20),dp(8),dp(20),dp(8))
        box.addView(label("Knight v1.2.0   •   Move Helper",15f,mint))
        fun slider(title:String,minimum:Int,maximum:Int,step:Int,current:Int):SeekBar{
            val text=label("$title  $current",16f,mint)
            box.addView(text)
            val seek=SeekBar(this)
            seek.max=(maximum-minimum)/step
            seek.progress=(current-minimum)/step
            seek.setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(s:SeekBar,n:Int,user:Boolean){text.text="$title  "+(minimum+n*step)}
                override fun onStartTrackingTouch(s:SeekBar){}
                override fun onStopTrackingTouch(s:SeekBar){}
            })
            box.addView(seek,LinearLayout.LayoutParams(-1,dp(44)))
            return seek
        }
        val level=slider("Approximate Elo",400,2200,50,elo)
        val limit=slider("Search level",1,5,1,cap)
        box.addView(label("Stockfish 17.1  •  400–1300 simulated. Search level caps beginner depth and sets thinking time for native Elo.",13f))
        box.addView(label("Enter both colors manually. Tap a suggestion to play it. Scores are from your side.",14f))
        AlertDialog.Builder(this).setTitle("Game settings").setView(ScrollView(this).apply{addView(box)})
            .setPositiveButton("Apply"){_,_->
                elo=400+level.progress*50;cap=1+limit.progress
                prefs.edit().putInt("elo",elo).putInt("cap",cap).apply()
                eloButton.text="Elo $elo"
                board.pos?.let{display(it)}
            }.setNegativeButton("Cancel",null).show()
    }
    private fun importGame(){
        val input=EditText(this).apply{hint="1. e4 e5 2. Nf3 Nc6 *";minLines=4;maxLines=9}
        AlertDialog.Builder(this).setTitle("Replace game from PGN").setView(input)
            .setMessage("Paste one game. Moves are entered manually.")
            .setPositiveButton("Load"){_,_->runCommand("pgn "+input.text.toString())}
            .setNegativeButton("Cancel",null).show()
    }
    override fun onDestroy(){
        sequence++
        worker.execute { engine.close() }
        worker.shutdown()
        super.onDestroy()
    }
}
