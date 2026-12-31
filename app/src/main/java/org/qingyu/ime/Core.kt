package org.qingyu.ime

enum class Caps { OFF,ONCE,LOCKED }
class Shift {
    var state=Caps.OFF
        private set
    private var last=0L
    fun tap(time:Long){
        state=when {
            state==Caps.OFF->Caps.ONCE
            state==Caps.ONCE && time-last in 0..430 -> Caps.LOCKED
            else -> Caps.OFF
        }
        last=time
    }
    fun used(){if(state==Caps.ONCE)clear()}
    fun clear(){state=Caps.OFF;last=0}
}
class ClipBook {
    val pins=mutableListOf<String>()
    val recent=mutableListOf<String>()
    val phrases=mutableListOf("好的谢谢。","抱歉，我现在不方便接电话，稍后联系。","我正在开会，有急事请发短信。","我很快就到，请稍微等一会儿。")
    fun record(s:String){
        if(s.isBlank() || s.length>12000 || s in pins)return
        recent.remove(s);recent.add(0,s)
        if(recent.size>20)recent.removeAt(20)
    }
    fun pin(s:String):Boolean {
        if(pins.remove(s))record(s)
        else {
            if(pins.size>=10)return false
            recent.remove(s);pins.add(0,s)
        }
        return true
    }
    fun erase(){pins.clear();recent.clear();phrases.clear()}
}
enum class Swipe { LETTER, PREVIEW, COMMIT, CANCEL }
class Gesture(private val distance:Float) {
    private var previewed=false
    fun choice(x:Float,up:Float):Swipe{
        val dx=kotlin.math.abs(x)
        if(dx>distance*1.6f || up < -distance)return Swipe.CANCEL
        if(up>=distance*.55f){
            if(dx>up)return Swipe.CANCEL
            previewed=true
            return if(up>=distance)Swipe.COMMIT else Swipe.PREVIEW
        }
        return if(previewed)Swipe.CANCEL else Swipe.LETTER
    }
}
fun privateField(type:Int,options:Int):Boolean {
    val kind=type and 15
    val variation=type and 0xff0
    return kind!=1 || variation in listOf(0x80,0x90,0xe0) || options and 0x1000000 != 0
}
