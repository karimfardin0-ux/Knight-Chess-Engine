package dev.knight

import android.content.Context
import android.graphics.*
import android.view.*

class ChessBoard(context:Context,val tap:(String)->Unit):View(context){
    var pos:Position?=null
    var suggestion:String?=null
    var flipped=false
    var selected=""
    private val brush=Paint(Paint.ANTI_ALIAS_FLAG)
    private fun index(cell:Int):Int=if(flipped)63-cell else cell
    private fun name(n:Int)="abcdefgh"[n%8].toString()+(n/8+1)
    override fun onMeasure(w:Int,h:Int){
        val side=MeasureSpec.getSize(w).coerceAtMost((560*resources.displayMetrics.density).toInt())
        setMeasuredDimension(side,side)
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        if(e.action==MotionEvent.ACTION_UP && e.x>=0 && e.y>=0 && e.x<width && e.y<height){
            performClick()
            tap(name(index((7-(e.y*8/height).toInt())*8+(e.x*8/width).toInt())))
        }
        return true
    }
    override fun performClick():Boolean { super.performClick();return true }
    override fun onDraw(c:Canvas){
        val p=pos?:return
        val side=width/8f
        val last=p.moves.lastOrNull().orEmpty().take(4).chunked(2)
        for(row in 0..7)for(col in 0..7){
            val i=index((7-row)*8+col)
            val sq=name(i)
            val x=col*side
            val y=row*side
            val dark=(row+col)%2==1
            brush.style=Paint.Style.FILL
            brush.color=Color.parseColor(when{
                selected==sq -> "#F2B75E"
                sq in last -> if(dark)"#B4B16A" else "#E7D68C"
                dark -> "#649387"
                else -> "#DAE8DD"
            })
            c.drawRect(x,y,x+side,y+side,brush)
            brush.color=if(dark)Color.WHITE else Color.rgb(46,85,76)
            brush.textSize=side*.20f
            if(col==0)c.drawText(sq.substring(1),x+side*.03f,y+side*.20f,brush)
            if(row==7)c.drawText(sq.take(1),x+side*.84f,y+side*.96f,brush)
            if(selected.isNotEmpty()&&p.legal.any{it.startsWith(selected+sq)}){
                brush.color=0x80315249.toInt()
                val empty=p.cells[i]=='.'
                brush.style=if(empty)Paint.Style.FILL else Paint.Style.STROKE
                brush.strokeWidth=side*.07f
                c.drawCircle(x+side/2,y+side/2,side*(if(empty).14f else .44f),brush)
            }
            if(p.cells[i]!='.'){
                c.save()
                c.translate(x,y)
                c.scale(side/100,side/100)
                piece(c,p.cells[i])
                c.restore()
            }
        }
        if(selected.isEmpty())suggestion?.let { move ->
            fun center(j:Int):PointF {
                val n=index((move[j]-'a')+8*(move[j+1]-'1'))
                return PointF((n%8+.5f)*side,(7-n/8+.5f)*side)
            }
            val a=center(0);val b=center(2)
            val x=b.x-a.x;val y=b.y-a.y
            val len=kotlin.math.hypot(x,y)
            c.save();c.translate(a.x,a.y)
            c.rotate(Math.toDegrees(kotlin.math.atan2(y,x).toDouble()).toFloat())
            val tip=len-side*.10f
            val base=tip-side*.34f
            brush.color=0xDAE8791F.toInt()
            brush.style=Paint.Style.FILL
            c.drawPath(Path().apply{
                moveTo(side*.17f,-side*.07f);lineTo(base,-side*.07f)
                lineTo(base,-side*.22f);lineTo(tip,0f);lineTo(base,side*.22f)
                lineTo(base,side*.07f);lineTo(side*.17f,side*.07f);close()
            },brush)
            c.restore()
        }
    }
    private fun piece(c:Canvas,p:Char){
        val ink=Color.rgb(20,32,39)
        val paper=Color.rgb(255,252,237)
        val fill=if(p.isUpperCase())paper else ink
        val detail=if(p.isUpperCase())ink else paper
        brush.strokeJoin=Paint.Join.ROUND
        brush.strokeCap=Paint.Cap.ROUND
        brush.strokeWidth=3.3f
        fun polygon(vararg points:Int){
            val path=Path()
            path.moveTo(points[0].toFloat(),points[1].toFloat())
            for(j in 2 until points.size step 2)path.lineTo(points[j].toFloat(),points[j+1].toFloat())
            path.close()
            brush.style=Paint.Style.FILL
            brush.color=fill
            c.drawPath(path,brush)
            brush.style=Paint.Style.STROKE
            brush.color=ink
            c.drawPath(path,brush)
        }
        fun orb(x:Float,y:Float,r:Float){
            brush.style=Paint.Style.FILL
            brush.color=fill
            c.drawCircle(x,y,r,brush)
            brush.style=Paint.Style.STROKE
            brush.color=ink
            c.drawCircle(x,y,r,brush)
        }
        fun line(x:Float,y:Float,u:Float,v:Float){
            brush.color=detail
            c.drawLine(x,y,u,v,brush)
        }
        when(p.uppercaseChar()){
            'P'->{
                polygon(28,77,40,55,35,50,42,41,58,41,65,50,60,55,72,77)
                orb(50f,34f,14f)
            }
            'N'->{
                polygon(25,78,31,65,49,49,48,43,29,54,19,46,33,27,32,14,44,21,53,18,68,29,76,47,76,77)
                line(40f,32f,42f,32f)
                line(56f,25f,66f,41f)
                line(66f,41f,70f,61f)
            }
            'R'->{
                polygon(23,20,35,20,35,30,44,30,44,20,56,20,56,30,65,30,65,20,77,20,77,38,66,46,68,69,74,77,26,77,32,69,34,46,23,38)
                line(35f,43f,65f,43f)
            }
            'B'->{
                orb(50f,17f,5f)
                polygon(24,77,39,61,29,44,33,34,50,20,67,34,71,44,61,61,76,77)
                line(61f,31f,49f,44f)
                line(39f,58f,61f,58f)
            }
            'Q'->{
                polygon(24,76,33,63,16,30,39,48,33,23,46,42,50,16,56,42,68,23,62,48,84,30,67,63,76,76)
                for((x,y) in listOf(16 to 30,33 to 23,50 to 16,68 to 23,84 to 30))orb(x.toFloat(),y.toFloat(),4f)
                line(35f,61f,65f,61f)
            }
            'K'->{
                polygon(46,10,54,10,54,17,62,17,62,24,54,24,54,37,46,37,46,24,38,24,38,17,46,17)
                polygon(26,76,33,60,20,42,23,32,34,29,50,39,66,29,77,32,80,42,67,60,74,76)
                line(35f,59f,65f,59f)
                line(50f,40f,50f,53f)
            }
        }
        polygon(26,74,74,74,80,85,20,85)
        line(30f,77f,70f,77f)
    }
}
