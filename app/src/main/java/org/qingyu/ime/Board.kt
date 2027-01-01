package org.qingyu.ime

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.util.TypedValue
import android.text.SpannableString
import android.text.style.RelativeSizeSpan
import android.text.style.ForegroundColorSpan
import android.os.SystemClock
import android.text.TextUtils
import android.view.*
import android.view.KeyEvent.*
import android.widget.*
import kotlin.math.*

class Board(val ime:Keyboard){
    private val metrics get()=ime.resources.displayMetrics
    private fun dp(n:Int)=(n*metrics.density).roundToInt()
    val root=object:FrameLayout(ime){
        override fun dispatchTouchEvent(event:MotionEvent):Boolean{
            if(event.actionMasked==MotionEvent.ACTION_DOWN||event.actionMasked==MotionEvent.ACTION_POINTER_DOWN){
                if(ime.prefs.getBoolean("buzz",true))performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                if(ime.prefs.getBoolean("sound",false)){
                    val audio=ime.getSystemService(android.media.AudioManager::class.java)
                    if(audio.ringerMode==android.media.AudioManager.RINGER_MODE_NORMAL)
                        audio.playSoundEffect(android.media.AudioManager.FX_KEYPRESS_STANDARD,ime.prefs.getInt("volume",25)/100f)
                }
            }
            return super.dispatchTouchEvent(event)
        }
    }
    private val box=LinearLayout(ime).apply{orientation=1}
    private val tip=Face(ime).apply{gravity=Gravity.CENTER;preview=true;includeFontPadding=false;elevation=dp(7).toFloat();visibility=View.GONE}
    private var h=dp(316)
    private var small=false
    private var fg=0
    private var key=0
    private var bg=0
    private var aux=0
    private var teal=0
    private var gray=0
    private val accent=Colors.ACCENT
    private lateinit var colors:Colors
    private var dialog:LinearLayout?=null
    private var bar:LinearLayout?=null
    private var tools:LinearLayout?=null
    private var abc=mutableMapOf<Char,TextView>()
    private var caps:TextView?=null
    private var copy:TextView?=null
    private var cut:TextView?=null
    private var voiceStatus:TextView?=null
    private var voiceDraft:TextView?=null
    private var meter:SpeechMeter?=null
    private var transcript:ScrollView?=null
    private var lastVoiceMode=""
    private var repeat:Runnable?=null
    private var spaceKey:TextView?=null
    private var toolColor=0
    private var dim=0
    private var shade=0
    private val w get()=min(metrics.widthPixels,dp(445))
    private fun u(f:Float)=(w*f/100).roundToInt()
    private val keys get()=ime.mode=="keys" || ime.mode=="numbers"
    private fun face(color:Int):LayerDrawable{
        val depth=max(1,u(.36f))
        val radius=ime.prefs.getInt("radius",8).coerceIn(0,16)
        // Inset the painted key only. The full cell belongs to the touch target.
        val x=u(.43f)
        val y=u(.54f)
        return LayerDrawable(arrayOf(round(shade,radius),round(color,radius))).apply{
            setLayerInset(0,x,y+depth,x,y);setLayerInset(1,x,y,x,y+depth)
        }
    }
    private fun icon(v:Face,s:String){
        fun pic(id:Int,p:Float=5.8f,angle:Float=0f,mic:Boolean=false)=v.art(id,u(p),angle,mic)
        when(s){
            "⚙"->pic(R.drawable.ic_grid)
            "☺"->pic(R.drawable.ic_face)
            "语音"->pic(R.drawable.ic_mic,5.6f,0f,true)
            "‹Ⅰ›"->pic(R.drawable.ic_cursor)
            "⌄"->pic(if(v.contentDescription=="展开候选")R.drawable.ic_down else R.drawable.ic_hide)
            "⇧"->pic(if(ime.mode=="edit")R.drawable.ic_dir else R.drawable.ic_shift,5.8f,if(ime.mode=="edit")-90f else 0f)
            "⇪"->pic(R.drawable.ic_caps)
            "⌫"->pic(if(ime.mode=="edit")R.drawable.ic_erase else R.drawable.ic_del)
            "↵"->pic(R.drawable.ic_enter)
            "⇦"->pic(R.drawable.ic_dir,5.6f,180f)
            "⇨"->pic(R.drawable.ic_dir,5.6f)
            "⇩"->pic(R.drawable.ic_dir,5.6f,90f)
            "⇤"->pic(R.drawable.ic_jump,6f,180f)
            "⇥"->pic(R.drawable.ic_jump,6f)
            "⌨"->pic(R.drawable.ic_smallkbd,7f)
            "❐"->pic(R.drawable.ic_pages,7f)
            "清理"->pic(R.drawable.ic_sweep,5.5f)
            "＋"->pic(R.drawable.ic_plus,5.5f)
            "‹"->pic(R.drawable.ic_back,5.5f)
            "★","☆"->pic(R.drawable.ic_pin,5f,35f)
        }
    }
    private var symbolTab=0
    private fun row()=LinearLayout(ime).apply{gravity=Gravity.CENTER}
    private fun col()=row().apply{orientation=1}
    private fun round(color:Int,r:Int=7)=GradientDrawable().apply{setColor(color);cornerRadius=dp(r).toFloat()}
    private fun LinearLayout.add(v:View,w:Float=1f,gap:Int=0){
        val p=if(orientation==0)LinearLayout.LayoutParams(0,-1,w) else LinearLayout.LayoutParams(-1,0,w)
        p.setMargins(gap,gap,gap,gap)
        addView(v,p)
    }
    private fun label(s:String,sz:Int=16,color:Int=fg)=Face(ime).apply{
        text=s;setTextSize(TypedValue.COMPLEX_UNIT_PX,w*sz/393f*(if(small).87f else 1f));setTextColor(color)
        gravity=Gravity.CENTER;includeFontPadding=false;maxLines=1;ellipsize=TextUtils.TruncateAt.END
    }
    private fun LinearLayout.btn(s:String,w:Float=1f,sz:Int=16,fill:Int=0,color:Int=fg,
        gap:Int=0,r:Int=8,hint:String=s,go:()->Unit):TextView{
        val v=label(s,sz,color)
        v.contentDescription=hint
        if(fill!=0)v.background=if(keys&&gap==2)face(fill) else round(fill,r)
        if(w!=5f && ime.mode!="candidates" && ime.mode!="symbols" && ime.mode!="emoji" && ime.mode!="kaomoji")icon(v,s)
        if(s=="‹" && ime.mode in listOf("candidates","symbols"))icon(v,s)
        if(s=="‹" && hint==s)v.contentDescription="返回"
        v.isSoundEffectsEnabled=false;v.setOnClickListener{go()}
        add(v,w,if(keys && gap==2)0 else dp(gap));return v
    }
    private fun palette(){
        colors=Colors(ime)
        bg=colors.surface;aux=colors.secondary;fg=colors.ink;key=colors.card
        gray=colors.muted;teal=colors.teal;toolColor=colors.tools;dim=gray;shade=colors.shade
        box.background=round(bg,0).apply{
            if(!small){val radius=u(5.2f).toFloat();cornerRadii=floatArrayOf(radius,radius,radius,radius,0f,0f,0f,0f)}
        }
    }
    init{
        root.addView(box,FrameLayout.LayoutParams(-1,h))
        root.addView(tip,FrameLayout.LayoutParams(dp(53),dp(57)))
    }
    fun stop(){
        repeat?.let{mainThread.removeCallbacks(it)};repeat=null;tip.visibility=View.GONE
        dialog?.let{root.removeView(it)}
        dialog=null
    }
    fun drawBoard(){
        inSheet=false
        stop()
        nineRail=null;retry=null;spaceKey=null
        box.removeAllViews();abc.clear();caps=null;copy=null;cut=null;bar=null;tools=null
        voiceStatus=null;voiceDraft=null;meter=null;transcript=null
        small=metrics.widthPixels>metrics.heightPixels || metrics.widthPixels<dp(348)
        palette()
        val ratio=.82f
        h=min(dp(336),min((metrics.widthPixels*ratio).toInt(),(metrics.heightPixels*.52f).toInt())).coerceAtLeast(dp(176))
        val scale=ime.prefs.getInt("size",100).coerceIn(80,120)
        if(scale!=100)h=(h*scale/100).coerceIn(dp(166),max(dp(166),(metrics.heightPixels*.57f).toInt()))
        val field=ime.draftField
        val floatingHeight=if(field==null)0 else min(dp(170),(metrics.heightPixels*.31f).toInt())
        val gap=if(field==null)0 else dp(if(small)6 else 12)
        box.layoutParams=FrameLayout.LayoutParams(-1,h).apply{topMargin=floatingHeight+2*gap}
        val side=if(keys)u(.45f) else dp(3)
        box.setPadding(side,0,side,if(keys&&!small)u(3.6f) else dp(3))
        when(ime.mode){
            "edit"->editing()
            "clips","phrases"->library()
            "emoji","symbols","kaomoji"->tiles()
            "voice"->voice()
            "candidates"->expanded()
            else->keyboard()
        }
        if(field!=null)draftWindow(field,floatingHeight,gap)
    }
    fun applyFloatingInsets(out:android.inputmethodservice.InputMethodService.Insets){
        val window=dialog?:return
        if(!root.isAttachedToWindow || window.width==0)return
        val xy=IntArray(2)
        box.getLocationInWindow(xy)
        out.contentTopInsets=xy[1]
        out.visibleTopInsets=xy[1]
        out.touchableInsets=android.inputmethodservice.InputMethodService.Insets.TOUCHABLE_INSETS_REGION
        out.touchableRegion.set(xy[0],xy[1],xy[0]+box.width,xy[1]+box.height)
        window.getLocationInWindow(xy)
        out.touchableRegion.op(xy[0],xy[1],xy[0]+window.width,xy[1]+window.height,android.graphics.Region.Op.UNION)
    }
    @SuppressLint("ClickableViewAccessibility")
    private fun draftWindow(field:DraftField,height:Int,gap:Int){
        val title=if(ime.editingPhrase<0)"新建常用语" else "编辑常用语"
        val compact=height<dp(135)
        val card=col().apply{
            background=round(key,20).apply{setStroke(1,aux)}
            elevation=dp(6).toFloat()
            accessibilityPaneTitle=title
            isClickable=true
            setPadding(dp(10),0,dp(10),dp(if(compact)7 else 12))
        }
        dialog=card
        val width=min(dp(382),(metrics.widthPixels*.9f).roundToInt())
        root.addView(card,FrameLayout.LayoutParams(width,height,Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{topMargin=gap})
        fun move(x:Float,y:Float){
            val left=(root.width-card.width)/2f
            val maxX=(left-dp(3)).coerceAtLeast(0f)
            val maxY=(root.height-card.height-gap-dp(3)).toFloat().coerceAtLeast(0f)
            field.offsetX=x.coerceIn(-maxX,maxX)
            field.offsetY=y.coerceIn(-gap*.75f,maxY)
            card.translationX=field.offsetX;card.translationY=field.offsetY
        }
        card.addOnLayoutChangeListener{_,_,_,_,_,_,_,_,_->move(field.offsetX,field.offsetY)}
        val head=row()
        card.addView(head,LinearLayout.LayoutParams(-1,dp(if(compact)42 else 56)))
        head.btn("取消",color=gray){ime.endDraft(false)}
        val handle=col()
        handle.addView(View(ime).apply{background=round(aux,3)},LinearLayout.LayoutParams(dp(36),dp(4)))
        handle.addView(label(title,17).apply{setTypeface(typeface,Typeface.BOLD)},LinearLayout.LayoutParams(-1,dp(if(compact)29 else 34)))
        head.add(handle,2.1f)
        var dx=0f;var dy=0f
        handle.setOnTouchListener{_,event->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN->{dx=event.rawX-field.offsetX;dy=event.rawY-field.offsetY}
                MotionEvent.ACTION_MOVE->move(event.rawX-dx,event.rawY-dy)
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL->root.requestLayout()
            }
            true
        }
        head.btn("保存",fill=accent,color=Color.WHITE,gap=if(compact)4 else 8,r=20){ime.endDraft(true)}
        (field.parent as? ViewGroup)?.removeView(field)
        field.apply{
            hint="输入常用语"
            setTextColor(fg);setHintTextColor(gray)
            background=round(bg,13)
            gravity=Gravity.TOP or Gravity.START
            setTextSize(TypedValue.COMPLEX_UNIT_DIP,16f)
            setPadding(dp(12),dp(if(compact)6 else 12),dp(12),dp(4))
        }
        card.add(field)
        field.requestFocus()
    }
    private fun preview(v:View,s:String,choice:Int=0,index:Int?=null){
        if(ime.secure || !ime.prefs.getBoolean("preview",true))return
        val bounds=android.graphics.Rect(0,0,v.width,v.height)
        root.offsetDescendantRectToMyCoords(v,bounds)
        val p=tip.layoutParams as FrameLayout.LayoutParams
        val cancel=choice<0
        tip.previewIndex=index
        tip.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(if(cancel)15 else if(index!=null)21 else 28).toFloat())
        p.width=if(index!=null)dp(8+34*s.length) else max(dp(53),ceil(tip.paint.measureText(s)).toInt()+dp(16))
        p.height=dp(if(cancel)36 else if(index!=null)48 else 57)
        p.leftMargin=(bounds.centerX()-p.width/2).coerceIn(0,max(0,root.width-p.width))
        p.topMargin=max(0,bounds.top-p.height-dp(3))
        tip.layoutParams=p;tip.text=s;tip.invalidate()
        tip.background=round(if(choice==1)accent else key,12)
        tip.setTextColor(if(index!=null)fg else when(choice){1->Color.WHITE;0->teal;else->gray})
        tip.visibility=View.VISIBLE
    }
    @SuppressLint("ClickableViewAccessibility")
    private fun touch(v:View,alt:String?=null,hold:(()->Unit)?=null,arrow:Boolean=false,space:Boolean=false,group:String?=null){
        var sliding=false
        var x=0f;var y=0f;var repeated=false
        var last=Swipe.LETTER
        var letters:LetterSlide?=null
        var gesture=Gesture(dp(18).toFloat())
        fun end(){
            repeat?.let{mainThread.removeCallbacks(it)}
            repeat=null;tip.visibility=View.GONE;v.alpha=1f
            if(group!=null)(v as TextView).text=group
        }
        fun move(px:Float,py:Float){
            if(alt==null || repeated)return
            val slide=letters
            if(slide!=null && group!=null){
                val previous=slide.index
                slide.move(px-x,y-py)
                if(slide.cancelled){
                    if(last!=Swipe.CANCEL)preview(v,"取消",-1)
                    last=Swipe.CANCEL
                    return
                }
                if(slide.horizontal){
                    val i=slide.index
                    if(previous!=i){
                        (v as TextView).text=SpannableString(group).apply{
                            setSpan(ForegroundColorSpan(teal),i,i+1,0)
                            setSpan(android.text.style.StyleSpan(Typeface.BOLD),i,i+1,0)
                        }
                        preview(v,group,index=i)
                    }
                    return
                }
                if(!slide.vertical)return
            }
            if(!ime.prefs.getBoolean("swipe",true))return
            val now=gesture.choice(px-x,y-py)
            if(now==last)return
            last=now
            when(now){
                Swipe.LETTER->preview(v,(v as TextView).text.toString())
                Swipe.CANCEL->preview(v,"取消",-1)
                Swipe.PREVIEW->preview(v,alt,1)
                Swipe.COMMIT->{
                    repeated=true
                    preview(v,alt,1)
                    ime.punctuation(alt)
                }
            }
        }
        v.setOnTouchListener{_,e->
            when(e.actionMasked){
                MotionEvent.ACTION_DOWN->{
                    end();x=e.x;y=e.y;sliding=false;repeated=arrow;last=Swipe.LETTER;v.alpha=.7f
                    gesture=Gesture(dp(18).toFloat())
                    if(arrow)v.performClick()
                    letters=group?.let{LetterSlide(it.length,metrics.density)}
                    if(group!=null)preview(v,group,index=-1)
                    else if(alt!=null)preview(v,(v as TextView).text.toString())
                    if(hold!=null && (!space || ime.prefs.getBoolean("repeat",true))){
                        repeat=object:Runnable{
                            override fun run(){
                                if(!v.isAttachedToWindow || repeat!==this)return
                                repeated=true;hold();if(repeat===this)mainThread.postDelayed(this,if(arrow)42 else 80)
                            }
                        }
                        mainThread.postDelayed(repeat!!,if(arrow)255 else 395)
                    }
                }
                MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                    if(alt!=null){
                        // Fast swipes can cross the threshold between two dispatched frames.
                        for(i in 0 until e.historySize)move(e.getHistoricalX(i),e.getHistoricalY(i))
                        move(e.x,e.y)
                    }else if(space && ime.prefs.getBoolean("slide",true) && !ime.secure && (sliding || (!repeated && abs(e.x-x)>=dp(12) && abs(e.x-x)>abs(e.y-y)))){
                        if(!sliding){end();repeated=true;sliding=true}
                        val step=dp(10).coerceAtLeast(1)
                        val steps=((e.x-x)/step).toInt().coerceIn(-24,24)
                        repeat(abs(steps)){ime.moveHorizontal(steps.sign)}
                        x+=steps*step
                    }else if(abs(e.x-x)>v.width||abs(e.y-y)>v.height){end();repeated=true}
                    if(e.actionMasked==MotionEvent.ACTION_UP){
                        end()
                        val index=letters?.index ?: -1
                        if(index>=0 && group!=null){
                            ime.exactPinyin(group[index].lowercaseChar())
                        }else if(!repeated)when(last){
                            Swipe.LETTER->v.performClick()
                            Swipe.PREVIEW->ime.punctuation(alt!!)
                            else->Unit
                        }
                    }
                }
                MotionEvent.ACTION_CANCEL->end()
            };true
        }
    }
    private fun LinearLayout.keycap(s:String,alt:String,weight:Float=1f,nine:Boolean=false,go:()->Unit){
        val wrap=FrameLayout(ime)
        val v=label(s,if(nine)18 else if(ime.mode=="numbers"||s=="，"||s=="。")19 else 23)
        if(s=="，"||s=="。")v.fontFeatureSettings="palt"
        v.setPadding(0,u(1.3f),0,0);v.background=face(key);v.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        val group=if(nine && alt!="1")s else null
        v.contentDescription=if(group!=null)"$s，左右滑动指定拼音字母，上滑 $alt" else "$s，上滑 $alt"
        v.isSoundEffectsEnabled=false;v.setOnClickListener{go()};touch(v,alt,group=group)
        if(nine){
            v.letterSpacing=.045f
            v.setPadding(0,if(small)0 else u(.9f),0,0)
            v.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
        }
        wrap.addView(v,FrameLayout.LayoutParams(-1,-1))
        wrap.addView(label(alt,11,dim).apply{fontFeatureSettings="palt";importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO},
            FrameLayout.LayoutParams(-2,-2,Gravity.END or Gravity.TOP).apply{rightMargin=dp(6);topMargin=u(1.05f)})
        add(wrap,weight)
        if(s.length==1 && s[0] in 'a'..'z')abc[s[0]]=v
    }
    fun letters(){
        val active=ime.shift.state!=Caps.OFF
        abc.forEach{(c,v)->v.text=if(active)c.uppercase() else c.toString()}
        spaceKey?.apply{
            val locked=ime.shift.state==Caps.LOCKED
            text=if(locked)"大写锁定" else if(ime.secure)"空格" else if(ime.zh)"青屿" else "English"
            (this as Face).island=ime.zh&&!locked&&!ime.secure
            if(island)art(R.drawable.ic_mount,u(4.5f)) else clearArt()
        }
        caps?.apply{
            text=if(ime.shift.state==Caps.LOCKED)"⇪" else "⇧"
            background=face(if(active)accent else aux);setTextColor(if(active)Color.WHITE else fg)
            icon(this as Face,text.toString())
        }
    }
    private fun LinearLayout.spaceButton(weight:Float,size:Int,gap:Int):TextView{
        val space=btn("空格",weight,size,key,dim,gap,hint="空格，长按连续输入"){ime.space()}
        touch(space,hold={ime.space()},space=true)
        return space
    }
    private var nineRail:LinearLayout?=null
    private var retry:TextView?=null

    private fun nineBoard(){
        val area=row()
        box.add(area,3f)
        val rail=col().apply{background=face(aux)}
        area.add(rail,.72f)
        nineRail=rail
        val grid=col()
        area.add(grid,3f)
        for(i in 0..2){
            val line=row()
            grid.add(line)
            for(j in 0..2){
                val digit=('1'.code+3*i+j).toChar()
                line.keycap(NineKey.keys[digit-'1'],digit.toString(),nine=true){
                    if(digit=='1')ime.punctuation("'") else ime.key(digit)
                }
            }
        }
        val actions=col()
        area.add(actions,.72f)
        val del=actions.btn("⌫",fill=aux,gap=2,hint="退格"){ime.back()}
        touch(del,hold={ime.back()})
        retry=actions.btn("重输",sz=16,fill=aux,gap=2){
            if(ime.frame.raw.isEmpty())ime.text("@") else ime.clearSpelling()
        }
        actions.btn("全键",sz=16,fill=aux,gap=2,hint="切换全键拼音"){ime.finishThen{ime.switchLayout()}}
        updateRail(ime.frame)
    }
    private fun updateRail(f:Frame){
        val rail=nineRail?:return
        retry?.apply{
            text=if(f.raw.isEmpty())"@" else "重输"
            contentDescription=text
        }
        rail.removeAllViews()
        if(f.readings.isEmpty()){
            for(s in listOf("！","？","、"))rail.btn(s,sz=19){ime.text(s)}.apply{fontFeatureSettings="palt"}
            return
        }
        val scroll=ScrollView(ime).apply{isVerticalScrollBarEnabled=false}
        val list=col()
        scroll.addView(list,FrameLayout.LayoutParams(-1,-2))
        rail.add(scroll)
        val rows=if(f.readings.size>=5 && f.readings.first().length>1 && f.readings[4].length==1)5 else 4
        val height=((h-box.paddingBottom)*3f/4.92f/rows).toInt()
        f.readings.forEachIndexed{i,reading->
            val v=label(reading,if(reading.length>4)14 else 16,if(i==0)teal else fg)
            v.contentDescription="拼音 $reading"
            v.isSoundEffectsEnabled=false
            v.setOnClickListener{ime.refine(reading,f)}
            if(i==0)v.setTypeface(v.typeface,Typeface.BOLD)
            list.addView(v,LinearLayout.LayoutParams(-1,height))
        }
    }
    private fun keyboard(){
        val num=ime.mode=="numbers"
        val toolbarHeight=((h-box.paddingBottom)*.92f/4.92f).toInt()
        bar=row().also{box.addView(it,LinearLayout.LayoutParams(-1,toolbarHeight))}
        tools=row().also{box.addView(it,LinearLayout.LayoutParams(-1,toolbarHeight))}
        strip()
        if(!num && ime.zh && ime.nine && !ime.secure)nineBoard() else fullBoard(num)
        val bottom=row();box.add(bottom)
        bottom.btn(if(num)"ABC" else "123",1.32f,16,aux,gap=2){ime.change(if(num)"keys" else "numbers")}
        bottom.btn("符",1f,17,aux,gap=2){ime.finishThen{openTiles(false)}}
        val comma=if(ime.zh)"，" else ","
        val dot=if(ime.zh)"。" else "."
        bottom.keycap(comma,if(ime.zh)"…" else "<",.9f){ime.text(comma)}
        val shortcut=!ime.secure && ime.draftField==null
        spaceKey=bottom.spaceButton(if(shortcut)2.33f else 3.33f,14,2)
        bottom.keycap(dot,if(ime.zh)"～" else ">",.9f){ime.text(dot)}
        bottom.btn(if(ime.zh)"中/英" else "英/中",1.32f,16,aux,gap=2){ime.toggleLang()}.apply{
            text=SpannableString(text).apply{setSpan(RelativeSizeSpan(.74f),1,3,0);setSpan(ForegroundColorSpan(gray),1,3,0)}
        }
        letters()
        if(shortcut){
            val clip=bottom.clipButton(fill=aux,gap=2)
            (clip as Face).art(R.drawable.ic_pages,u(5.8f))
        }
        bottom.btn("↵",1.5f,24,accent,Color.WHITE,2,hint="回车"){ime.enter()}
    }
    private fun fullBoard(num:Boolean){
        val lines=if(num)listOf("1234567890","@#￥%&-+()","*!?：/.") else listOf("qwertyuiop","asdfghjkl","zxcvbnm")
        val marks=if(ime.zh)"1234567890@#￥%&-+（）！？、：；“”" else "1234567890@#$%&-+()!?/:;_="
        val extra="！@#￥%…&*（）～^€|_=[]~×<>;÷,"
        var idx=0
        lines.forEachIndexed{i,line->
            val r=row();box.add(r)
            if(i==1)r.setPadding(metrics.widthPixels/21,0,metrics.widthPixels/21,0)
            if(i==2&&!num)caps=r.btn("⇧",1.55f,23,aux,gap=2,hint="大写，双击锁定"){if(!ime.prefs.getBoolean("dbl",true) && ime.shift.state!=Caps.OFF)ime.shift.clear() else ime.shift.tap(SystemClock.uptimeMillis());letters()}
            for(c in line){
                val mark=(if(num)extra else marks)[idx++].toString()
                r.keycap(c.toString(),mark){if(num)ime.text(c.toString()) else ime.key(c)}
            }
            if(i==2){
                val del=r.btn("⌫",1.55f,22,aux,gap=2,hint="退格"){ime.back()}
                touch(del,hold={ime.back()})
            }
        }
    }
    private fun LinearLayout.lockedReadings(f:Frame){
        val scroll=HorizontalScrollView(ime).apply{isHorizontalScrollBarEnabled=false}
        val chips=row()
        for(pick in f.picks.sortedBy{it.start}){
            val label=label(pick.reading+" ×",14,teal).apply{
                contentDescription="重选 "+pick.reading
                setPadding(dp(7),0,dp(7),0)
                background=round(aux,8)
                isSoundEffectsEnabled=false
                setOnClickListener{ime.unlock(pick,f)}
            }
            chips.addView(label,LinearLayout.LayoutParams(-2,-1).apply{rightMargin=dp(4)})
        }
        scroll.addView(chips,FrameLayout.LayoutParams(-2,-1))
        chips.measure(View.MeasureSpec.UNSPECIFIED,View.MeasureSpec.UNSPECIFIED)
        addView(scroll,LinearLayout.LayoutParams(min(chips.measuredWidth,u(32f)),if(small)-1 else u(9.4f)))
        scroll.post{scroll.fullScroll(View.FOCUS_RIGHT)}
    }
    fun strip(){
        val a=bar?:return
        val b=tools?:return
        a.removeAllViews();b.removeAllViews()
        // Candidates and tools share a single slot. Typing must not move the keys.
        val f=ime.frame
        updateRail(f)
        val composing=f.raw.isNotEmpty()
        a.visibility=if(composing)View.VISIBLE else View.GONE
        b.visibility=if(composing)View.GONE else View.VISIBLE
        a.setPadding(dp(4),0,dp(4),0)
        if(composing){
            val scroll=HorizontalScrollView(ime)
            val r=row()
            if(nineRail!=null && f.picks.isNotEmpty())a.lockedReadings(f)
            if(!ime.preeditShown)a.add(label(f.display.ifBlank{f.raw},15,teal),1.8f)
            scroll.addView(r,FrameLayout.LayoutParams(-2,-1))
            a.add(scroll,6f)
            f.choices.take(10).forEachIndexed{i,s->
                val tv=label(s,19,if(i==0)teal else fg)
                if(i==0){tv.background=round(colors.highlight,9);tv.setTypeface(tv.typeface,Typeface.BOLD)}
                tv.setPadding(dp(11),0,dp(11),0);tv.setOnClickListener{ime.pick(i,f)}
                r.addView(tv,LinearLayout.LayoutParams(-2,if(small)-1 else u(9.4f)))
            }
            if(nineRail==null)a.btn("分词",1.15f,14,color=teal){ime.punctuation("'")}
            a.btn("⌄",1.1f,sz=21,hint="展开候选"){ime.expand()}
            return
        }
        if(ime.draftField!=null){
            b.btn("☺",color=toolColor,hint="表情"){ime.finishThen{openTiles(true)}}
            b.btn("⇦",color=toolColor,hint="光标左移"){ime.moveHorizontal(-1)}
            b.btn("⇨",color=toolColor,hint="光标右移"){ime.moveHorizontal(1)}
            b.clipButton()
            return
        }
        b.btn("⚙",.76f,sz=22,color=toolColor,hint="设置"){ime.settings()}
        if(!ime.secure){
            if(ime.zh && !ime.nine && ime.engine && ime.mode=="keys"){
                b.btn("九键",.79f,14,color=teal,hint="切换九键拼音"){ime.switchLayout()}
            }
            b.btn("☺",sz=25,color=toolColor,hint="表情"){ime.finishThen{openTiles(true)}}.setOnLongClickListener{ime.punctuation("'");true}
            b.btn("语音",color=Color.WHITE,hint="离线语音输入"){
                ime.finishThen{ime.voiceEn=ime.prefs.getBoolean("voiceEn",!ime.zh);ime.voiceState="离线听写";ime.change("voice")}
            }
            b.btn("‹Ⅰ›",sz=21,color=toolColor,hint="文字编辑与剪贴板"){ime.finishThen{ime.change("edit")}}
        }else b.add(label("隐私输入",14,gray),3f)
        b.btn("⌄",.76f,sz=23,color=toolColor,hint="收起键盘"){ime.requestHideSelf(0)}
    }
    private fun expanded(){
        val f=ime.frame
        val head=row();box.add(head,.8f)
        head.btn("‹",sz=26){ime.change("keys")}
        head.add(label(f.display,16,teal),4f)
        head.btn("取消"){ime.clearSpelling()}
        val list=col();val scroll=ScrollView(ime);scroll.addView(list);box.add(scroll,4f)
        f.choices.chunked(4).forEachIndexed{n,words->
            val r=row();list.addView(r,LinearLayout.LayoutParams(-1,dp(48)))
            words.forEachIndexed{i,s->r.btn(s,sz=16,fill=key,gap=2){ime.pick(n*4+i,f)}}
        }
    }
    private fun openTiles(emoji:Boolean){
        symbolTab=if(emoji && ime.recentEmoji.isEmpty())1 else 0
        ime.change(if(emoji)"emoji" else "symbols")
    }
    private fun tiles(){
        val emoji=ime.mode=="emoji"
        val faces=ime.mode=="kaomoji"
        val recent=if(faces)ime.recentFaces else ime.recentEmoji
        val groups=when{
            emoji || faces->linkedMapOf("最近" to recent.toList()) + if(faces)Tiles.kaomoji else Tiles.emoji
            else->Tiles.symbols
        }
        val tabs=row()
        val controls=dp(if(small)38 else 47)
        box.addView(tabs,LinearLayout.LayoutParams(-1,controls))
        groups.keys.forEachIndexed{i,name->
            val selected=symbolTab==i
            tabs.btn(name,sz=15,fill=if(selected)aux else 0,color=if(selected)teal else fg,gap=2){
                symbolTab=i;drawBoard()
            }.isSelected=selected
        }
        val items=groups.values.elementAt(symbolTab)
        val columns=when{faces->3;emoji->7;else->6}
        val scroll=ScrollView(ime)
        val grid=col()
        scroll.addView(grid)
        if(items.isEmpty())box.add(label("暂无记录",15,gray)) else box.add(scroll)
        val rowHeight=max(dp(if(small)42 else 48),u(12f))
        val emojiFont=if(emoji)ime.resources.getFont(R.font.tiles) else null
        items.chunked(columns).forEach{line->
            val r=row()
            grid.addView(r,LinearLayout.LayoutParams(-1,rowHeight))
            line.forEach{s->
                val tile=r.btn(s,sz=when{emoji->26;faces->17;else->21},fill=if(emoji)0 else key,gap=if(emoji)0 else 2){
                    ime.punctuation(s)
                    if((emoji || faces) && !ime.secure){
                        recent.remove(s);recent.add(0,s)
                        if(recent.size>if(faces)18 else 35)recent.removeAt(recent.lastIndex)
                    }
                }
                if(emojiFont!=null)tile.typeface=emojiFont
                if(faces){
                    tile.setPadding(dp(3),0,dp(3),0)
                    tile.setAutoSizeTextTypeUniformWithConfiguration(10,17,1,TypedValue.COMPLEX_UNIT_DIP)
                }
            }
            repeat(columns-line.size){r.add(View(ime))}
        }
        val foot=row()
        box.addView(foot,LinearLayout.LayoutParams(-1,controls))
        foot.btn("ABC",1.25f,15,aux,gap=2,hint="返回键盘"){ime.change("keys")}
        if(!ime.secure){
            val switch=foot.btn(if(emoji)"符" else "☺",fill=aux,gap=2,hint=if(emoji)"符号" else "表情"){openTiles(!emoji)}
            if(!emoji)icon(switch as Face,"☺")
            if(faces)foot.btn("符",fill=aux,gap=2,hint="符号"){openTiles(false)}
            else foot.btn("颜文字",1.45f,14,aux,gap=2){
                symbolTab=if(ime.recentFaces.isEmpty())1 else 0
                ime.change("kaomoji")
            }
        }
        foot.spaceButton(if(ime.secure)2.7f else 1.8f,15,2)
        val del=foot.btn("⌫",1.15f,fill=aux,gap=2,hint="退格"){ime.back()}
        icon(del as Face,"⌫");touch(del,hold={ime.back()})
        icon(foot.btn("↵",1.15f,fill=accent,color=Color.WHITE,gap=2,hint="回车"){ime.enter()} as Face,"↵")
    }
    private fun LinearLayout.clipButton(fill:Int=0,gap:Int=0)=
        btn("❐",fill=fill,color=toolColor,gap=gap,hint="打开剪贴板"){ime.openClipboard()}
    private fun footer(){
        val r=row();r.setPadding(dp(10),0,dp(10),0);box.add(r,.95f)
        r.btn("⌨",sz=26,hint="返回键盘"){ime.change("keys")}
        r.add(View(ime),3.7f)
        r.clipButton()
    }
    private fun editing(){
        val top=row();box.add(top,.82f)
        top.add(label("文字编辑",17,teal).apply{setPadding(dp(14),0,0,0);setTypeface(typeface,Typeface.BOLD);gravity=Gravity.START or Gravity.CENTER_VERTICAL},5f)
        val body=row();box.add(body,3.9f)
        val pad=col();pad.background=round(key,14);body.add(pad,5.4f,dp(2))
        fun LinearLayout.arrow(s:String,code:Int,w:Float=1f):TextView{
            val v=btn(s,w,24){ime.arrow(code)}
            touch(v,hold={ime.arrow(code)},arrow=true)
            return v
        }
        pad.arrow("⇧",KEYCODE_DPAD_UP)
        val mid=row();pad.add(mid)
        mid.arrow("⇦",KEYCODE_DPAD_LEFT)
        mid.btn(if(ime.selecting)"结束选择" else "开始选择",1.32f,16,if(ime.selecting)accent else key,if(ime.selecting)Color.WHITE else fg,4){
            ime.selecting=!ime.selecting;drawBoard()
        }.apply{if(!ime.selecting)background=round(key,7).also{it.setStroke(dp(1),aux)}}
        mid.arrow("⇨",KEYCODE_DPAD_RIGHT)
        pad.arrow("⇩",KEYCODE_DPAD_DOWN)
        pad.addView(View(ime).apply{setBackgroundColor(bg)},LinearLayout.LayoutParams(-1,dp(1)))
        val jumps=row();pad.add(jumps)
        fun divider(){jumps.addView(View(ime).apply{setBackgroundColor(bg)},LinearLayout.LayoutParams(dp(1),-1))}
        fun jump(label:String,end:Boolean){
            jumps.btn(label,sz=24,hint=if(end)"文末，长按到行尾" else "文首，长按到行首"){
                ime.jump(end)
            }.apply{setOnLongClickListener{ime.arrow(if(end)KEYCODE_MOVE_END else KEYCODE_MOVE_HOME);true}}
        }
        jump("⇤",false);divider()
        jumps.btn("全选"){ime.selecting=false;ime.currentInputConnection?.performContextMenuAction(android.R.id.selectAll);drawBoard()}
        divider();jump("⇥",true)
        val rail=col();body.add(rail)
        touch(rail.btn("⌫",sz=22,fill=aux,gap=2,hint="退格"){ime.back()},hold={ime.back()})
        copy=rail.btn("复制",fill=aux,gap=2){ime.copy(false)}
        cut=rail.btn("剪切",fill=aux,gap=2){ime.copy(true)}
        rail.btn("粘贴",fill=aux,gap=2){ime.paste()}
        selection();footer()
    }
    fun selection(){
        listOf(copy,cut).forEach{v->v?.isEnabled=ime.selected;v?.alpha=if(ime.selected)1f else .5f}
    }
    private fun library(){
        val phrases=ime.mode=="phrases"
        val book=ime.book
        val head=row();box.add(head,1.05f)
        head.btn("‹",sz=27,hint=if(ime.draftField!=null)"返回草稿" else if(ime.libraryOrigin=="edit")"返回编辑" else "返回键盘"){ime.closeLibrary()}
        val tabs=row();tabs.background=round(key,26);head.add(tabs,1.96f,dp(6))
        tabs.btn("剪贴板",fill=if(!phrases)colors.highlight else 0,color=if(!phrases)teal else gray,gap=3,r=24){ime.change("clips")}
        tabs.btn("常用语",fill=if(phrases)colors.highlight else 0,color=if(phrases)teal else gray,gap=3,r=24){ime.change("phrases")}
        if(phrases && ime.draftField!=null)head.add(View(ime))
        else head.btn(if(phrases)"＋" else "清理",color=toolColor,
            hint=if(phrases)"新建常用语" else "清空未置顶记录"){
            if(phrases)ime.beginDraft("",-1) else ime.clearHistory()
        }.apply{
            if(!phrases && book.recent.isEmpty()){isEnabled=false;alpha=.4f}
        }
        val items=if(phrases)book.phrases else book.pins+book.recent
        if(items.isEmpty()){
            box.add(label(if(phrases)"暂无常用语" else "暂无记录",15,gray),4f)
        }else{
            val scroll=ScrollView(ime)
            val list=col();scroll.addView(list);box.add(scroll,4f)
            items.forEachIndexed{i,value->
                val r=row();r.background=round(key,16)
                list.addView(r,LinearLayout.LayoutParams(-1,dp(if(small)46 else 55)).apply{setMargins(dp(13),dp(4),dp(13),dp(4))})
                val t=r.btn(value,5f,16,color=fg){ime.write(value)}
                t.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                t.setPadding(dp(12),0,dp(9),0);t.maxLines=2;t.gravity=Gravity.CENTER_VERTICAL or Gravity.START
                if(ime.draftField==null)t.setOnLongClickListener{
                    val options=mutableListOf<Pair<String,()->Unit>>()
                    options.add(if(phrases)"编辑" to {ime.beginDraft(value,i)} else "转为常用语" to {ime.beginDraft(value,-1)})
                    options.add("删除" to {
                        if(phrases)book.phrases.removeAt(i) else {book.recent.remove(value);book.pins.remove(value)}
                        ime.saveBook();drawBoard()
                    })
                    sheet(value,options)
                    true
                }
                if(!phrases)r.btn(if(value in book.pins)"★" else "☆",sz=21,color=teal,hint="切换置顶"){
                    if(book.pin(value)){ime.saveBook();drawBoard()}else ime.notice("最多置顶 10 条")
                }
            }
        }
        footer()
    }
    // A clipboard update must not replace the long-press menu mid-tap.
    private var inSheet=false
    fun refreshClips(){if(!inSheet)drawBoard()}
    private fun sheet(message:String,actions:List<Pair<String,()->Unit>>){
        inSheet=true
        box.removeAllViews()
        val body=ScrollView(ime)
        body.addView(label(message,16).apply{maxLines=Int.MAX_VALUE;setPadding(dp(14),dp(16),dp(14),dp(16))})
        box.add(body,3f)
        val r=row();box.add(r)
        r.btn("取消",fill=key,gap=3){drawBoard()}
        actions.forEach{(s,f)->r.btn(s,fill=key,color=teal,gap=3){f()}}
    }
    private fun voiceMode()=if(ime.recognition!=null)ime.voiceState else "idle"
    fun voiceLevel(level:Float,seconds:Int){
        if(lastVoiceMode!="正在听写")return
        meter?.push(level)
        val count=seconds.coerceIn(0,30).toString().padStart(2,'0')
        val status="正在听写   00:$count / 00:30"
        if(voiceStatus?.text!=status)voiceStatus?.text=status
    }
    fun voiceUpdate(){
        if(lastVoiceMode!=voiceMode()){drawBoard();return}
        val draft=voiceDraft?:return
        if(draft.text.toString()!=ime.voiceText){
            draft.text=ime.voiceText
            transcript?.let{it.post{it.fullScroll(View.FOCUS_DOWN)}}
        }
    }
    private fun voice(){
        lastVoiceMode=voiceMode()
        val idle=lastVoiceMode=="idle"
        val live=lastVoiceMode=="正在听写"
        val compact=h<dp(240)
        box.setPadding(dp(10),0,dp(10),dp(if(compact)3 else 10))
        val head=row()
        box.addView(head,LinearLayout.LayoutParams(-1,dp(if(compact)40 else 58)))
        head.btn("‹",color=toolColor,hint="取消听写"){ime.change("keys")}
        val tabs=row().apply{background=round(key,28)}
        head.add(tabs,2.7f,dp(if(compact)3 else 8))
        listOf("普通话","English").forEachIndexed{i,name->
            val current=ime.voiceEn==(i==1)
            tabs.btn(name,sz=15,fill=if(current)colors.highlight else 0,color=if(current)teal else gray,gap=3,r=22){
                ime.voiceEn=i==1;ime.prefs.edit().putBoolean("voiceEn",ime.voiceEn).apply();drawBoard()
            }.apply{isSelected=current;isEnabled=idle}
        }
        head.btn(if(idle)"设置" else "取消",sz=15,color=teal){
            if(idle)ime.settings() else ime.change("keys")
        }
        if(idle){
            box.add(View(ime),.6f)
        }else{
            val scroll=ScrollView(ime).apply{isFillViewport=true}
            transcript=scroll
            box.add(scroll,1.9f,dp(4))
            voiceDraft=label(ime.voiceText,19).apply{
                setHintTextColor(gray)
                maxLines=Int.MAX_VALUE;ellipsize=null;setLineSpacing(dp(4).toFloat(),1f)
                gravity=Gravity.CENTER
                setPadding(dp(14),dp(6),dp(14),dp(6))
            }
            scroll.addView(voiceDraft)
        }
        val controls=FrameLayout(ime)
        box.add(controls,2.15f)
        meter=SpeechMeter(ime).apply{recording=live}
        controls.addView(meter,FrameLayout.LayoutParams(-1,-1))
        val action=label("",16,Color.WHITE).apply{
            contentDescription=if(idle)"开始听写" else "停止听写并填入输入框"
            art(if(idle)R.drawable.ic_mic else R.drawable.ic_stop,dp(if(compact)26 else 34))
            isEnabled=idle || live
            setOnClickListener{if(idle)ime.voiceStart() else ime.recognition?.finish()}
        }
        val side=dp(if(compact)54 else 84)
        controls.addView(action,FrameLayout.LayoutParams(side,side,Gravity.CENTER))
        val text=when{
            idle->ime.voiceState.ifBlank{"离线听写"}
            live->"正在听写   00:00 / 00:30"
            else->ime.voiceState
        }
        voiceStatus=label(text,14,if(idle)gray else teal)
        box.add(voiceStatus!!,.86f)
        if(idle)box.add(View(ime),.6f)
    }
}
