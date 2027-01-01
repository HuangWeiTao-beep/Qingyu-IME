package org.qingyu.ime
import org.junit.Assert.*
import org.junit.Test

class CoreTest{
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
        val s=Shift();s.tap(2);s.used();assertEquals(Caps.OFF,s.state)
        s.tap(100);s.tap(450);repeat(5){s.used()};assertEquals(Caps.LOCKED,s.state)
        s.tap(900);assertEquals(Caps.OFF,s.state)
        s.tap(1000);s.tap(1431);assertEquals(Caps.OFF,s.state)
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
