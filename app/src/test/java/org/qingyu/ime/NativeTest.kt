package org.qingyu.ime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import android.net.Uri
import android.view.MotionEvent
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h800dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class NativeTest{
    private fun picture(view:android.view.View, name:String){
        val dir=System.getProperty("qingyu.testRoot")?:return
        val w=view.resources.displayMetrics.widthPixels
        view.measure(android.view.View.MeasureSpec.makeMeasureSpec(w,1073741824),0)
        view.layout(0,0,w,view.measuredHeight)
        val bmp=android.graphics.Bitmap.createBitmap(w,view.height,android.graphics.Bitmap.Config.ARGB_8888)
        view.draw(android.graphics.Canvas(bmp))
        File(dir,"$name.png").outputStream().use{bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,it)}
    }
    @Test fun installAndType(){
        val zip=System.getProperty("qingyu.pack")
        Assume.assumeTrue(zip!=null)
        val ctx=RuntimeEnvironment.getApplication()
        val voiceFile=File(zip!!).parentFile!!.resolve("Qingyu-voice.zip")
        if(voiceFile.isFile){assertTrue(install(ctx,Uri.fromFile(voiceFile)).contains("模型已导入"));assertTrue(ctx.voiceReady(false)&&ctx.voiceReady(true))}
        val file=File(ctx.cacheDir,"bad.zip").apply{writeText("unsafe")}
        assertTrue(install(ctx,Uri.fromFile(file)).startsWith("校验失败"))
        assertFalse(ctx.ready())
        assertEquals("雾凇拼音已部署",install(ctx,Uri.fromFile(File(zip))))
        repeat(2){
            assertTrue(Engine.begin(ctx))
            for((s,out) in mapOf("nihao" to "你好","woaini" to "我爱你","shurufa" to "输入法")){
                s.forEach{Engine.input(it.code,0,10)}
                assertEquals(out,Engine.input(-3,0,80)?.choices?.first())
                assertEquals(out,Engine.input(32,0,10)?.commit)
            }
            Engine.end()
            Engine.shutdown()
        }
        val personal=Term("青屿遇见山","qyaj")
        fun typed():Frame?{
            assertTrue(Engine.begin(ctx))
            personal.code.forEach{Engine.input(it.code,0,10)}
            val result=Engine.input(-3,0,10)
            Engine.end()
            return result
        }
        val built=File(ctx.base,"user/build/rime_ice.schema.yaml")
        val before=built.lastModified()
        fun timed(which:String,terms:List<Term>){
            val start=System.nanoTime()
            PersonalData.update(ctx,terms)
            val elapsed=System.nanoTime()-start
            System.getProperty("qingyu.testRoot")?.let{
                File(it,"times").appendText("$which ${elapsed/1000000.0} ms\n")
            }
            assertEquals(before,built.lastModified())
        }
        fun nine(code:String):Frame{
            assertTrue(Engine.begin(ctx,nine=true))
            code.forEach{Engine.input(it.code,0,10)}
            return Engine.input(-3,0,24)!!
        }
        timed("insert",listOf(personal))
        assertTrue(personal.word in typed()!!.choices)
        timed("delete",emptyList())
        assertFalse(personal.word in typed()!!.choices)
        PersonalData.update(ctx,listOf(personal))
        assertEquals(personal.word,nine("7925").choices.first())
        Engine.end()
        val changed=Term("青屿九键","qyjj")
        PersonalData.update(ctx,listOf(changed))
        assertFalse(personal.word in nine("7925").choices)
        assertEquals(changed.word,nine("7955").choices.first())
        val hello=nine("64426")
        assertEquals("你好",hello.choices.first())
        assertEquals("ni hao",hello.spelling)
        assertEquals(3,hello.rawOffset(4))
        assertEquals(4,hello.visualOffset(3))
        assertEquals("你好",Engine.input(32,0,10)?.commit)
        assertEquals("中国",nine("94664486").choices.first())
        assertEquals("输入法",nine("7487832").choices.first())
        assertEquals("你好",nine("64'426").choices.first())
        val amb=nine("64")
        assertTrue("mi" in amb.readings)
        val filter=Engine.input(-3,0,32,refine="mi")!!
        assertEquals("mi",filter.raw)
        assertTrue("米" in filter.choices)
        Engine.end()
        PersonalData.update(ctx,listOf(personal),false)
        val compiled=File(ctx.base,"user/build/rime_ice.schema.yaml").readText()
        assertTrue(compiled.substringAfter("\ntranslator:").substringBefore("\n  preedit_format").contains("enable_user_dict: false"))
        assertTrue(personal.word in typed()!!.choices)
        PersonalData.update(ctx,emptyList(),true)
        assertFalse(personal.word in typed()!!.choices)
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        val root=ime.onCreateInputView()
        val info=android.view.inputmethod.EditorInfo().apply{inputType=1}
        fun waitForEngine(){
            repeat(18){
                worker.submit{}.get()
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            }
        }
        ime.onStartInputView(info,false)
        val box=(root as android.view.ViewGroup).getChildAt(0) as android.view.ViewGroup
        val row=box.getChildAt(1)
        assertNotNull(row)
        waitForEngine()
        assertSame(row,box.getChildAt(1))
        assertTrue(ime.zh && ime.engine)
        picture(root,"zh-board")
        "shan".forEach(ime::key)
        waitForEngine()
        assertEquals("山",ime.frame.choices[0])
        picture(root,"zh-candidates")
        ime.pick(0,ime.frame);waitForEngine()
        assertEquals("山",ime.result)
        "nihao".forEach(ime::key);ime.space();waitForEngine()
        assertEquals("山你好",ime.result)
        "bug".forEach(ime::key)
        ime.toggleLang()
        ime.key('s')
        waitForEngine()
        assertEquals("山你好bugs",ime.result)
        assertTrue(!ime.zh && ime.frame.raw.isEmpty() && !ime.preeditShown)
        ime.toggleLang()
        "nihao".forEach(ime::key);waitForEngine()
        assertEquals("你好",ime.frame.choices.first())
        ime.toggleLang();waitForEngine()
        assertEquals("山你好bugsnihao",ime.result)
        ime.toggleLang()
        // Move into a spaced preedit with the editor caret, then delete and reinsert.
        val prefix=ime.result
        fun moveTo(visual:Int){
            val ic=ime.currentInputConnection
            val pos=prefix.length+visual
            ic.setSelection(pos,pos)
            ime.onUpdateSelection(-1,-1,pos,pos,prefix.length,ime.result.length)
        }
        "nihao".forEach(ime::key);waitForEngine()
        assertEquals(prefix+"ni hao",ime.result)
        moveTo(4)
        ime.back();waitForEngine()
        assertEquals("niao",ime.frame.raw)
        assertEquals(prefix.length+2,android.text.Selection.getSelectionEnd((ime.currentInputConnection as android.view.inputmethod.BaseInputConnection).editable))
        ime.key('h');waitForEngine()
        assertEquals(prefix+"ni hao",ime.result)
        assertEquals("你好",ime.frame.choices.first())
        assertEquals(prefix.length+4,android.text.Selection.getSelectionEnd((ime.currentInputConnection as android.view.inputmethod.BaseInputConnection).editable))
        ime.moveHorizontal(-1);ime.back();ime.key('i');waitForEngine()
        assertEquals("nihao",ime.frame.raw)
        moveTo(0);ime.back();waitForEngine()
        assertEquals("nihao",ime.frame.raw)
        moveTo(3);ime.punctuation("'");waitForEngine()
        assertEquals("ni'hao",ime.frame.raw)
        ime.back();waitForEngine()
        assertEquals("nihao",ime.frame.raw)
        ime.clearSpelling();waitForEngine()
        assertEquals(prefix,ime.result)
        ime.beginDraft("",-1)
        "nihao".forEach(ime::key);waitForEngine()
        picture(root,"phrase-pinyin")
        ime.draftField!!.setSelection(4)
        ime.back();ime.key('h');ime.space();waitForEngine()
        assertEquals("你好",ime.draft)
        picture(root,"phrase-ready")
        assertEquals(prefix,ime.result)
        ime.endDraft(false)
        ime.beginDraft("",-1)
        "bug".forEach(ime::key);ime.toggleLang();waitForEngine()
        assertEquals("bug",ime.draft)
        ime.endDraft(false);ime.change("keys");ime.toggleLang()
        "nihao".forEach(ime::key);ime.toggleLang()
        ime.onFinishInputView(true)
        ime.onStartInputView(android.view.inputmethod.EditorInfo().apply{inputType=0x81},false)
        waitForEngine()
        assertEquals("山你好bugsnihao",ime.result)
        ime.prefs.edit().putBoolean("defaultZh",true).apply()
        ime.onStartInputView(info,false);waitForEngine()
        fun visible(v:android.view.View):List<android.widget.TextView> = when{
            v.visibility!=android.view.View.VISIBLE->emptyList()
            v is android.widget.TextView->listOf(v)
            v is android.view.ViewGroup->(0 until v.childCount).flatMap{visible(v.getChildAt(it))}
            else->emptyList()
        }
        fun tap(label:String){
            val key=visible(root).firstOrNull{it.isClickable && it.text.toString()==label}
            assertNotNull("Missing key $label",key)
            assertTrue(key!!.performClick())
        }
        fun selectLayout(nine:Boolean){
            assertFalse(visible(root).any{it.text.toString() in listOf("九键","全键")})
            tap("⚙")
            val intent=Shadows.shadowOf(ctx).nextStartedActivity
            assertEquals(Settings::class.java.name,intent.component?.className)
            ime.onFinishInputView(true)
            waitForEngine()
            val activity=Robolectric.buildActivity(Settings::class.java,intent).setup()
            try{
                fun click(label:String){
                    val v=activity.get().window.decorView
                    val matches=ArrayList<android.view.View>()
                    v.findViewsWithText(matches,label,android.view.View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION)
                    val item=matches.single{it.isClickable && it.contentDescription==label}
                    assertTrue(item.performClick())
                    waitForEngine()
                }
                click("键盘与输入")
                click(if(nine)"九键拼音" else "全键拼音")
                assertEquals(nine,ime.prefs.getBoolean("nine",!nine))
            }finally{activity.pause().stop().destroy()}
            ime.onStartInputView(info,false)
            waitForEngine()
            assertTrue(ime.zh && ime.engine)
            assertEquals(nine,ime.nine)
            assertFalse(visible(root).any{it.text.toString() in listOf("九键","全键")})
        }
        // Simulate an upgrade from build 8. No re-import and no loss of terms.
        assertTrue(File(ctx.base,"user/build/t9.prism.bin").delete())
        selectLayout(true)
        assertTrue(ime.nine && Engine.nineReady(ctx))
        picture(root,"nine")
        tap("：")
        assertEquals(prefix+"：",ime.result)
        tap("123");tap("0");tap("ABC");waitForEngine()
        assertTrue(ime.nine && ime.zh && ime.mode=="keys")
        assertTrue(ime.result.endsWith("0"))
        assertTrue(ime.frame.raw.isEmpty())
        val original=ime.result
        fun typeDigits(code:String){code.forEach{tap(NineKey.keys[it-'1'])};waitForEngine()}
        fun clickAndCheck(key:String,raw:String){
            tap(key);waitForEngine()
            assertEquals("After $key",raw,ime.frame.raw)
        }
        fun slideKey(label:String,path:List<Int>,up:Int=0,shot:String?=null,cancel:Boolean=false){
            val group=visible(root).first{it.isClickable && it.text.toString()==label}
            val width=ime.resources.displayMetrics.widthPixels
            root.measure(android.view.View.MeasureSpec.makeMeasureSpec(width,android.view.View.MeasureSpec.EXACTLY),0)
            root.layout(0,0,width,root.measuredHeight)
            val rect=android.graphics.Rect(0,0,group.width,group.height)
            val board=root as android.view.ViewGroup
            board.offsetDescendantRectToMyCoords(group,rect)
            val density=ime.resources.displayMetrics.density
            val before=ime.frame.raw
            fun dispatch(action:Int,dx:Int,dy:Int){
                val event=MotionEvent.obtain(0L,0L,action,rect.exactCenterX()+dx*density,rect.exactCenterY()-dy*density,0)
                try{assertTrue(board.dispatchTouchEvent(event))}finally{event.recycle()}
            }
            dispatch(MotionEvent.ACTION_DOWN,0,0)
            path.forEach{dispatch(MotionEvent.ACTION_MOVE,it,up)}
            if(shot!=null){
                val tip=board.getChildAt(1) as Face
                assertEquals(1,tip.previewIndex)
                assertEquals(before,ime.frame.raw)
                picture(root,shot)
            }
            dispatch(if(cancel)MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,path.lastOrNull()?:0,up)
            waitForEngine()
        }
        slideKey("GHI",listOf(-20));assertEquals("g",ime.frame.raw);clickAndCheck("重输","")
        slideKey("GHI",listOf(22));assertEquals("i",ime.frame.raw);clickAndCheck("重输","")
        slideKey("GHI",listOf(-25,20,0),shot="nine-slide")
        assertEquals("h",ime.frame.raw)
        assertTrue(ime.preeditShown)
        slideKey("ABC",listOf(-20));slideKey("MNO",listOf(20))
        assertEquals("hao",ime.frame.raw)
        assertTrue("好" in ime.frame.choices)
        picture(root,"nine-hao")
        clickAndCheck("重输","")
        slideKey("GHI",listOf(-20),cancel=true)
        assertEquals("",ime.frame.raw)
        slideKey("GHI",listOf(1));assertEquals("4",ime.frame.raw);clickAndCheck("重输","")
        slideKey("PQRS",listOf(36,-34,15));assertEquals("r",ime.frame.raw);clickAndCheck("重输","")
        typeDigits("64426")
        clickAndCheck("n","n4426")
        assertTrue(ime.frame.readings.containsAll(listOf("g","h","i")))
        clickAndCheck("i","ni426")
        assertTrue("hao" in ime.frame.readings)
        clickAndCheck("h","nih26")
        clickAndCheck("a","niha6")
        clickAndCheck("o","nihao")
        assertEquals("你好",ime.frame.choices.first())
        picture(root,"nine-letters")
        clickAndCheck("⌫","niha6")
        clickAndCheck("⌫","nih26")
        clickAndCheck("重输","")
        assertTrue(ime.frame.picks.isEmpty())
        typeDigits("64426")
        clickAndCheck("ni","ni426")
        picture(root,"nine-next")
        clickAndCheck("hao","nihao")
        picture(root,"nine-locked")
        clickAndCheck("ni ×","64hao")
        clickAndCheck("mi","mihao")
        clickAndCheck("mi ×","64hao")
        clickAndCheck("ni","nihao")
        assertEquals("你好",ime.frame.choices.first())
        clickAndCheck("重输","")
        typeDigits("64")
        clickAndCheck("ni","ni")
        typeDigits("426")
        clickAndCheck("hao","nihao")
        clickAndCheck("⌫","ni426")
        clickAndCheck("⌫","ni42")
        clickAndCheck("重输","")
        typeDigits("641426")
        clickAndCheck("ni","ni'426")
        clickAndCheck("hao","ni'hao")
        clickAndCheck("⌫","ni'426")
        clickAndCheck("⌫","64'426")
        clickAndCheck("重输","")
        assertEquals(original,ime.result)
        typeDigits("64426")
        assertEquals(original+"ni hao",ime.result)
        assertEquals("你好",ime.frame.choices.first())
        picture(root,"nine-hello")
        tap("⌫");waitForEngine()
        assertEquals("6442",ime.frame.raw)
        typeDigits("6")
        tap("你好");waitForEngine()
        assertEquals(original+"你好",ime.result)
        typeDigits("64")
        tap("mi");waitForEngine()
        assertEquals("mi",ime.frame.raw)
        tap("重输");waitForEngine()
        assertTrue(ime.frame.raw.isEmpty())
        typeDigits("641426")
        assertEquals("你好",ime.frame.choices.first())
        tap("青屿");waitForEngine()
        assertEquals(original+"你好你好",ime.result)
        tap("中/英");tap("a");waitForEngine()
        assertTrue(ime.result.endsWith("你好a"))
        tap("英/中");waitForEngine()
        assertTrue(ime.zh && ime.nine)
        ime.prefs.edit().putInt("theme",2).apply()
        ime.onStartInputView(info,false);waitForEngine()
        assertTrue(ime.zh && ime.nine)
        typeDigits("94664486")
        picture(root,"nine-dark")
        tap("重输");waitForEngine()
        typeDigits("284")
        clickAndCheck("b","b84")
        clickAndCheck("u","bu4")
        clickAndCheck("g","bug")
        clickAndCheck("中/英","")
        assertTrue(ime.result.endsWith("bug"))
        tap("英/中");waitForEngine()
        slideKey("GHI",listOf(22,0),shot="nine-slide-dark")
        typeDigits("26")
        assertEquals("h26",ime.frame.raw)
        tap("好");waitForEngine()
        assertTrue(ime.result.endsWith("bug好"))
        slideKey("GHI",listOf(0),up=24)
        assertTrue(ime.result.endsWith("bug好4"))
        selectLayout(false)
        assertFalse(ime.nine)
        val previous=ime.result
        ime.onStartInputView(info,false)
        "nihao".forEach(ime::key)
        ime.onStartInputView(android.view.inputmethod.EditorInfo().apply{inputType=0x81},false)
        waitForEngine()
        assertEquals(previous,ime.result)
        assertFalse(ime.zh || ime.engine || ime.nine || visible(root).any{it.text.toString()=="九键"})
        service.destroy();waitForEngine()
        Engine.shutdown()
        System.getProperty("qingyu.testRoot")?.let{measureStartup(File(it,"startup.csv"))}
        System.getProperty("qingyu.audio")?.let{exerciseVoice(File(it))}
    }
}
