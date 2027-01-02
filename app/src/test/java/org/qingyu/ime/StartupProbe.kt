package org.qingyu.ime

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import org.robolectric.Robolectric
import org.robolectric.Shadows
import java.io.File

// Same deployed dictionary and process. Host timings include Robolectric and queue barriers.
// Do not use these values as device latency or assert wall-clock thresholds in CI.
internal fun measureStartup(output:File){
    val service=Robolectric.buildService(Probe::class.java).create()
    val ime=service.get()
    ime.prefs.edit().putBoolean("nine",false).putBoolean("defaultZh",true).apply()
    val root=ime.onCreateInputView() as ViewGroup
    val box=root.getChildAt(0) as ViewGroup
    val info=EditorInfo().apply{inputType=1}
    fun layout(){
        val w=root.resources.displayMetrics.widthPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),0)
        root.layout(0,0,w,root.measuredHeight)
    }
    fun drain(n:Int){
        repeat(n){
            worker.submit{}.get()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
        }
    }
    fun elapsed(start:Long)=(System.nanoTime()-start)/1_000_000.0
    output.bufferedWriter().use{out->
        out.appendLine("iteration,layout_ms,open_to_candidate_ms,next_four_ms,two_switches_ms,board_replaced")
        repeat(24){i->
            val start=System.nanoTime()
            ime.onStartInput(info,false)
            ime.onStartInputView(info,false)
            layout()
            val visible=elapsed(start)
            val row=box.getChildAt(box.childCount-1)
            ime.key('n')
            drain(2);layout()
            val first=elapsed(start)
            check(ime.frame.raw=="n" && ime.frame.choices.isNotEmpty())
            val replaced=if(row===box.getChildAt(box.childCount-1))0 else 1
            val typing=System.nanoTime()
            "ihao".forEach(ime::key)
            drain(4);layout()
            val rest=elapsed(typing)
            check("你好" in ime.frame.choices)
            ime.clearSpelling();drain(1)
            val switching=System.nanoTime()
            ime.toggleLang();ime.toggleLang();layout()
            val switches=elapsed(switching)
            check(ime.zh && ime.engine)
            ime.onFinishInputView(true);ime.onWindowHidden();drain(1)
            out.appendLine("$i,$visible,$first,$rest,$switches,$replaced")
        }
    }
    service.destroy()
    worker.submit{Engine.shutdown()}.get()
}
