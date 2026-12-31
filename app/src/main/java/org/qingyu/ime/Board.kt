package org.qingyu.ime

import android.annotation.SuppressLint
import android.content.res.Configuration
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
    val root=FrameLayout(ime)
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
    private val accent=0xff098579.toInt()
    private var bar:LinearLayout?=null
    private var tools:LinearLayout?=null
    private var abc=mutableMapOf<Char,TextView>()
    private var caps:TextView?=null
    private var copy:TextView?=null
    private var cut:TextView?=null
    private var voiceStatus:TextView?=null
    private var voiceDraft:TextView?=null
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
        // Inset the painted key only. The full cell belongs to the touch target.
        val x=u(.43f)
        val y=u(.54f)
        return LayerDrawable(arrayOf(round(shade,7),round(color,7))).apply{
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
        v.setOnClickListener{go()}
        add(v,w,if(keys && gap==2)0 else dp(gap));return v
    }
    private fun palette(edit:Boolean){
        val dark=when(ime.prefs.getInt("theme",0)){
            1->false;2->true
            else->ime.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK==Configuration.UI_MODE_NIGHT_YES
        }
        fun tone(day:String,night:String)=Color.parseColor("#"+if(dark)night else day)
        bg=if(edit)tone("e5e6e8","20262a") else tone("e0eeeb","152729")
        aux=if(edit)tone("cdced0","424b51") else tone("c4dad6","405c5e")
        fg=if(edit)tone("53565a","f3f3f3") else tone("1e322f","f1faf8")
        key=tone("ffffff","314749")
        gray=tone("677973","acc1bb")
        teal=tone("007166","76dfcd")
        toolColor=tone("355650","c3d8d5");dim=tone("708582","a2bbb6");shade=tone("AEC7C2","0E1B1C")
        root.background=round(bg,0).apply{
            if(!edit&&!small){val radius=u(5.2f).toFloat();cornerRadii=floatArrayOf(radius,radius,radius,radius,0f,0f,0f,0f)}
        }
    }
    init{
        root.addView(box,FrameLayout.LayoutParams(-1,h))
        root.addView(tip,FrameLayout.LayoutParams(dp(53),dp(57)))
    }
    fun stop(){
        repeat?.let{mainThread.removeCallbacks(it)};repeat=null;tip.visibility=View.GONE

    }
    fun drawBoard(){
        inSheet=false
        stop()
        box.removeAllViews();abc.clear();caps=null;copy=null;cut=null;bar=null;tools=null
        voiceStatus=null;voiceDraft=null
        val edit=ime.mode in listOf("edit","clips","phrases")
        small=metrics.widthPixels>metrics.heightPixels || metrics.widthPixels<dp(348)
        palette(edit)
        val ratio=if(keys).82f else .87f
        h=min(dp(if(keys)336 else 350),min((metrics.widthPixels*ratio).toInt(),(metrics.heightPixels*.52f).toInt())).coerceAtLeast(dp(176))
        box.layoutParams=FrameLayout.LayoutParams(-1,h)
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
    }
    private fun preview(v:View,s:String,choice:Int=0){
        if(ime.secure)return
        val bounds=android.graphics.Rect(0,0,v.width,v.height)
        root.offsetDescendantRectToMyCoords(v,bounds)
        val p=tip.layoutParams as FrameLayout.LayoutParams
        val cancel=choice<0
        tip.setTextSize(TypedValue.COMPLEX_UNIT_PX,dp(if(cancel)15 else 28).toFloat())
        p.width=max(dp(53),ceil(tip.paint.measureText(s)).toInt()+dp(16))
        p.height=dp(if(cancel)36 else 57)
        p.leftMargin=(bounds.centerX()-p.width/2).coerceIn(0,max(0,root.width-p.width))
        p.topMargin=max(0,bounds.top-p.height-dp(3))
        tip.layoutParams=p;tip.text=s
        tip.background=round(if(choice==1)accent else key,12)
        tip.setTextColor(when(choice){1->Color.WHITE;0->teal;else->gray})
        tip.visibility=View.VISIBLE
    }
    @SuppressLint("ClickableViewAccessibility")
    private fun touch(v:View,alt:String?=null,hold:(()->Unit)?=null){
        var x=0f;var y=0f;var repeated=false
        var last=Swipe.LETTER
        var gesture=Gesture(dp(18).toFloat())
        fun end(){repeat?.let{mainThread.removeCallbacks(it)};repeat=null;tip.visibility=View.GONE;v.alpha=1f}
        fun move(px:Float,py:Float){
            if(alt==null || repeated)return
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
                    end();x=e.x;y=e.y;repeated=false;last=Swipe.LETTER;v.alpha=.7f
                    gesture=Gesture(dp(18).toFloat())
                    if(alt!=null)preview(v,(v as TextView).text.toString())
                    if(hold!=null){
                        repeat=object:Runnable{
                            override fun run(){
                                if(!v.isAttachedToWindow || repeat!==this)return
                                repeated=true;hold();if(repeat===this)mainThread.postDelayed(this,80)
                            }
                        }
                        mainThread.postDelayed(repeat!!,395)
                    }
                }
                MotionEvent.ACTION_MOVE,MotionEvent.ACTION_UP->{
                    if(alt!=null){
                        // Fast swipes can cross the threshold between two dispatched frames.
                        for(i in 0 until e.historySize)move(e.getHistoricalX(i),e.getHistoricalY(i))
                        move(e.x,e.y)
                    }else if(abs(e.x-x)>v.width||abs(e.y-y)>v.height){end();repeated=true}
                    if(e.actionMasked==MotionEvent.ACTION_UP){
                        end()
                        if(!repeated)when(last){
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
    private fun LinearLayout.keycap(s:String,alt:String,weight:Float=1f,go:()->Unit){
        val wrap=FrameLayout(ime)
        val v=label(s,if(ime.mode=="numbers"||s=="，"||s=="。")19 else 23)
        if(s=="，"||s=="。")v.fontFeatureSettings="palt"
        v.setPadding(0,u(1.3f),0,0);v.background=face(key);v.typeface=Typeface.create("sans-serif",Typeface.NORMAL)
        v.contentDescription="$s，上滑 $alt";v.setOnClickListener{go()};touch(v,alt)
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
        touch(space,hold={ime.space()})
        return space
    }
    private fun keyboard(){
        val num=ime.mode=="numbers"
        bar=row().also{box.add(it,.92f)}
        tools=row().also{box.add(it,.92f)}
        strip()
        val lines=if(num)listOf("1234567890","@#￥%&-+()","*!?：/.") else listOf("qwertyuiop","asdfghjkl","zxcvbnm")
        val marks=if(ime.zh)"1234567890@#￥%&-+（）！？、：；“”" else "1234567890@#$%&-+()!?/:;_="
        val extra="！@#￥%…&*（）～^€|_=[]~×<>;÷,"
        var idx=0
        lines.forEachIndexed{i,line->
            val r=row();box.add(r)
            if(i==1)r.setPadding(metrics.widthPixels/21,0,metrics.widthPixels/21,0)
            if(i==2&&!num)caps=r.btn("⇧",1.55f,23,aux,gap=2,hint="大写，双击锁定"){ime.shift.tap(SystemClock.uptimeMillis());letters()}
            for(c in line){
                val mark=(if(num)extra else marks)[idx++].toString()
                r.keycap(c.toString(),mark){if(num)ime.text(c.toString()) else ime.key(c)}
            }
            if(i==2){
                val del=r.btn("⌫",1.55f,22,aux,gap=2,hint="退格"){ime.back()}
                touch(del,hold={ime.back()})
            }
        }
        val bottom=row();box.add(bottom)
        bottom.btn(if(num)"ABC" else "123",1.32f,16,aux,gap=2){ime.change(if(num)"keys" else "numbers")}
        bottom.btn("符",1f,17,aux,gap=2){ime.finishThen{openTiles(false)}}
        val comma=if(ime.zh)"，" else ","
        val dot=if(ime.zh)"。" else "."
        bottom.keycap(comma,if(ime.zh)"…" else "<",.9f){ime.text(comma)}
        val shortcut=!ime.secure && ime.draft==null
        spaceKey=bottom.spaceButton(if(shortcut)2.33f else 3.33f,14,2)
        bottom.keycap(dot,if(ime.zh)"～" else ">",.9f){ime.text(dot)}
        bottom.btn(if(ime.zh)"中/英" else "英/中",1.32f,16,aux,gap=2){ime.toggleLang()}.apply{
            text=SpannableString(text).apply{setSpan(RelativeSizeSpan(.74f),1,3,0);setSpan(ForegroundColorSpan(gray),1,3,0)}
        }
        letters()
        if(shortcut){
            val clip=bottom.btn("❐",1f,fill=aux,gap=2,hint="剪贴板与常用语"){ime.finishThen{ime.change("clips")}}
            (clip as Face).art(R.drawable.ic_pages,u(5.8f))
        }
        bottom.btn("↵",1.5f,24,accent,Color.WHITE,2,hint="回车"){ime.enter()}
    }
    fun strip(){
        val a=bar?:return
        val b=tools?:return
        a.removeAllViews();b.removeAllViews()
        // Candidates and tools share a single slot. Typing must not move the keys.
        val f=ime.frame
        val composing=f.raw.isNotEmpty()
        val showBar=composing || ime.draft!=null
        a.visibility=if(showBar)View.VISIBLE else View.GONE
        b.visibility=if(showBar)View.GONE else View.VISIBLE
        a.setPadding(dp(4),0,dp(4),0)
        if(composing){
            val scroll=HorizontalScrollView(ime)
            val r=row()
            if(!ime.preeditShown)a.add(label(f.display.ifBlank{f.raw},15,teal),1.8f)
            scroll.addView(r,FrameLayout.LayoutParams(-2,-1))
            a.add(scroll,6f)
            f.choices.forEachIndexed{i,s->
                val tv=label(s,19,if(i==0)teal else fg)
                if(i==0){tv.background=round(if(fg< -8000000)0xffc0e6de.toInt() else 0xff225650.toInt(),9);tv.setTypeface(tv.typeface,Typeface.BOLD)}
                tv.setPadding(dp(11),0,dp(11),0);tv.setOnClickListener{ime.pick(i,f)}
                r.addView(tv,LinearLayout.LayoutParams(-2,if(small)-1 else u(9.4f)))
            }
            a.btn("分词",1.15f,14,color=teal){ime.punctuation("'")}
            a.btn("⌄",1.1f,sz=21,hint="展开候选"){ime.expand()}
            return
        }
        if(ime.draft!=null){
            a.add(label(ime.draft!!.ifEmpty{"输入文字…"},15).apply{ellipsize=TextUtils.TruncateAt.START},4f)
            a.btn("☺",color=toolColor,hint="表情"){openTiles(true)}
            a.btn("粘贴"){ime.paste()}
            a.btn("取消"){ime.endDraft(false)}
            a.btn(if(ime.editingPhrase==null)"上屏" else "保存",color=teal){ime.endDraft(true)}
            return
        }
        b.btn("⚙",.76f,sz=22,color=toolColor,hint="设置"){ime.settings()}
        if(!ime.secure){
            b.btn("☺",sz=25,color=toolColor,hint="表情"){ime.finishThen{openTiles(true)}}.setOnLongClickListener{ime.punctuation("'");true}
            b.btn("语音",color=Color.WHITE,hint="离线语音输入"){
                ime.finishThen{ime.voiceEn=!ime.zh;ime.voiceState="离线听写";ime.change("voice")}
            }
            b.btn("‹Ⅰ›",sz=21,color=toolColor,hint="文字编辑与剪贴板"){ime.finishThen{ime.change("edit")}}
        }else b.add(label("隐私输入 · 不学习",14,gray),3f)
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
        if(items.isEmpty())box.add(label(if(faces)"还没有最近使用的颜文字" else "还没有最近使用的表情",15,gray)) else box.add(scroll)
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
    private fun footer(clips:Boolean){
        val r=row();r.setPadding(dp(10),0,dp(10),0);box.add(r,.95f)
        r.btn("⌨",sz=26,hint="返回键盘"){ime.change("keys")}
        r.add(View(ime),3.7f)
        r.btn("❐",sz=25,hint=if(clips)"从系统粘贴" else "剪贴板与常用语"){
            if(clips)ime.paste() else ime.change("clips")
        }
    }
    private fun editing(){
        val top=row();box.add(top,.82f)
        top.add(label("    文字编辑",17).apply{gravity=Gravity.START or Gravity.CENTER_VERTICAL},5f)
        val body=row();box.add(body,3.9f)
        val pad=col();pad.background=round(key,14);body.add(pad,5.4f,dp(2))
        fun LinearLayout.arrow(s:String,code:Int,w:Float=1f):TextView{
            val v=btn(s,w,24){ime.arrow(code)}
            touch(v,hold={ime.arrow(code)})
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
        selection();footer(false)
    }
    fun selection(){
        listOf(copy,cut).forEach{v->v?.isEnabled=ime.selected;v?.alpha=if(ime.selected)1f else .5f}
    }
    private fun library(){
        val phrases=ime.mode=="phrases"
        val book=ime.book
        val head=row();box.add(head,1.05f)
        head.btn("‹",sz=27,hint=if(ime.libraryOrigin=="edit")"返回编辑" else "返回键盘"){ime.closeLibrary()}
        val tabs=row();tabs.background=round(key,26);head.add(tabs,1.96f,dp(6))
        tabs.btn("剪贴板",fill=if(!phrases)bg else 0,gap=3,r=24){ime.change("clips")}
        tabs.btn("常用语",fill=if(phrases)bg else 0,gap=3,r=24){ime.change("phrases")}
        head.btn(if(phrases)"＋" else "清理",sz=if(phrases)24 else 15){
            if(phrases)ime.beginDraft("",-1)
            else if(book.recent.isEmpty())ime.notice("暂无未置顶的记录")
            else {
                val pending=book.recent.toSet()
                sheet("清空未置顶的记录？",listOf("清空" to {book.recent.removeAll(pending);drawBoard()}))
            }
        }
        val items=if(phrases)book.phrases else book.pins+book.recent
        if(items.isEmpty()){
            box.add(label(if(phrases)"点右上角 ＋ 添加常用语" else "复制的内容可以在这里查看并粘贴",16),4f)
        }else{
            val scroll=ScrollView(ime)
            val list=col();scroll.addView(list);box.add(scroll,4f)
            items.forEachIndexed{i,value->
                val r=row();r.background=round(key,16)
                list.addView(r,LinearLayout.LayoutParams(-1,dp(if(small)46 else 55)).apply{setMargins(dp(13),dp(4),dp(13),dp(4))})
                val t=r.btn(value,5f,16,color=if(fg< -8000000)0xff111111.toInt() else fg){ime.write(value)}
                t.typeface=Typeface.create("sans-serif-medium",Typeface.NORMAL)
                t.setPadding(dp(12),0,dp(9),0);t.maxLines=2;t.gravity=Gravity.CENTER_VERTICAL or Gravity.START
                t.setOnLongClickListener{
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
        footer(true)
    }
    // Never replace a deletion confirmation with a live list mid-tap.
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
    private fun voiceMode()=when{
        ime.recognition!=null->"running"
        ime.voiceText.isNotBlank()->"done"
        else->"idle"
    }
    fun voiceUpdate(){
        if(lastVoiceMode!=voiceMode())drawBoard()
        else{
            voiceDraft?.text=ime.voiceText
            voiceStatus?.text=ime.voiceState
        }
    }
    private fun voice(){
        lastVoiceMode=voiceMode()
        val head=row();box.add(head)
        head.btn("‹",sz=25,hint="取消听写"){ime.change("keys")}
        voiceStatus=label(ime.voiceState,16,teal);head.add(voiceStatus!!,4f)
        head.btn("设置",sz=14){ime.settings()}
        val scroll=ScrollView(ime);box.add(scroll,2.2f)
        voiceDraft=label(ime.voiceText,19).apply{maxLines=Int.MAX_VALUE;setPadding(dp(18),dp(12),dp(18),dp(10))}
        scroll.addView(voiceDraft)
        val foot=row();box.add(foot)
        when(lastVoiceMode){
            "running"->{
                foot.btn("取消",fill=aux,gap=4){ime.change("keys")}
                foot.btn("停止",fill=accent,color=Color.WHITE,gap=4){ime.recognition?.finish()}
            }
            "done"->{
                foot.btn("取消",fill=aux,gap=4){ime.change("keys")}
                foot.btn("修改",fill=key,gap=4){ime.beginDraft(ime.voiceText,null)}
                foot.btn("确认上屏",fill=accent,color=Color.WHITE,gap=4){ime.write(ime.voiceText);ime.change("keys")}
            }
            else->{
                foot.btn(if(ime.voiceEn)"English" else "普通话",fill=key,gap=4){ime.voiceEn=!ime.voiceEn;drawBoard()}
                foot.btn("开始听写",fill=accent,color=Color.WHITE,gap=4){ime.voiceStart()}
            }
        }
    }
}
