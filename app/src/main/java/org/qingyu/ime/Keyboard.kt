package org.qingyu.ime

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject

open class Keyboard:InputMethodService(){
    lateinit var panel:Board
    var mode="keys"
    var zh=false
    var secure=true
    var engine=false
    var frame=Frame()
    var selecting=false
    var selected=false
    var shift=Shift()
    var book=ClipBook()
    val recentEmoji=mutableListOf<String>()
    val recentFaces=mutableListOf<String>()
    var preeditShown=false
        private set
    private var composingTarget:android.view.inputmethod.InputConnection?=null
    private fun finishPreedit(){
        val ic=composingTarget
        if(preeditShown && ic!=null && ic===currentInputConnection){
            ic.setComposingText("",1)
            ic.finishComposingText()
        }
        composingTarget=null;preeditShown=false
    }
    private fun display(next:Frame){
        if(draft!=null){write(next.commit);return}
        val ic=currentInputConnection?:return
        ic.beginBatchEdit()
        try{
            if(next.commit.isNotEmpty()){
                ic.commitText(next.commit,1)
                composingTarget=null;preeditShown=false
            }
            if(next.raw.isNotEmpty()){
                preeditShown=ic.setComposingText(next.display.ifBlank{next.raw},1)
                composingTarget=if(preeditShown)ic else null
            }else finishPreedit()
        }finally{ic.endBatchEdit()}
    }
    var draft:String?=null
    var editingPhrase:Int?=null
    var voiceText=""
    var voiceState=""
    var recognition:Dictation?=null
    var voiceEn=false
    private var wipe=0L
    private var generation=0
    private var waiting=false
    private val pending=ArrayDeque<()->Unit>()
    private var active=false
    private val clipboard get()=getSystemService(ClipboardManager::class.java)
    private lateinit var monitor:ClipMonitor
    private val rereadClipboard=Runnable{
        if(active && !secure && mode=="clips")monitor.sync()
    }
    var libraryOrigin="keys"
        private set
    fun closeLibrary()=change(libraryOrigin)
    private val screenState=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){
            if(intent.action==Intent.ACTION_USER_PRESENT){monitor.resume();return}
            if(intent.action!=Intent.ACTION_SCREEN_OFF)return
            monitor.lock()
            recognition?.close();recognition=null;voiceText=""
            if(active){
                generation++;pending.clear();waiting=false
                finishPreedit();frame=Frame()
                draft=null;editingPhrase=null;shift.clear();selecting=false
                if(zh||engine)worker.execute{Engine.input(-2,0,0)}
                change("keys")
            }
        }
    }
    override fun onCreate(){
        super.onCreate()
        val f=IntentFilter(Intent.ACTION_SCREEN_OFF).apply{addAction(Intent.ACTION_USER_PRESENT)}
        if(Build.VERSION.SDK_INT>=33)registerReceiver(screenState,f,Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenState,f)
        loadBook()
        monitor=ClipMonitor(this){text->
            if(prefs.getLong("wipe",0)!=wipe)loadBook()
            book.record(text)
            if(active && !secure && mode=="clips")panel.refreshClips()
        }
        monitor.start()
    }
    override fun onCreateInputView():View{
        panel=Board(this)
        panel.drawBoard()
        return panel.root
    }
    private fun loadBook(){
        recentEmoji.clear();recentFaces.clear()
        wipe=prefs.getLong("wipe",0)
        book=ClipBook()
        runCatching{
            val stored=JSONObject(prefs.getString("book",null)?:return)
            fun read(name:String,into:MutableList<String>){
                val arr=stored.getJSONArray(name)
                into.clear();for(i in 0 until arr.length())into.add(arr.getString(i))
            }
            read("p",book.pins); read("s",book.phrases)
        }
    }
    fun saveBook(){
        if(secure||wipe!=prefs.getLong("wipe",0))return
        val obj=JSONObject().put("p",JSONArray(book.pins)).put("s",JSONArray(book.phrases))
        prefs.edit().putString("book",obj.toString()).apply()
    }
    private fun exit(){
        mainThread.removeCallbacks(rereadClipboard)
        finishPreedit();generation++;pending.clear();waiting=false;active=false
        recognition?.close();recognition=null
        frame=Frame();engine=false;shift.clear();selecting=false;selected=false
        draft=null;editingPhrase=null;voiceText="";mode="keys";secure=true;zh=false
        if(::panel.isInitialized)panel.stop()
        worker.execute{Engine.end()}
    }
    override fun onStartInput(attribute:EditorInfo,restarting:Boolean){
        exit()
        // Android also starts input for windows without a text editor, e.g. a reading page.
        // A visible TYPE_NULL keyboard still uses the conservative onStartInputView policy.
        monitor.privateEditor=if(attribute.inputType==InputType.TYPE_NULL)
            attribute.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING!=0
        else privateField(attribute.inputType,attribute.imeOptions)
        super.onStartInput(attribute,restarting)
    }
    override fun onStartInputView(info:EditorInfo,restarting:Boolean){
        super.onStartInputView(info,restarting)
        exit()
        if(!::panel.isInitialized)return
        if(prefs.getLong("wipe",0)!=wipe)loadBook()
        active=true
        secure=privateField(info.inputType,info.imeOptions)
        monitor.privateEditor=secure
        monitor.resume()
        libraryOrigin="keys"
        val numeric=(info.inputType and InputType.TYPE_MASK_CLASS) in 2..4
        mode=if(numeric)"numbers" else "keys"
        selected=info.initialSelStart>=0 && info.initialSelEnd!=info.initialSelStart
        zh=!secure && ready() && prefs.getBoolean("zh",true) &&
            info.inputType and InputType.TYPE_MASK_VARIATION !in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,InputType.TYPE_TEXT_VARIATION_URI)
        panel.drawBoard()
        if(!secure && ready()){
            val token=generation
            val ctx=applicationContext
            worker.execute {
                val ok=runCatching{Engine.begin(ctx)}.getOrDefault(false)
                mainThread.post{
                    if(token==generation){
                        engine=ok
                        if(!ok){zh=false;notice("雾凇启动失败，请检查资源")}
                        panel.drawBoard()
                    }
                }
            }
        }
    }
    override fun onFinishInputView(finishingInput:Boolean){exit();super.onFinishInputView(finishingInput)}
    override fun onFinishInput(){exit();monitor.privateEditor=false;super.onFinishInput()}
    override fun onWindowHidden(){exit();super.onWindowHidden()}
    override fun onDestroy(){monitor.stop();unregisterReceiver(screenState);exit();super.onDestroy()}
    override fun onUnbindInput(){exit();super.onUnbindInput()}
    override fun onEvaluateFullscreenMode()=false
    override fun onUpdateSelection(oldSelStart:Int,oldSelEnd:Int,newSelStart:Int,newSelEnd:Int,candidatesStart:Int,candidatesEnd:Int){
        super.onUpdateSelection(oldSelStart,oldSelEnd,newSelStart,newSelEnd,candidatesStart,candidatesEnd)
        val now=newSelStart>=0 && newSelEnd!=newSelStart
        if(now!=selected){selected=now;if(active&&mode=="edit")panel.selection()}
    }
    fun notice(s:String){Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}
    fun settings(){
        recognition?.close();recognition=null
        startActivity(Intent(this,Settings::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
    fun change(to:String){
        if(secure && to !in listOf("numbers","keys","symbols"))return
        if(mode=="voice"&&to!="voice"){recognition?.close();recognition=null;voiceText=""}
        if(mode=="edit"&&to!="edit")selecting=false
        mainThread.removeCallbacks(rereadClipboard)
        if(to=="clips"){
            if(mode=="keys" || mode=="numbers" || mode=="edit")libraryOrigin=mode
            monitor.sync()
            // Clipboard access may lag the window focus handoff. One bounded retry, no polling.
            mainThread.postDelayed(rereadClipboard,250)
        }
        mode=to
        panel.drawBoard()
    }
    fun write(text:String){
        if(!active || text.isEmpty())return
        val draftText=draft
        if(draftText!=null){
            if(draftText.length+text.length<=12000)draft=draftText+text
            panel.strip()
        }else currentInputConnection?.commitText(text,1)
    }
    private fun send(code:Int,expand:Boolean=false,ctrl:Boolean=false){
        val ic=currentInputConnection?:return
        val t=SystemClock.uptimeMillis()
        val mods=(if(expand)KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0) or (if(ctrl)KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON else 0)
        for(a in 0..1)ic.sendKeyEvent(KeyEvent(t,t,a,code,0,mods,KeyCharacterMap.VIRTUAL_KEYBOARD,0,KeyEvent.FLAG_SOFT_KEYBOARD))
    }
    fun arrow(code:Int){if(!secure)send(code,selecting)}
    fun jump(end:Boolean){if(!secure)send(if(end)KeyEvent.KEYCODE_MOVE_END else KeyEvent.KEYCODE_MOVE_HOME,selecting,true)}
    private fun erase(){
        val s=draft
        if(s==null)send(KeyEvent.KEYCODE_DEL)
        else if(s.isNotEmpty()){
            val it=android.icu.text.BreakIterator.getCharacterInstance()
            it.setText(s);it.last();draft=s.take(it.previous().coerceAtLeast(0));panel.strip()
        }
    }
    // Serialize dependent key actions, but never wait for JNI on the UI thread.
    private fun enqueue(action:()->Unit){
        if(!active)return
        if(pending.size>=100){notice("输入繁忙");return}
        pending.addLast(action);drain()
    }
    private fun drain(){while(!waiting && pending.isNotEmpty())pending.removeFirst().invoke()}
    private fun request(code:Int,index:Int=0,literal:String?=null,after:()->Unit={}){
        val token=generation
        val limit=if(mode=="candidates"||code==-3)80 else 10
        waiting=true
        worker.execute{
            val next=runCatching{Engine.input(code,index,limit)}.getOrNull()
            mainThread.post{
                if(token!=generation)return@post
                if(next==null){
                    finishPreedit();engine=false;zh=false;frame=Frame();notice("中文引擎不可用")
                    change("keys")
                }else{
                    frame=next
                    display(if(literal!=null)next.copy(commit=literal) else next)
                    if(mode=="candidates" && code!=-3)change("keys") else panel.strip()
                    after()
                }
                waiting=false;drain()
            }
        }
    }
    fun finishThen(action:()->Unit)=enqueue{
        if(frame.raw.isNotEmpty())request(-4,after=action) else action()
    }
    fun text(s:String)=finishThen{write(s)}
    fun key(c:Char){
        val upper=shift.state!=Caps.OFF
        val chinese=zh && !upper
        if(shift.state==Caps.ONCE){shift.used();panel.letters()}
        if(chinese)enqueue{if(zh&&!secure)request(c.code) else write(c.toString())}
        else text(if(upper)c.uppercase() else c.toString())
    }
    fun punctuation(c:String){
        if(c=="'"&&zh)enqueue{if(frame.raw.isNotEmpty())request(39) else write(c)}
        else text(c)
    }
    fun pick(i:Int,seen:Frame)=enqueue{if(frame===seen)request(-1,i)}
    fun clearSpelling()=enqueue{request(-2){change("keys")}}
    fun expand()=enqueue{if(frame.raw.isNotEmpty())request(-3){change("candidates")}}
    fun back()=enqueue{if(frame.raw.isNotEmpty())request(0xff08) else erase()}
    fun space()=enqueue{if(frame.raw.isNotEmpty())request(32) else write(" ")}
    fun enter()=enqueue{
        if(frame.raw.isNotEmpty())request(0xff0d)
        else if(draft!=null)write("\n")
        else if(!sendDefaultEditorAction(true))send(KeyEvent.KEYCODE_ENTER)
    }
    fun toggleLang()=enqueue{
        if(secure){notice("隐私模式仅允许直接输入");return@enqueue}
        if(!zh && !engine){notice("请先导入雾凇拼音");settings();return@enqueue}
        val raw=frame.raw
        fun switch(){
            zh=!zh;shift.clear();prefs.edit().putBoolean("zh",zh).apply();change("keys")
        }
        // Read the raw sequence after pending keys. Clear Rime without selecting or learning a word.
        if(zh && raw.isNotEmpty())request(-2,literal=raw){switch()} else switch()
    }
    fun beginDraft(value:String,phrase:Int?){
        editingPhrase=phrase;draft=value;change("keys")
    }
    fun endDraft(save:Boolean)=enqueue{
        val done={
            val t=draft.orEmpty()
            val pos=editingPhrase
            draft=null;editingPhrase=null
            if(pos==null){if(save)write(t);change("keys")}
            else {
                if(save&&t.isNotBlank()){
                    if(pos<0)book.phrases.add(0,t) else book.phrases[pos]=t
                    saveBook()
                }
                change("phrases")
            }
        }
        if(frame.raw.isNotEmpty())request(if(save)-4 else -2,after=done) else done()
    }
    fun copy(cut:Boolean){
        if(secure)return
        val ic=currentInputConnection?:return
        if(ic.getSelectedText(0).isNullOrBlank()){notice("请先选择文字");return}
        if(ic.performContextMenuAction(if(cut)android.R.id.cut else android.R.id.copy)){
            // Respect the sensitivity flag supplied by the editor, including asynchronous copies.
            monitor.sync();selecting=false;panel.drawBoard()
        }else notice("此应用不支持这项操作")
    }
    fun paste(){
        if(secure)return
        val clip=runCatching{clipboard.primaryClip}.getOrNull()
        val s=if(clip==null||clip.itemCount==0)null else clip.getItemAt(0).text?.toString()
        if(s.isNullOrEmpty()){notice("没有可粘贴的文字");return}
        if(s.length>100000){notice("文字过长");return}
        write(s)
        if(mode=="clips")monitor.sync()
    }
    fun voiceStart(){
        if(secure||mode!="voice"||recognition!=null)return
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED||!voiceReady(voiceEn)){
            notice("请先导入模型并授权麦克风");settings();return
        }
        voiceText="";voiceState="正在加载"
        val token=generation
        recognition=Dictation(this,voiceEn){state,text,done->
            if(active&&token==generation&&mode=="voice"){
                voiceText=text;voiceState=state
                if(done)recognition=null
                panel.voiceUpdate()
            }
        }
        panel.drawBoard();recognition?.start()
    }
    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
        if(keyCode==KeyEvent.KEYCODE_BACK && active){
            if(frame.raw.isNotEmpty()){clearSpelling();return true}
            if(draft!=null){endDraft(false);return true}
            if(mode!="keys"){change(if(mode in listOf("clips","phrases"))libraryOrigin else "keys");return true}
        }
        return super.onKeyDown(keyCode,event)
    }
}
