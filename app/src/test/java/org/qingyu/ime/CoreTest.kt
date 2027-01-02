package org.qingyu.ime
import org.junit.Assert.*
import org.junit.Test

class CoreTest{
    @Test fun slideLetters(){
        val three=LetterSlide(3,2f)
        three.move(10f,0f);assertEquals(-1,three.index)
        three.move(-40f,0f);assertEquals(0,three.index)
        three.move(50f,0f);assertEquals(2,three.index)
        three.move(0f,48f);assertEquals(1,three.index)
        three.move(0f,-70f);assertTrue(three.cancelled)
        three.move(50f,0f);assertEquals(-1,three.index)
        val four=LetterSlide(4,1f)
        listOf(-38f,-16f,12f,36f).forEachIndexed{i,x->
            four.move(x,0f);assertEquals(i,four.index)
        }
        val number=LetterSlide(3,1f)
        number.move(-4f,14f);number.move(-25f,18f)
        assertTrue(number.vertical)
        assertEquals(-1,number.index)
    }
    @Test fun nineKeySpelling(){
        assertEquals("22233344455566677778889999",NineKey.encode(('a'..'z').joinToString("")))
        val frame=NineKey.annotate(Frame(raw="64426",display="64 426"),listOf("ni hao","mi gao","ni gan"))
        assertEquals("ni hao",frame.spelling)
        assertEquals(listOf("ni","m","n","o","mi"),frame.readings)
        for(i in 0..5)assertEquals(i,frame.rawOffset(frame.visualOffset(i)))
        assertEquals("ni h",NineKey.annotate(Frame(raw="644",display="64 4"),listOf("ni hui")).spelling)
        val partial=NineKey.annotate(Frame(raw="64426",display="你426"),listOf("hao"))
        assertTrue(partial.readings.isEmpty())
        assertEquals(2,partial.rawOffset(1))
        assertEquals("64",NineKey.annotate(Frame(raw="64"),listOf("wo")).spelling)
    }
    @Test fun consecutiveRefinements(){
        fun annotated(raw:String)=NineKey.annotate(Frame(raw=raw),listOf("ni hao","ni gao","mi gan"))
        var current=annotated("64426")
        for((input,expected) in listOf("n" to "n4426","i" to "ni426","h" to "nih26","a" to "niha6","o" to "nihao")){
            val (raw,picks)=NineKey.choose(current,input)!!
            assertEquals(expected,raw)
            current=NineKey.carry(current,annotated(raw),picks)
        }
        assertTrue(current.readings.isEmpty())
        assertEquals(5,current.picks.size)
        val (raw,kept)=NineKey.unlock(current,current.picks[1])!!
        assertEquals("n4hao",raw)
        assertEquals(listOf("n","h","a","o"),kept.map{it.reading})
        assertEquals("nihao",NineKey.choose(annotated(raw),"i")!!.first)
        assertTrue(NineKey.carry(current,Frame(),null).picks.isEmpty())
        assertTrue(NineKey.carry(current,Frame(raw="nihao",display="你hao"),null).picks.isEmpty())
    }
    @Test fun nineSyllablesAndBoundaries(){
        val f=NineKey.annotate(Frame(raw="ni'426"),listOf("ni hao","mi gan","ni gao","ni ha"))
        assertEquals("hao",f.readings.first())
        assertFalse("gan" in f.readings)
        assertEquals("ni'hao",NineKey.choose(f,"hao")!!.first)
        assertNull(NineKey.choose(f,"ni"))
        val g=NineKey.annotate(Frame(raw="zhong486"),listOf("zhong guo","zhong huo"))
        assertEquals("zhongguo",NineKey.choose(g,"guo")!!.first)
        for(digit in '2'..'9'){
            val typed=NineKey.annotate(Frame(raw="ni"+digit),emptyList())
            assertEquals(NineKey.keys[digit-'1'].lowercase(),typed.readings.joinToString(""))
        }
    }
    @Test fun compositionOffsets(){
        val auto=Frame(raw="nihao",display="ni hao")
        assertEquals(2,auto.rawOffset(2))
        assertEquals(2,auto.rawOffset(3))
        for(i in 0..5)assertEquals(i,auto.rawOffset(auto.visualOffset(i)))
        val explicit=Frame(raw="ni'hao",display="ni'hao")
        assertEquals(3,explicit.rawOffset(3))
        val partial=Frame(raw="nihao",display="你hao")
        assertEquals(2,partial.rawOffset(1))
        assertEquals(1,partial.visualOffset(2))
    }
    @Test fun caps(){
        val s=Shift()
        s.tap();assertEquals(Caps.ONCE,s.state)
        s.used();assertEquals(Caps.OFF,s.state)
        repeat(3){
            s.tap();s.tap();repeat(5){s.used()};assertEquals(Caps.LOCKED,s.state)
            s.tap();assertEquals(Caps.OFF,s.state)
        }
    }
    @Test fun swipe(){
        val g=Gesture(18f)
        assertEquals(Swipe.LETTER,g.choice(1f,7f))
        assertEquals(Swipe.PREVIEW,g.choice(1f,11f))
        assertEquals(Swipe.CANCEL,g.choice(0f,1f))
        assertEquals(Swipe.CANCEL,g.choice(25f,18f))
        assertEquals(Swipe.COMMIT,g.choice(0f,18f))
        assertEquals(Swipe.COMMIT,g.choice(0f,140f))
    }
    @Test fun clips(){
        val c=ClipBook()
        repeat(35){c.record(it.toString())}
        assertEquals(20,c.recent.size);c.record("30");assertEquals("30",c.recent.first())
        repeat(10){assertTrue(c.pin((it+15).toString()))}
        assertFalse(c.pin("28"));c.record("15");assertFalse("15" in c.recent)
        c.recent.clear();assertEquals(10,c.pins.size);assertTrue(c.phrases.isNotEmpty())
        c.erase();assertTrue(c.phrases.isEmpty())
    }
    @Test fun privateEditors(){
        for(type in listOf(0,0x81,0x91,0xe1,0x12,2,3,4))assertTrue(privateField(type,0))
        assertTrue(privateField(1,0x01000000))
        assertFalse(privateField(0x20001,0x10000000))
    }
}
