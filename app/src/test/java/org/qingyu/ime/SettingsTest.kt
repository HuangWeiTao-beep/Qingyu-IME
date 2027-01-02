package org.qingyu.ime

import android.app.Dialog
import android.graphics.*
import android.os.Looper
import android.provider.Settings.Secure
import android.view.*
import android.widget.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.io.RandomAccessFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h852dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsTest{
    private val controller=Robolectric.buildActivity(Settings::class.java)
    private val app get()=controller.get()
    private val view get()=app.findViewById<ViewGroup>(android.R.id.content).getChildAt(0)
    private fun walk(v:View):List<View> = listOf(v)+if(v is ViewGroup)(0 until v.childCount).flatMap{walk(v.getChildAt(it))} else emptyList()
    private fun idle()=Shadows.shadowOf(Looper.getMainLooper()).idle()
    private fun click(label:String,root:View=view){
        val node=walk(root).firstOrNull{it.isClickable && (it.contentDescription==label || (it is TextView && it.text.toString()==label))}
            ?:error("Missing $label: "+walk(root).mapNotNull{it.contentDescription}.joinToString())
        assertTrue(node.performClick());idle()
    }
    private fun setup(installed:Boolean=true){
        val c=RuntimeEnvironment.getApplication()
        if(installed){
            Secure.putString(c.contentResolver,Secure.DEFAULT_INPUT_METHOD,"org.qingyu.ime/.Keyboard")
            // Status fixtures only; native inference / deployment use the separate integration test.
            File(c.base,"user").mkdirs()
            File(c.base,"user/ready").writeText("fixture")
            packs.drop(1).forEach{p->RandomAccessFile(File(c.base,p.file),"rw").use{it.setLength(p.expanded)}}
        }
        controller.setup();idle()
    }
    private fun render(name:String,root:View=view){
        val dm=app.resources.displayMetrics
        root.measure(View.MeasureSpec.makeMeasureSpec(dm.widthPixels,View.MeasureSpec.EXACTLY),
                     View.MeasureSpec.makeMeasureSpec(dm.heightPixels,View.MeasureSpec.EXACTLY))
        root.layout(0,0,dm.widthPixels,dm.heightPixels)
        val dir=System.getProperty("qingyu.testRoot")?:return
        val bmp=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(dir,"$name.png").outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
        bmp.recycle()
    }
    private fun back(){app.onBackPressed();idle()}
    @After fun finish(){controller.pause().stop().destroy()}
    @Test fun appearanceAndResources(){
        setup()
        render("settings-home")
        click("外观与布局");render("settings-look")
        click("深色");render("settings-look-dark")
        assertTrue(Colors(app).dark)
        val sample=walk(view).filterIsInstance<KeyPreview>().single()
        val slider=walk(view).filterIsInstance<SeekBar>().first()
        val old=sample.percent
        slider.onKeyDown(KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_DPAD_RIGHT))
        assertTrue(sample.percent>old)
        assertEquals(sample.percent,app.prefs.getInt("size",0))
        back();render("settings-dark")
        click("切换至浅色模式")
        click("离线资源");render("settings-resources")
        click("雾凇拼音")
        assertTrue(ShadowDialog.getLatestDialog().isShowing)
        ShadowDialog.getLatestDialog().dismiss()
        back()
        click("键盘与输入")
        render("settings-input")
        click("再次点按 Shift 锁定大写")
        assertFalse(app.prefs.getBoolean("dbl",true))
        click("按键音效");assertTrue(app.prefs.getBoolean("sound",false))
        back();click("关于青屿");render("settings-about")
        back();click("试输入");render("settings-trial")
        val edit=walk(view).filterIsInstance<EditText>().single()
        edit.setText("你好");click("完成")
        assertTrue(walk(view).filterIsInstance<TextView>().any{it.text.toString()=="你好"})
    }
    @Test fun nineKeyPreferenceAndPreview(){
        setup(false)
        click("键盘与输入");click("九键拼音")
        assertTrue(app.prefs.getBoolean("nine",false))
        render("nine-settings")
        File(app.base,"user").mkdirs()
        File(app.base,"user/ready").writeText("fixture")
        back();click("外观与布局")
        render("nine-look")
        back();click("键盘与输入");click("全键拼音")
        assertFalse(app.prefs.getBoolean("nine",true))
    }
    @Test fun sharedClipboardAndPrivateSettings(){
        setup(false)
        render("settings-first")
        val b=Library.get(app)
        b.record("西湖边见")
        click("剪贴板与常用语");render("settings-clips")
        click("置顶记录");assertEquals(listOf("西湖边见"),b.pins)
        click("常用语");click("新建常用语")
        val dialog=ShadowDialog.getLatestDialog()
        val content=dialog.window!!.decorView
        val input=walk(content).filterIsInstance<EditText>().single()
        input.setText("周日");input.setSelection(2)
        click("打开剪贴板",content)
        val entry=walk(content).filterIsInstance<TextView>().first{it.text=="西湖边见"}
        assertTrue(entry.performClick())
        click("保存",content)
        assertEquals("周日西湖边见",b.phrases.first())
        b.record("不落盘")
        assertFalse(app.prefs.getString("book","")!!.contains("不落盘"))
        click("历史记录");click("清空历史");assertTrue(b.recent.isEmpty())
        assertEquals(1,b.pins.size)
        click("自动记录剪贴板");back()
        click("隐私与安全");render("settings-privacy")
        assertFalse(app.prefs.getBoolean("autoClips",true))
        click("数据管理");back();back()
        click("语音输入");click("English");render("settings-voice")
        assertTrue(app.prefs.getBoolean("voiceEn",false))
        click("试用听写")
        assertTrue(walk(view).any{it.contentDescription=="从本地导入资源"})
    }
    @Test @Config(qualifiers="w320dp-h640dp-xhdpi")
    fun smallScreen(){
        setup()
        render("settings-small")
        click("外观与布局");render("settings-small-look")
        back();click("个人词库");render("settings-words")
    }
    @Test @Config(qualifiers="w800dp-h393dp-land-xhdpi")
    fun landscape(){
        setup()
        render("settings-land")
        click("外观与布局");render("settings-land-look")
    }
}
