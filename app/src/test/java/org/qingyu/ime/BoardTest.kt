package org.qingyu.ime
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.TextView

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h800dp-xxhdpi")
class BoardTest{
    private fun views(node:View):List<TextView> = when(node){
        is TextView->listOf(node)
        is ViewGroup->(0 until node.childCount).flatMap{views(node.getChildAt(it))}
        else->emptyList()
    }
    @Test fun editorFlow(){
        val service=Robolectric.buildService(Keyboard::class.java).create()
        val ime=service.get()
        val root=ime.onCreateInputView()
        fun input(type:Int){ime.onStartInputView(EditorInfo().apply{inputType=type},false)}
        fun click(s:String){assertTrue(views(root).first{it.text.toString()==s}.performClick())}
        input(1)
        click("‹Ⅰ›");click("开始选择");assertTrue(ime.selecting)
        click("❐");click("常用语");click("＋");click("a");click("保存")
        assertEquals("a",ime.book.phrases.first())
        click("剪贴板");click("‹");click("⌨")
        click("⇧");click("⇧");assertEquals(Caps.LOCKED,ime.shift.state)
        input(0x81)
        assertEquals(Caps.OFF,ime.shift.state)
        assertFalse(views(root).any{it.text=="语音"||it.text=="‹Ⅰ›"})
        ime.change("edit");assertEquals("keys",ime.mode)
        service.destroy()
    }
    @Test fun setupOpens(){
        val c=Robolectric.buildActivity(Settings::class.java).setup()
        assertTrue(views(c.get().window.decorView).any{it.text=="启用青屿输入法"})
        c.pause().stop().destroy()
    }
}
