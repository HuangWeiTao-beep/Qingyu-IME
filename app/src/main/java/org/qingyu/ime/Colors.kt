package org.qingyu.ime

import android.content.Context
import android.content.res.Configuration

class Colors(ctx:Context){
    val dark=when(ctx.prefs.getInt("theme",0)){
        1->false
        2->true
        else->ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK==Configuration.UI_MODE_NIGHT_YES
    }
    private fun tone(day:Long,night:Long)=(if(dark)night else day).toInt()
    val surface=tone(0xffe0eeeb,0xff152729)
    val card=tone(0xffffffff,0xff314749)
    val secondary=tone(0xffc4dad6,0xff405c5e)
    val ink=tone(0xff1e322f,0xfff1faf8)
    val muted=tone(0xff526e68,0xffb1c9c4)
    val teal=tone(0xff006e62,0xff76dfcd)
    val tools=tone(0xff355650,0xffc3d8d5)
    val highlight=tone(0xffc0e6de,0xff225650)
    val shade=tone(0xffaec7c2,0xff0e1b1c)
    companion object { const val ACCENT=0xff087c70.toInt() }
}
