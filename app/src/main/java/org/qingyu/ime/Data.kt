package org.qingyu.ime

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import java.io.*
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.zip.GZIPInputStream
import java.util.zip.ZipFile

const val ICE = "1b6b7d8f02889df9a7fb17e6597bcb4b3835c8f9"
const val HF = "0b8ad96c026b90e3d47e20fa2b3d7b0c87a68239"
val mainThread = Handler(Looper.getMainLooper())
val worker = Executors.newSingleThreadExecutor()
val Context.base get() = noBackupFilesDir
val Context.prefs get() = getSharedPreferences("local", Context.MODE_PRIVATE)
fun Context.ready() = File(base,"user/ready").isFile
fun Context.voiceReady(en:Boolean) = File(base,"silero_vad.onnx").isFile &&
    File(base,if(en)"en-ru-uk.tzf" else "zh.tzf").isFile

data class Resource(val file:String,val hash:String,val expanded:Long) {
    val link get() = if(file=="ice") "https://codeload.github.com/iDvel/rime-ice/zip/$ICE"
        else "https://huggingface.co/TelegramMessenger/TinyASR/resolve/$HF/models/$file.gz"
}
val packs=listOf(
    Resource("ice","c06d86bb818d9f47f4697f24165586c8d79970daf2dc9c38f817c603e07df652",0),
    Resource("zh.tzf","533cd1ccf30fc6f4e0308dfa81f80f0323bacc51a927c1850a24e7a8e176bb59",49852403),
    Resource("en-ru-uk.tzf","5215d4e6c90b9c119f1267862d83833ba5b6ea9c28c5df4ebefe4265e26f2f53",38257705),
    Resource("silero_vad.onnx","4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13",2204103)
)

object Rime {
    init { System.loadLibrary("qingyu") }
    external fun open(source:String, data:String, deploy:Boolean):Boolean
    external fun reset(active:Boolean,nine:Boolean):Boolean
    external fun refine(text:String):Boolean
    external fun step(key:Int, index:Int=0, limit:Int=10, caret:Int=-1):Array<ByteArray?>?
    external fun close()
}

// Worker-confined. An editor never inherits another editor's native composition.
object Engine {
    private var loaded=false
    private var active=false
    fun shutdown(){
        if(loaded) Rime.close()
        loaded=false; active=false
    }
    fun nineReady(ctx:Context)=listOf("t9.schema.yaml","t9.prism.bin").all{File(ctx.base,"user/build/$it").length()>0}
    fun begin(ctx:Context, deploy:Boolean=false, prepared:Boolean=false,nine:Boolean=false):Boolean {
        if(!ctx.ready() && !deploy) return false
        val user=File(ctx.base,"user")
        // Preview 1 shipped the T9 source in the imported ZIP but only built the full keyboard.
        val build=deploy || (nine && !nineReady(ctx))
        if(build && loaded)shutdown()
        if(!loaded){
            val src=File(ctx.base,"ice")
            if(build){
                user.mkdirs()
                for(name in listOf("lua/lunar.db","en_dicts/cn_en.txt")){
                    val f=File(user,name)
                    if(!f.exists())File(src,name).copyTo(f)
                }
                if(!prepared)PersonalData.prepare(ctx)
                File(user,"default.custom.yaml").writeText("patch:\n  schema_list:\n    - schema: rime_ice\n    - schema: t9\n")
            }
            loaded=Rime.open(src.path,user.path,build)
            if(!loaded){Rime.close();return false}
        }
        if(nine && !nineReady(ctx))return false
        active=Rime.reset(true,nine)
        if(deploy) {
            check(active && File(user,"build/rime_ice.table.bin").isFile)
            File(user,"ready").writeText(ICE)
        }
        return active
    }
    fun end(){if(loaded)Rime.reset(false,false);active=false}
    fun input(key:Int,index:Int,limit:Int,caret:Int=-1,refine:String?=null):Frame?{
        if(!active)return null
        if(refine!=null && !Rime.refine(refine)){
            // Older librime builds may not expose set_input.
            Rime.step(-2,0,0)
            refine.forEach{Rime.step(it.code,0,0)}
        }
        val result=Rime.step(key,index,limit,caret)?:return null
        fun at(i:Int)=result[i]?.decodeToString().orEmpty()
        val choices=(4 until 4+limit).mapNotNull{result[it]?.decodeToString()}
        val frame=Frame(at(0),at(1),at(2),choices,at(3).toInt())
        if(result.size==4+limit)return frame
        return NineKey.annotate(frame, List(choices.size){at(4+limit+it)})
    }
}

