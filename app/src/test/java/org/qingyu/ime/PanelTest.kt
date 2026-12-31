package org.qingyu.ime

import android.graphics.*
import android.view.*
import android.view.inputmethod.EditorInfo
import android.widget.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(org.robolectric.RobolectricTestRunner::class)
@Config(sdk=[35],qualifiers="w393dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PanelTest {
    private val service=Robolectric.buildService(Probe::class.java)
    private lateinit var ime:Probe
    private lateinit var root:FrameLayout
    @Before fun start(){
        ime=service.create().get()
        ime.prefs.edit().putInt("theme",2).apply()
        root=ime.onCreateInputView() as FrameLayout
        ime.onStartInputView(EditorInfo().apply{inputType=1},false)
        ime.zh=true
        ime.panel.drawBoard()
        render()
    }
    @After fun stop(){service.destroy()}
    private fun texts(v:View=root):List<TextView> = when{
        v.visibility!=View.VISIBLE->emptyList()
        v is TextView->listOf(v)
        v is ViewGroup->(0 until v.childCount).flatMap{texts(v.getChildAt(it))}
        else->emptyList()
    }
    private fun key(s:String)=texts().first{it.text.toString()==s && it.isClickable}
    private fun tap(s:String){assertTrue(key(s).performClick())}
    private fun bounds(v:View)=Rect(0,0,v.width,v.height).apply{root.offsetDescendantRectToMyCoords(v,this)}
    private fun render(name:String?=null){
        val w=ime.resources.displayMetrics.widthPixels
        root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),0)
        root.layout(0,0,w,root.measuredHeight)
        val dir=System.getProperty("qingyu.testRoot")?:return
        if(name==null)return
        val bmp=Bitmap.createBitmap(w,root.height,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(dir,"$name.png").outputStream().use{bmp.compress(Bitmap.CompressFormat.PNG,100,it)}
    }
    private fun event(action:Int,x:Int,y:Int){
        val e=MotionEvent.obtain(0,0,action,x.toFloat(),y.toFloat(),0)
        try{assertTrue(root.dispatchTouchEvent(e))}finally{e.recycle()}
    }
    private fun cancel(s:String,shot:String?=null){
        val r=bounds(key(s))
        val x=r.centerX()
        val y=r.centerY()
        event(MotionEvent.ACTION_DOWN,x,y)
        event(MotionEvent.ACTION_MOVE,x,y-(12*ime.resources.displayMetrics.density).toInt())
        render()
        val tip=root.getChildAt(1) as TextView
        assertEquals(if(s=="q")"1" else "0",tip.text.toString())
        event(MotionEvent.ACTION_MOVE,x,y)
        render(shot)
        assertEquals("取消",tip.text.toString())
        assertEquals(1,tip.layout.lineCount)
        assertTrue(tip.paint.measureText("取消")<tip.width && tip.lineHeight<=tip.height)
        val pixels=Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888)
        root.draw(Canvas(pixels))
        for(half in 0..1){
            val start=tip.left+half*tip.width/2
            assertTrue("Each cancellation glyph should have ink", (start until start+tip.width/2).any{x->
                (tip.top until tip.bottom).any{y->Color.red(pixels.getPixel(x,y))>120}
            })
        }
        assertTrue(tip.left>=0 && tip.right<=root.width && tip.top>=0)
        event(MotionEvent.ACTION_UP,x,y)
        assertEquals(View.GONE,tip.visibility)
        assertTrue(ime.result.isEmpty())
    }
    @Test fun geometryAndGestures(){
        render("dark")
        val q=bounds(key("q"))
        val density=ime.resources.displayMetrics.density
        assertTrue(q.width()/density>38 && q.height()/density>61)
        assertEquals(q.right,bounds(key("w")).left)
        assertEquals(q.bottom,bounds(key("a")).top)
        assertFalse(texts().any{it.text in listOf("我","你","好的")})
        cancel("q","cancel")
        cancel("p")
        val x=q.right-1
        event(MotionEvent.ACTION_DOWN,x,q.centerY())
        event(MotionEvent.ACTION_MOVE,x,q.top)
        assertEquals("1",ime.result)
        event(MotionEvent.ACTION_MOVE,x,q.top-1)
        event(MotionEvent.ACTION_MOVE,x,q.centerY())
        event(MotionEvent.ACTION_UP,x,q.centerY())
        assertEquals("1",ime.result)
        ime.frame=Frame(raw="ni",display="ni",choices=listOf("你","泥"))
        ime.panel.strip();render()
        assertEquals(q,bounds(key("q")))
        assertNotNull(key("你"))
        ime.frame=Frame();ime.panel.strip();render()
        assertEquals(q,bounds(key("q")))
        ime.toggleLang();render()
        assertFalse(texts().any{it.text in listOf("I","the","and")})
    }
    @Test @Config(qualifiers="w320dp-h600dp-xhdpi")
    fun smallAndLargeFont(){
        org.robolectric.RuntimeEnvironment.setFontScale(1.8f)
        ime.panel.drawBoard();render()
        cancel("p","small-cancel")
    }
    @Test @Config(qualifiers="w800dp-h360dp-land-xhdpi")
    fun landscape(){cancel("q","land-cancel")}
    @Test fun instantSwipeAndShortRelease(){
        val q=bounds(key("q"))
        val x=q.centerX()
        val y=q.centerY()
        fun swipe(n:Int,action:Int=MotionEvent.ACTION_MOVE)=event(action,x,y-(n*ime.resources.displayMetrics.density).toInt())
        event(MotionEvent.ACTION_DOWN,x,y)
        swipe(10)
        assertEquals("",ime.result)
        swipe(18)
        assertEquals("1",ime.result)
        render("swipe")
        swipe(40);swipe(0);swipe(0,MotionEvent.ACTION_UP)
        assertEquals("1",ime.result)
        event(MotionEvent.ACTION_DOWN,x,y)
        swipe(12,MotionEvent.ACTION_UP)
        assertEquals("11",ime.result)
        event(MotionEvent.ACTION_DOWN,x,y)
        swipe(11);swipe(11,MotionEvent.ACTION_CANCEL)
        assertEquals("11",ime.result)
        event(MotionEvent.ACTION_DOWN,x,y)
        swipe(50,MotionEvent.ACTION_UP)
        assertEquals("111",ime.result)
    }
    @Test fun liveClipboard(){
        val clip=bounds(key("❐"))
        val enter=bounds(key("↵"))
        assertEquals(enter.left,clip.right)
        assertEquals(enter.bottom,clip.bottom)
        tap("❐")
        val manager=ime.getSystemService(android.content.ClipboardManager::class.java)
        listOf("周六早上八点出发，记得带水。","我很快就到，请稍等一会儿。","集合地点在公园东门。").forEach{
            manager.setPrimaryClip(android.content.ClipData.newPlainText("text",it))
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
        }
        assertEquals(3,ime.book.recent.size)
        assertTrue(ime.result.isEmpty())
        render("auto-clips")
        tap("‹")
        tap("‹Ⅰ›");render("dark-edit")
    }
    @Test fun panels(){
        tap("☺");render("emoji")
        assertTrue(key("🫠").paint.hasGlyph("🫠"))
        assertEquals(216,Tiles.emoji.values.flatten().distinct().size)
        assertEquals(156,Tiles.symbols.values.sumOf{it.size})
        tap("最近");assertTrue(texts().any{it.text=="还没有最近使用的表情"})
        for((group,data) in Tiles.emoji){
            tap(group);render()
            assertTrue(data.all{s->texts().any{it.text==s}})
        }
        tap("手势");tap("🙏🏽");tap("爱心");tap("👨‍👩‍👧‍👦");tap("手势");tap("🙏🏽")
        assertEquals("🙏🏽👨‍👩‍👧‍👦🙏🏽",ime.result)
        tap("最近");assertEquals(listOf("🙏🏽","👨‍👩‍👧‍👦"),ime.recentEmoji)
        tap("符");render("symbols")
        for((group,data) in Tiles.symbols){
            tap(group);render()
            assertTrue(data.all{s->texts().any{it.text==s}})
        }
        tap("⇧");tap("单位");tap("㎏");tap("数学");tap("∫");tap("空格")
        assertTrue(ime.result.endsWith("⇧㎏∫ "))
        tap("☺");tap("🙏🏽");tap("ABC")
        assertEquals("keys",ime.mode)
        tap("☺");tap("笑脸")
        Tiles.emoji.getValue("笑脸").forEach{tap(it)}
        assertEquals(Tiles.emoji.getValue("笑脸").takeLast(35).reversed(),ime.recentEmoji)
        tap("ABC")
        ime.onStartInputView(EditorInfo().apply{inputType=0x81},false)
        tap("符");assertFalse(texts().any{it.text=="☺" || it.text=="最近"})
    }
    @Test fun heldSpaceAndRelease(){
        val host=Robolectric.buildActivity(android.app.Activity::class.java).setup()
        host.get().setContentView(root)
        val clock=org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper())
        fun waitMs(ms:Long)=clock.idleFor(java.time.Duration.ofMillis(ms))
        fun holdSpace(action:Int,ms:Long){
            waitMs(1)
            val v=texts().first{it.contentDescription=="空格，长按连续输入"}
            assertTrue(v.isAttachedToWindow)
            fun send(code:Int){
                val e=MotionEvent.obtain(0,0,code,v.width/2f,v.height/2f,0)
                try{assertTrue(v.dispatchTouchEvent(e))}finally{e.recycle()}
            }
            val count=ime.result.length
            send(MotionEvent.ACTION_DOWN)
            waitMs(ms)
            if(ms<395)assertEquals(count,ime.result.length)
            else assertTrue(ime.result.length>=count+3)
            val beforeUp=ime.result.length
            send(action)
            waitMs(650)
            assertEquals(beforeUp+if(ms<395 && action==MotionEvent.ACTION_UP)1 else 0,ime.result.length)
            assertTrue(ime.result.all{it==' '})
        }
        try{
            holdSpace(MotionEvent.ACTION_UP,100)
            holdSpace(MotionEvent.ACTION_UP,660)
            ime.toggleLang()
            holdSpace(MotionEvent.ACTION_CANCEL,630)
            tap("123");holdSpace(MotionEvent.ACTION_UP,600)
            tap("符");holdSpace(MotionEvent.ACTION_UP,600)
            tap("☺");holdSpace(MotionEvent.ACTION_UP,600)
            tap("颜文字");holdSpace(MotionEvent.ACTION_UP,600)
        }finally{host.pause().stop().destroy()}
    }
    @Test fun kaomoji(){
        tap("☺");tap("颜文字");render("kaomoji")
        assertEquals(75,Tiles.kaomoji.values.flatten().distinct().size)
        for((name,entries) in Tiles.kaomoji){
            tap(name);render()
            for(s in entries){
                val cell=key(s)
                assertEquals(s,0,cell.layout.getEllipsisCount(0))
            }
        }
        tap("(－_－) zzZ");tap("开心");tap("(≧▽≦)")
        assertEquals("(－_－) zzZ(≧▽≦)",ime.result)
        tap("符");tap("颜文字");render()
        assertEquals(listOf("(≧▽≦)","(－_－) zzZ"),ime.recentFaces)
        tap("(≧▽≦)")
        assertTrue(ime.recentEmoji.isEmpty())
        tap("ABC")
        ime.onStartInputView(EditorInfo().apply{inputType=0x81},false)
        tap("符");assertFalse(texts().any{it.text=="颜文字"})
    }
}
