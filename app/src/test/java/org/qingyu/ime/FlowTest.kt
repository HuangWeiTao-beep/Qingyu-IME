package org.qingyu.ime

import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.*
import android.view.*
import android.graphics.*
import android.view.inputmethod.*
import android.widget.*
import java.io.File

class Probe:Keyboard(){
    val field by lazy{EditText(this)}
    val events=mutableListOf<KeyEvent>()
    private val connection by lazy {
        object:BaseInputConnection(field,true){
            override fun sendKeyEvent(event:KeyEvent):Boolean{
                events.add(event)
                return true
            }
        }
    }
    override fun getCurrentInputConnection():InputConnection=connection
    val result get()=connection.editable.toString()
}
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FlowTest {
    private fun views(v:View):List<TextView> = when(v){
        is TextView->listOf(v)
        is ViewGroup->(0 until v.childCount).flatMap{views(v.getChildAt(it))}
        else->emptyList()
    }
    @Test fun textAndLayout(){
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        val root=ime.onCreateInputView()
        ime.onStartInputView(EditorInfo().apply{inputType=1},false)
        fun click(s:String){views(root).first{it.text.toString()==s}.performClick()}
        fun render(name:String){
            val width=ime.resources.displayMetrics.widthPixels
            root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED))
            root.layout(0,0,width,root.measuredHeight)
            assertTrue(root.height>100)
            val out=Bitmap.createBitmap(width,root.height,Bitmap.Config.ARGB_8888)
            root.draw(Canvas(out))
            val dir=System.getProperty("qingyu.testRoot")?:return
            File(dir,"$name.png").outputStream().use{out.compress(Bitmap.CompressFormat.PNG,100,it)}
        }
        render("board")
        click("⇧");click("⇧");click("H");click("I");click("⇪");click("a")
        assertEquals("HIa",ime.result)
        click("123");click("3");click("ABC")
        assertEquals("HIa3",ime.result)
        click("‹Ⅰ›");render("edit");click("❐");render("clips");click("常用语");render("phrases")
        click("好的谢谢。");assertEquals("HIa3好的谢谢。",ime.result)
        click("⌨");click("☺");click("😀");assertTrue(ime.result.endsWith("😀"))
        ime.onFinishInputView(true)
        ime.write("X");assertTrue(ime.result.endsWith("😀"))
        service.destroy()
    }
}
