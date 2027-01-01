package org.qingyu.ime

import android.app.Activity
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.*
import android.graphics.drawable.*
import android.text.TextUtils
import android.util.TypedValue
import android.view.*
import android.widget.*
import kotlin.math.*

/** Dimensions are in the demo's 393-wide design grid. Wide windows center the form. */
abstract class SettingsUI:Activity(){
    protected val density get()=resources.displayMetrics.density
    protected val unit get()=min(resources.configuration.screenWidthDp.coerceAtLeast(320),480)*density/393f
    protected fun px(n:Number)=(n.toFloat()*unit).roundToInt()
    protected var dark=false
    fun tone(day:Int,night:Int)=(if(dark)night else day) or Color.BLACK
    val ink get()=tone(0x1e302f,0xedf7f6)
    val green get()=tone(0x087d70,0x6ee0ca)
    val accent=0xff098577.toInt()
    protected val bg get()=tone(0xf4f7f7,0x101b1e)
    protected val paper get()=tone(0xffffff,0x1c2a2e)
    protected val muted get()=tone(0x687c7a,0xb1c2c1)
    protected val soft get()=tone(0xe9efee,0x293b40)
    protected val dim get()=tone(0x9aaaa9,0x819799)
    protected val line get()=tone(0xe9eeee,0x2d3c40)
    protected val danger get()=tone(0xcc473d,0xff958c)
    protected val tint get()=tone(0xdff4ef,0x224843)
    protected val lake by lazy{BitmapFactory.decodeResource(resources,R.drawable.qy_lake)}
    protected fun shape(color:Int,r:Int=20)=GradientDrawable().apply{setColor(color);cornerRadius=px(r).toFloat()}
    protected fun col()=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
    protected fun row()=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
    protected fun View.pad(x:Int,y:Int=x){setPadding(px(x),px(y),px(x),px(y))}
    protected fun LinearLayout.put(v:View,w:Int=-1,h:Int=-2,weight:Float=0f,top:Int=0,left:Int=0){
        addView(v,LinearLayout.LayoutParams(w,h,weight).apply{topMargin=px(top);leftMargin=px(left)})
    }
    protected fun LinearLayout.space(weight:Float=1f){put(Space(this@SettingsUI),0,0,weight)}
    protected fun txt(value:String,size:Number=16,color:Int=ink,bold:Boolean=false,center:Boolean=false)=TextView(this).apply{
        text=value;includeFontPadding=false
        setTextColor(color)
        setTextSize(TypedValue.COMPLEX_UNIT_PX,px(size)*resources.configuration.fontScale.coerceIn(.9f,1.35f))
        gravity=if(center)Gravity.CENTER else Gravity.START or Gravity.CENTER_VERTICAL
        if(bold)typeface=Typeface.create(Typeface.SANS_SERIF,700,false)
    }
    protected fun image(icon:Int,color:Int=ink)=ImageView(this).apply{
        setImageResource(icon)
        if(color!=0)setColorFilter(color)
        scaleType=ImageView.ScaleType.FIT_CENTER
    }
    protected fun View.tap(name:String?=null,fn:()->Unit){
        if(name!=null)contentDescription=name
        isFocusable=true
        foreground=RippleDrawable(ColorStateList.valueOf(0x240d8278),null,shape(Color.WHITE,12))
        setOnClickListener{fn()}
    }
    protected fun iconButton(icon:Int,name:String,fn:()->Unit)=image(icon).apply{pad(9);tap(name,fn)}
    protected fun action(label:String,secondary:Boolean=false,red:Boolean=false,id:Int=0,fn:()->Unit):LinearLayout{
        val button=row()
        val fg=if(secondary)ink else Color.WHITE
        button.minimumHeight=px(49)
        button.gravity=Gravity.CENTER
        button.background=shape(when{red->0xffc74942.toInt();secondary->soft;else->accent},16)
        if(id!=0)button.put(image(id,fg),px(20),px(20))
        button.put(txt(label,16,fg,center=true),-2,left=if(id==0)0 else 8)
        button.tap(label,fn)
        return button
    }
    protected fun LinearLayout.heading(title:String,top:Int=20){
        put(txt(title,14,muted).apply{letterSpacing=.03f;setPadding(px(14),0,0,px(9))},top=top)
    }
    protected fun LinearLayout.hintLine(t:String){
        put(txt(t,13.5f,muted).apply{pad(14,9);setLineSpacing(0f,1.15f)})
    }
    protected fun LinearLayout.card(top:Int=0,init:LinearLayout.()->Unit):LinearLayout{
        val box=col().apply{background=shape(paper);clipToOutline=true;init()}
        put(box,top=top)
        return box
    }
    private fun blend(a:Int,b:Int,f:Float)=Color.rgb(
        (Color.red(a)*(1-f)+Color.red(b)*f).roundToInt(),
        (Color.green(a)*(1-f)+Color.green(b)*f).roundToInt(),
        (Color.blue(a)*(1-f)+Color.blue(b)*f).roundToInt())
    protected fun tile(icon:Int,title:String="",large:Boolean=false):View{
        val base=when(icon){
            R.drawable.qy_kbd->0x0b9985
            R.drawable.qy_style->0x8f70d3
            R.drawable.ic_mic->0x4084de
            R.drawable.qy_board->0xd78936
            R.drawable.qy_box->0x3987d3
            R.drawable.qy_audio->0x478ed2
            R.drawable.qy_book->0x14978c
            R.drawable.qy_shield->0x4a9f66
            R.drawable.qy_info->0x6a80a7
            R.drawable.qy_github->0x435764
            R.drawable.qy_chat->0xbb7dd8
            R.drawable.qy_note->0x6896bc
            else->0x0c8e80
        } or Color.BLACK
        val fg=if(dark)blend(base,Color.WHITE,.5f) else base
        val v=if(icon==0)txt(title,14,fg,true,true) else image(icon,fg).apply{pad(if(large)13 else 7)}
        v.background=shape(blend(paper,base,if(dark).25f else .11f),if(large)15 else 11)
        return v
    }
    protected fun LinearLayout.item(title:String,icon:Int=0,value:String="",sub:String="",mono:String="",color:Int=ink,
                                  tail:View?=null,chevron:Boolean=true,external:Boolean=false,fn:(()->Unit)?=null):LinearLayout{
        val hasTile=icon!=0||mono.isNotEmpty()
        if(childCount>0)addView(View(this@SettingsUI).apply{setBackgroundColor(line)},
            LinearLayout.LayoutParams(-1,max(1,px(.7f))).apply{leftMargin=px(if(hasTile)64 else 16);rightMargin=px(16)})
        val r=row()
        r.minimumHeight=px(56)
        r.pad(15,10)
        if(hasTile)r.put(tile(icon,mono),px(34),px(34))
        val labels=col()
        labels.put(txt(title,16,color).apply{maxLines=2;ellipsize=TextUtils.TruncateAt.END})
        if(sub.isNotEmpty())labels.put(txt(sub,13,muted),top=3)
        r.put(labels,0,-2,1f,left=if(hasTile)14 else 0)
        if(value.isNotEmpty())r.put(txt(value,14,if(value.contains("已就绪")||value=="下载")green else muted).apply{
            if(value=="下载"){pad(12,6);background=shape(tint,16)}
        },-2,left=6)
        if(tail!=null)r.put(tail,-2,-2,left=6)
        else if(fn!=null && chevron)r.put(image(if(external)R.drawable.qy_ext else R.drawable.qy_right,dim),px(17),px(17),left=6)
        if(fn!=null)r.tap(title,fn)
        put(r)
        return r
    }
    protected fun LinearLayout.toggle(key:String,title:String,sub:String="",default:Boolean=true,change:(Boolean)->Unit){
        val on=prefs.getBoolean(key,default)
        val track=FrameLayout(this@SettingsUI).apply{
            minimumWidth=px(46);minimumHeight=px(27);background=shape(if(on)accent else dim,15)
            pad(3)
            addView(View(context).apply{background=shape(Color.WHITE,12);elevation=px(1).toFloat()},
                FrameLayout.LayoutParams(px(21),px(21),Gravity.CENTER_VERTICAL or if(on)Gravity.END else Gravity.START))
        }
        val r=item(title,sub=sub,tail=track){change(!on)}
        r.contentDescription=if(sub.isBlank())title else "$title，$sub"
        r.accessibilityDelegate=object:View.AccessibilityDelegate(){
            override fun onInitializeAccessibilityNodeInfo(host:View,info:android.view.accessibility.AccessibilityNodeInfo){
                super.onInitializeAccessibilityNodeInfo(host,info)
                info.className="android.widget.Switch";info.isCheckable=true;info.isChecked=on
            }
        }
    }
    protected fun LinearLayout.tabs(names:List<String>,active:Int,art:List<Int> = emptyList(),top:Int=0,fn:(Int)->Unit){
        val bar=row().apply{background=shape(soft,14);pad(4)}
        names.forEachIndexed{i,t->
            val fg=if(active==i)green else ink
            val b=row().apply{gravity=Gravity.CENTER;minimumHeight=px(39);isSelected=active==i}
            if(i==active)b.background=shape(paper,11)
            if(art.isNotEmpty())b.put(image(art[i],fg),px(16),px(16))
            b.put(txt(t,14,fg,center=true),-2,left=if(art.isEmpty())0 else 5)
            b.tap(t){fn(i)}
            bar.put(b,0,-2,1f)
        }
        put(bar,top=top)
    }
    protected fun LinearLayout.slider(title:String,key:String,min:Int,max:Int,step:Int,default:Int,unitLabel:String,update:(Int)->Unit){
        val current=prefs.getInt(key,default).coerceIn(min,max)
        val value=txt("$current$unitLabel",14,green)
        val group=col().apply{pad(16,10)}
        val r=row().apply{put(txt(title),0,-2,1f);put(value,-2)}
        group.put(r)
        val seek=object:SeekBar(this@SettingsUI){
            private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
            override fun onDraw(c:Canvas){
                val y=height/2f
                val l=paddingLeft.toFloat()
                val r=(width-paddingRight).toFloat()
                val x=l+(r-l)*progress/this.max.coerceAtLeast(1)
                val radius=unit*2.65f
                paint.color=soft
                c.drawRoundRect(l,y-radius,r,y+radius,radius,radius,paint)
                paint.color=accent
                c.drawRoundRect(l,y-radius,x,y+radius,radius,radius,paint)
                c.drawCircle(x,y,11.8f*unit,paint)
                paint.color=Color.WHITE
                c.drawCircle(x,y,9.4f*unit,paint)
            }
        }.apply{
            this.max=(max-min)/step;progress=(current-min)/step
            contentDescription=title
            thumb=shape(Color.WHITE,12).apply{setSize(px(23),px(23));setStroke(px(2),accent)}
            thumbTintList=null
            pad(12,1)
            setOnSeekBarChangeListener(object:SeekBar.OnSeekBarChangeListener{
                override fun onProgressChanged(bar:SeekBar,p:Int,fromUser:Boolean){
                    if(!fromUser)return
                    val number=min+p*step
                    value.text="$number$unitLabel";update(number)
                    prefs.edit().putInt(key,number).apply()
                }
                override fun onStartTrackingTouch(bar:SeekBar){}
                override fun onStopTrackingTouch(bar:SeekBar){}
            })
        }
        group.put(seek,-1,px(43));put(group)
    }
    protected var modal:Dialog?=null
    @Suppress("ClickableViewAccessibility")
    protected fun sheet(title:String,floating:Boolean=false,init:LinearLayout.(Dialog)->Unit){
        modal?.dismiss()
        val dialog=Dialog(this,android.R.style.Theme_Material_Light_Dialog_NoActionBar)
        modal=dialog
        val body=col().apply{pad(17,12)}
        val head=row()
        val handle=View(this).apply{background=shape(dim,3)}
        body.addView(handle,LinearLayout.LayoutParams(px(37),px(4)).apply{gravity=Gravity.CENTER_HORIZONTAL})
        head.put(txt(title,19,ink,true),0,-2,1f)
        head.put(iconButton(R.drawable.qy_close,"关闭"){dialog.dismiss()}.apply{background=shape(soft,20)},px(36),px(36))
        body.put(head,top=8)
        val content=col()
        content.init(dialog)
        body.put(ScrollView(this).apply{addView(content);isVerticalScrollBarEnabled=false},-1,-2,1f,10)
        body.background=shape(bg,23).apply{if(!floating){
            val a=px(23).toFloat();cornerRadii=floatArrayOf(a,a,a,a,0f,0f,0f,0f)
        }}
        dialog.setContentView(body)
        dialog.setOnDismissListener{if(modal===dialog)modal=null}
        val win=dialog.window!!
        win.setBackgroundDrawable(ColorDrawable(0))
        win.setDimAmount(.33f)
        win.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        win.setGravity(if(floating)Gravity.CENTER else Gravity.BOTTOM)
        if(floating){
            var startX=0f;var startY=0f
            val drag=View.OnTouchListener{_,event->
                val p=win.attributes
                when(event.actionMasked){
                    MotionEvent.ACTION_DOWN->{startX=event.rawX-p.x;startY=event.rawY-p.y}
                    MotionEvent.ACTION_MOVE->{
                        val dx=max(0,(resources.displayMetrics.widthPixels-body.width)/2)
                        val dy=max(0,(resources.displayMetrics.heightPixels-body.height)/2-px(38))
                        p.x=(event.rawX-startX).roundToInt().coerceIn(-dx,dx)
                        p.y=(event.rawY-startY).roundToInt().coerceIn(-dy,dy)
                        win.attributes=p
                    }
                }
                true
            }
            head.setOnTouchListener(drag);handle.setOnTouchListener(drag)
        }
        dialog.show()
        win.setLayout(px(if(floating)358 else 393),-2)
    }
    protected fun confirm(title:String,detail:String,verb:String="删除",fn:()->Unit){
        sheet(title){dialog->
            hintLine(detail)
            val buttons=row()
            buttons.put(action("取消",true){dialog.dismiss()},0,-2,1f)
            buttons.put(action(verb,red=true){dialog.dismiss();fn()},0,-2,1f,left=10)
            put(buttons,top=8)
        }
    }
    protected fun toast(t:String)=Toast.makeText(this,t,Toast.LENGTH_SHORT).show()
}
