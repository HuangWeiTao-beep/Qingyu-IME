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
        ime.change("voice")
        ime.voiceText="尚未上屏的内容"
        ime.beginDraft(ime.voiceText,null)
        ime.sendBroadcast(Intent(Intent.ACTION_SCREEN_OFF))
        Shadows.shadowOf(Looper.getMainLooper()).idle()
        assertEquals("keys",ime.mode)
        assertNull(ime.draft);assertTrue(ime.result.isEmpty())
        ime.change("voice")
        ime.recognition=Dictation(ime,false){_,_,_->fail("stale callback")}
        ime.onFinishInputView(true)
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
}
