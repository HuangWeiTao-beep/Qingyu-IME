package org.qingyu.ime

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.inputmethodservice.InputMethodService
import android.os.*
import android.text.InputType
import android.view.*
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.BaseInputConnection
import android.widget.*

open class Keyboard:InputMethodService(){
    lateinit var panel:Board
    var mode="keys"
    var zh=false
    var nine=false
        private set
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
    private val target get()=draftField?.connection ?: currentInputConnection
    private var spanStart=-1
    private var cursor=0
    private var updating=false
    private fun resetSpan(){
        composingTarget=null;preeditShown=false;spanStart=-1;cursor=0
    }
    private fun finishPreedit(){
        val ic=composingTarget
        if(preeditShown && ic!=null && ic===target){
            ic.setComposingText("",1)
            ic.finishComposingText()
        }
        resetSpan()
    }
    private fun display(next:Frame){
        val ic=target?:return
        updating=true
        ic.beginBatchEdit()
        try{
            if(next.commit.isNotEmpty()){
                ic.commitText(next.commit,1)
                resetSpan()
            }
            if(next.raw.isNotEmpty()){
                preeditShown=ic.setComposingText(next.spelling,1)
                composingTarget=if(preeditShown)ic else null
                cursor=next.caret.coerceIn(0,next.raw.length)
                draftField?.let{spanStart=BaseInputConnection.getComposingSpanStart(it.text)}
                if(preeditShown && spanStart>=0 && cursor<next.raw.length){
                    val pos=spanStart+next.visualOffset(cursor)
                    ic.setSelection(pos,pos)
                }
            }else finishPreedit()
        }finally{ic.endBatchEdit();updating=false}
    }
    var draftField:DraftField?=null
        private set
    val draft get()=draftField?.text?.toString()
    var editingPhrase=-1
        private set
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
    private var draftOrigin="keys"
    fun openClipboard(){
        if(secure || !active || mode=="clips")return
        finishThen{change("clips")}
    }
    fun closeLibrary()=change(if(draftField!=null)draftOrigin else libraryOrigin)
    fun clearHistory(){
        if(!active || secure || mode!="clips")return
        Library.clearHistory(this)
        panel.drawBoard()
    }
    private val screenState=object:BroadcastReceiver(){
        override fun onReceive(context:Context,intent:Intent){
            if(intent.action==Intent.ACTION_USER_PRESENT){monitor.resume();return}
            if(intent.action!=Intent.ACTION_SCREEN_OFF)return
            monitor.lock()
            recognition?.close();recognition=null;voiceText=""
            if(active){
                generation++;pending.clear();waiting=false
                finishPreedit();frame=Frame()
                draftField=null;editingPhrase=-1;shift.clear();selecting=false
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
        book=Library.get(this)
    }
    fun saveBook(){
        if(!secure && wipe==prefs.getLong("wipe",0))Library.save(this,book)
    }
    private fun exit(){
        mainThread.removeCallbacks(rereadClipboard)
        finishPreedit();generation++;pending.clear();waiting=false;active=false
        recognition?.close();recognition=null
        frame=Frame();engine=false;shift.clear();selecting=false;selected=false
        draftField=null;editingPhrase=-1;voiceText="";mode="keys";secure=true;zh=false;nine=false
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
        zh=!secure && ready() && prefs.getBoolean("defaultZh",prefs.getBoolean("zh",true)) &&
            info.inputType and InputType.TYPE_MASK_VARIATION !in listOf(InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,InputType.TYPE_TEXT_VARIATION_URI)
        nine=!secure && ready() && prefs.getBoolean("nine",false)
        panel.drawBoard()
        if(!secure && ready())openSchema(nine)
    }
    // Schema activation is serialized with input. A focus change invalidates the callback and the queue.
    private fun openSchema(requestNine:Boolean){
        val token=generation
        val ctx=applicationContext
        if(requestNine && !Engine.nineReady(ctx))notice("首次使用，正在准备九键拼音")
        waiting=true
        worker.execute{
            fun open(useNine:Boolean)=runCatching{Engine.begin(ctx,nine=useNine)}.getOrDefault(false)
            val ok=open(requestNine)
            val fallback=!ok && requestNine && open(false)
            mainThread.post{
                if(token!=generation)return@post
                engine=ok || fallback
                if(!ok){
                    pending.clear()
                    nine=false
                    if(fallback){
                        prefs.edit().putBoolean("nine",false).apply()
                        notice("九键未就绪，已切回全键")
                    }else{zh=false;notice("雾凇启动失败，请检查资源")}
                }
                waiting=false
                panel.drawBoard()
                drain()
            }
        }
    }
    fun switchLayout()=enqueue{
        if(secure || !zh || !engine || frame.raw.isNotEmpty())return@enqueue
        nine=!nine
        prefs.edit().putBoolean("nine",nine).apply()
        shift.clear()
        change("keys")
        openSchema(nine)
    }
    private fun applyChoice(choice:Pair<String,List<NinePick>>?){
        if(choice!=null)request(-5,refine=choice.first,picks=choice.second)
    }
    fun refine(reading:String,seen:Frame)=enqueue{
        if(!secure && zh && nine && frame===seen)applyChoice(NineKey.choose(seen,reading))
    }
    fun unlock(pick:NinePick,seen:Frame)=enqueue{
        if(!secure && zh && nine && frame===seen)applyChoice(NineKey.unlock(seen,pick))
    }
    override fun onFinishInputView(finishingInput:Boolean){exit();super.onFinishInputView(finishingInput)}
    override fun onFinishInput(){exit();monitor.privateEditor=false;super.onFinishInput()}
    override fun onWindowHidden(){exit();super.onWindowHidden()}
    override fun onDestroy(){monitor.stop();unregisterReceiver(screenState);exit();super.onDestroy()}
    override fun onUnbindInput(){exit();super.onUnbindInput()}
    override fun onEvaluateFullscreenMode()=false
    override fun onComputeInsets(outInsets:Insets){
        super.onComputeInsets(outInsets)
        // Only the keyboard resizes the host. The editor floats in the IME layer above it.
        if(::panel.isInitialized && draftField!=null)panel.applyFloatingInsets(outInsets)
    }
    override fun onUpdateSelection(oldSelStart:Int,oldSelEnd:Int,newSelStart:Int,newSelEnd:Int,candidatesStart:Int,candidatesEnd:Int){
        super.onUpdateSelection(oldSelStart,oldSelEnd,newSelStart,newSelEnd,candidatesStart,candidatesEnd)
        if(active && !updating && draftField==null && preeditShown && composingTarget===currentInputConnection){
            if(candidatesStart>=0 && candidatesEnd-candidatesStart==frame.spelling.length &&
                newSelStart==newSelEnd && newSelEnd in candidatesStart..candidatesEnd){
                spanStart=candidatesStart
                cursor=frame.rawOffset(newSelEnd-candidatesStart)
            }else if(spanStart>=0 && newSelStart>=0 && (candidatesStart<0 ||
                newSelStart !in spanStart..spanStart+frame.spelling.length ||
                newSelEnd !in spanStart..spanStart+frame.spelling.length)){
                // The editor moved outside our span. Keep its text and release the old session.
                resetSpan();frame=Frame()
                currentInputConnection?.finishComposingText()
                generation++;pending.clear();waiting=false
                worker.execute{Engine.input(-2,0,0)}
                if(mode=="candidates")change("keys") else panel.strip()
            }
        }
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
            if(mode!="clips" && mode!="phrases"){
                if(draftField!=null)draftOrigin=mode else libraryOrigin=mode
            }
            monitor.sync()
            // Clipboard access may lag the window focus handoff. One bounded retry, no polling.
            mainThread.postDelayed(rereadClipboard,250)
        }
        mode=to
        panel.drawBoard()
    }
    fun write(text:String){
        if(!active || text.isEmpty())return
        target?.commitText(text,1)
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
        draftField?.erase() ?: send(KeyEvent.KEYCODE_DEL)
    }
    private fun syncDraftCursor(){
        val field=draftField?:return
        if(preeditShown && spanStart>=0)
            cursor=frame.rawOffset((field.selectionEnd-spanStart).coerceIn(0,frame.spelling.length))
    }
    fun moveHorizontal(direction:Int)=enqueue{
        if(frame.raw.isNotEmpty()){
            syncDraftCursor()
            if(spanStart<0 && draftField==null){
                send(if(direction<0)KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
            }else if(spanStart>=0){
                cursor=(cursor+direction).coerceIn(0,frame.raw.length)
                val pos=spanStart+frame.visualOffset(cursor)
                target?.setSelection(pos,pos)
            }
        }else{
            val field=draftField
            if(field==null)send(if(direction<0)KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT)
            else {
                val it=android.icu.text.BreakIterator.getCharacterInstance()
                it.setText(field.text.toString())
                val next=if(direction<0)it.preceding(field.selectionEnd) else it.following(field.selectionEnd)
                if(next>=0)field.setSelection(next)
            }
        }
    }
    // Serialize dependent key actions, but never wait for JNI on the UI thread.
    private fun enqueue(action:()->Unit){
        if(!active)return
        if(pending.size>=100){notice("输入繁忙");return}
        pending.addLast(action);drain()
    }
    private fun drain(){while(!waiting && pending.isNotEmpty())pending.removeFirst().invoke()}
    private fun request(code:Int,index:Int=0,literal:String?=null,refine:String?=null,picks:List<NinePick>?=null,after:()->Unit={}){
        val token=generation
        val edits=code in 50..57 || code in 'a'.code..'z'.code || code==39 || code==0xff08
        if(edits)syncDraftCursor()
        if(code==0xff08 && cursor==0 && frame.raw.isNotEmpty())return
        val caret=if(edits && cursor<frame.raw.length)cursor else -1
        val limit=if(mode=="candidates"||code==-3)80 else if(nine)24 else 10
        waiting=true
        worker.execute{
            val next=runCatching{Engine.input(code,index,limit,caret,refine)}.getOrNull()
            mainThread.post{
                if(token!=generation)return@post
                if(next==null){
                    finishPreedit();engine=false;zh=false;frame=Frame();notice("中文引擎不可用")
                    change("keys")
                }else{
                    val updated=if(nine)NineKey.carry(frame,next,picks) else next
                    frame=if(code==-3)updated.copy(caret=cursor) else updated
                    if(code!=-3)display(if(literal!=null)next.copy(commit=literal) else next)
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
    fun exactPinyin(c:Char)=enqueue{
        if(zh && nine && !secure && c in 'a'..'z')request(c.code)
    }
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
    fun back()=enqueue{
        if(frame.raw.isEmpty()){erase();return@enqueue}
        syncDraftCursor()
        val last=frame.picks.lastOrNull()
        if(nine && last!=null && cursor==frame.raw.length && last.lengthAtPick==frame.raw.length)
            applyChoice(NineKey.unlock(frame,last))
        else request(0xff08)
    }
    fun space()=enqueue{if(frame.raw.isNotEmpty())request(32) else write(" ")}
    fun enter()=enqueue{
        if(frame.raw.isNotEmpty())request(0xff0d)
        else if(draftField!=null)write("\n")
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
    fun beginDraft(value:String,phrase:Int){
        if(secure || !active || draftField!=null)return
        editingPhrase=phrase;draftField=DraftField(this,value);change("keys")
    }
    fun endDraft(save:Boolean)=enqueue{
        if(draftField==null)return@enqueue
        val done=fun(){
            val t=draft.orEmpty()
            val pos=editingPhrase
            if(save && t.isBlank()){notice("请先输入文字");return}
            draftField=null;editingPhrase=-1
            // Discard key taps queued for the closed dialog, never forward them to the host.
            pending.clear()
            if(save){
                if(pos !in book.phrases.indices)book.phrases.add(0,t) else book.phrases[pos]=t
                saveBook()
            }
            change("phrases")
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
        prepareDictation()?.start()
    }
    internal fun prepareDictation():Dictation?{
        if(!active || secure || mode!="voice" || recognition!=null || draftField!=null)return null
        val editor=currentInputConnection?:return null
        val token=generation
        voiceText="";voiceState="正在加载"
        lateinit var session:Dictation
        session=Dictation(this,voiceEn){state,text,done->
            if(active && token==generation && mode=="voice" && recognition===session){
                if(done)recognition=null
                if(secure || currentInputConnection!==editor){
                    change("keys")
                }else if(done && text.isNotBlank()){
                    // Commit only the final transcript, once. Do not invoke the editor's send action.
                    if(!editor.commitText(text,1))notice("当前输入框无法插入听写内容")
                    change("keys")
                }else{
                    voiceText=if(done)"" else text
                    voiceState=state
                    panel.voiceUpdate()
                }
            }
        }
        session.meter={level,seconds->panel.voiceLevel(level,seconds)}
        recognition=session
        panel.drawBoard()
        return session
    }
    override fun onKeyDown(keyCode:Int,event:KeyEvent):Boolean{
        if(keyCode==KeyEvent.KEYCODE_BACK && active){
            if(frame.raw.isNotEmpty()){clearSpelling();return true}
            if(mode=="clips" || mode=="phrases"){closeLibrary();return true}
            if(draftField!=null && mode=="keys"){endDraft(false);return true}
            if(mode!="keys"){change("keys");return true}
        }
        return super.onKeyDown(keyCode,event)
    }
}
