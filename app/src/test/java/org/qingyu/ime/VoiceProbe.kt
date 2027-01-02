package org.qingyu.ime

import android.content.Intent
import android.os.*
import org.robolectric.Robolectric
import org.robolectric.Shadows
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

// Optional host JNI integration. The two local speech samples are not packaged.
internal fun exerciseVoice(dir:File){
    val controller=Robolectric.buildService(VoiceService::class.java).create()
    val service=controller.get()
    val remote=Messenger(service.onBind(Intent()))
    val main=Looper.getMainLooper()
    fun drain(){
        Shadows.shadowOf(main).idle()
        worker.submit{}.get()
        Shadows.shadowOf(main).idle()
    }
    try{
        for(lang in listOf("zh","en","zh")){
            val english=lang=="en"
            val results=mutableListOf<String>()
            val session=Dictation(service,english){_,text,done->if(done)results.add(text)}
            var ready=false
            var ack=0
            val receiver=Messenger(Handler(main){msg->
                when(msg.what){
                    LOAD->ready=true
                    PCM,FINISH->{
                        ack+=msg.arg2
                        session.acceptEvents(msg.peekData()?.getString("events")?:"[]",msg.what==FINISH)
                    }
                    else->error("VoiceService failed")
                }
                true
            })
            fun send(code:Int,samples:ShortArray?=null){
                remote.send(Message.obtain(null,code).apply{
                    arg1=if(english)1 else 0
                    replyTo=receiver
                    if(samples!=null)data=Bundle().apply{putShortArray("pcm",samples)}
                })
            }
            send(LOAD);drain();check(ready)
            val source=ByteBuffer.wrap(File(dir,"$lang.s16").readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            while(source.hasRemaining()){
                val chunk=ShortArray(minOf(source.remaining(),1600))
                source.get(chunk)
                send(PCM,chunk)
                drain()
            }
            send(FINISH);drain()
            check(ack==source.limit())
            val text=results.single()
            check(if(english)text.any{it in 'a'..'z'} else text.any{it in '一'..'鿿'})
            send(RELEASE);drain()
        }
    }finally{controller.destroy();drain()}
}
