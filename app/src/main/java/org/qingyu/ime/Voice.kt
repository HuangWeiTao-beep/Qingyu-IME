package org.qingyu.ime

import android.annotation.SuppressLint
import android.app.Service
import android.content.*
import android.media.*
import android.os.*
import org.json.JSONArray
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

private const val LOAD=1
private const val PCM=2
private const val FINISH=3
private const val RELEASE=4
private const val ERROR=5
private object Asr {
    init {System.loadLibrary("dictate")}
    external fun load(model:String,vad:String,english:Boolean):Boolean
    external fun push(samples:ShortArray?):ByteArray?
    external fun free()
}

// No recording in the native process. Bounded PCM messages arrive from the active IME.
class VoiceService:Service(){
    private val incoming=Messenger(Handler(Looper.getMainLooper()) { msg ->
        val code=msg.what
        val en=msg.arg1==1
        val answer=msg.replyTo
        val pcm=msg.data.getShortArray("pcm")
        worker.execute {
            val reply=Message.obtain(null,code).apply{arg2=pcm?.size?:0}
            try{
                when(code){
                    LOAD->check(Asr.load(base.path+"/"+if(en)"en-ru-uk.tzf" else "zh.tzf",base.path+"/silero_vad.onnx",en))
                    PCM,FINISH->{
                        val json=checkNotNull(Asr.push(if(code==PCM)checkNotNull(pcm) else null)).decodeToString()
                        reply.data=Bundle().apply{putString("events",json)}
                    }
                    RELEASE->Asr.free()
                }
            }catch(_:Throwable){reply.what=ERROR}
            if(code!=RELEASE)runCatching{answer.send(reply)}
        }
        true
    })
    override fun onBind(intent:Intent)=incoming.binder
    override fun onDestroy(){worker.execute{runCatching{Asr.free()}};super.onDestroy()}
}

class Dictation(private val ctx:Context,private val english:Boolean,
                private val show:(String,String,Boolean)->Unit):ServiceConnection{
    @Volatile private var closed=false
    @Volatile private var stop=false
    private var bound=false
    private var remote:Messenger?=null
    private val backlog=AtomicInteger()
    private val fixed=StringBuilder()
    private var provisional=""
    private fun words(array:JSONArray,prefix:String):String{
        val result=StringBuilder()
        for(i in 0 until array.length()){
            val word=array.getJSONObject(i)
            if((prefix.isNotEmpty()||result.isNotEmpty()) && !word.optBoolean("join",!english))result.append(' ')
            result.append(word.getString("text"))
        }
        return result.toString()
    }
    private fun update(json:String) {
        val events=JSONArray(json)
        for(i in 0 until events.length()){
            val e=events.getJSONObject(i)
            when(e.getString("type")){
                "commit","replace"->{
                    if(e.getString("type")=="replace")fixed.clear()
                    fixed.append(words(e.getJSONArray("words"),fixed.toString()));provisional=""
                }
                "partial"->{
                    val front=words(e.getJSONArray("open"),fixed.toString())
                    provisional=front+words(e.getJSONArray("tail"),fixed.toString()+front)
                }
            }
        }
    }
    private val timeout=Runnable{fail("听写超时，请重试")}
    private val receiver=Messenger(Handler(Looper.getMainLooper()){msg->
        if(!closed)try{
            when(msg.what){
                LOAD->{mainThread.removeCallbacks(timeout);if(!stop)record() else close()}
                PCM,FINISH->{
                    if(msg.what==PCM)backlog.addAndGet(-msg.arg2)
                    update(msg.data.getString("events","[]"))
                    if(msg.what==FINISH){
                        close()
                        show(if(fixed.isBlank())"未识别到语音" else "请确认转写",fixed.toString(),true)
                    }else if(!stop)show("正在听写",fixed.toString()+provisional,false)
                }
                else->fail("语音引擎不可用")
            }
        }catch(_:Exception){fail("无法解析转写结果")}
        true
    })
    private fun send(code:Int,pcm:ShortArray?=null):Boolean{
        if(closed&&code!=RELEASE)return false
        val target=remote?:return false
        return runCatching{target.send(Message.obtain(null,code).apply{
            arg1=if(english)1 else 0;replyTo=receiver
            if(pcm!=null)data=Bundle().apply{putShortArray("pcm",pcm)}
        })}.isSuccess
    }
    fun start(){
        mainThread.postDelayed(timeout,15000)
        bound=runCatching{ctx.bindService(Intent(ctx,VoiceService::class.java),this,Context.BIND_AUTO_CREATE)}.getOrDefault(false)
        if(!bound)fail("无法启动语音引擎")
    }
    override fun onServiceConnected(name:ComponentName,binder:IBinder){
        if(closed)return
        remote=Messenger(binder)
        if(!send(LOAD))fail("加载失败")
    }
    override fun onServiceDisconnected(name:ComponentName){fail("语音进程中断")}
    override fun onBindingDied(name:ComponentName){fail("语音服务已退出")}
    private fun fail(reason:String){if(!closed){close();show(reason,"",true)}}
    fun close(){
        if(closed)return
        closed=true;stop=true;mainThread.removeCallbacks(timeout)
        send(RELEASE)
        if(bound)runCatching{ctx.unbindService(this)}
        bound=false;remote=null
    }
    fun finish(){
        if(closed||stop)return
        stop=true;show("正在收尾",fixed.toString()+provisional,false)
        mainThread.postDelayed(timeout,15000)
    }
    @SuppressLint("MissingPermission")
    private fun record(){
        show("正在听写","",false)
        thread(name="Qingyu-PCM"){
            var mic:AudioRecord?=null
            try{
                val mono=AudioFormat.CHANNEL_IN_MONO
                val format=AudioFormat.ENCODING_PCM_16BIT
                val min=AudioRecord.getMinBufferSize(16000,mono,format)
                check(min>0)
                if(closed)return@thread
                mic=AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,mono,format,maxOf(12800,min*2))
                check(mic.state==AudioRecord.STATE_INITIALIZED)
                if(closed)return@thread
                mic.startRecording()
                check(mic.recordingState==AudioRecord.RECORDSTATE_RECORDING)
                val frame=ShortArray(1600)
                val start=SystemClock.elapsedRealtime()
                while(!closed && !stop && SystemClock.elapsedRealtime()-start<30000){
                    val n=mic.read(frame,0,frame.size,AudioRecord.READ_NON_BLOCKING)
                    check(n>=0 && mic.activeRecordingConfiguration?.isClientSilenced!=true)
                    if(n>0){
                        check(backlog.addAndGet(n)<=32000)
                        check(send(PCM,frame.copyOf(n)))
                    }
                    Thread.sleep(70)
                }
            }catch(_:Exception){
                mainThread.post{fail("录音中断、设备繁忙或推理积压")};return@thread
            }finally{
                runCatching{mic?.stop()};mic?.release()
            }
            mainThread.post{if(!closed){finish();if(!send(FINISH))fail("收尾失败")}}
        }
    }
}
