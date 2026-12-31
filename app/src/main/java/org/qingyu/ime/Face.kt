package org.qingyu.ime

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.widget.TextView

/** Original V4 paths rendered independently of the device's symbol fonts. */
@SuppressLint("ViewConstructor")
class Face(ctx:Context):TextView(ctx){
    private var icon:Drawable?=null
    private var angle=0f
    private var size=0
    private var circle=false
    var island=false
    var preview=false
    fun clearArt(){icon=null;invalidate()}
    fun art(id:Int,pixels:Int,angle:Float=0f,mic:Boolean=false){
        icon=context.getDrawable(id)?.mutate()
        size=pixels;this.angle=angle;circle=mic
        invalidate()
    }
    override fun onDraw(c:Canvas){
        if(preview){
            // The tip resizes during a single gesture. Center each new string directly.
            val label=text.toString()
            paint.color=currentTextColor
            val x=(width-paint.measureText(label))*.5f
            c.drawText(label,x,(height-paint.ascent()-paint.descent())*.5f,paint)
            return
        }
        val img=icon?:return super.onDraw(c)
        val side=minOf(size,width,height)
        val x=width*.5f;val y=height*.5f
        c.save()
        c.translate(x,y)
        if(circle){
            c.drawCircle(0f,0f,minOf(height*.45f,width*.48f,side*.9f),Paint(Paint.ANTI_ALIAS_FLAG).apply{color=0xff0d8b7c.toInt()})
        }
        if(island){
            val label="青屿"
            val p=paint
            val total=p.measureText(label)+side*1.4f
            val start=-total/2
            p.color=currentTextColor
            c.drawText(label,start+side*1.4f,-(p.ascent()+p.descent())/2,p)
            c.translate(start+side/2,0f)
        }
        c.rotate(angle)
        img.setTint(if(island)0xff098577.toInt() else currentTextColor)
        img.setBounds(-side/2,-side/2,side/2,side/2)
        img.draw(c)
        c.restore()
    }
}
