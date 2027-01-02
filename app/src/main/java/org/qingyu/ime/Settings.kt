package org.qingyu.ime

import android.Manifest
import android.app.Dialog
import android.content.*
import android.content.pm.PackageManager
import android.graphics.*
import android.net.Uri
import android.os.*
import android.text.*
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import java.io.File
import android.provider.Settings as SystemSettings
import org.qingyu.ime.R.drawable.*

private const val SITE="https://github.com/HuangWeiTao-beep/Qingyu-IME"
private val themes=listOf("跟随系统","浅色","深色")
private val voiceNames=listOf("普通话","English")
private val labels=listOf("雾凇拼音","中文语音","英文语音","语音检测")
private val initials=listOf("文","中","EN","")
private val sizes=listOf(17,37,33,2)
private val categories=listOf("历史记录","常用语","置顶")
private val dataGroups=listOf("个人词库","剪贴历史","置顶内容","常用语")

private enum class Page(val title:String){
    HOME("青屿输入法"), INPUT("键盘与输入"), LOOK("外观与布局"), VOICE("语音输入"),
    CLIPS("剪贴板与常用语"), RESOURCES("离线资源"), WORDS("个人词库"), PRIVACY("隐私与安全"),
    DATA("数据管理"), ABOUT("关于青屿"), TRIAL("试输入")
}

