package org.qingyu.ime

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.*

/** The same WebP, crop and gradients as the HTML design. */
internal class Lake(private val lake:Bitmap,private val dark:Boolean,private val hero:Boolean,private val trial:Boolean=false):Drawable(){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val filter=ColorMatrixColorFilter(ColorMatrix().apply{
        setSaturation(if(dark)1.35f else 1.18f)
        if(dark)postConcat(ColorMatrix().apply{setScale(.45f,.5f,.59f,1f)})
    })
    override fun draw(c:Canvas){
        val w=bounds.width().toFloat()
        val h=bounds.height().toFloat()
        if(w==0f||h==0f)return
        c.save()
        c.translate(bounds.left.toFloat(),bounds.top.toFloat())
        val r=w*.059f
        c.clipPath(Path().apply{addRoundRect(0f,0f,w,h,r,r,Path.Direction.CW)})
        if(trial){
            val paper=if(dark)0xff1c2a2e.toInt() else Color.WHITE
            c.drawColor(paper)
            val band=min(h*.6f,w*.51f)
            c.clipRect(0f,h-band,w,h)
            val bh=max(w*lake.height/lake.width,band)
            val x=(w-bh*lake.width/lake.height)/2
            c.drawBitmap(lake,null,RectF(x,h-bh,w-x,h),p)
            p.shader=LinearGradient(0f,h-band,0f,h,
                intArrayOf(paper,paper and 0xccffffff.toInt(),paper),floatArrayOf(0f,.72f,1f),Shader.TileMode.CLAMP)
            c.drawRect(0f,h-band,w,h,p)
            p.shader=null
            c.restore()
            return
        }
        val scale=max(w*(if(hero)1.08f else 1f)/lake.width,h/lake.height)
        val left=(w-lake.width*scale)/2
        val y=(h-lake.height*scale)*(if(hero).45f else .5f)
        c.save()
        if(hero)c.scale(-1f,1f,w/2,h/2)
        p.colorFilter=filter
        c.drawBitmap(lake,null,RectF(left,y,w-left,y+lake.height*scale),p)
        c.restore()
        p.colorFilter=null
        fun wash(colors:List<Long>,stops:FloatArray?,side:Boolean=false){
            p.shader=LinearGradient(0f,0f,if(side)w else 0f,if(side)h*.12f else h,colors.map{it.toInt()}.toIntArray(),stops,Shader.TileMode.CLAMP)
            c.drawRect(0f,0f,w,h,p);p.shader=null
        }
        if(!hero){
            if(dark)c.drawColor(0x75112333) else wash(listOf(0x40ebf6f1,0xa8f1faf2,0x53ecf6ef),floatArrayOf(0f,.67f,1f))
        }else if(dark){
            wash(listOf(0x9c142950,0x80103b49),null)
            wash(listOf(0xff1e4644,0xd91a4249,0x3011274a),floatArrayOf(0f,.33f,.76f),true)
            p.color=0xfffffae3.toInt()
            p.shader=RadialGradient(w*.804f,h*.24f,w*.125f,0x42fffce0,0x00fffce0,Shader.TileMode.CLAMP)
            c.drawCircle(w*.804f,h*.24f,w*.125f,p)
            p.shader=null
            c.drawCircle(w*.804f,h*.24f,w*.031f,p)
            for((x,yy) in listOf(.91f to .18f,.68f to .13f,.58f to .25f))c.drawCircle(w*x,h*yy,w*.002f,p)
        }else{
            wash(listOf(0x0071c7bc,0xa371c7bc),floatArrayOf(.44f,1f))
            wash(listOf(0xffd1f2ea,0xeeddf6ed,0x88d8f3ed,0x00ccefe7),floatArrayOf(0f,.22f,.48f,.70f),true)
        }
        c.restore()
    }
    override fun setAlpha(a:Int){p.alpha=a}
    override fun setColorFilter(f:ColorFilter?){p.colorFilter=f}
    @Deprecated("Drawable") override fun getOpacity()=PixelFormat.TRANSLUCENT
}

