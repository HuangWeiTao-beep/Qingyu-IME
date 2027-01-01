package org.qingyu.ime

/** One manual choice. Offsets refer to raw keys, never the spaces added by Rime. */
data class NinePick(val start:Int,val reading:String,val lengthAtPick:Int){
    val end get()=start+reading.length
}

/** The same keypad mapping as rime-ice's t9.schema.yaml. Rime still ranks every candidate. */
internal object NineKey {
    val keys=listOf("分词","ABC","DEF","GHI","JKL","MNO","PQRS","TUV","WXYZ")
    private const val digits="22233344455566677778889999"
    fun digit(c:Char)=if(c in 'a'..'z')digits[c-'a'] else c
    fun encode(code:String)=buildString{code.forEach{append(digit(it))}}

    // Only substitute a reading when it maps back to exactly the typed keys.
    // A completion ("644" -> "ni hui") must never add phantom positions to the caret.
    fun annotate(frame:Frame,comments:List<String>):Frame{
        if(frame.raw.isEmpty())return frame
        val original=frame.spelling
        val syllables=comments.firstOrNull().orEmpty().split(' ')
        var index=0
        val text=buildString{
            var start=0
            for(i in 0..original.length){
                if(i<original.length && original[i]!=' ' && original[i]!='\'')continue
                val part=original.substring(start,i)
                val reading=syllables.getOrNull(index++).orEmpty().take(part.length)
                if(part.isNotEmpty() && reading.length==part.length && reading.indices.all{
                    reading[it] in 'a'..'z' && (part[it]==reading[it] || part[it]==digit(reading[it]))
                })append(reading) else append(part)
                if(i<original.length)append(original[i])
                start=i+1
            }
        }
        // Replaying a mixed raw string would discard a partially converted Chinese prefix.
        if(original.replace(" ","")!=frame.raw)return frame.copy(display=text)
        return frame.copy(display=text,readings=options(frame.raw,comments))
    }

    private fun options(raw:String,comments:List<String>):List<String>{
        val at=raw.indexOfFirst{it in '2'..'9'}
        if(at<0)return emptyList()
        val prefix=raw.take(at).replace("'","")
        val syllables=linkedSetOf<String>()
        for(comment in comments){
            var offset=0
            for(py in comment.split(' ')){
                if(py.isEmpty() || !py.all{it in 'a'..'z'})break
                if(offset==prefix.length){
                    if(py.length>1 && raw.startsWith(encode(py),at))syllables.add(py)
                    break
                }
                if(!prefix.startsWith(py,offset))break
                offset+=py.length
            }
        }
        val letters=keys[raw[at]-'1'].lowercase().map{it.toString()}
        // Keep every individual letter within reach even when a key has many readings.
        return syllables.take(1)+letters+syllables.drop(1)
    }

    fun choose(frame:Frame,reading:String):Pair<String,List<NinePick>>?{
        if(reading !in frame.readings)return null
        val at=frame.raw.indexOfFirst{it in '2'..'9'}
        if(at<0 || !frame.raw.startsWith(encode(reading),at))return null
        val pick=NinePick(at,reading,frame.raw.length)
        return frame.raw.replaceRange(at,pick.end,reading) to (frame.picks+pick)
    }

    fun unlock(frame:Frame,pick:NinePick):Pair<String,List<NinePick>>?{
        if(pick !in frame.picks || !frame.raw.startsWith(pick.reading,pick.start))return null
        return frame.raw.replaceRange(pick.start,pick.end,encode(pick.reading)) to (frame.picks-pick)
    }

    // Edits in the middle can split a lock. Re-anchor intact letters instead of
    // treating a later backspace as an undo of a stale position.
    fun carry(before:Frame,next:Frame,replacement:List<NinePick>?):Frame{
        if(next.raw.isEmpty() || next.commit.isNotEmpty() || next.rawOffset(0)!=0)return next
        val previous=replacement ?: before.picks
        if(previous.isEmpty())return next
        val retained=previous.filter{next.raw.startsWith(it.reading,it.start)}
        if(replacement!=null || next.raw.startsWith(before.raw) || before.raw.startsWith(next.raw))
            return next.copy(picks=retained)
        return next.copy(picks=Regex("[a-z]").findAll(next.raw).map{
            NinePick(it.range.first,it.value,0)
        }.toList())
    }
}

/** Travel is relative to touch-down, so the whole key works for either hand. */
internal class LetterSlide(private val count:Int,private val unit:Float){
    var horizontal=false
        private set
    var vertical=false
        private set
    var cancelled=false
        private set
    var index=-1
        private set

    fun move(dx:Float,up:Float){
        if(vertical || cancelled)return
        val x=dx/unit
        val y=up/unit
        if(y < -30f){cancelled=true;index=-1;return}
        if(!horizontal){
            if(y>=9.9f && y>=kotlin.math.abs(x)){vertical=true;return}
            if(kotlin.math.abs(x)<11f || kotlin.math.abs(x)<=kotlin.math.abs(y))return
            horizontal=true
        }
        index=if(count==3)when{
            x<=-10f->0
            x>=10f->2
            else->1
        }else when{
            x<=-28f->0
            x<0f->1
            x<28f->2
            else->3
        }
    }
}
