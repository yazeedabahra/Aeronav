package com.yvora.app

import kotlin.math.abs
import kotlin.math.sqrt

internal enum class ShakeDirection { RIGHT, LEFT, UP, DOWN }
internal enum class ShakeSensitivity(val threshold:Float){
    LOW(6.8f), NORMAL(4.8f), HIGH(3.5f);
    fun title()=when(this){LOW->localized("Low (firm shake)","منخفضة (هزّة واضحة)");NORMAL->localized("Normal","متوسطة");HIGH->localized("High (gentle shake)","مرتفعة (هزّة خفيفة)")}
}
internal data class ScreenAcceleration(val x:Float,val y:Float,val z:Float){
    companion object{
        // Android device x points right and y up in natural orientation.
        fun rotate(x:Float,y:Float,z:Float,rotation:Int)=when(rotation){
            1->ScreenAcceleration(y,-x,z)
            2->ScreenAcceleration(-x,-y,z)
            3->ScreenAcceleration(-y,x,z)
            else->ScreenAcceleration(x,y,z)
        }
    }
}
internal fun ShakeDirection.swipe(reverse:Boolean)=when(this){
    ShakeDirection.RIGHT->if(reverse)"right" else "left"
    ShakeDirection.LEFT->if(reverse)"left" else "right"
    else->null
}
/** First intentional acceleration impulse chooses direction, never the recoil.
 * Require a quiet baseline, a dominant screen axis and two agreeing samples.
 * After a decision, cooldown plus a new quiet baseline are mandatory. */
internal class ShakeEngine(private val sensitivity:ShakeSensitivity){
    private var last=-1L
    private var quietSince=-1L
    private var armed=false
    private var candidate:ShakeDirection?=null
    private var candidateAt=-1L
    private var count=0
    private var blockedUntil=0L
    fun reset(){last=-1;quietSince=-1;armed=false;candidate=null;candidateAt=-1;count=0;blockedUntil=0}
    private fun disarm(now:Long,cooldown:Long=0){
        armed=false;candidate=null;count=0;candidateAt=-1;quietSince=-1;blockedUntil=maxOf(blockedUntil,now+cooldown)
    }
    fun update(v:ScreenAcceleration,now:Long):ShakeDirection?{
        if(!v.x.isFinite()||!v.y.isFinite()||!v.z.isFinite()||now<0){reset();return null}
        if(last>=0&&(now<=last||now-last>180L)){reset()}
        last=now
        val ax=abs(v.x);val ay=abs(v.y);val az=abs(v.z)
        val magnitude=sqrt(ax*ax+ay*ay+az*az)
        if(now<blockedUntil)return null
        if(!armed){
            if(magnitude<=1.8f){
                if(quietSince<0)quietSince=now
                if(now-quietSince>=280L)armed=true
            }else quietSince=-1
            return null
        }
        val threshold=sensitivity.threshold
        val direction=when{
            ax>=threshold && ax>=1.45f*maxOf(ay,az)->if(v.x>0)ShakeDirection.RIGHT else ShakeDirection.LEFT
            ay>=threshold && ay>=1.45f*maxOf(ax,az)->if(v.y>0)ShakeDirection.UP else ShakeDirection.DOWN
            else->null
        }
        if(direction==null){
            if(candidate!=null || magnitude>=threshold)disarm(now,180L)
            return null
        }
        if(candidate==null){candidate=direction;candidateAt=now;count=1;return null}
        if(direction!=candidate||now-candidateAt>120L){disarm(now,200L);return null}
        count++
        if(count>=2 && now-candidateAt>=12L){
            disarm(now,750L)
            return direction
        }
        return null
    }
}
/** Fallback gravity estimate for devices without a linear acceleration sensor.
 * Warm up after registration; never use the first sample as a gesture. */
internal class GravityRemoval {
    private var last=-1L
    private var started=-1L
    private var gx=0f;private var gy=0f;private var gz=0f
    fun reset(){last=-1;started=-1}
    fun update(x:Float,y:Float,z:Float,now:Long):ScreenAcceleration?{
        if(!x.isFinite()||!y.isFinite()||!z.isFinite()){reset();return null}
        if(last<0||now<=last||now-last>180L){gx=x;gy=y;gz=z;last=now;started=now;return null}
        val dt=(now-last).toFloat();last=now
        val a=dt/(350f+dt)
        gx+=a*(x-gx);gy+=a*(y-gy);gz+=a*(z-gz)
        return if(now-started<500L)null else ScreenAcceleration(x-gx,y-gy,z-gz)
    }
}
