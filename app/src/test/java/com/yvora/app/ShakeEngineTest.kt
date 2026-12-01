package com.yvora.app
import org.junit.Assert.*
import org.junit.Test
class ShakeEngineTest{
    private fun v(x:Float=0f,y:Float=0f,z:Float=0f)=ScreenAcceleration(x,y,z)
    private fun arm(e:ShakeEngine,start:Long=0){for(i in 0..15)assertNull(e.update(v(),start+i*20))}
    @Test fun rightAndRecoil(){
        val e=ShakeEngine(ShakeSensitivity.NORMAL);arm(e)
        assertNull(e.update(v(7f),320));assertEquals(ShakeDirection.RIGHT,e.update(v(6f),340))
        for(i in 0..10)assertNull(e.update(v(-8f),360+i*20L))
    }
    @Test fun leftUpAndDiagonal(){
        val e=ShakeEngine(ShakeSensitivity.NORMAL);arm(e)
        assertNull(e.update(v(-7f),320));assertEquals(ShakeDirection.LEFT,e.update(v(-7f),340))
        e.reset();arm(e);assertNull(e.update(v(y=7f),320));assertEquals(ShakeDirection.UP,e.update(v(y=7f),340))
        e.reset();arm(e);assertNull(e.update(v(7f,7f),320));assertNull(e.update(v(7f,7f),340))
    }
    @Test fun noQuietOrStaleNoAction(){
        val e=ShakeEngine(ShakeSensitivity.NORMAL)
        for(i in 0..30)assertNull(e.update(v(7f),i*20L))
        e.reset();arm(e);assertNull(e.update(v(7f),320));assertNull(e.update(v(7f),700))
    }
    @Test fun screenAxesAndPageDirection(){
        assertEquals(v(2f,-1f,3f),ScreenAcceleration.rotate(1f,2f,3f,1))
        assertEquals("left",ShakeDirection.RIGHT.swipe(false))
        assertEquals("right",ShakeDirection.RIGHT.swipe(true))
        assertNull(ShakeDirection.UP.swipe(false))
    }
    @Test fun stationaryAccelerometerGravityRemoved(){
        val g=GravityRemoval()
        for(i in 0..30){val a=g.update(0f,9.8f,0f,i*20L);if(i>=25)assertEquals(0f,a!!.y,.001f)}
    }
}
