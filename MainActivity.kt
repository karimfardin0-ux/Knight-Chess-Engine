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
    private var turns=Turns(Mode.ASSIST,true)
    private var paused=false
    private var sequence=0
    private val segments=mutableListOf<Pair<Button,()->Boolean>>()
    private lateinit var resumeButton:Button
    private var busy=false
    private lateinit var board:ChessBoard
    private lateinit var status:TextView
    private lateinit var history:TextView
    private lateinit var meta:TextView
    private val mint=Color.rgb(146,229,193)
    private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
    private fun column()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;gravity=Gravity.CENTER_HORIZONTAL}
    private fun label(s:String,size:Float,color:Int=Color.WHITE)=TextView(this).apply{
        text=s;textSize=size;setTextColor(color);setPadding(0,dp(6),0,dp(6))
    }
    override fun onCreate(saved:Bundle?){
        super.onCreate(saved)
        engine=Engine(applicationInfo.nativeLibraryDir+"/libstockfish.so")
        elo=prefs.getInt("elo",1200)
        cap=prefs.getInt("cap",4)
        val legacy=prefs.getInt("side",0)
        val defaultMode=if(legacy==2)Mode.LOCAL else Mode.ASSIST
        turns=Turns(Mode.valueOf(prefs.getString("mode",defaultMode.name)!!),prefs.getBoolean("myWhite",legacy!=1))
        paused=prefs.getBoolean("paused",false)
        val page=column()
        val scroll=ScrollView(this)
        page.setBackgroundColor(Color.rgb(15,27,32))
        scroll.setBackgroundColor(Color.rgb(15,27,32))
        page.setOnApplyWindowInsetsListener { v,i ->
            v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom)
            i
        }
        val root=column()
        root.setPadding(dp(12),dp(10),dp(12),dp(24))
        scroll.addView(root)
        fun strip()=LinearLayout(this).also {
            it.gravity=Gravity.CENTER_VERTICAL
            it.setPadding(dp(10),0,dp(10),0)
            page.addView(it,LinearLayout.LayoutParams(-1,-2))
        }
        fun segment(row:LinearLayout,name:String,chosen:()->Boolean,action:()->Unit){
            val b=Button(this).apply {
                text=name;isAllCaps=false;textSize=14f
                setPadding(dp(3),0,dp(3),0)
                minimumWidth=0;minWidth=0
                setOnClickListener { if(!chosen())action() }
            }
            segments.add(b to chosen)
            row.addView(b,LinearLayout.LayoutParams(0,dp(48),1f).apply{setMargins(dp(2),dp(2),dp(2),dp(2))})
        }
        val colors=strip()
        colors.addView(label("My Side   ",16f,mint))
        segment(colors,"White",{turns.myWhite}){change(turns.copy(myWhite=true))}
        segment(colors,"Black",{!turns.myWhite}){change(turns.copy(myWhite=false))}
        val modes=strip()
        segment(modes,"My Side Helper",{turns.mode==Mode.ASSIST}){change(turns.copy(mode=Mode.ASSIST))}
        segment(modes,"Play vs Engine",{turns.mode==Mode.VERSUS}){change(turns.copy(mode=Mode.VERSUS))}
        meta=label("",14f)
        page.addView(meta)
        status=label("",16f,mint)
        page.addView(status)
        resumeButton=Button(this).apply{
            text="Resume engine";isAllCaps=false;visibility=View.GONE
            setOnClickListener { if(!busy)runCommand(board.pos?.restore()?:return@setOnClickListener) }
        }
        root.addView(resumeButton)
        page.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        paintControls()
        board=ChessBoard(this,::tap)
        board.flipped=prefs.getBoolean("flip",!turns.myWhite)
        root.addView(board,LinearLayout.LayoutParams(-1,-2))
        fun row(vararg items:Pair<String,()->Unit>){
            val strip=LinearLayout(this)
            root.addView(strip,LinearLayout.LayoutParams(-1,-2))
            for((name,action) in items){
                val button=Button(this).apply{
                    text=name;isAllCaps=false;textSize=14f
                    setTextColor(mint)
                    setPadding(0,0,0,0)
                    setOnClickListener { if(!busy)action() }
                }
                strip.addView(button,LinearLayout.LayoutParams(0,dp(50),1f))
            }
        }
        row("New game" to {
            AlertDialog.Builder(this).setMessage("Start a new game with your current settings?")
                .setPositiveButton("Start"){_,_->runCommand("ucinewgame")}.setNegativeButton("Cancel",null).show()
        },"Undo" to {undo()},"Flip" to {
            board.flipped=!board.flipped
            prefs.edit().putBoolean("flip",board.flipped).apply()
            board.invalidate()
        })
        row("Import PGN" to {importGame()},"Settings" to {settings()},"FEN" to {
            val text=label(board.pos?.fen.orEmpty(),16f)
            text.setTextIsSelectable(true);text.setPadding(dp(20),dp(16),dp(20),dp(16))
            AlertDialog.Builder(this).setTitle("Current position").setView(text).setPositiveButton("Done",null).show()
        })
        root.addView(label("M O V E S",12f,mint))
        history=label("",17f)
        history.setTextIsSelectable(true)
        root.addView(history)
        setContentView(page)
        runCommand(prefs.getString("position","position startpos")!!,paused)
    }
    private fun paintControls(){
        for((button,selected) in segments){
            val active=selected()
            button.isSelected=active
            button.setTextColor(if(active)Color.rgb(15,27,32) else Color.WHITE)
            button.background=android.graphics.drawable.GradientDrawable().apply{
                cornerRadius=dp(12).toFloat()
                setColor(if(active)mint else Color.rgb(40,55,62))
            }
        }
    }
    private fun change(next:Turns){
        if(next.myWhite!=turns.myWhite)board.flipped=!next.myWhite
        turns=next
        paintControls()
        prefs.edit().putString("mode",next.mode.name).putBoolean("myWhite",next.myWhite)
            .putBoolean("flip",board.flipped).apply()
        // Rebase on the displayed position, discarding any pending old-side reply.
        runCommand(board.pos?.restore()?:prefs.getString("position","position startpos")!!)
    }
    private fun engineTurn(p:Position)=turns.automatic(p.white,p.over)
    private fun show(p:Position,detail:String=""){
        board.pos=p;board.selected="";board.invalidate()
        history.text=p.history().ifBlank { "Starting position" }
        val turn=if(p.white)"White" else "Black"
        val mine=if(turns.myWhite)"White" else "Black"
        val other=if(turns.myWhite)"Black" else "White"
        val helper=turns.mode==Mode.ASSIST
        val waiting=paused && engineTurn(p)
        resumeButton.visibility=if(waiting)View.VISIBLE else View.GONE
        status.text=when{
            p.over->p.status
            waiting->"Paused • $turn to move"
            engineTurn(p)->"Stockfish is playing $turn…"
            helper->"Enter opponent’s move • $turn"
            else->"$turn to move"
        } + if(!p.over && p.status=="Check")" • Check" else ""
        meta.text=when(turns.mode){
            Mode.LOCAL->"Local • Two players"
            Mode.ASSIST->"Engine plays my $mine • Elo $elo"+detail
            Mode.VERSUS->"I play $mine • Engine $other • Elo $elo"
        }
        prefs.edit().putString("position",p.restore()).putBoolean("paused",waiting).apply()
    }
    private fun runCommand(cmd:String,hold:Boolean=false){
        val ticket=++sequence
        val policy=turns
        busy=true
        resumeButton.visibility=View.GONE
        status.text="Updating…"
        val profile=Strength.profile(elo,cap)
        worker.execute {
            try{
                val p=engine.update(cmd)
                runOnUiThread {
                    if(isDestroyed || ticket!=sequence)return@runOnUiThread
                    paused=hold && policy.automatic(p.white,p.over)
                    busy=policy.automatic(p.white,p.over,paused)
                    show(p)
                    if(busy)worker.execute {
                        try{
                            val (next,choice)=engine.reply(p,profile)
                            runOnUiThread {
                                if(!isDestroyed && sequence==ticket){
                                    busy=false
                                    show(next," • Depth "+choice.depth)
                                }
                            }
                        }catch(e:Exception){failed(ticket,e)}
                    }
                }
            }catch(e:Exception){failed(ticket,e)}
        }
    }
    private fun failed(ticket:Int,e:Exception){
        runOnUiThread {
            if(!isDestroyed && sequence==ticket){
                busy=false
                board.pos?.let{paused=engineTurn(it);show(it)}
                status.text=e.message?:"Engine error"
            }
        }
    }
    private fun undo(){
        val p=board.pos?:return
        if(p.moves.isEmpty())return
        runCommand(p.restore(p.moves.size-turns.undoCount(p.white,p.moves.size)),true)
    }
    private fun tap(square:String){
        val p=board.pos?:return
        if(busy||p.over||engineTurn(p))return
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
        val local=CheckBox(this).apply { text="Two players on this board";isChecked=turns.mode==Mode.LOCAL }
        box.addView(local)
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
        box.addView(label("Applies to this game. The engine moves immediately if it is its turn.",14f))
        AlertDialog.Builder(this).setTitle("Game settings").setView(ScrollView(this).apply{addView(box)})
            .setPositiveButton("Apply"){_,_->
                elo=400+level.progress*50;cap=1+limit.progress
                prefs.edit().putInt("elo",elo).putInt("cap",cap).apply()
                val mode=when{
                    local.isChecked->Mode.LOCAL
                    turns.mode==Mode.LOCAL->Mode.ASSIST
                    else->turns.mode
                }
                if(mode!=turns.mode)change(turns.copy(mode=mode)) else runCommand("",paused)
            }.setNegativeButton("Cancel",null).show()
    }
    private fun importGame(){
        val input=EditText(this).apply{hint="1. e4 e5 2. Nf3 Nc6 *";minLines=4;maxLines=9}
        AlertDialog.Builder(this).setTitle("Replace game from PGN").setView(input)
            .setMessage("Paste one game. The engine will reply on its turn.")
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
