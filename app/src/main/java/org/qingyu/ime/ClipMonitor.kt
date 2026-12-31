package org.qingyu.ime

import android.app.KeyguardManager
import android.content.ClipboardManager
import android.content.Context
import android.os.PowerManager
import android.os.SystemClock

/** Service-scoped. Never resolves a URI or stores the system clipboard on disk. */
class ClipMonitor(private val ctx:Context,private val record:(String)->Unit) {
    private val clipboard=ctx.getSystemService(ClipboardManager::class.java)
    private val guard=ctx.getSystemService(KeyguardManager::class.java)
    private val power=ctx.getSystemService(PowerManager::class.java)
    private var running=false
    private var locked=false
    var privateEditor=false
    private var excludedThrough=0L
    private var excludedUptime=0L
    private var lastStamp:Pair<Long,Int>?=null
    private val changed=ClipboardManager.OnPrimaryClipChangedListener {
        if(running){
            if(allowed())sync(freshEvent=true)
            else {
                // Do not read a private clip. Only exclude copies up to this event,
                // so missing a later notification cannot block the next public clip.
                excludedThrough=System.currentTimeMillis()
                excludedUptime=SystemClock.uptimeMillis()
            }
        }
    }
    fun start(){
        running=true
        runCatching{clipboard.addPrimaryClipChangedListener(changed)}
    }
    fun stop(){
        running=false
        runCatching{clipboard.removePrimaryClipChangedListener(changed)}
    }
    fun lock(){locked=true}
    fun resume(){
        locked=false
        sync()
    }
    private fun allowed()=running && !privateEditor && !locked &&
        ctx.prefs.getBoolean("autoClips",true) && power.isInteractive && !guard.isDeviceLocked

    fun sync()=sync(freshEvent=false)
    private fun sync(freshEvent:Boolean){
        if(!allowed())return
        // One snapshot, like manual paste. Metadata and text must describe the same copy.
        val clip=runCatching{clipboard.primaryClip}.getOrNull()?:return
        val info=clip.description
        if(info.extras?.getBoolean("android.content.extra.IS_SENSITIVE")==true || clip.itemCount==0)return
        val since=maxOf(ctx.prefs.getLong("wipe",0),ctx.prefs.getLong("clipSince",0))
        val stamp=info.timestamp
        // Android uses wall time. Some providers (including Robolectric) use uptime
        // or zero. Never compare a relative timestamp directly to an epoch cutoff.
        if(stamp>SystemClock.uptimeMillis()){
            if(stamp<=maxOf(since,excludedThrough))return
        }else if(!freshEvent && (since>0 || (excludedThrough>0 && stamp<=excludedUptime)))return
        val text=clip.getItemAt(0).text?:return
        if(text.length !in 1..12000 || text.isBlank())return
        val value=text.toString()
        val id=stamp to value.hashCode()
        if(id==lastStamp)return
        lastStamp=id
        record(value)
    }
}
