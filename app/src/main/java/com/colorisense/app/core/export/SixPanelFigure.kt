package com.colorisense.app.core.export

import android.graphics.*
import com.colorisense.app.core.algorithm.RegressionEngine
import com.colorisense.app.core.model.*
import com.colorisense.app.presentation.dashboard.CalibrationUiState
import java.util.Locale

object SixPanelFigure {
    fun render(state: CalibrationUiState): Bitmap {
        val output=Bitmap.createBitmap(2400,1900,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(output);canvas.drawColor(Color.WHITE)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG)
        fun label(s:String,x:Float,y:Float,size:Float=25f,color:Int=Color.DKGRAY){paint.color=color;paint.textSize=size;canvas.drawText(s,x,y,paint)}
        label("ColoriSense · ${state.metadata.analyte.ifBlank{"Calibration"}}".take(90),80f,65f,40f)
        label("${state.savedTitle ?: "Unsaved session"} · OLS · concentration (µM) · zero omitted".take(120),80f,108f)
        if(state.metadata.operator.isNotBlank() || state.metadata.batch.isNotBlank())label(listOf(state.metadata.operator,state.metadata.batch).filter{it.isNotBlank()}.joinToString(" · ").take(120),80f,145f)
        val samples=state.roisWithStats.filter{!it.first.isBlank && it.first.concentration>0}.sortedBy{it.first.concentration}
        val reference=RegressionEngine.blankReference(state.roisWithStats)
        val shown=samples.take(20);val cell=2240f/shown.size.coerceAtLeast(1)
        shown.forEachIndexed{i,(r,s)->
            val left=80+i*cell
            paint.color=if(s.isUsable)Color.rgb(s.meanR.toInt().coerceIn(0,255),s.meanG.toInt().coerceIn(0,255),s.meanB.toInt().coerceIn(0,255)) else Color.LTGRAY
            canvas.drawRect(left,180f,left+cell-8,216f,paint)
            state.sourceBitmap?.let { source ->
                val radius=(maxOf(r.width,r.height)*2.75f).coerceAtLeast(20f)
                val rect=Rect((r.center.x-radius).toInt().coerceIn(0,source.width-1),(r.center.y-radius).toInt().coerceIn(0,source.height-1),(r.center.x+radius).toInt().coerceIn(1,source.width),(r.center.y+radius).toInt().coerceIn(1,source.height))
                if(rect.width()>0 && rect.height()>0){
                    val factor=minOf((cell-8)/rect.width(),150f/rect.height());val w=rect.width()*factor;val h=rect.height()*factor
                    canvas.drawBitmap(source,rect,RectF(left+(cell-w)/2,235f,left+(cell+w)/2,235f+h),null)
                }
            }
            label("%.4g".format(Locale.US,r.concentration),left+5,425f,22f)
        }
        if(samples.size>20)label("First 20 image crops shown; plots include all nonblank samples.",80f,455f,22f)
        val features=listOf(ColorFeature.RAW_R,ColorFeature.RAW_G,ColorFeature.RAW_B,ColorFeature.RATIO_RG,ColorFeature.RATIO_RB,ColorFeature.RATIO_GB)
        val colors=listOf(Color.rgb(180,40,40),Color.rgb(35,120,55),Color.rgb(35,50,145),Color.rgb(210,90,10),Color.rgb(120,45,150),Color.rgb(0,125,135))
        features.forEachIndexed{i,feature->
            val x0=80f+(i%3)*780f;val y0=510f+(i/3)*660f;val color=colors[i]
            val reg=state.allRegressions.firstOrNull{it.feature==feature}
            label(feature.displayName,x0,y0,27f,color)
            label(reg?.let{"R² = %.4f · n = %d · [%.4g–%.4g] µM".format(Locale.US,it.rSquared,it.points.size,it.points.minOfOrNull{p->p.first} ?: Double.NaN,it.points.maxOfOrNull{p->p.first} ?: Double.NaN).replace("NaN","—")} ?: "Unavailable in saved method",x0,y0+38,25f,color)
            label(reg?.formulaString ?: "",x0,y0+72,21f,color)
            val pts=samples.map{it.first.concentration to it.second.getFeatureValue(feature,reference)}.filter{it.second.isFinite()}
            if(pts.isEmpty())return@forEachIndexed
            val xmin=0.0;val xmax=(pts.maxOf{it.first}*1.04).coerceAtLeast(1.0)
            var ymin=pts.minOf{it.second};var ymax=pts.maxOf{it.second};val pad=((ymax-ymin)*.1).coerceAtLeast(.00001);ymin-=pad;ymax+=pad
            val l=x0+65;val t=y0+108;val w=620f;val h=420f
            fun xx(x:Double)=(l+w*((x-xmin)/(xmax-xmin))).toFloat()
            fun yy(y:Double)=(t+h-h*((y-ymin)/(ymax-ymin))).toFloat()
            for(k in 0..4){val x=xmax*k/4;val y=ymin+(ymax-ymin)*k/4;paint.color=Color.rgb(230,230,230);paint.strokeWidth=1f;canvas.drawLine(xx(x),t,xx(x),t+h,paint);canvas.drawLine(l,yy(y),l+w,yy(y),paint);label(if(x>=1000) "%.0f".format(Locale.US,x) else "%.3g".format(Locale.US,x),xx(x)-15,t+h+30,20f);label("%.3g".format(Locale.US,y),x0,yy(y)+6,20f)}
            paint.color=Color.DKGRAY;paint.style=Paint.Style.STROKE;paint.strokeWidth=2f;canvas.drawRect(l,t,l+w,t+h,paint);paint.style=Paint.Style.FILL
            canvas.save();canvas.clipRect(l,t,l+w,t+h)
            if(reg?.isValid==true && reg.points.isNotEmpty()){
                val lo=reg.points.minOf{it.first};val hi=reg.points.maxOf{it.first};paint.color=Color.argb(20,Color.red(color),Color.green(color),Color.blue(color));canvas.drawRect(xx(lo),t,xx(hi),t+h,paint)
                paint.color=color;paint.strokeWidth=3f;canvas.drawLine(xx(lo),yy(reg.slope*lo+reg.intercept),xx(hi),yy(reg.slope*hi+reg.intercept),paint)
            }
            pts.forEach{(x,y)->val inside=reg?.points?.any{it.first==x && kotlin.math.abs(it.second-y)<1e-9}==true;paint.color=if(inside)color else Color.LTGRAY;canvas.drawCircle(xx(x),yy(y),if(inside)7f else 6f,paint)}
            canvas.restore();label("Concentration (µM)",l+180,t+h+68,24f)
        }
        label("Grey circles: outside fit · Stored image-derived responses · Review experimental validity separately",80f,1870f,23f)
        return output
    }
}
