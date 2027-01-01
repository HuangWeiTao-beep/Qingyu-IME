package org.qingyu.ime

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import kotlin.math.min

/** Draws only recent amplitude values. No samples or animation timer survive the panel. */
class SpeechMeter(context:Context,attrs:AttributeSet?=null):View(context,attrs){
    private val colors=Colors(context)
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply{strokeCap=Paint.Cap.ROUND}
    private val levels=FloatArray(15)
    private val density=resources.displayMetrics.density
    var illustrative=false
    private val idleWave=floatArrayOf(.07f,.16f,.3f,.5f,.35f,.19f,.32f,.64f,.57f,.36f,.19f,.12f,.26f,.15f,.06f)
    var recording=false
        set(value){field=value;invalidate()}
    fun push(level:Float){
        levels.copyInto(levels,1,0,levels.lastIndex)
        levels[0]=level.coerceIn(0f,1f)
        invalidate()
    }
    override fun onDraw(c:Canvas){
        val x=width*.5f
        val y=height*.5f
        val radius=min(y,50*density)
        paint.style=Paint.Style.FILL
        paint.color=colors.teal;paint.alpha=if(recording)40 else 20
        c.drawCircle(x,y,radius,paint)
        paint.color=Colors.ACCENT
        c.drawCircle(x,y,radius*.8f,paint)
        paint.style=Paint.Style.STROKE
        paint.color=colors.teal
        paint.strokeWidth=3*density
        val pitch=min((x-radius-22*density)/levels.size,7*density)
        if(pitch<=0f)return
        for(i in levels.indices){
            val offset=radius+12*density+i*pitch
            val level=if(recording)levels[i] else if(illustrative)idleWave[i] else 0f
            paint.alpha=if(illustrative && !recording)104 else ((if(recording)232 else 84)*(1f-i*.05f)).toInt()
            val half=level*radius*.56f+density
            c.drawLine(x-offset,y-half,x-offset,y+half,paint)
            c.drawLine(x+offset,y-half,x+offset,y+half,paint)
        }
    }
}
