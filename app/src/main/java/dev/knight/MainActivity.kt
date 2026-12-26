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
    private var side=0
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
        side=prefs.getInt("side",0)
        val scroll=ScrollView(this)
        scroll.setBackgroundColor(Color.rgb(15,27,32))
        scroll.setOnApplyWindowInsetsListener { v,i ->
            v.setPadding(i.systemWindowInsetLeft,i.systemWindowInsetTop,i.systemWindowInsetRight,i.systemWindowInsetBottom)
            i
        }
        val root=column()
        root.setPadding(dp(12),dp(10),dp(12),dp(24))
        scroll.addView(root)
        root.addView(label("♞   K N I G H T",22f,mint))
        meta=label("",14f)
        root.addView(meta)
        status=label("",18f,mint)
        root.addView(status)
        board=ChessBoard(this,::tap)
        board.flipped=prefs.getBoolean("flip",false)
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
        setContentView(scroll)
        runCommand(prefs.getString("position","position startpos")!!)
    }
    private fun engineTurn(p:Position)=side!=2 && p.white==(side==1)
    private fun show(p:Position,detail:String=""){
        board.pos=p;board.selected="";board.invalidate()
        history.text=p.history().ifBlank { "Tap a piece to begin" }
        val turn=if(p.white)"White" else "Black"
        status.text=when{
            p.over->p.status
            engineTurn(p)->"Knight is thinking…"
            p.status=="Check"->"$turn in check"
            else->"$turn to move"
        }
        meta.text=if(side==2)"Local  •  Two players" else "Elo $elo  •  You play "+(if(side==0)"White" else "Black")+detail
        prefs.edit().putString("position",p.restore()).apply()
    }
    private fun runCommand(cmd:String){
        if(busy)return
        busy=true
        status.text="Updating…"
        val profile=Strength.profile(elo,cap)
        worker.execute {
            try {
                val p=engine.update(cmd)
                val needsMove=!p.over && engineTurn(p)
                runOnUiThread {
                    if(!isDestroyed){ show(p);busy=needsMove }
                }
                if(needsMove){
                    val (next,choice)=engine.reply(p,profile)
                    runOnUiThread {
                        if(!isDestroyed){show(next,"  •  Depth "+choice.depth);busy=false}
                    }
                }
            }catch(e:Exception){
                runOnUiThread {
                    if(!isDestroyed){
                        busy=false
                        board.pos?.let{show(it)}
                        status.text=e.message?:"Engine error"
                    }
                }
            }
        }
    }
    private fun undo(){
        val p=board.pos?:return
        if(p.moves.isEmpty())return
        val n=if(side==2||engineTurn(p))1 else 2
        runCommand(p.restore((p.moves.size-n).coerceAtLeast(0)))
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
        val mode=Spinner(this)
        mode.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,
            arrayOf("Play White","Play Black","Two players"))
        mode.setSelection(side)
        box.addView(mode,LinearLayout.LayoutParams(-1,-2))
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
                if(side!=mode.selectedItemPosition)board.flipped=mode.selectedItemPosition==1
                side=mode.selectedItemPosition
                prefs.edit().putInt("elo",elo).putInt("cap",cap).putInt("side",side).putBoolean("flip",board.flipped).apply()
                runCommand("")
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
        worker.execute { engine.close() }
        worker.shutdown()
        super.onDestroy()
    }
}
