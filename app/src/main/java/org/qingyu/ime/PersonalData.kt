package org.qingyu.ime

import android.content.Context
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.WeakHashMap

// The activity and IME run in the same process. Only pins and phrases survive it.
internal object Library {
    private val books = WeakHashMap<Context,Pair<Long,ClipBook>>()
    fun get(ctx:Context):ClipBook {
        val app=ctx.applicationContext
        val version=ctx.prefs.getLong("wipe",0)
        books[app]?.takeIf{it.first==version}?.let{return it.second}
        val book=ClipBook()
        val stored=ctx.prefs.getString("book",null)
        if(stored!=null)runCatching {
            val obj=JSONObject(stored)
            fun read(key:String,target:MutableList<String>){
                val values=obj.getJSONArray(key)
                target.clear()
                for(i in 0 until values.length())target.add(values.getString(i))
            }
            read("p",book.pins)
            read("s",book.phrases)
        }
        books[app]=version to book
        return book
    }
    fun save(ctx:Context,book:ClipBook){
        val obj=JSONObject().put("p",JSONArray(book.pins)).put("s",JSONArray(book.phrases))
        ctx.prefs.edit().putString("book",obj.toString()).apply()
    }
    fun clearHistory(ctx:Context){
        ctx.prefs.edit().putLong("clipSince",System.currentTimeMillis()).apply()
        get(ctx).recent.clear()
    }
}

internal data class Term(val word:String,val code:String){
    init {
        require(word.length in 1..64 && word.isNotBlank() && !word.startsWith('#') && word.none{it.isISOControl()})
        require(code.matches(Regex("[a-z]{1,48}")))
    }
}

// Preserve the upstream stabledb vocabulary. Our rows are appended as literal
// Rime table entries; user input never becomes YAML or executable Lua.
internal object PersonalData {
    fun terms(ctx:Context):List<Term>{
        val array=JSONArray(ctx.prefs.getString("terms","[]"))
        return List(array.length()){i->
            val pair=array.getJSONArray(i)
            Term(pair.getString(0),pair.getString(1))
        }
    }
    private fun write(file:File,text:String){
        val atomic=AtomicFile(file)
        val stream=atomic.startWrite()
        try{
            stream.write(text.toByteArray())
            atomic.finishWrite(stream)
        }catch(e:Throwable){atomic.failWrite(stream);throw e}
    }
    // StableDB reads these tables when opening a session. No schema rebuild is needed for a word.
    private fun phrases(ctx:Context,words:List<Term>){
        val user=File(ctx.base,"user")
        val custom=File(ctx.base,"ice/custom_phrase.txt").readText()
        write(File(user,"custom_phrase.txt"), buildString{
            append(custom.trimEnd());append('\n')
            words.forEach{append(it.word);append('\t');append(it.code);append("\t1000\n")}
        })
        write(File(user,"custom_phrase_t9.txt"),buildString{
            append("# Rime table\n# coding: utf-8\n#@/db_name\tcustom_phrase_t9.txt\n#@/db_type\ttabledb\n")
            words.forEach{append(it.word);append('\t');append(NineKey.encode(it.code));append("\t1000\n")}
        })
    }
    fun prepare(ctx:Context,words:List<Term> = terms(ctx),learn:Boolean=ctx.prefs.getBoolean("learn",true)){
        phrases(ctx,words)
        val user=File(ctx.base,"user")
        // t9_processor belongs to the upstream mobile frontend. We handle its keys in Board.
        write(File(user,"t9.custom.yaml"),"""patch:
  engine/processors: [ascii_composer, recognizer, key_binder, speller, punctuator, selector, navigator, express_editor]
  translator/enable_user_dict: $learn
  translator/always_show_comments: true
""")
        write(File(user,"rime_ice.custom.yaml"),"patch:\n  translator/enable_user_dict: $learn\n")
    }
    fun update(ctx:Context,words:List<Term> = terms(ctx),learn:Boolean=ctx.prefs.getBoolean("learn",true)){
        val installed=ctx.ready()
        val old=terms(ctx)
        val learningChanged=learn!=ctx.prefs.getBoolean("learn",true)
        if(!learningChanged && old==words)return
        if(installed && !learningChanged){
            try{
                phrases(ctx,words)
            }catch(failure:Throwable){
                phrases(ctx,old)
                throw failure
            }
        }else if(installed){
            Engine.shutdown()
            try{
                prepare(ctx,words,learn)
                check(Engine.begin(ctx,true,prepared=true))
                Engine.end()
            }catch(failure:Throwable){
                Engine.shutdown()
                check(Engine.begin(ctx,true))
                Engine.end()
                throw failure
            }
        }
        val array=JSONArray()
        words.forEach{array.put(JSONArray(listOf(it.word,it.code)))}
        check(ctx.prefs.edit().putString("terms",array.toString()).putBoolean("learn",learn).commit())
    }
    fun clear(ctx:Context){
        Engine.shutdown()
        ctx.prefs.edit().remove("terms").apply()
        val user=File(ctx.base,"user")
        check(user.deleteRecursively())
        if(File(ctx.base,"ice").isDirectory){
            check(Engine.begin(ctx,true))
            Engine.end()
        }
    }
}
