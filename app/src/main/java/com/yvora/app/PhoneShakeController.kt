package com.yvora.app

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.WindowManager
import androidx.core.content.ContextCompat

/** Explicit in-memory session. No camera, network, storage of sensor samples, or new permission.
 * All callbacks and Android input dispatch run on the main thread. */
internal class PhoneShakeController(
    private val context:Context,
    private val canDispatch:()->Boolean,
    private val dispatch:(ShakeDirection,Boolean)->Boolean
):SensorEventListener{
    private val sensors=context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val power=context.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val lock=context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
    private val wm=context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val sensor=sensors.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION)
        ?:sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gravity=GravityRemoval()
    private var detector=ShakeEngine(ShakeSensitivity.NORMAL)
    private var reverse=false
    private var listening=false
    private var receiverRegistered=false
    private var lastRotation=-1
    private var allowedLast=false
    var enabled=false
        private set
    val available get()=sensor!=null
    var status="Off"
        private set
    private val receiver=object:BroadcastReceiver(){
        override fun onReceive(c:Context?,i:Intent?){refresh()}
    }
    fun start(sensitivity:ShakeSensitivity,reverseDirection:Boolean):Boolean{
        stop()
        if(sensor==null)return false
        detector=ShakeEngine(sensitivity);reverse=reverseDirection
        enabled=true
        try{
            ContextCompat.registerReceiver(context,receiver,IntentFilter().apply{
                addAction(Intent.ACTION_SCREEN_OFF);addAction(Intent.ACTION_SCREEN_ON);addAction(Intent.ACTION_USER_PRESENT)
            },ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered=true
            refresh()
            return enabled
        }catch(_:RuntimeException){stop();return false}
    }
    fun configure(sensitivity:ShakeSensitivity,reverseDirection:Boolean){
        detector=ShakeEngine(sensitivity);reverse=reverseDirection;gravity.reset();allowedLast=false
    }
    fun stop(){
        enabled=false;stopListening()
        if(receiverRegistered){try{context.unregisterReceiver(receiver)}catch(_:RuntimeException){};receiverRegistered=false}
        status="Off"
    }
    private fun stopListening(){
        if(listening)sensors.unregisterListener(this)
        listening=false;detector.reset();gravity.reset();allowedLast=false;lastRotation=-1
    }
    private fun unlocked()=power.isInteractive && !lock.isKeyguardLocked && !lock.isDeviceLocked
    private fun refresh(){
        if(!enabled || !unlocked()){
            stopListening()
            if(enabled)status="Paused: screen locked"
            return
        }
        if(!listening){
            val s=sensor ?: return
            listening=sensors.registerListener(this,s,20_000,Handler(Looper.getMainLooper()))
            if(!listening){stop();return}
            status="Ready: hold still, then shake"
        }
    }
    @Suppress("DEPRECATION")
    override fun onSensorChanged(event:SensorEvent){
        if(!enabled || !listening || event.values.size<3)return
        if(!unlocked()){refresh();return}
        if(!canDispatch()){
            if(allowedLast){detector.reset();gravity.reset();allowedLast=false}
            return
        }
        if(!allowedLast){detector.reset();gravity.reset();allowedLast=true}
        val rotation=wm.defaultDisplay.rotation
        if(rotation!=lastRotation){detector.reset();gravity.reset();lastRotation=rotation}
        val now=event.timestamp/1_000_000L
        val values=event.values
        val raw=if(event.sensor.type==Sensor.TYPE_ACCELEROMETER)
            gravity.update(values[0],values[1],values[2],now) ?: return
        else ScreenAcceleration(values[0],values[1],values[2])
        val direction=detector.update(ScreenAcceleration.rotate(raw.x,raw.y,raw.z,rotation),now) ?: return
        if(direction==ShakeDirection.DOWN){status="Down: no action";return}
        val ok=dispatch(direction,reverse)
        status=if(ok)"${direction.name}: command requested" else "Command rejected"
    }
    override fun onAccuracyChanged(sensor:Sensor?,accuracy:Int){}
}
