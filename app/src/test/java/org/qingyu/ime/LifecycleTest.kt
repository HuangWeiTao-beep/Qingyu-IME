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