/** A non-editable view. Tapping opens the actual system IME in a test editor. */
internal class KeyPreview(ctx:Context,private val ui:SettingsUI):View(ctx){
    private val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{textAlign=Paint.Align.CENTER}
    private val glyphs=mutableMapOf<Int,Drawable>()
    private val zh=ctx.prefs.getBoolean("defaultZh",ctx.prefs.getBoolean("zh",true)) && ctx.ready()
    private val nine=zh && ctx.prefs.getBoolean("nine",false)
    var percent=ctx.prefs.getInt("size",100)
    var radius=ctx.prefs.getInt("radius",8)
    override fun onMeasure(widthMeasureSpec:Int,heightMeasureSpec:Int){
        val w=MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w,(w*(.212f+.548f*percent/100)).roundToInt())
    }
    override fun onDraw(c:Canvas){
        val colors=Colors(context)
        val unit=width/100f
        val heightUnits=height/unit
        c.save();c.scale(unit,unit)
        val bg=ui.tone(0xdfeaeb,0x142627)
        p.color=bg;c.drawRoundRect(0f,0f,100f,heightUnits,5.4f,5.4f,p)
        fun icon(res:Int,x:Float,y:Float,side:Float,tint:Int=ui.ink){
            val img=glyphs.getOrPut(res){context.getDrawable(res)!!.mutate()}
            img.setTint(tint)
            c.save();c.translate(x-side/2,y-side/2);c.scale(side/100,side/100)
            img.setBounds(0,0,100,100);img.draw(c);c.restore()
        }
        val tools=listOf(R.drawable.ic_grid,R.drawable.ic_face,R.drawable.ic_mic,R.drawable.ic_cursor,R.drawable.ic_hide)
        p.color=ui.accent;c.drawCircle(50f,7.15f,5.25f,p)
        tools.forEachIndexed{i,id->icon(id,listOf(6.3f,25.5f,50f,74.5f,93.7f)[i],7.15f,5.9f,if(i==2)Color.WHITE else ui.ink)}
        val keyH=(heightUnits-21.2f)/4
        val rad=radius*.245f
        val marks=if(zh)"1234567890@#￥%&-+（）！？、：；“”" else "1234567890@#$%&-+()!?/:;_="
        var n=0
        fun text(t:String,x:Float,y:Float,size:Float,color:Int){
            p.textSize=size;p.color=color;c.drawText(t,x,y-(p.ascent()+p.descent())/2,p)
        }
        fun key(x:Float,w:Float,row:Int,title:String,id:Int=0,func:Boolean=false){
            val top=14.25f+row*(keyH+1.55f)
            val cy=top+keyH/2;val cx=x+w/2
            val enter=id==R.drawable.ic_enter
            p.color=colors.shade;c.drawRoundRect(x,top+.46f,x+w,top+keyH+.46f,rad,rad,p)
            p.color=when{enter->ui.accent;func->colors.secondary;else->colors.card}
            c.drawRoundRect(x,top,x+w,top+keyH,rad,rad,p)
            when{
                id!=0->icon(id,cx,cy,5.8f,if(enter)Color.WHITE else ui.ink)
                nine && row<3->{
                    text(title,cx,cy+.5f,if(func)4f else 4.6f,ui.ink)
                    if(!func)text((++n).toString(),x+w-2.6f,top+2.6f,2.7f,colors.muted)
                }
                row<3->{
                    text(title,cx,cy+.8f,6.3f,ui.ink)
                    text(marks[n++].toString(),x+w-2.1f,top+2.6f,2.7f,colors.muted)
                }
                title=="青屿"->{icon(R.drawable.ic_mount,cx-4.6f,cy,4.4f,ui.green);text(title,cx+2.5f,cy,3.45f,colors.muted)}
                else->text(title,cx,cy,if(title=="English"||title.contains('/'))3.45f else 4f,ui.ink)
            }
        }
        if(nine){
            p.color=colors.secondary
            c.drawRoundRect(1.35f,14.25f,16.3f,14.25f+3*keyH+3.1f,rad,rad,p)
            for(i in 0..2){
                text(listOf("！","？","、")[i],9f,14.25f+keyH/2+i*(keyH+1.55f),4.6f,ui.ink)
                for(j in 0..2)key(17.25f+j*22.25f,21.2f,i,NineKey.keys[i*3+j])
                key(84f,14.65f,i,listOf("","@","全键")[i],if(i==0)R.drawable.ic_del else 0,true)
            }
        }else{
            listOf("qwertyuiop","asdfghjkl","zxcvbnm").forEachIndexed{i,line->
                val left=listOf(1.35f,6.28f,16.1f)[i]
                line.forEachIndexed{j,ch->key(left+j*9.84f,8.76f,i,ch.toString())}
            }
            key(1.35f,13.6f,2,"",R.drawable.ic_shift,true)
            key(85.05f,13.6f,2,"",R.drawable.ic_del,true)
        }
        val texts=listOf("123","符",if(zh)"，" else ",",if(zh)"青屿" else "English",if(zh)"。" else ".",if(zh)"中/英" else "英/中","","")
        var x=1.35f
        listOf(1.35f,1f,.87f,3.6f,.87f,1.35f,1f,1.35f).forEachIndexed{i,v->
            val w=v*7.88f
            key(x,w,3,texts[i],when(i){6->R.drawable.ic_pages;7->R.drawable.ic_enter;else->0},i !in 2..4)
            if(i==2 || i==4)text(if(i==2)"…" else "～",x+w-2.4f,14.25f+3*(keyH+1.55f)+2.6f,2.7f,colors.muted)
            x+=w+1.08f
        }
        c.restore()
    }
}
