package org.qingyu.ime
import android.content.Intent
import android.os.Looper
import android.view.inputmethod.EditorInfo
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class LifecycleTest{
    @Test fun hiddenViewsReleasedAndKeyboardRestarts(){
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        val root=ime.onCreateInputView() as android.view.ViewGroup
        val box=root.getChildAt(0) as android.view.ViewGroup
        val info=EditorInfo().apply{inputType=1}
        try{
            ime.book.record("保留的历史")
            for(mode in listOf("clips","emoji","phrases","voice","keys")){
                ime.onStartInput(info,false)
                ime.onStartInputView(info,false)
                ime.change(mode)
                if(mode=="keys")ime.beginDraft("草稿",-1)
                val session=if(mode=="voice")ime.prepareDictation() else null
                session?.acceptEvents(words,false)
                assertTrue(box.childCount>0)
                ime.onFinishInputView(true)
                ime.onWindowHidden()
                ime.onFinishInput()
                session?.acceptEvents(words,true)
                assertEquals(0,box.childCount)
                assertNull(ime.draft)
                assertNull(ime.recognition)
                assertTrue(ime.voiceText.isEmpty() && ime.result.isEmpty())
                assertTrue("保留的历史" in ime.book.recent)
            }
            ime.onStartInputView(info,false)
            assertTrue(box.childCount>0)
            ime.key('a')
            assertEquals("a",ime.result)
        }finally{service.destroy()}
    }
    @Test fun silentChunksKeepPreviewAndFinalResult(){
        val ime=Robolectric.buildService(Probe::class.java).create()
        try{
            val updates=mutableListOf<Pair<String,Boolean>>()
            val session=Dictation(ime.get(),true){_,text,done->updates.add(text to done)}
            session.acceptEvents("""[{"type":"commit","words":[{"text":"Good"}]}]""",false)
            session.acceptEvents("""[{"type":"partial","open":[{"text":"morning"}],"tail":[{"text":"everyone"}]}]""",false)
            repeat(20){session.acceptEvents("[]",false)}
            assertEquals(listOf("Good" to false,"Good morning everyone" to false),updates)
            session.acceptEvents("""[{"type":"commit","words":[{"text":"morning"},{"text":"!","join":true}]}]""",false)
            repeat(2){session.acceptEvents("[]",true)}
            assertEquals("Good morning!" to true,updates.last())
            assertEquals(1,updates.count{it.second})
        }finally{ime.destroy()}
    }
    @Test fun abandonDraftOnLockAndFinish(){
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        ime.onCreateInputView()
        ime.onStartInputView(EditorInfo().apply{inputType=1},false)
        ime.beginDraft("未保存的常用语",-1)
        ime.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("keys",ime.mode)
        assertNull(ime.draft);assertTrue(ime.result.isEmpty())
        ime.change("voice")
        val session=ime.prepareDictation()!!
        ime.onFinishInputView(true)
        session.acceptEvents(words,true)
        assertTrue(ime.result.isEmpty())
        assertNull(ime.recognition);assertTrue(ime.voiceText.isEmpty());service.destroy()
    }
    @Test fun deniedInPrivateField(){
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        ime.onCreateInputView()
        ime.onStartInputView(EditorInfo().apply{inputType=0x81},false)
        ime.change("voice");ime.voiceStart();assertNull(ime.recognition)
        ime.paste();assertTrue(ime.result.isEmpty());service.destroy()
    }

    private val words="""[{"type":"commit","words":[{"text":"测试"}]}]"""
    @Test fun cancelledOrInterruptedVoiceNeverCommits(){
        val service=Robolectric.buildService(Probe::class.java).create()
        val ime=service.get()
        ime.onCreateInputView()
        fun start():Dictation{
            ime.onStartInputView(EditorInfo().apply{inputType=1},false)
            ime.change("voice")
            return ime.prepareDictation()!!.also{it.acceptEvents(words,false)}
        }
        try{
            val locked=start()
            ime.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            locked.acceptEvents(words,true)
            val old=start()
            val current=start()
            old.acceptEvents(words,true)
            assertSame(current,ime.recognition)
            current.onServiceDisconnected(android.content.ComponentName(ime,VoiceService::class.java))
            assertEquals("语音进程中断",ime.voiceState)
            assertTrue(ime.voiceText.isEmpty())
            val empty=ime.prepareDictation()!!
            empty.acceptEvents("[]",true)
            assertEquals("未识别到语音",ime.voiceState)
            assertNull(ime.recognition)
            assertTrue(ime.result.isEmpty())
        }finally{service.destroy()}
    }
}
