package org.qingyu.ime

import android.content.*
import android.os.*
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h800dp-xxhdpi")
class ClipboardTest {
    private val service=Robolectric.buildService(Probe::class.java)
    private lateinit var ime:Probe
    private lateinit var root:View
    private val clipboard get()=RuntimeEnvironment.getApplication().getSystemService(ClipboardManager::class.java)
    private fun idle()=Shadows.shadowOf(Looper.getMainLooper()).idle()
    private fun input(type:Int=1)=ime.onStartInputView(EditorInfo().apply{inputType=type},false)
    private fun copied(text:String,sensitive:Boolean=false){
        val data=ClipData.newPlainText("text",text)
        if(sensitive)data.description.extras=PersistableBundle().apply{putBoolean(ClipDescription.EXTRA_IS_SENSITIVE,true)}
        clipboard.setPrimaryClip(data)
        idle()
    }
    private fun views(v:View=root):List<TextView> = when {
        v.visibility!=View.VISIBLE->emptyList()
        v is TextView->listOf(v)
        v is ViewGroup->(0 until v.childCount).flatMap{views(v.getChildAt(it))}
        else->emptyList()
    }
    private fun button(text:String)=views().first{it.text.toString()==text && it.isClickable}
    private fun tap(text:String){assertTrue(button(text).performClick())}
    @Before fun start(){
        ime=service.create().get()
        root=ime.onCreateInputView()
        input()
    }
    @After fun stop(){service.destroy()}