data class Frame(val commit:String="",val raw:String="",val display:String="",val choices:List<String> = emptyList(),val caret:Int=raw.length,
                 val readings:List<String> = emptyList(),val picks:List<NinePick> = emptyList()){
    private fun matches(key:Char,letter:Char)=key==letter || (key in '2'..'9' && NineKey.digit(letter)==key)
    val spelling get()=display.ifBlank{raw}
    // Work back from the unconverted suffix. Automatic spaces have no raw key,
    // while an explicit apostrophe counts. A previously chosen prefix stays intact.
    fun rawOffset(visual:Int):Int {
        var i=raw.length
        for(j in spelling.lastIndex downTo visual.coerceAtLeast(0)){
            val c=spelling[j]
            if(c==' ')continue
            if(i==0 || !matches(raw[i-1],c))break
            i--
        }
        return i
    }
    fun visualOffset(offset:Int):Int {
        var i=raw.length
        var j=spelling.length
        while(j>0 && i>offset){
            val c=spelling[j-1]
            if(c!=' '){
                if(i==0 || !matches(raw[i-1],c))break
                i--
            }
            j--
        }
        return j
    }
}

fun File.chunkFrom(input:InputStream,maximum:Long):String {
    val sha=MessageDigest.getInstance("SHA-256")
    var total=0L
    outputStream().buffered().use { out ->
        val buf=ByteArray(65536)
        while(true){
            val n=input.read(buf)
            if(n<0)break
            total+=n
            require(total<=maximum)
            sha.update(buf,0,n);out.write(buf,0,n)
        }
    }
    return sha.digest().joinToString(""){"%02x".format(it.toInt() and 255)}
}

fun install(ctx:Context,uri:Uri):String {
    val tmp=File(ctx.base,"import.part")
    val stage=File(ctx.base,"new.part")
    try{
        val hash=ctx.contentResolver.openInputStream(uri)!!.use{tmp.chunkFrom(it,74_000_000)}
        if(hash=="f7b3f674d7b49479316ca9166cc7dcb33d91242022fc42db255622d72caf6cc2"){
            stage.deleteRecursively();check(stage.mkdirs())
            ZipFile(tmp).use{zip->
                for(model in packs.drop(1)){
                    val compressed=File(stage,"model.gz")
                    val entry=checkNotNull(zip.getEntry(model.file+".gz"))
                    check(zip.getInputStream(entry).use{compressed.chunkFrom(it,40000000)}==model.hash)
                    val plain=File(stage,model.file)
                    GZIPInputStream(compressed.inputStream().buffered()).use{plain.chunkFrom(it,model.expanded)}
                    check(plain.length()==model.expanded)
                }
                for(model in packs.drop(1))check(File(stage,model.file).renameTo(File(ctx.base,model.file)))
            }
            return "中文、英文和语音检测模型已导入"
        }
        val p=packs.firstOrNull{it.hash==hash}?:return "校验失败，请使用本页链接下载的原文件"
        if(p.file!="ice"){
            GZIPInputStream(tmp.inputStream().buffered()).use{stage.chunkFrom(it,p.expanded)}
            check(stage.length()==p.expanded && stage.renameTo(File(ctx.base,p.file)))
            return "导入成功 · "+p.file
        }
        if(ctx.ready())return "已安装此版本的雾凇拼音"
        val dest=File(ctx.base,"ice")
        stage.deleteRecursively()
        ZipFile(tmp).use{ zip ->
            for(entry in zip.entries()){
                if(entry.isDirectory)continue
                val name=entry.name.removePrefix("rime-ice-$ICE/")
                require(name!=entry.name && ".." !in name && !name.startsWith("/"))
                if('/' in name && name.substringBefore('/') !in listOf("cn_dicts","en_dicts","lua","opencc"))continue
                val out=File(stage,name)
                out.parentFile!!.mkdirs()
                zip.getInputStream(entry).use{ out.chunkFrom(it,64_000_000) }
            }
        }
        Engine.shutdown()
        dest.deleteRecursively()
        check(stage.renameTo(dest))
        check(Engine.begin(ctx,true));Engine.end()
        return "雾凇拼音已部署"
    }finally{tmp.delete();stage.deleteRecursively()}
}