class Settings:SettingsUI(){
    private lateinit var root:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var page:LinearLayout
    private var current=Page.HOME
    private val stack=mutableListOf<Pair<Page,Int>>()
    private var clipTab=0
    private val book get()=Library.get(this)
    private val manager get()=getSystemService(InputMethodManager::class.java)
    private val english get()=prefs.getBoolean("voiceEn",false)
    private val defaultZh get()=prefs.getBoolean("defaultZh",prefs.getBoolean("zh",true))
    private var trial=""
    private var speech:Dictation?=null
    private var firstLaunch=true
    private var resumed=false
    private var imeState=0
    private var busy=false
    private var status=""
    private val version by lazy{packageManager.getPackageInfo(packageName,0).versionName.orEmpty()}

    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        if(state!=null){
            current=Page.valueOf(checkNotNull(state.getString("page")))
            clipTab=state.getInt("tab")
            state.getStringArrayList("stack")?.forEach{stack.add(Page.valueOf(it) to 0)}
        }
        draw()
    }
    override fun onSaveInstanceState(out:Bundle){
        super.onSaveInstanceState(out)
        out.putString("page",current.name)
        out.putInt("tab",clipTab)
        out.putStringArrayList("stack",ArrayList(stack.map{it.first.name}))
    }
    override fun onResume(){
        super.onResume();resumed=true
        if(!firstLaunch && current!=Page.TRIAL)draw()
        firstLaunch=false
    }
    override fun onPause(){
        resumed=false
        speech?.close();speech=null
        super.onPause()
    }
    override fun onDestroy(){
        modal?.dismiss();super.onDestroy()
    }
    override fun onWindowFocusChanged(hasFocus:Boolean){
        super.onWindowFocusChanged(hasFocus)
        if(hasFocus && resumed && current==Page.HOME && inputState()!=imeState)draw()
    }
    private fun inputState():Int {
        val chosen=SystemSettings.Secure.getString(contentResolver,SystemSettings.Secure.DEFAULT_INPUT_METHOD)
        if(chosen?.let{ComponentName.unflattenFromString(it)}?.packageName==packageName)return 2
        return if(manager.enabledInputMethodList.any{it.packageName==packageName})1 else 0
    }
    private fun go(p:Page){
        stack.add(current to scroll.scrollY)
        showPage(p,0)
    }
    private fun showPage(p:Page,y:Int){
        modal?.dismiss()
        speech?.close();speech=null
        if(current==Page.TRIAL)manager.hideSoftInputFromWindow(root.windowToken,0)
        current=p;draw(y)
    }
    @Deprecated("Use system back")
    override fun onBackPressed()=back()
    private fun back(){
        if(stack.isEmpty()){finish();return}
        val (p,y)=stack.removeAt(stack.lastIndex)
        showPage(p,y)
    }
    private fun open(intent:Intent){
        runCatching{startActivity(intent)}.onFailure{toast("未找到可用的应用")}
    }
    private fun browse(url:String)=open(Intent(Intent.ACTION_VIEW,Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    private fun activate(){
        when(inputState()){
            0->open(Intent(SystemSettings.ACTION_INPUT_METHOD_SETTINGS))
            else->manager.showInputMethodPicker()
        }
    }
    private fun set(key:String,on:Boolean){
        val edit=prefs.edit().putBoolean(key,on)
        if(key=="autoClips")edit.putLong("clipSince",System.currentTimeMillis())
        edit.apply();draw()
    }
    private fun theme(new:Int){prefs.edit().putInt("theme",new).apply();draw()}

    @Suppress("DEPRECATION")
    private fun draw(y:Int=if(::scroll.isInitialized)scroll.scrollY else 0){
        dark=Colors(this).dark
        window.statusBarColor=bg;window.navigationBarColor=bg
        val sensitive=current in listOf(Page.CLIPS,Page.WORDS,Page.TRIAL,Page.VOICE) || (current==Page.HOME && trial.isNotEmpty())
        if(sensitive)window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        root=col().apply{setBackgroundColor(bg);isFocusableInTouchMode=true}
        val margin=((resources.displayMetrics.widthPixels-px(393))/2).coerceAtLeast(0)
        root.setPadding(margin,0,margin,0)
        root.setOnApplyWindowInsetsListener{v,i->
            val l=i.systemWindowInsetLeft;val r=i.systemWindowInsetRight
            val side=((resources.displayMetrics.widthPixels-l-r-px(393))/2).coerceAtLeast(0)
            v.setPadding(l+side,i.systemWindowInsetTop,r+side,i.systemWindowInsetBottom)
            i
        }
        header()
        page=col().apply{setPadding(px(19),px(6),px(19),px(if(current==Page.TRIAL)12 else 20))}
        scroll=ScrollView(this).apply{
            isVerticalScrollBarEnabled=false
            isFillViewport=current==Page.TRIAL
            addView(page)
        }
        root.put(scroll,-1,0,1f)
        if(busy && current!=Page.TRIAL){
            page.put(ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal).apply{isIndeterminate=true},-1,px(8))
            page.hintLine("正在处理…")
        }
        when(current){
            Page.HOME->home()
            Page.INPUT->input()
            Page.LOOK->appearance()
            Page.VOICE->voice()
            Page.RESOURCES->resourcesPage()
            Page.WORDS->words()
            Page.CLIPS->clips()
            Page.PRIVACY->privacy()
            Page.DATA->data()
            Page.ABOUT->about()
            Page.TRIAL->trial()
        }
        setContentView(root)
        if(Build.VERSION.SDK_INT>=30){
            val bars=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if(dark)0 else bars,bars)
        }else window.decorView.systemUiVisibility=if(dark)0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        val sc=scroll
        if(y>0)sc.post{sc.scrollTo(0,y)}
        root.requestApplyInsets()
    }
    private fun header(){
        val nav=row()
        if(current==Page.HOME){
            nav.pad(20,0)
            nav.put(txt(current.title,26,ink,true).apply{letterSpacing=.015f},0,-2,1f,left=4)
            nav.put(iconButton(if(dark)qy_sun else qy_moon,if(dark)"切换至浅色模式" else "切换至深色模式"){
                theme(if(dark)1 else 2)
            }.apply{background=shape(paper,23)},px(42),px(42))
        }else{
            nav.pad(12,0)
            nav.put(iconButton(ic_back,"返回"){back()},px(44),px(44))
            nav.put(txt(current.title,19,ink,true,true),0,-2,1f)
            val next=when(current){
                Page.LOOK->txt("还原",14,green,center=true).apply{tap{
                    prefs.edit().remove("size").remove("radius").remove("theme").remove("sound").remove("buzz").apply()
                    draw()
                }}
                Page.TRIAL->txt("完成",14,green,center=true).apply{tap{back()}}
                Page.RESOURCES->iconButton(ic_plus,"导入资源"){pickResources()}
                Page.WORDS->iconButton(ic_plus,"添加词条"){editTerm()}
                Page.CLIPS->if(clipTab==0)iconButton(ic_sweep,"清空历史"){clearHistory()} else Space(this)
                else->Space(this)
            }
            nav.put(next,px(44),px(44))
        }
        root.put(nav,-1,px(if(current==Page.HOME)63 else 55))
    }
    private fun LinearLayout.link(p:Page,art:Int,value:String="")=item(p.title,art,value){go(p)}
    private fun home(){
        imeState=inputState()
        val hero=col().apply{background=Lake(lake,dark,true);setPadding(px(16),px(22),px(16),px(15))}
        val identity=row()
        identity.put(image(qy_logo,0),px(53),px(53))
        val info=col()
        info.put(txt("青屿",21,tone(0x103e38,0xedf7f6),true).apply{letterSpacing=.06f})
        val state=row()
        state.put(View(this).apply{background=shape(if(imeState==2)tone(0x129e74,0x6be2bf) else 0xffd48932.toInt(),8)},px(8),px(8))
        state.put(txt(listOf("尚未启用","已启用 · 待切换","正在使用")[imeState],13,tone(0x346e62,0xa4ded5)),-2,left=6)
        info.put(state,top=4);identity.put(info,-2,left=14)
        identity.tap("输入法状态"){activate()}
        hero.put(identity,-2,-2,left=4)
        hero.space()
        if(imeState==2){
            val test=row().apply{background=shape(if(dark)0xd9192931.toInt() else 0xdaffffff.toInt(),13);pad(14,0)}
            test.put(image(qy_pen,muted),px(19),px(19))
            test.put(txt(trial.ifEmpty{"在这里试试输入…"},15,muted).apply{setSingleLine();ellipsize=TextUtils.TruncateAt.END},0,-2,1f,left=10)
            test.put(image(qy_kbd,green),px(21),px(21))
            test.tap("试输入"){go(Page.TRIAL)}
            hero.put(test,-1,px(46))
        }else hero.put(action(if(imeState==0)"启用青屿输入法" else "切换至青屿"){activate()})
        page.put(hero,-1,px(155))
        page.heading("输入设置")
        page.card{
            link(Page.INPUT,qy_kbd)
            link(Page.LOOK,qy_style,themes[prefs.getInt("theme",0)])
            link(Page.VOICE,ic_mic,voiceNames[if(english)1 else 0])
            link(Page.CLIPS,qy_board)
        }
        page.heading("资源与数据")
        val n=packs.indices.count{installed(it)}
        page.card{
            link(Page.RESOURCES,qy_box,if(n==4)"已就绪" else "$n / 4")
            link(Page.WORDS,qy_book)
            link(Page.PRIVACY,qy_shield)
        }
        page.card(16){link(Page.ABOUT,qy_info,version)}
    }
    private fun trial(){
        val box=page.card{
            pad(17)
            val counter=txt("",14,muted)
            val editor=EditText(this@Settings).apply{
                background=null;gravity=Gravity.TOP or Gravity.START
                pad(2,0);setLineSpacing(0f,1.3f)
                setTextColor(ink);setHintTextColor(muted);textSize=18f
                hint=if(ready())"试试输入 nihao 或 qingyu" else "在这里试试输入…"
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                isSaveEnabled=false
                addTextChangedListener(object:TextWatcher{
                    override fun beforeTextChanged(s:CharSequence?,start:Int,count:Int,after:Int){}
                    override fun onTextChanged(s:CharSequence?,start:Int,before:Int,count:Int){}
                    override fun afterTextChanged(t:Editable?){
                        trial=t.toString()
                        counter.text="${trial.codePointCount(0,trial.length)} 字"
                    }
                })
                setText(trial);setSelection(length())
            }
            put(editor,-1,0,1f)
            val foot=row()
            foot.put(counter,0,-2,1f)
            foot.put(txt("清空",14,green).apply{pad(5);tap{editor.text.clear()}},-2)
            put(foot)
            editor.post{
                if(editor.isAttachedToWindow){
                    editor.requestFocus()
                    manager.showSoftInput(editor,InputMethodManager.SHOW_IMPLICIT)
                }
            }
        }
        box.background=Lake(lake,dark,false,trial=true)
        box.minimumHeight=px(110)
        box.layoutParams=LinearLayout.LayoutParams(-1,0,1f)
    }
    private fun LinearLayout.pref(key:String,title:String,sub:String="",default:Boolean=true){
        toggle(key,title,sub,default){set(key,it)}
    }
    private fun feedback(){
        page.heading("按键反馈")
        page.card{
            pref("buzz","按键振动")
            pref("sound","按键音效",default=false)
            if(current==Page.INPUT && prefs.getBoolean("sound",false))slider("音量","volume",0,100,5,25,"%"){}
        }
    }
    private fun input(){
        page.heading("中文键盘",10)
        page.tabs(listOf("全键拼音","九键拼音"),if(prefs.getBoolean("nine",false))1 else 0){which->
            if(busy)return@tabs
            if(which==1 && ready() && !Engine.nineReady(this)){
                job{ctx->
                    check(Engine.begin(ctx,nine=true))
                    Engine.end()
                    ctx.prefs.edit().putBoolean("nine",true).apply()
                    "九键拼音已就绪"
                }
            }else set("nine",which==1)
        }
        page.heading("输入偏好")
        page.card{
            item("默认语言",value=if(defaultZh)"中文" else "英文"){
                sheet("默认语言"){dialog->
                    card{listOf("中文","英文").forEachIndexed{i,t->
                        item(t,tail=if((i==0)==defaultZh)image(qy_check,green) else null,chevron=false){
                            dialog.dismiss();set("defaultZh",i==0)
                        }
                    }}
                }
            }
            pref("preview","按键预览")
            pref("swipe","上滑输入符号")
            pref("dbl","再次点按 Shift 锁定大写")
        }
        page.heading("空格键")
        page.card{pref("slide","左右滑动移动光标");pref("repeat","长按连续输入空格")}
        feedback()
        page.put(action("试输入",id=qy_kbd){go(Page.TRIAL)},top=16)
    }
    private fun appearance(){
        val sample=KeyPreview(this,this).apply{tap("打开试输入"){go(Page.TRIAL)}}
        page.put(sample)
        page.heading("界面主题")
        page.tabs(themes,prefs.getInt("theme",0),listOf(qy_device,qy_sun,qy_moon)){theme(it)}
        page.heading("键盘布局")
        page.card{
            slider("键盘高度","size",80,120,5,100,"%"){sample.percent=it;sample.requestLayout()}
            slider("按键圆角","radius",0,16,1,8," dp"){sample.radius=it;sample.invalidate()}
        }
        feedback()
    }
    // The existing serial Rime worker also owns deployment and data changes.
    private fun job(work:(Context)->String){
        if(busy){toast("请等待当前操作完成");return}
        val app=applicationContext
        busy=true;status="";draw()
        worker.execute{
            val result=runCatching{work(app)}.getOrElse{"操作失败，请检查原始文件和可用空间"}
            mainThread.post{
                if(!isDestroyed){
                    busy=false;status=result
                    if(current!=Page.TRIAL && modal==null && speech==null)draw()
                    if(resumed&&current!=Page.RESOURCES)toast(result)
                }
            }
        }
    }
    private fun pickResources(){
        if(busy){toast("正在处理");return}
        val intent=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{
            type="*/*";addCategory(Intent.CATEGORY_OPENABLE);putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true)
        }
        runCatching{startActivityForResult(intent,42)}.onFailure{toast("未找到文件选择器")}
    }
    @Deprecated("System picker")
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){
        if(requestCode!=42||resultCode!=RESULT_OK)return
        val items=data?.clipData
        val uris=if(items!=null)(0 until items.itemCount).mapNotNull{items.getItemAt(it).uri} else listOfNotNull(data?.data)
        if(uris.size !in 1..4){toast("请选择 1 至 4 个文件");return}
        job{ctx->uris.joinToString("\n"){install(ctx,it)}}
    }
    private fun installed(i:Int)=if(i==0)ready() else File(base,packs[i].file).length()==packs[i].expanded
    private fun resourcesPage(){
        fun LinearLayout.pack(i:Int){
            val ok=installed(i)
            val tail=if(ok)row().apply{
                put(image(qy_check,green),px(16),px(16))
                put(txt("已就绪",14,green),-2,left=4)
                put(image(qy_right,dim),px(16),px(16),left=6)
            }else null
            item(labels[i],if(i==3)qy_audio else 0,if(ok)"" else "下载","${sizes[i]} MB",initials[i],tail=tail,chevron=false){
                if(!ok)browse(packs[i].link) else resourceDetails(i)
            }
        }
        page.heading("拼音输入",10)
        page.card{pack(0)}
        page.heading("语音识别")
        page.card{for(i in 1..3)pack(i)}
        page.put(action("从本地导入资源",id=qy_file){pickResources()},top=16)
        page.hintLine("下载会打开浏览器并联网。导入时选择原文件，无需解压。")
        if(status.isNotEmpty())page.hintLine(status)
    }
    private fun resourceDetails(i:Int){
        sheet(labels[i]){dialog->
            card{item("${sizes[i]} MB",if(i==3)qy_audio else 0,"已就绪",mono=initials[i])}
            hintLine(listOf("提供中文全拼和候选词。","普通话听写需要中文语音和语音检测。","英语听写需要英文语音和语音检测。","中文和英文听写共用此资源。")[i])
            put(action("重新导入"){dialog.dismiss();pickResources()})
            put(action("在浏览器中下载",true){dialog.dismiss();browse(packs[i].link)},top=10)
            put(txt("移除资源",15,danger,center=true).apply{
                pad(10);tap{
                    confirm("移除"+labels[i],if(i==0)"保留个人词库。再次导入雾凇拼音后可继续使用。" else "移除后需重新导入才能使用相关听写功能。","移除"){
                        job{c->
                            if(i==0){
                                Engine.shutdown()
                                check(File(c.base,"user/ready").delete())
                                check(File(c.base,"ice").deleteRecursively())
                                check(File(c.base,"user/build").deleteRecursively())
                            }else check(File(c.base,packs[i].file).delete())
                            "已移除"+labels[i]
                        }
                    }
                }
            },top=5)
        }
    }
    private fun granted()=checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED
    private fun permission(){
        if(granted() || (prefs.getBoolean("requestedMic",false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO))){
            open(Intent(SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:$packageName")))
        }else{
            prefs.edit().putBoolean("requestedMic",true).apply()
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO),11)
        }
    }
    private fun LinearLayout.permissionRow(){
        item("麦克风权限",ic_mic,if(granted())"已授权" else "未授权"){permission()}
    }
    private fun voice(){
        val area=FrameLayout(this)
        val meter=SpeechMeter(this).apply{illustrative=true}
        val mic=image(ic_mic,Color.WHITE)
        area.addView(meter,FrameLayout.LayoutParams(-1,px(84),Gravity.CENTER))
        area.addView(mic,FrameLayout.LayoutParams(px(32),px(32),Gravity.CENTER))
        page.put(area,-1,px(106),top=8)
        val title=txt("离线听写",16,ink,true,true)
        val transcript=txt("点击麦克风试用听写",13,muted,center=true).apply{
            maxLines=4;ellipsize=TextUtils.TruncateAt.START
        }
        page.put(title,top=1);page.put(transcript,top=6)
        page.heading("听写语言",34)
        page.tabs(voiceNames,if(english)1 else 0){if(speech==null)set("voiceEn",it==1)}
        page.heading("语音设置")
        page.card{
            permissionRow()
            link(Page.RESOURCES,qy_box,if(voiceReady(english))"已就绪" else "待导入")
        }
        page.hintLine("单次最长 30 秒，录音仅在本机处理。")
        area.tap("试用听写"){
            val running=speech
            if(running!=null){
                if(meter.recording)running.finish() else {running.close();speech=null;draw()}
                return@tap
            }
            if(!voiceReady(english)){toast("请先导入语音和语音检测资源");go(Page.RESOURCES);return@tap}
            if(!granted()){permission();return@tap}
            title.text="正在加载";transcript.text=""
            mic.setImageResource(ic_stop)
            area.contentDescription="停止听写"
            lateinit var session:Dictation
            session=Dictation(this,english){state,text,done->
                if(speech===session && resumed){
                    title.text=state
                    transcript.text=text
                    if(done){
                        speech=null;meter.recording=false
                        mic.setImageResource(ic_mic);area.contentDescription="试用听写"
                        if(text.isNotBlank()){trial=text;go(Page.TRIAL)}
                    }else if(state=="正在听写")meter.recording=true
                }
            }
            session.meter={level,time->meter.push(level);title.text="正在听写　${time} s / 30 s"}
            speech=session;session.start()
        }
    }
    private fun LinearLayout.learnRow(){
        toggle("learn","学习常用词"){on->
            job{ctx->PersonalData.update(ctx,learn=on);if(on)"已开启学习" else "已关闭学习"}
        }
    }
    private fun words(){
        val entries=PersonalData.terms(this)
        page.card{learnRow()}
        page.heading("个人词库 · ${entries.size}")
        page.card{
            if(entries.isEmpty())empty("暂无自定义词条")
            entries.forEach{term->item(term.word,value=term.code,tail=image(qy_pen,green)){editTerm(term)}}
        }
        page.put(action("添加词条",id=ic_plus){editTerm()},top=16)
        page.hintLine("这里只列出手动添加的词条。雾凇自动学习的记录可在数据管理中清除。")
    }
    private fun field(value:String,placeholder:String,limit:Int,lines:Int=1)=EditText(this).apply{
        background=shape(paper,13);pad(13)
        setTextColor(ink);setHintTextColor(muted)
        hint=placeholder;isSaveEnabled=false;gravity=Gravity.TOP or Gravity.START
        inputType=InputType.TYPE_CLASS_TEXT or if(lines==1)0 else InputType.TYPE_TEXT_FLAG_MULTI_LINE
        setLines(lines);maxLines=lines;textSize=16f
        filters=arrayOf(InputFilter.LengthFilter(limit))
        setText(value);setSelection(length())
    }
    private fun LinearLayout.editActions(dialog:Dialog,remove:(()->Unit)?,save:()->Unit){
        val buttons=row()
        buttons.put(action("取消",true){dialog.dismiss()},0,-2,1f)
        buttons.put(action("保存"){save()},0,-2,1f,left=10)
        put(buttons,top=14)
        if(remove!=null)put(txt("删除",15,danger,center=true).apply{
            pad(9);tap{confirm("删除条目","删除后无法撤销。"){remove()}}
        },top=4)
    }
    private fun editTerm(old:Term?=null){
        sheet(if(old==null)"新建词条" else "编辑词条",true){dialog->
            val word=field(old?.word.orEmpty(),"输入词条",64)
            val code=field(old?.code.orEmpty(),"拼音或简码，例如 qingyu",48).apply{
                inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS
            }
            put(word);put(code,top=9)
            val words=PersonalData.terms(this@Settings).toMutableList()
            if(old!=null)words.remove(old)
            fun applyChanges(){
                dialog.dismiss()
                job{c->PersonalData.update(c,words);if(c.ready())"个人词库已更新" else "词条已保存，导入雾凇拼音后生效"}
            }
            editActions(dialog,if(old==null)null else ({applyChanges()})){
                val term=runCatching{Term(word.text.toString().trim(),code.text.toString().trim().lowercase())}.getOrNull()
                when{
                    term==null->toast("请填写词条和字母简码")
                    term in words->toast("已有相同词条")
                    else->{words.add(0,term);applyChanges()}
                }
            }
        }
    }
    private fun LinearLayout.empty(label:String){put(txt(label,14,muted,center=true).apply{pad(20)})}
    private fun clearHistory(){
        Library.clearHistory(this)
        draw()
    }
    private fun clips(){
        page.tabs(categories,clipTab){clipTab=it;draw(0)}
        val items=when(clipTab){0->book.recent;1->book.phrases;else->book.pins}
        page.heading((if(clipTab==0)"最近复制" else categories[clipTab])+" · "+items.size)
        page.card{
            if(items.isEmpty())empty("暂无内容")
            items.toList().forEachIndexed{i,value->
                val phrase=clipTab==1
                val edit=iconButton(if(phrase)qy_pen else ic_pin,when(clipTab){0->"置顶记录";1->"编辑";else->"取消置顶"}){
                    if(phrase)editPhrase(value,i)
                    else if(book.pin(value)){saveBook();toast(if(clipTab==0)"已置顶" else "已取消置顶")}
                    else toast("最多置顶 10 条")
                }.apply{
                    setColorFilter(green);minimumWidth=px(39);minimumHeight=px(39)
                    if(!phrase)rotation=35f
                }
                item(value,tail=edit){
                    if(phrase)editPhrase(value,i) else clipDetails(value,items)
                }
            }
        }
        if(clipTab==1)page.put(action("新建常用语",id=ic_plus){editPhrase()},top=16)
        if(clipTab==0){
            page.heading("偏好设置")
            page.card{pref("autoClips","自动记录剪贴板")}
            page.hintLine("最近 20 条仅保留在内存中。置顶内容和常用语在本机明文保存。")
        }
    }
    private fun saveBook(){
        Library.save(this,book)
        draw()
    }
    private fun clipDetails(value:String,items:MutableList<String>){
        sheet(if(clipTab==0)"剪贴历史" else "置顶内容"){dialog->
            put(txt(value,15).apply{setTextIsSelectable(true);pad(8)})
            put(action("存为常用语"){editPhrase(value)},top=12)
            put(action("插入试输入框",true){trial+=value;go(Page.TRIAL)},top=10)
            put(txt("删除这条记录",15,danger,center=true).apply{
                pad(12);tap{items.remove(value);dialog.dismiss();saveBook()}
            })
        }
    }
    private fun editPhrase(value:String="",index:Int=-1){
        sheet(if(index<0)"新建常用语" else "编辑常用语",true){dialog->
            val draft=field(value,"输入常用语",maxOf(12000,value.length),4)
            put(draft)
            val chooser=col()
            val open=row().apply{
                background=shape(tint,18);pad(12,6)
                put(image(ic_pages,green),px(18),px(18));put(txt("打开剪贴板",14,green),-2,left=5)
                tap("打开剪贴板"){
                    if(chooser.childCount>0){chooser.removeAllViews();return@tap}
                    val entries=book.pins+book.recent
                    if(entries.isEmpty())chooser.empty("暂无记录")
                    entries.forEach{str->
                        chooser.put(txt(str,14).apply{
                            background=shape(paper,10);pad(10);maxLines=1;ellipsize=TextUtils.TruncateAt.END
                            tap{
                                val a=draft.selectionStart.coerceAtLeast(0)
                                val b=draft.selectionEnd.coerceAtLeast(0)
                                if(draft.length()-kotlin.math.abs(b-a)+str.length>12000)toast("内容过长")
                                else draft.text.replace(minOf(a,b),maxOf(a,b),str)
                            }
                        },top=6)
                    }
                }
            }
            put(open,-2,top=10)
            put(chooser)
            editActions(dialog,if(index<0)null else ({book.phrases.remove(value);saveBook()})){
                val text=draft.text.toString()
                when{
                    text.isBlank()->toast("请输入常用语")
                    (index<0 || text!=value) && text in book.phrases->toast("已有相同内容")
                    else->{
                        if(index>=0 && book.phrases.getOrNull(index)==value)book.phrases[index]=text
                        else book.phrases.add(0,text)
                        clipTab=1;dialog.dismiss();saveBook()
                    }
                }
            }
        }
    }
    private fun privacy(){
        val intro=page.card(6){}
        val r=row().apply{pad(17);put(tile(qy_shield,large=true),px(47),px(47))}
        r.put(col().apply{put(txt("本地处理",18,ink,true));put(txt("输入和听写数据仅在设备上处理",13,muted),top=3)},0,-2,1f,left=13)
        intro.put(r)
        page.heading("个人数据")
        page.card{
            pref("autoClips","自动记录剪贴板","收起键盘后也可能记录复制内容")
            learnRow()
            link(Page.DATA,qy_drive)
        }
        page.hintLine("置顶内容和常用语以明文保存在本机，请勿保存密码。")
        page.heading("权限与保护")
        page.card{
            permissionRow()
            item("密码输入保护",ic_lock,"始终开启","停用候选、学习、语音和剪贴板")
        }
    }
    private fun data(){
        page.heading("本地数据",10)
        page.card{
            val numbers=listOf(PersonalData.terms(this@Settings).size,book.recent.size,book.pins.size,book.phrases.size)
            dataGroups.forEachIndexed{i,t->
                item(t,value=if(i==0)"${numbers[i]} 条自定义" else "${numbers[i]} 条"){
                    if(i==1)clearHistory()
                    else confirm("清除$t",if(i==0)"同时清除自定义词条和雾凇学习记录，无法撤销。" else "清除后无法撤销。","清除"){
                        if(i==0)job{ctx->PersonalData.clear(ctx);"个人词库已清除"}
                        else {if(i==2)book.pins.clear() else book.phrases.clear();saveBook()}
                    }
                }
            }
        }
        page.heading("语音")
        page.card{item("移除语音模型",color=danger,chevron=false){
            confirm("移除语音模型","下次听写前需重新导入模型。","移除"){
                job{ctx->packs.drop(1).forEach{val f=File(ctx.base,it.file);check(!f.exists()||f.delete())};"已移除模型"}
            }
        }}
    }
    private fun about(){
        val hero=col().apply{background=Lake(lake,dark,false);gravity=Gravity.CENTER}
        hero.put(image(qy_logo,0),px(63),px(63))
        hero.put(txt("青屿输入法",21,ink,true,true),top=6)
        hero.put(txt("Qingyu IME　·　$version",14,muted,center=true),top=5)
        hero.put(txt("让输入回归纯粹。",15,ink,center=true).apply{letterSpacing=.13f},top=12)
        page.put(hero,-1,px(220))
        page.card(16){
            item("GitHub 项目",qy_github,external=true){browse(SITE)}
            item("检查更新",qy_reset,external=true){browse("$SITE/releases")}
            item("问题反馈",qy_chat,external=true){browse("$SITE/issues")}
        }
        page.card(16){
            item("开源许可",qy_note,external=true){browse("$SITE/blob/main/COPYING")}
            item("第三方声明",qy_book){
                sheet("第三方声明"){
                    card{assets.list("notices").orEmpty().forEach{file->
                        item(file){
                            val body=assets.open("notices/$file").bufferedReader().use{it.readText()}
                            sheet(file){put(txt(body,13).apply{setTextIsSelectable(true)})}
                        }
                    }}
                }
            }
        }
        page.put(txt("开源　·　离线　·　无广告",14,muted,center=true),top=22)
    }
}
