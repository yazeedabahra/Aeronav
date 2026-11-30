package com.yvora.app

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.PixelFormat
import androidx.camera.core.ImageProxy

/** Worker-owned reusable camera-source bitmap. NEVER hand this bitmap to MPImage:
 * the mirrored output remains independently owned by the MediaPipe image.
 * Only use the tightly packed RGBA layout supported by CameraX; other formats use toBitmap. */
internal class CameraFramePrep {
    private var source:Bitmap?=null
    private val matrix=Matrix()
    private var lastRotation=Int.MIN_VALUE
    fun prepare(image:ImageProxy):Bitmap {
        val plane=image.planes.firstOrNull()
        val rotation=image.imageInfo.rotationDegrees
        var pooled=false
        var returnedInput=false
        val input=if(image.format==PixelFormat.RGBA_8888 && plane!=null &&
            plane.pixelStride==4 && plane.rowStride==image.width*4 &&
            plane.buffer.remaining()>=image.width*image.height*4){
            val old=source
            if(old==null || old.width!=image.width || old.height!=image.height){
                old?.recycle();source=Bitmap.createBitmap(image.width,image.height,Bitmap.Config.ARGB_8888)
            }
            val bitmap=source!!
            val bytes=plane.buffer.duplicate()
            bitmap.copyPixelsFromBuffer(bytes)
            pooled=true;bitmap
        }else image.toBitmap()
        if(rotation!=lastRotation){
            matrix.reset();matrix.postRotate(rotation.toFloat());matrix.postScale(-1f,1f);lastRotation=rotation
        }
        try{
            val output=Bitmap.createBitmap(input,0,0,input.width,input.height,matrix,true)
            // Mirroring should always allocate a distinct output; defend ownership if not.
            returnedInput=output===input && !pooled
            return if(output===input && pooled)input.copy(Bitmap.Config.ARGB_8888,false) ?: error("Bitmap copy failed") else output
        }finally{
            // Non-pooled input is safe to release because the mirror matrix is non-identity.
            if(pooled)input.eraseColor(0) else if(!returnedInput)input.recycle()
        }
    }
    fun clear(){source?.recycle();source=null}
}
