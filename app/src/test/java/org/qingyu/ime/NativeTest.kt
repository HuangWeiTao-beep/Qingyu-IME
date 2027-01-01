package org.qingyu.ime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config
import android.net.Uri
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
        ime.onStartInputView(info,false);waitForEngine()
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
        ime.draftField!!.setSelection(4)
        ime.back();ime.key('h');ime.space();waitForEngine()
        assertEquals("你好",ime.draft)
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
        service.destroy();waitForEngine()
        Engine.shutdown()
    }
}