    @Test fun systemCopyBeforePasteAndLivePanel(){
        ime.onWindowHidden()
        copied("周六上午八点")
        copied("东门见")
        input()
        tap("❐")
        assertEquals(listOf("东门见","周六上午八点"),ime.book.recent)
        assertEquals("",ime.result)
        copied("周六上午八点")
        assertEquals(listOf("周六上午八点","东门见"),ime.book.recent)
        tap("周六上午八点")
        assertEquals("周六上午八点",ime.result)
        copied("新的内容")
        tap("新的内容")
        assertEquals("周六上午八点新的内容",ime.result)
        tap("‹");assertEquals("keys",ime.mode)
        tap("123");tap("❐");tap("常用语")
        ime.onKeyDown(KeyEvent.KEYCODE_BACK,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK))
        assertEquals("numbers",ime.mode)
        tap("ABC");tap("‹Ⅰ›")
        assertFalse(views().any{it.contentDescription=="撤销" || it.text=="↶"})
        tap("❐");tap("‹");assertEquals("edit",ime.mode)
    }
    @Test fun firstOpenPinnedAndClear(){
        ime.prefs.edit().putBoolean("autoClips",false).apply()
        copied("关闭时不自动记录")
        assertTrue(ime.book.recent.isEmpty())
        ime.prefs.edit().putBoolean("autoClips",true).apply()
        copied("保留");tap("❐");tap("☆")
        copied("常规");tap("清理")
        assertTrue(ime.book.recent.isEmpty())
        assertTrue(views().none{it.text=="清空" || it.text=="清空未置顶的记录？"})
        assertEquals("常规",clipboard.primaryClip!!.getItemAt(0).text)
        assertEquals("clips",ime.mode)
        assertEquals("好的谢谢。",ime.book.phrases.first())
        tap("‹");tap("❐")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertTrue(ime.book.recent.isEmpty())
        copied("刚复制")
        tap("‹");tap("❐")
        assertEquals(listOf("保留"),ime.book.pins)
        assertEquals(listOf("刚复制"),ime.book.recent)
        button("刚复制").performLongClick();tap("删除")
        tap("‹");tap("❐")
        assertTrue(ime.book.recent.isEmpty())
    }
    @Test fun privateAndUnsupportedClips(){
        copied("不可自动保留",true)
        tap("❐");assertTrue(ime.book.recent.isEmpty())
        input(0x81)
        assertFalse(views().any{it.text=="❐"})
        copied("隐私输入")
        input()
        tap("❐")
        assertTrue(ime.book.recent.isEmpty())
        copied("a".repeat(12001))
        clipboard.setPrimaryClip(ClipData.newRawUri("URI",android.net.Uri.parse("content://example/1")))
        idle()
        assertTrue(ime.book.recent.isEmpty())
        copied("普通内容")
        assertEquals(listOf("普通内容"),ime.book.recent)
        ime.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF));idle()
        copied("锁屏复制")
        ime.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT));idle()
        assertEquals(listOf("普通内容"),ime.book.recent)
        copied("解锁复制")
        input();tap("❐")
        assertEquals(listOf("解锁复制","普通内容"),ime.book.recent)
    }
    @Test fun listenerReleasedAndLatestRecovered(){
        val listener=ClipMonitor(ime){fail("Stopped listener called")}
        listener.start();listener.stop()
        copied("最新一条")
        val before=mutableListOf<String>()
        val fresh=ClipMonitor(ime){before.add(it)}
        fresh.start()
        try{
            fresh.resume();fresh.sync()
            assertEquals(listOf("最新一条"),before)
        }finally{fresh.stop()}
    }

    @Test fun nonEditingWindowBetweenApps(){
        ime.onFinishInputView(true)
        ime.onFinishInput()
        // Focus on a read-only app window, without a visible input view.
        ime.onStartInput(EditorInfo().apply{inputType=0},false)
        copied("在网页里复制的内容")
        copied("第二次复制")
        ime.onFinishInput()
        ime.onStartInput(EditorInfo().apply{inputType=1},false)
        input()
        tap("❐")
        assertEquals("",ime.result)
        assertEquals(listOf("第二次复制","在网页里复制的内容"),ime.book.recent)
        tap("第二次复制")
        assertEquals("第二次复制",ime.result)
    }
    @Test fun previousPrivateEventDoesNotBlockNewCopyWithoutNotification(){
        val seen=mutableListOf<String>()
        val other=ClipMonitor(ime){seen.add(it)}
        other.start()
        other.privateEditor=true
        copied("隐私框中复制")
        other.privateEditor=false
        other.resume()
        assertTrue(seen.isEmpty())
        other.stop()
        SystemClock.sleep(20)
        copied("公开网页复制")
        other.start()
        try{
            other.resume();other.sync()
            assertEquals(listOf("公开网页复制"),seen)
        }finally{other.stop()}
    }

    @Test fun lateClipboardAtFocusHandoff(){
        // Drop listener registrations to model a device that sends no notification.
        org.robolectric.shadows.ShadowClipboardManager.reset()
        tap("❐")
        copied("焦点切换后才可读")
        assertTrue(ime.book.recent.isEmpty())
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertEquals(listOf("焦点切换后才可读"),ime.book.recent)
        assertEquals("",ime.result)
        tap("焦点切换后才可读")
        assertEquals("焦点切换后才可读",ime.result)
        copied("不持续轮询")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))
        assertEquals(listOf("焦点切换后才可读"),ime.book.recent)
    }
    @Test fun privateWindowAndRetryCancellation(){
        ime.onStartInput(EditorInfo().apply{inputType=0;imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING},false)
        copied("禁止个性化")
        input(0)
        copied("可见的未知输入类型")
        input()
        tap("❐")
        assertTrue(ime.book.recent.isEmpty())
        org.robolectric.shadows.ShadowClipboardManager.reset()
        tap("‹")
        SystemClock.sleep(20)
        copied("退出面板后复制")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertTrue(ime.book.recent.isEmpty())
    }

    @Test fun wallClockClipAfterSettingsCutoff(){
        org.robolectric.shadows.ShadowClipboardManager.reset()
        // The shadow normally timestamps clips with uptime. Exercise epoch milliseconds as well.
        val cutoff=1_700_000_000_000L
        ime.prefs.edit().putLong("clipSince",cutoff).apply()
        fun setAt(time:Long,value:String){
            copied(value)
            org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(
                clipboard.primaryClip!!.description,"setTimestamp",
                org.robolectric.util.ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType,time))
        }
        setAt(cutoff-1,"早于启用时间")
        tap("❐");assertTrue(ime.book.recent.isEmpty())
        setAt(cutoff+1,"新复制的文字")
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(300))
        assertEquals(listOf("新复制的文字"),ime.book.recent)
        assertEquals("",ime.result)
    }

    @Test fun pasteWithoutLeavingPanel(){
        copied("置顶文本")
        tap("❐");tap("☆")
        copied("最新文本")
        val current=button("最新文本")
        var expected=""
        for(item in listOf("置顶文本","最新文本","置顶文本","❐","❐")){
            tap(item);idle()
            if(item!="❐")expected+=item
            assertEquals(expected,ime.result)
            assertEquals("clips",ime.mode)
            assertTrue(views().none{it.text=="确认上屏"})
            assertSame(current,button("最新文本"))
            assertTrue(ime.events.isEmpty())
        }
        tap("常用语")
        repeat(2){tap("好的谢谢。")}
        assertEquals("phrases",ime.mode)
        assertEquals(expected+"好的谢谢。好的谢谢。",ime.result)
    }

    @Test fun allClipboardIconsOpenWithoutWriting(){
        copied("剪贴内容")
        fun open(){
            assertEquals("打开剪贴板",button("❐").contentDescription)
            tap("❐")
            assertEquals("clips",ime.mode)
            assertEquals("",ime.result)
            assertTrue(ime.events.isEmpty())
        }
        open();open();tap("常用语");open();tap("‹")
        tap("123");open();tap("‹");assertEquals("numbers",ime.mode)
        tap("ABC");tap("‹Ⅰ›");open();tap("常用语");tap("＋")
        tap("a");open();assertEquals("a",ime.draft)
        tap("剪贴内容");tap("剪贴内容")
        assertEquals("a剪贴内容剪贴内容",ime.draft)
        assertEquals("",ime.result)
        ime.onKeyDown(KeyEvent.KEYCODE_BACK,KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_BACK))
        assertEquals("keys",ime.mode)
        tap("保存")
        assertEquals("a剪贴内容剪贴内容",ime.book.phrases.first())
        assertEquals("",ime.result)
        tap("‹");assertEquals("edit",ime.mode)
        tap("粘贴");assertEquals("剪贴内容",ime.result)
    }
    @Test fun clearDoesNotReimportOldSystemClip(){
        val stamp=System.currentTimeMillis()-1000
        copied("旧条目")
        org.robolectric.util.ReflectionHelpers.callInstanceMethod<Unit>(
            clipboard.primaryClip!!.description,"setTimestamp",
            org.robolectric.util.ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType,stamp))
        tap("❐");tap("清理")
        val seen=mutableListOf<String>()
        val fresh=ClipMonitor(ime){seen.add(it)}
        fresh.start()
        try{fresh.resume();assertTrue(seen.isEmpty())}finally{fresh.stop()}
    }
}
