
package com.codewall

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.PickVisualMediaRequest
import android.graphics.Color as AndroidColor
import android.app.WallpaperManager
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val StudioBg = Color(0xFF070A12)
private val StudioPanel = Color(0xD91A2233)
private val StudioLine = Color(0x42FFFFFF)
private val StudioText = Color(0xFFF2F5FF)
private val StudioMuted = Color(0xFF9AA7BE)
private val StudioAccent = Color(0xFF8D82FF)
private data class StudioNav(val title:String,val icon:String,val badge:String="")

@Composable
fun PoiPaperStudio(prefs:Prefs,onApplyWallpaper:()->Unit,onStopWallpaper:()->Unit,onOpenEditor:()->Unit,onOpenBrush:()->Unit,onOpenLayout:()->Unit) {
    val nav=remember { listOf(StudioNav("Главная","⌂"),StudioNav("Персонажи","✧"),StudioNav("Фигуры","◇"),StudioNav("Фото и стиль","▧"),StudioNav("Ещё","•••")) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    // Keep navigation targets within the known route table after process/state restoration.
    val safePage = page.coerceIn(0, 12)
    var expanded by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var pro by rememberSaveable { mutableStateOf(prefs.sp.getBoolean("studio_pro",false)) }
    val initialHsv=remember { FloatArray(3).also { AndroidColor.colorToHSV(prefs.colorInt,it) } }
    var hue by rememberSaveable { mutableFloatStateOf(initialHsv[0]) }
    var sat by rememberSaveable { mutableFloatStateOf(initialHsv[1]) }
    var light by rememberSaveable { mutableFloatStateOf(initialHsv[2].coerceIn(.15f,1f)) }
    var previousColor by rememberSaveable { mutableIntStateOf(prefs.colorInt) }
    var channel by rememberSaveable { mutableIntStateOf(0) }
    var preset by rememberSaveable { mutableIntStateOf(0) }
    val context=LocalContext.current
    val lifecycleOwner=LocalLifecycleOwner.current
    var running by rememberSaveable { mutableStateOf(runCatching { WallpaperManager.getInstance(context).wallpaperInfo?.packageName == context.packageName }.getOrDefault(false)) }
    var applying by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(lifecycleOwner,context) {
        val observer=LifecycleEventObserver { _,event -> if(event==Lifecycle.Event.ON_RESUME) { running=runCatching { WallpaperManager.getInstance(context).wallpaperInfo?.packageName==context.packageName }.getOrDefault(false); applying=false } }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    var dock by rememberSaveable { mutableStateOf(prefs.sp.getString("studio_dock","Слева") ?: "Слева") }
    var blur by rememberSaveable { mutableFloatStateOf(prefs.sp.getFloat("studio_blur",18f)) }
    var alpha by rememberSaveable { mutableFloatStateOf(prefs.sp.getFloat("studio_alpha",.78f)) }
    var radius by rememberSaveable { mutableFloatStateOf(prefs.sp.getFloat("studio_radius",24f)) }
    var iconSize by rememberSaveable { mutableFloatStateOf(prefs.sp.getFloat("studio_icon",22f)) }
    var autoHide by rememberSaveable { mutableFloatStateOf(prefs.sp.getFloat("studio_hide",0f)) }
    val haptic=LocalHapticFeedback.current
    val color=remember(hue,sat,light) { Color(AndroidColor.HSVToColor(floatArrayOf(hue,sat,light))) }
    LaunchedEffect(color) { prefs.colorInt = color.toArgb() }
    val dockWidth by animateDpAsState(if(expanded) 250.dp else 66.dp,spring(dampingRatio=.72f,stiffness=380f),label="dock-width")
    LaunchedEffect(expanded,autoHide) { if(expanded && autoHide>0f) { kotlinx.coroutines.delay((autoHide*1000f).toLong()); expanded=false } }
    MaterialTheme(colorScheme=darkColorScheme(primary=StudioAccent,secondary=Color(0xFF53D8C8),background=StudioBg,surface=StudioPanel,onSurface=StudioText)) {
    BoxWithConstraints(Modifier.fillMaxSize().background(StudioBg)) {
        val compact=maxWidth<600.dp
        val effectiveDock=if(compact && dock!="Снизу") "Снизу" else dock
        AmbientStudioBackground()
        Column(Modifier.fillMaxSize().padding(start=if(effectiveDock=="Слева")if(expanded)266.dp else 82.dp else 16.dp,end=if(effectiveDock=="Справа")if(expanded)266.dp else 82.dp else 16.dp,top=18.dp,bottom=if(effectiveDock=="Снизу")100.dp else 16.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                ElectricPoiLogo(Modifier.size(if(compact)126.dp else 190.dp,48.dp),color)
                Spacer(Modifier.weight(1f))
                Text(if(running)"● LIVE" else "STUDIO",color=StudioMuted,fontSize=10.sp,modifier=Modifier.clip(CircleShape).background(Color.White.copy(.07f)).padding(10.dp))
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(when(safePage){0->"Главная";1->"Персонажи";2->"Фигуры";3->"Фото и стиль";4,11,12->"Ещё";5->"Парные обои";6->"3D-предпросмотр";7->"Настройки";8->"Виджеты";9->"Профиль";10->"ASCII & Topology";else->"PoiCopy"},color=StudioText,fontSize=24.sp,fontWeight=FontWeight.Bold)
                    Text("PoiCopy · Ultimate Studio",color=StudioMuted,fontSize=12.sp)
                }
                Button(onClick={haptic.performHapticFeedback(HapticFeedbackType.LongPress);if(running){applying=false;onStopWallpaper()}else{applying=true;onApplyWallpaper()}},enabled=!applying,shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=color.copy(.24f))) {
                    if(applying) CircularProgressIndicator(Modifier.size(16.dp),color=StudioText,strokeWidth=2.dp)
                    else Text(if(running)"Остановить" else "Запустить обои",color=StudioText,fontSize=11.sp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState())) {
                    key(safePage) {
                    when(safePage) {
                        0 -> StudioScene(prefs,color,Color(previousColor),hue,sat,light,channel,{previousColor=prefs.colorInt;hue=it;preset=-1;haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)},{previousColor=prefs.colorInt;sat=it;preset=-1},{previousColor=prefs.colorInt;light=it;preset=-1},{channel=it},pro,{pro=it;prefs.sp.edit().putBoolean("studio_pro",it).apply()},{val restore=previousColor;previousColor=prefs.colorInt;val hsv=FloatArray(3);AndroidColor.colorToHSV(restore,hsv);hue=hsv[0];sat=hsv[1];light=hsv[2]},onApplyWallpaper,onOpenBrush)
                        1 -> StudioCharacterLibrary(prefs)
                        2 -> StudioShapeLibrary(prefs)
                        3 -> StudioTextStudio(prefs,onOpenEditor,onOpenBrush)
                        4 -> StudioShaderLibrary(prefs)
                        5 -> StudioCouple(prefs)
                        6 -> StudioPreview(prefs)
                        7 -> StudioSettings(dock,{dock=it;prefs.sp.edit().putString("studio_dock",it).apply()},blur,{blur=it;prefs.sp.edit().putFloat("studio_blur",it).apply()},alpha,{alpha=it;prefs.sp.edit().putFloat("studio_alpha",it).apply()},radius,{radius=it;prefs.sp.edit().putFloat("studio_radius",it).apply()},iconSize,{iconSize=it;prefs.sp.edit().putFloat("studio_icon",it).apply()},autoHide,{autoHide=it;prefs.sp.edit().putFloat("studio_hide",it).apply()},onOpenLayout)
                        8 -> StudioWidgets(prefs)
                        9 -> StudioProfile(prefs)
                        10 -> StudioTopology(prefs)
                        11 -> StudioMore { destination -> page=destination; query="" }
                        12 -> StudioDiagnostics()
                    }
                    }
                    if(safePage==0 && compact) {
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text("ПРЕСЕТЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
                            listOf("Aurora","Neon Pulse","Deep Space","Liquid Glass","Mono Bloom").forEachIndexed { i,name -> StudioPreset(name,preset==i,color){previousColor=prefs.colorInt;preset=i;hue=listOf(145f,280f,215f,185f,0f)[i];sat=if(i==4)0f else .8f;light=1f} }
                        }
                    }
                }
                if(safePage==0 && !compact) Column(Modifier.width(140.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("ПРЕСЕТЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
                    listOf("Aurora","Neon Pulse","Deep Space","Liquid Glass","Mono Bloom").forEachIndexed { i,name -> StudioPreset(name,preset==i,color){previousColor=prefs.colorInt;preset=i;hue=listOf(145f,280f,215f,185f,0f)[i];sat=if(i==4)0f else .8f;light=1f} }
                }
            }
        }
        val alignment=when(effectiveDock){"Справа"->Alignment.CenterEnd;"Снизу"->Alignment.BottomCenter;else->Alignment.CenterStart}
        StudioDock(nav,if(safePage in 5..12)4 else safePage,expanded,if(effectiveDock=="Снизу")(maxWidth-16.dp).coerceAtMost(420.dp) else dockWidth,blur,alpha,radius,iconSize,alignment,{expanded=!expanded;haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)},{page=if(it==4)11 else it;expanded=false;query=""})
    }
    }
}

@Composable private fun rememberStudioMotion(durationMillis: Long): Float {
    val owner = LocalLifecycleOwner.current
    var started by remember(owner) {
        mutableStateOf(owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(owner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> started = true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_DESTROY -> started = false
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    var phase by remember(durationMillis) { mutableFloatStateOf(0f) }
    LaunchedEffect(durationMillis, started) {
        if (started) {
            val frameMillis = 1000L / 30L
            while (true) {
                delay(frameMillis)
                phase += frameMillis.toFloat() / durationMillis.coerceAtLeast(frameMillis)
                if (phase >= 1f) phase -= 1f
            }
        }
    }
    return phase
}

@Composable private fun AmbientStudioBackground() {
    // Static ambient lighting avoids a permanent full-screen animation loop.
    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension * .72f
        val x = size.width * .78f
        val y = size.height * .18f
        drawCircle(Brush.radialGradient(listOf(Color(0x302E73FF), Color.Transparent), Offset(x,y), r), r, Offset(x,y))
        val r2 = size.minDimension * .52f
        val x2 = size.width * .08f
        val y2 = size.height * .84f
        drawCircle(Brush.radialGradient(listOf(Color(0x2220D6A1), Color.Transparent), Offset(x2,y2), r2), r2, Offset(x2,y2))
        drawRect(Brush.verticalGradient(listOf(Color(0x140A1022), Color.Transparent, Color(0x16040A13))))
    }
}
@Composable private fun StudioDock(items:List<StudioNav>,selected:Int,expanded:Boolean,width:androidx.compose.ui.unit.Dp,blur:Float,alpha:Float,radius:Float,iconSize:Float,alignment:Alignment,onToggle:()->Unit,onSelect:(Int)->Unit) {
    val horizontal=alignment==Alignment.BottomCenter
    val shape=RoundedCornerShape(radius.coerceIn(8f,32f).dp)
    val glass=Brush.linearGradient(listOf(
        Color(0xCC202B42).copy(alpha=(alpha+blur/150f).coerceIn(.35f,.96f)),
        StudioPanel.copy(alpha=alpha.coerceIn(.35f,.96f)),
        Color(0xAA111827).copy(alpha=alpha.coerceIn(.35f,.96f))
    ))
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.align(alignment).padding(8.dp)
                .width(if(horizontal)width.coerceAtMost(330.dp) else width)
                .heightIn(max=650.dp)
                .shadow(24.dp,shape)
                .clip(shape)
                .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.34f),Color.White.copy(.04f),StudioAccent.copy(.3f))),shape)
        ) {
            Box(Modifier.matchParentSize().background(glass))
            Column(Modifier.padding(8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                    Box(Modifier.size(42.dp).clip(CircleShape).background(Color.White.copy(.1f)).clickable(onClick=onToggle),contentAlignment=Alignment.Center) {
                        Text(if(expanded)"‹" else "☰",color=StudioText,fontSize=iconSize.sp)
                    }
                    if(expanded){Spacer(Modifier.width(8.dp));Text("POICOPY STUDIO",color=StudioText,fontSize=10.sp,fontWeight=FontWeight.Bold)}
                }
                if(horizontal) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    items.forEachIndexed{i,item->StudioDockItem(item,i==selected,true,iconSize,horizontal=true){onSelect(i)}}
                } else {
                    items.forEachIndexed{i,item->StudioDockItem(item,i==selected,expanded,iconSize){onSelect(i)}}
                }
            }
        }
    }
}
@Composable private fun StudioDockItem(item:StudioNav,active:Boolean,expanded:Boolean,size:Float,horizontal:Boolean=false,onClick:()->Unit) {
    val a by animateFloatAsState(if(active)1f else 0f,spring(dampingRatio=.72f,stiffness=380f),label="dock-active")
    val itemWidth=if(horizontal) Modifier.widthIn(min=52.dp,max=120.dp) else Modifier.fillMaxWidth()
    Row(itemWidth.clip(RoundedCornerShape(16.dp)).background(Color.White.copy(.11f*a)).clickable(onClick=onClick).padding(horizontal=10.dp,vertical=11.dp),verticalAlignment=Alignment.CenterVertically) {
        Text(item.icon,color=if(active)Color.White else StudioMuted,fontSize=size.sp)
        if(expanded){Spacer(Modifier.width(10.dp));Text(item.title,color=if(active)StudioText else StudioMuted,fontSize=11.sp,maxLines=1,overflow=TextOverflow.Ellipsis,modifier=Modifier.weight(1f));if(item.badge.isNotEmpty())Text(item.badge,color=StudioAccent,fontSize=9.sp)}
    }
}
@Composable private fun ElectricPoiLogo(modifier:Modifier,color:Color) {
    Canvas(modifier) { drawIntoCanvas { c ->
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 31.dp.toPx()
            typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.BOLD)
            this.color = AndroidColor.WHITE
            setShadowLayer(12.dp.toPx(), 0f, 0f, color.copy(alpha=.82f).toArgb())
        }
        c.nativeCanvas.drawText("PoiCopy", 2.dp.toPx(), size.height*.72f, p)
        val bolt = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color.copy(alpha=.82f).toArgb()
            strokeWidth = 1.4.dp.toPx()
            style = android.graphics.Paint.Style.STROKE
            setShadowLayer(4.dp.toPx(), 0f, 0f, this.color)
        }
        val path = android.graphics.Path()
        for (i in 0..3) {
            val x = size.width * (.12f + i*.21f)
            path.moveTo(x, 5.dp.toPx()); path.lineTo(x+3.dp.toPx(), 13.dp.toPx())
            path.lineTo(x-2.dp.toPx(), 18.dp.toPx()); path.lineTo(x+4.dp.toPx(), 25.dp.toPx())
        }
        c.nativeCanvas.drawPath(path, bolt)
    } }
}
@Composable private fun StudioCard(content:@Composable ColumnScope.()->Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth()
            .shadow(10.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xE51A2335), Color(0xD9111725), Color(0xE51B2033))))
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.18f), StudioLine, StudioAccent.copy(.16f))), shape)
            .padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp),
        content=content
    )
}


@Composable private fun StudioWidgets(prefs: Prefs) {
    val context = LocalContext.current
    val manager = remember { android.appwidget.AppWidgetManager.getInstance(context) }
    val widgets = listOf(
        Triple("Cyber / Glass Clock", "Часы, дата и день недели", PoiPaperClockWidget::class.java),
        Triple("Music Glass Pill", "Мини-плеер и кнопки управления", PoiPaperMediaWidget::class.java),
        Triple("Battery Aura", "Заряд и состояние устройства", PoiPaperBatteryWidget::class.java),
        Triple("Custom Text", "Своя надпись или статус", PoiPaperTextWidget::class.java),
        Triple("Wallpaper Switcher", "Смена сцены, цвета и эффекта", PoiPaperWallpaperWidget::class.java)
    )
    var selected by rememberSaveable { mutableIntStateOf(0) }
    var customText by rememberSaveable { mutableStateOf("PoiPaper Studio") }
    var backgroundAlpha by rememberSaveable { mutableFloatStateOf(80f) }
    var radius by rememberSaveable { mutableFloatStateOf(20f) }
    var autoSync by rememberSaveable { mutableStateOf(true) }
    var widgetAccent by rememberSaveable { mutableIntStateOf(prefs.colorInt) }
    val widgetPresets = listOf(
        "Cyberpunk Neon" to 0xFF52F5C5.toInt(),
        "Minimal Glass" to 0xFFB8C7D9.toInt(),
        "Manga Ink" to 0xFFF0E8D8.toInt(),
        "Yosuga Sky" to 0xFF77C8FF.toInt(),
        "Solo Leveling" to 0xFF986BFF.toInt(),
        "Matrix ASCII" to 0xFF55FF77.toInt(),
        "AMOLED Stealth" to 0xFFFFFFFF.toInt(),
        "Retro Pixel" to 0xFFFFB454.toInt()
    )
    StudioCard {
        Text("СИСТЕМНЫЕ ВИДЖЕТЫ", color=StudioAccent, fontSize=10.sp, fontWeight=FontWeight.Bold)
        Text("Настоящие виджеты лаунчера Android", color=StudioText, fontSize=20.sp, fontWeight=FontWeight.Bold)
        Text("Добавляй несколько экземпляров. Каждый appWidgetId хранит собственные параметры.", color=StudioMuted, fontSize=12.sp)
    }
    Spacer(Modifier.height(10.dp))
    widgets.forEachIndexed { index, item ->
        StudioCard {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.first, color=StudioText, fontSize=15.sp, fontWeight=FontWeight.Bold)
                    Text(item.second, color=StudioMuted, fontSize=11.sp)
                }
                Text(if(selected==index) "ВЫБРАН" else "WIDGET", color=StudioAccent, fontSize=9.sp)
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius.dp)).background(Color(0xCC101827).copy(alpha=backgroundAlpha/100f)).border(1.dp,Color(widgetAccent).copy(alpha=.72f),RoundedCornerShape(radius.dp)).padding(14.dp)) {
                Column {
                    Text(if(index==0) "21:48" else if(index==1) "Now Playing" else if(index==2) "86%  ·  Battery" else if(index==3) customText else "✦  PoiPaper", color=StudioText, fontSize=19.sp, fontWeight=FontWeight.Bold)
                    Text(if(index==0) "Среда, 2 декабря" else if(index==1) "Music glass interface" else if(index==2) "System Aura" else if(index==3) "Твой текст на рабочем столе" else "Переключить сцену  ·  Цвет  ·  Эффект", color=Color(widgetAccent), fontSize=11.sp)
                }
            }
            Button(onClick={ selected=index }, colors=ButtonDefaults.buttonColors(containerColor=if(selected==index) StudioAccent.copy(.28f) else Color.White.copy(.08f))) {
                Text("Настроить этот виджет", color=StudioText)
            }
            Button(onClick={
                val supported = android.os.Build.VERSION.SDK_INT >= 26 && manager.isRequestPinAppWidgetSupported
                if (!supported) {
                    android.widget.Toast.makeText(context,"Добавь виджет через меню «Виджеты» лаунчера",android.widget.Toast.LENGTH_LONG).show()
                } else {
                    val callbackIntent = android.content.Intent(context, PoiPaperWidgetPinReceiver::class.java).apply {
                        action = "com.codewall.widget.PINNED"
                        putExtra("widget_title", if(index==3) customText else item.first)
                        putExtra("widget_subtitle", item.second)
                        putExtra("widget_background", 0xCC101827.toInt())
                        putExtra("widget_foreground", 0xFFF4F7FF.toInt())
                        putExtra("widget_accent", widgetAccent)
                        putExtra("widget_alpha", backgroundAlpha.toInt())
                        putExtra("widget_radius", radius.toInt())
                        putExtra("widget_auto_sync", autoSync)
                    }
                    val callback = android.app.PendingIntent.getBroadcast(context, item.third.name.hashCode(), callbackIntent, android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_MUTABLE)
                    val accepted = manager.requestPinAppWidget(android.content.ComponentName(context,item.third), null, callback)
                    if (!accepted) android.widget.Toast.makeText(context,"Лаунчер не принял запрос. Добавь PoiPaper через меню виджетов.",android.widget.Toast.LENGTH_LONG).show()
                }
            }, colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.22f))) {
                Text("Добавить на рабочий стол", color=StudioText)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
    StudioCard {
        Text("8 ГОТОВЫХ СТИЛЕЙ", color=StudioText, fontWeight=FontWeight.Bold)
        widgetPresets.forEachIndexed { presetIndex, preset ->
            Button(onClick={
                widgetAccent=preset.second
                backgroundAlpha=if(presetIndex==6) 100f else 82f
                radius=if(presetIndex==5) 4f else if(presetIndex==1) 28f else 20f
            }, colors=ButtonDefaults.buttonColors(containerColor=Color(preset.second).copy(alpha=.22f))) {
                Text(preset.first, color=StudioText, fontSize=11.sp)
            }
        }
    }
    StudioCard {
        Text("ОБЩИЙ СТИЛЬ НОВОГО ВИДЖЕТА", color=StudioText, fontWeight=FontWeight.Bold)
        Text("Прозрачность фона · ${backgroundAlpha.toInt()}%", color=StudioMuted, fontSize=11.sp)
        Slider(value=backgroundAlpha,onValueChange={backgroundAlpha=it},valueRange=0f..100f)
        Text("Скругление · ${radius.toInt()} dp", color=StudioMuted, fontSize=11.sp)
        Slider(value=radius,onValueChange={radius=it},valueRange=0f..36f)
        OutlinedTextField(value=customText,onValueChange={customText=it.take(80)},label={Text("Текст для виджета")},singleLine=true)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Checkbox(checked=autoSync,onCheckedChange={autoSync=it})
            Text("Авто-синхронизация с цветом обоев", color=StudioText, fontSize=12.sp)
        }
    }
}

@Composable private fun StudioProfile(prefs:Prefs) {
    val context=LocalContext.current
    val haptic=LocalHapticFeedback.current
    var used by rememberSaveable { mutableStateOf((prefs.sp.getBoolean("isAltushkaUsed",false) || prefs.sp.getBoolean("isAltushkaButtonUsed",false))) }
    var launching by rememberSaveable { mutableStateOf(false) }
    val glow = .485f + .235f * sin(rememberStudioMotion(2200L) * 2f * PI.toFloat())
    StudioCard {
        Text("Профиль PoiPaper",color=StudioText,fontSize=18.sp,fontWeight=FontWeight.Bold)
        Text("Параметры профиля и одноразовое внешнее действие",color=StudioMuted,fontSize=11.sp)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).clip(CircleShape).background(Brush.linearGradient(listOf(StudioAccent,Color(0xFF35D5C2)))),contentAlignment=Alignment.Center) {
                Text("P",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Black)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("PoiPaper User",color=StudioText,fontSize=14.sp,fontWeight=FontWeight.Bold)
                Text("Ultimate Studio · локальный профиль",color=StudioMuted,fontSize=10.sp)
            }
        }
        HorizontalDivider(color=StudioLine)
        Text("Одноразовое действие",color=StudioText,fontSize=14.sp,fontWeight=FontWeight.Bold)
        Text("Открывает Telegram во внешнем приложении или браузере. Кнопка доступна только до первого нажатия на этом устройстве.",color=StudioMuted,fontSize=11.sp,lineHeight=16.sp)
        AnimatedVisibility(visible=!used) {
            Button(
                onClick={
                    if(!used && !launching) {
                        launching=true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        val saved=prefs.sp.edit()
                            .putBoolean("isAltushkaUsed",true)
                            .putBoolean("isAltushkaButtonUsed",true)
                            .commit()
                        used=true
                        if(!saved) prefs.sp.edit().putBoolean("isAltushkaUsed",true).apply()
                        val telegram=Intent(Intent.ACTION_VIEW,Uri.parse("https://t.me/"))
                        try {
                            context.startActivity(telegram)
                        } catch (_:Exception) {
                            try { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://telegram.org/"))) } catch (_:Exception) { }
                        }
                        launching=false
                    }
                },
                enabled=!launching && !used,
                modifier=Modifier.fillMaxWidth().border(1.dp,StudioAccent.copy(alpha=glow),RoundedCornerShape(16.dp)),
                shape=RoundedCornerShape(16.dp),
                colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(alpha=.2f))
            ) {
                Text(if(launching)"Открываем…" else "Найти альтушку  ✦",color=StudioText,fontSize=13.sp,fontWeight=FontWeight.Bold)
            }
        }
        if(used) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Попытка использована",color=StudioMuted,fontSize=12.sp)
                Spacer(Modifier.weight(1f))
                Text("ОДИН РАЗ",color=StudioAccent,fontSize=9.sp,fontWeight=FontWeight.Bold)
            }
        }
        Text("Флаг хранится локально в SharedPreferences и не синхронизируется с аккаунтом.",color=StudioMuted,fontSize=10.sp)
    }
}

@Composable private fun StudioPhonePreview() {
    var tiltX by rememberSaveable { mutableFloatStateOf(0f) }
    var tiltY by rememberSaveable { mutableFloatStateOf(0f) }
    val phase = rememberStudioMotion(9000L)
    val smoothX by animateFloatAsState(tiltX,spring(dampingRatio=.78f,stiffness=260f),label="phone-tilt-x")
    val smoothY by animateFloatAsState(tiltY,spring(dampingRatio=.78f,stiffness=260f),label="phone-tilt-y")
    val background=remember { Brush.linearGradient(listOf(Color(0xFF101A3A),Color(0xFF172D49),Color(0xFF090D1C))) }
    val frameBrush=remember { Brush.linearGradient(listOf(Color(0xFF4A5368),Color(0xFF111827),Color(0xFF596176))) }
    StudioCard {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Предпросмотр смартфона",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text("Аппаратный 3D-наклон · отдельный слой рамки",color=StudioMuted,fontSize=10.sp)
            }
            Text("LIVE",color=Color(0xFF55D8B5),fontSize=9.sp,fontWeight=FontWeight.Bold)
        }
        Box(Modifier.fillMaxWidth().height(400.dp),contentAlignment=Alignment.Center) {
            Box(
                Modifier
                    .height(320.dp)
                    .width(168.dp)
                    .graphicsLayer {
                        rotationX=smoothX
                        rotationY=smoothY
                        cameraDistance=24f*density
                    }
                    .pointerInput(Unit) {
                        detectDragGestures(
                            onDragEnd={tiltX=0f;tiltY=0f},
                            onDragCancel={tiltX=0f;tiltY=0f}
                        ) { change,drag ->
                            change.consume()
                            tiltY=(tiltY+drag.x*.22f).coerceIn(-16f,16f)
                            tiltX=(tiltX-drag.y*.22f).coerceIn(-16f,16f)
                        }
                    }
                    .shadow(26.dp,RoundedCornerShape(34.dp))
                    .clip(RoundedCornerShape(34.dp))
                    .background(frameBrush)
                    .border(1.dp,Color.White.copy(.65f),RoundedCornerShape(34.dp))
                    .padding(6.dp)
            ) {
                Box(Modifier.fillMaxSize().clip(RoundedCornerShape(29.dp)).background(Color(0xFF080D1C))) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawRect(background)
                        val x=size.width*(.42f+.18f*sin(phase*6.28f))
                        val y=size.height*(.42f+.12f*cos(phase*6.28f))
                        drawCircle(Color(0xFF8A65F2).copy(alpha=.2f),size.minDimension*.65f,Offset(x,y))
                        drawCircle(Color(0xFF29D8C1).copy(alpha=.16f),size.minDimension*.48f,Offset(size.width*(.72f-.12f*cos(phase*6.28f)),size.height*.72f))
                        drawCircle(Color(0xFFB4A7FF).copy(alpha=.28f),size.minDimension*.19f,Offset(size.width*.52f,size.height*.52f))
                    }
                    Column(Modifier.fillMaxSize().padding(horizontal=13.dp,vertical=10.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Text("9:41",color=Color.White,fontSize=9.sp,fontWeight=FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                            Text("●  ▮  ▰",color=Color.White,fontSize=8.sp)
                        }
                        Spacer(Modifier.height(24.dp))
                        Text("Понедельник",color=Color.White.copy(.82f),fontSize=8.sp)
                        Text("9:41",color=Color.White,fontSize=39.sp,fontWeight=FontWeight.Light)
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            listOf("●","◉","▣","✦").forEach { glyph ->
                                Box(Modifier.size(29.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(.16f)),contentAlignment=Alignment.Center) {
                                    Text(glyph,color=Color.White,fontSize=13.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(9.dp))
                        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(.85f)).align(Alignment.CenterHorizontally))
                    }
                    Box(Modifier.align(Alignment.TopCenter).padding(top=7.dp).width(56.dp).height(15.dp).clip(CircleShape).background(Color.Black))
                }
            }
        }
        Text("Потяни рамку, чтобы наклонить корпус. Содержимое отделено от graphicsLayer и не пересоздаёт тяжёлые объекты при повороте.",color=StudioMuted,fontSize=10.sp,lineHeight=15.sp)
        OutlinedButton(onClick={tiltX=0f;tiltY=0f},shape=RoundedCornerShape(11.dp)) {
            Text("Сбросить наклон",fontSize=10.sp)
        }
    }
}

@Composable private fun StudioDevicePreview() {
    var desktop by rememberSaveable { mutableStateOf(true) }
    var tiltX by rememberSaveable { mutableFloatStateOf(0f) }
    var tiltY by rememberSaveable { mutableFloatStateOf(0f) }
    val phase = rememberStudioMotion(10000L)
    val smoothX by animateFloatAsState(tiltX,spring(dampingRatio=.78f,stiffness=260f),label="device-preview-x")
    val smoothY by animateFloatAsState(tiltY,spring(dampingRatio=.78f,stiffness=260f),label="device-preview-y")
    StudioCard {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Режим предпросмотра",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
                Text(if(desktop)"Настольный ПК · 16:10" else "Смартфон · экран блокировки",color=StudioMuted,fontSize=10.sp)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                FilterChip(desktop,{desktop=true;tiltX=0f;tiltY=0f},{Text("ПК",fontSize=10.sp)})
                FilterChip(!desktop,{desktop=false;tiltX=0f;tiltY=0f},{Text("Телефон",fontSize=10.sp)})
            }
        }
        if(desktop) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally) {
                Box(
                    Modifier.fillMaxWidth().padding(horizontal=3.dp).aspectRatio(16f/10f)
                        .graphicsLayer { rotationX=smoothX;rotationY=smoothY;cameraDistance=34f*density }
                        .pointerInput(Unit) {
                            detectDragGestures(onDragEnd={tiltX=0f;tiltY=0f},onDragCancel={tiltX=0f;tiltY=0f}) { change,drag ->
                                change.consume()
                                tiltY=(tiltY+drag.x*.16f).coerceIn(-12f,12f)
                                tiltX=(tiltX-drag.y*.16f).coerceIn(-12f,12f)
                            }
                        }
                        .shadow(24.dp,RoundedCornerShape(18.dp))
                        .clip(RoundedCornerShape(18.dp))
                        .background(Brush.linearGradient(listOf(Color(0xFF687386),Color(0xFF151B27),Color(0xFF465064))))
                        .border(1.dp,Color.White.copy(.42f),RoundedCornerShape(18.dp))
                        .padding(7.dp)
                ) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color(0xFF050A14))) {
                        Canvas(Modifier.fillMaxSize()) {
                            drawRect(Brush.linearGradient(listOf(Color(0xFF09152B),Color(0xFF101A3A),Color(0xFF070D19))))
                            val x=size.width*(.48f+.18f*sin(phase*6.28f))
                            val y=size.height*(.43f+.12f*cos(phase*6.28f))
                            drawCircle(Brush.radialGradient(listOf(Color(0xAA8A65F2),Color(0x448A65F2),Color.Transparent),Offset(x,y),size.minDimension*.65f),size.minDimension*.65f,Offset(x,y))
                            val x2=size.width*(.72f-.15f*cos(phase*6.28f))
                            drawCircle(Brush.radialGradient(listOf(Color(0x8832DCC7),Color.Transparent),Offset(x2,size.height*.68f),size.minDimension*.52f),size.minDimension*.52f,Offset(x2,size.height*.68f))
                            for(i in 0..16) {
                                val px=(i*71f+phase*size.width*.18f)%size.width
                                val py=(i*37f)%size.height
                                drawCircle(Color.White.copy(alpha=.28f+(i%3)*.12f),1.2.dp.toPx(),Offset(px,py))
                            }
                        }
                        Column(Modifier.fillMaxSize().padding(10.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("PoiPaper",color=Color.White,fontSize=10.sp,fontWeight=FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Text("◦  ◦  ◦",color=Color.White.copy(.7f),fontSize=9.sp)
                            }
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                                listOf("Wallpaper","Studio","Effects","Library").forEachIndexed { index,name ->
                                    Column(Modifier.clip(RoundedCornerShape(7.dp)).background(Color(0x55202C45)).padding(horizontal=8.dp,vertical=5.dp)) {
                                        Text(listOf("✦","◈","⌁","▦")[index],color=Color.White,fontSize=10.sp)
                                        Text(name,color=Color.White.copy(.8f),fontSize=6.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(7.dp)).background(Color(0xCC0C1424)).padding(horizontal=8.dp,vertical=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                Text("●  ◉  ▣  ✦",color=Color.White,fontSize=8.sp)
                                Spacer(Modifier.weight(1f))
                                Text("12:48  ·  03 Dec",color=Color.White.copy(.78f),fontSize=7.sp)
                            }
                        }
                    }
                }
                Box(Modifier.width(42.dp).height(28.dp).background(Brush.horizontalGradient(listOf(Color(0xFF1A2230),Color(0xFF7C8798),Color(0xFF1A2230)))))
                Box(Modifier.width(130.dp).height(8.dp).clip(RoundedCornerShape(bottomStart=8.dp,bottomEnd=8.dp)).background(Brush.horizontalGradient(listOf(Color(0xFF242D3D),Color(0xFF778397),Color(0xFF242D3D)))))
            }
            Text("Перетаскивай монитор, чтобы посмотреть объём корпуса.",color=StudioMuted,fontSize=10.sp)
        } else {
            StudioPhonePreview()
        }
        OutlinedButton(onClick={tiltX=0f;tiltY=0f},shape=RoundedCornerShape(11.dp)) {
            Text("Сбросить наклон",fontSize=10.sp)
        }
    }
}

@Composable private fun StudioScene(prefs:Prefs,color:Color,previousColor:Color,hue:Float,sat:Float,light:Float,channel:Int,onHue:(Float)->Unit,onSat:(Float)->Unit,onLight:(Float)->Unit,onChannel:(Int)->Unit,pro:Boolean,onPro:(Boolean)->Unit,onRestoreColor:()->Unit,onApply:()->Unit,onBrush:()->Unit) {
    var bright by rememberSaveable { mutableFloatStateOf(prefs.bright) }
    var speed by rememberSaveable { mutableFloatStateOf(prefs.speed) }
    var depth by rememberSaveable { mutableFloatStateOf(prefs.depth) }
    var scale by rememberSaveable { mutableFloatStateOf(prefs.scale) }
    var glow by rememberSaveable { mutableStateOf(prefs.glow) }
    var rainbow by rememberSaveable { mutableStateOf(prefs.rainbow) }
    var parallax by rememberSaveable { mutableStateOf(prefs.parallax) }
    var touch by rememberSaveable { mutableStateOf(prefs.touch) }
    var quality by rememberSaveable { mutableIntStateOf(prefs.quality) }
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)) {
        StudioDevicePreview()
        StudioCard {
            Text("Живой холст",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
            Text("3D COLOR SPHERE · цвет / Bloom / тень",color=StudioMuted,fontSize=11.sp)
            Row(verticalAlignment=Alignment.CenterVertically) {
                StudioColorSphere(color,onSat,onLight,Modifier.size(145.dp))
                Column(Modifier.weight(1f)) {
                    Text("Основной цвет",color=StudioText,fontWeight=FontWeight.SemiBold)
                    Text("#%02X%02X%02X".format((color.red*255).toInt(),(color.green*255).toInt(),(color.blue*255).toInt()),color=StudioMuted,fontSize=11.sp)
                    Row { listOf("Цвет","Bloom","Тень").forEachIndexed{i,s->FilterChip(channel==i,{onChannel(i)},{Text(s,fontSize=9.sp)})} }
                }
            }
            when(channel) {
                0 -> {
                    Text("Hue",color=StudioMuted,fontSize=11.sp);Slider(hue,onHue,valueRange=0f..360f)
                    Text("Насыщенность",color=StudioMuted,fontSize=11.sp);Slider(sat,onSat)
                    Text("Яркость цвета",color=StudioMuted,fontSize=11.sp);Slider(light,onLight,valueRange=.15f..1f)
                }
                1 -> {
                    StudioValue("Интенсивность Bloom",bright,{bright=it;prefs.bright=it},color)
                    Row(verticalAlignment=Alignment.CenterVertically){Text("Свечение включено",color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Switch(glow,{glow=it;prefs.glow=it})}
                }
                else -> {
                    StudioValue("Глубина тени",depth,{depth=it;prefs.depth=it},color)
                    Text("Параллакс и глубина управляют ощущением объёма сцены.",color=StudioMuted,fontSize=10.sp)
                }
            }
            Row(verticalAlignment=Alignment.CenterVertically){Text("Было",color=StudioMuted,fontSize=11.sp);Box(Modifier.padding(horizontal=7.dp).size(18.dp).clip(CircleShape).background(previousColor).clickable(onClick=onRestoreColor));Text("Стало",color=StudioMuted,fontSize=11.sp);Box(Modifier.padding(start=7.dp).size(18.dp).clip(CircleShape).background(color));Spacer(Modifier.weight(1f));Text("Touch & Drag",color=StudioAccent,fontSize=10.sp)}
        }
        StudioCard {
            Text("Easy / Pro Studio",color=StudioText,fontSize=16.sp,fontWeight=FontWeight.Bold)
            StudioValue("Яркость эффекта",bright,{bright=it;prefs.bright=it},color)
            StudioValue("Скорость анимации",speed/3f,{speed=it*3f;prefs.speed=speed},color,"${speed}×")
            Row(verticalAlignment=Alignment.CenterVertically){Text(if(pro)"Глубокая настройка Pro" else "Простая настройка Easy",color=StudioText);Spacer(Modifier.weight(1f));Switch(pro,onPro)}
            AnimatedVisibility(pro){Column {
                Text("Глубина и масштаб",color=StudioAccent,fontSize=12.sp)
                StudioValue("Глубина сцены",depth,{depth=it;prefs.depth=it},color)
                StudioValue("Масштаб объектов",scale/2f,{scale=it*2f;prefs.scale=scale},color)
                Row(verticalAlignment=Alignment.CenterVertically){Text("Свечение Bloom",color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Switch(glow,{glow=it;prefs.glow=it})}
                Row(verticalAlignment=Alignment.CenterVertically){Text("Радужный режим",color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Switch(rainbow,{rainbow=it;prefs.rainbow=it})}
                Row(verticalAlignment=Alignment.CenterVertically){Text("Параллакс",color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Switch(parallax,{parallax=it;prefs.parallax=it})}
                Row(verticalAlignment=Alignment.CenterVertically){Text("Отклик на касания",color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Switch(touch,{touch=it;prefs.touch=it})}
                Text("Качество рендера",color=StudioMuted,fontSize=11.sp)
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf("Эко","Баланс","Макс").forEachIndexed{i,s->FilterChip(quality==i,{quality=i;prefs.quality=i},{Text(s,fontSize=10.sp)})}}
            }}
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){OutlinedButton(onClick=onBrush){Text("Рисовать")};Button(onClick=onApply){Text("Применить")}}
        }
        StudioCard {
            Text("Color Pill Switcher",color=StudioText,fontWeight=FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                val palettes=listOf(listOf(Color(0xFF00F5A0),Color(0xFF00D9F5)),listOf(Color(0xFF8A5CFF),Color(0xFFFF65C3)),listOf(Color(0xFFFFB347),Color(0xFFFF416C)),listOf(Color(0xFF1E3C72),Color(0xFF2A5298)),listOf(Color.White,Color.Gray))
                palettes.forEachIndexed{i,p->Column(Modifier.width(75.dp).clickable{onHue(listOf(160f,285f,15f,215f,0f)[i]);onSat(if(i==4)0f else .8f)}){Box(Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(10.dp)).background(Brush.linearGradient(p)));Text(listOf("Aurora","Anime","Flame","Ocean","Mono")[i],color=StudioMuted,fontSize=10.sp)}}
            }
        }
    }
}
@Composable private fun StudioMore(onNavigate:(Int)->Unit) {
    val items=listOf(
        Triple("Шейдеры и частицы","ASCII, эффекты и динамические слои",4),
        Triple("Парные обои 2.0","Разные сцены для блокировки и рабочего стола",5),
        Triple("3D Studio","Модели, материалы и вращение",6),
        Triple("Настройки интерфейса","Положение меню, стекло и размеры",7),
        Triple("Системные виджеты","Часы, музыка, батарея и текст",8),
        Triple("Профиль","Дополнительные функции профиля",9),
        Triple("ASCII & Topology","Процедурные ASCII- и 3D-сцены",10),
        Triple("Диагностика","Журнал ошибок и копирование отчёта",12)
    )
    StudioCard {
        Text("ДОПОЛНИТЕЛЬНЫЕ ИНСТРУМЕНТЫ",color=StudioAccent,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Главный экран оставлен для основных действий. Редкие и расширенные инструменты находятся здесь.",color=StudioMuted,fontSize=11.sp)
    }
    items.forEach { item ->
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(15.dp)).background(StudioPanel).border(1.dp,StudioLine,RoundedCornerShape(15.dp)).clickable { onNavigate(item.third) }.padding(14.dp),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.first,color=StudioText,fontSize=14.sp,fontWeight=FontWeight.SemiBold)
                Text(item.second,color=StudioMuted,fontSize=10.sp)
            }
            Text("›",color=StudioAccent,fontSize=23.sp)
        }
    }
}

@Composable private fun StudioDiagnostics() {
    val context=LocalContext.current
    var log by remember { mutableStateOf(CrashLog.read(context)) }
    StudioCard {
        Text("ДИАГНОСТИКА POICOPY",color=StudioAccent,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Журнал ошибок",color=StudioText,fontSize=19.sp,fontWeight=FontWeight.Bold)
        Text("Если приложение снова закроется, открой этот раздел после перезапуска и скопируй журнал. Он поможет найти точную причину.",color=StudioMuted,fontSize=11.sp,lineHeight=16.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick={log=CrashLog.read(context)}) { Text("Обновить",color=StudioText,fontSize=10.sp) }
            OutlinedButton(onClick={
                val clip=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clip.setPrimaryClip(android.content.ClipData.newPlainText("PoiCopy crash log",log.ifBlank { "Журнал пуст" }))
                android.widget.Toast.makeText(context,"Журнал скопирован",android.widget.Toast.LENGTH_SHORT).show()
            }) { Text("Копировать",color=StudioText,fontSize=10.sp) }
            TextButton(onClick={CrashLog.clear(context);log=""}) { Text("Очистить",color=StudioMuted,fontSize=10.sp) }
        }
        Text(if(log.isBlank()) "Ошибок пока нет." else log,color=if(log.isBlank())StudioMuted else Color(0xFFFFB8B8),fontSize=9.sp,lineHeight=13.sp)
    }
}

@Composable private fun StudioTopology(prefs: Prefs) {
    val scenes = listOf(
        "ASCII Bloom Rose" to 10, "ASCII Lakeside Seasons" to 11,
        "Fiber Optic Arcs" to 12, "Starburst" to 13, "Neon Skill Tree" to 14,
        "ASCII Torus" to 15, "ASCII Flow Waves" to 16, "Cyber Rain Pillars" to 17,
        "Wireframe Terrain" to 18, "Neural Nest / Radar" to 19
    )
    val engine = remember { GenerativeAsciiAndTopologyEngine() }
    val time = rememberStudioMotion(120000L) * 120f
    StudioCard {
        Text("GENERATIVE ASCII & TOPOLOGY", color = StudioAccent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text("10 процедурных сцен", color = StudioText, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text("Розы и сезонные пейзажи из символов, оптоволоконные дуги, геометрические вспышки и живые wireframe-сетки. Все сцены рисуются локально без загрузок и сетевых запросов.", color = StudioMuted, fontSize = 11.sp, lineHeight = 16.sp)
        Box(Modifier.fillMaxWidth().height(230.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF050914))) {
            Canvas(Modifier.fillMaxSize()) {
                drawIntoCanvas { canvas ->
                    val active = prefs.scene.takeIf { it in 10..19 } ?: 10
                    engine.draw(active, canvas.nativeCanvas, size.width, size.height, time, prefs.colorInt, prefs.density)
                }
            }
        }
        Text("ВЫБЕРИ СЦЕНУ", color = StudioMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        scenes.chunked(2).forEach { group ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEach { entry ->
                    FilterChip(
                        selected = prefs.scene == entry.second,
                        onClick = { prefs.scene = entry.second; prefs.stamp = System.currentTimeMillis() },
                        label = { Text(entry.first, fontSize = 9.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        Text("Выбранная сцена применяется к рабочему столу. Для отдельной сцены блокировки открой «Парные обои 2.0» и выбери её независимо.", color = StudioMuted, fontSize = 10.sp, lineHeight = 15.sp)
    }
}

@Composable private fun StudioColorSphere(color:Color,onSat:(Float)->Unit,onLight:(Float)->Unit,modifier:Modifier) {
    var point by remember{mutableStateOf(Offset(.7f,.28f))}
    val h=LocalHapticFeedback.current
    val sphereSizePx=with(androidx.compose.ui.platform.LocalDensity.current){145.dp.toPx()}
    val updatePoint:(Offset)->Unit={position->
        val x=(position.x/sphereSizePx).coerceIn(0f,1f)
        val y=(position.y/sphereSizePx).coerceIn(0f,1f)
        point=Offset(x,y);onSat(x);onLight((1f-y*.72f).coerceIn(.15f,1f))
        h.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    val interactive=modifier.pointerInput(Unit){detectTapGestures(onTap=updatePoint)}.pointerInput(Unit){detectDragGestures{change,_->updatePoint(change.position)}}
    Canvas(interactive){
        val d=min(size.width,size.height)*.86f;val center=Offset(size.width/2,size.height/2)
        drawCircle(Color.Black.copy(.5f),d*.48f,Offset(center.x,center.y+7.dp.toPx()))
        drawCircle(Brush.radialGradient(listOf(Color.White.copy(.86f),color,Color(0xFF171827),Color.Black),Offset(size.width*(.25f+point.x*.25f),size.height*(.15f+point.y*.25f)),d*.75f),d/2,center)
        drawCircle(Color.White.copy(.7f),5.dp.toPx(),Offset(size.width*point.x,size.height*point.y))
        drawCircle(Color.White.copy(.2f),12.dp.toPx(),Offset(size.width*point.x,size.height*point.y),style=Stroke(2.dp.toPx()))
    }
}
@Composable private fun StudioValue(label:String,v:Float,onChange:(Float)->Unit,color:Color,valueLabel:String?=null) {
    val animatedValue by animateFloatAsState(v,spring(dampingRatio=.78f,stiffness=500f),label="slider-value")
    Row(verticalAlignment=Alignment.CenterVertically){Text(label,color=StudioMuted,fontSize=11.sp);Spacer(Modifier.weight(1f));Text(valueLabel ?: "${(animatedValue*100).toInt()}%",color=StudioText,fontSize=10.sp)}
    Slider(v.coerceIn(0f,1f),onChange,colors=SliderDefaults.colors(activeTrackColor=color,thumbColor=Color.White))
}
@Composable private fun StudioPreset(name:String,active:Boolean,color:Color,onClick:()->Unit) {
    val scale by animateFloatAsState(if(active)1f else .97f,spring(dampingRatio=.62f,stiffness=520f),label="glide-select-scale")
    val fill by animateColorAsState(if(active)color.copy(.2f) else StudioPanel,spring(dampingRatio=.72f,stiffness=420f),label="glide-select-fill")
    val line by animateColorAsState(if(active)color.copy(.72f) else StudioLine,spring(dampingRatio=.72f,stiffness=420f),label="glide-select-line")
    Row(Modifier.fillMaxWidth().graphicsLayer(scaleX=scale,scaleY=scale).clip(RoundedCornerShape(14.dp)).background(fill).border(1.dp,line,RoundedCornerShape(14.dp)).clickable(onClick=onClick).padding(9.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(8.dp).clip(CircleShape).background(color));Spacer(Modifier.width(7.dp));Text(name,color=StudioText,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)}
}
@Composable private fun StudioCatalog(title:String,entries:List<String>,query:String,onQuery:(String)->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
        StudioCard{
            Text(title,color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
            val interaction=remember { MutableInteractionSource() }
            val focused by interaction.collectIsFocusedAsState()
            val focusAlpha by animateFloatAsState(if(focused)1f else 0f,spring(dampingRatio=.7f,stiffness=420f),label="search-focus")
            BasicTextField(query,onQuery,interactionSource=interaction,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.07f+focusAlpha*.04f)).border(1.dp,StudioAccent.copy(focusAlpha),RoundedCornerShape(12.dp)).padding(13.dp),singleLine=true,textStyle=androidx.compose.ui.text.TextStyle(color=StudioText,fontSize=13.sp),decorationBox={inner->if(query.isEmpty())Text("⌕  Быстрый поиск…",color=StudioMuted);inner()})
        }
        val filteredEntries = remember(entries, query) { entries.filter { it.contains(query, true) } }
        filteredEntries.forEachIndexed { i, s -> StudioCatalogEntry(s, i) }
    }
}
@Composable private fun StudioCatalogEntry(name:String,index:Int) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(StudioPanel).border(1.dp,StudioLine,RoundedCornerShape(13.dp)).padding(horizontal=13.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(listOf(StudioAccent,Color(0xFF48D9C1),Color(0xFFFF8FC7))[index%3]))
        Spacer(Modifier.width(10.dp))
        Text(name,color=StudioText,fontSize=12.sp,modifier=Modifier.weight(1f))
        Text("·",color=StudioMuted,fontSize=16.sp)
    }
}
@Composable private fun StudioTextStudio(prefs:Prefs,onEditor:()->Unit,onBrush:()->Unit) {
    var label by rememberSaveable { mutableStateOf(prefs.label) }
    var message by rememberSaveable { mutableStateOf(prefs.message) }
    var words by rememberSaveable { mutableStateOf(prefs.words) }
    var codeText by rememberSaveable { mutableStateOf(prefs.codeText) }
    var density by rememberSaveable { mutableFloatStateOf(prefs.density) }
    var applied by rememberSaveable { mutableStateOf(false) }
    StudioCard {
        Text("Photo, Text & Style Studio",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("Редактируй строки, которые использует движок живых обоев.",color=StudioMuted,fontSize=10.sp)
        StudioInput("Заголовок / подпись",label,{label=it;applied=false})
        StudioInput("Основное сообщение",message,{message=it;applied=false},multiline=true)
        StudioInput("Слова для анимации · через запятую",words,{words=it;applied=false},multiline=true)
        StudioInput("Текстовый / кодовый слой",codeText,{codeText=it;applied=false},multiline=true)
        StudioValue("Плотность композиции",density/3f,{density=it*3f;applied=false},StudioAccent,"${density}×")
        StudioCard {
            Text("ПРЕДПРОСМОТР",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
            Text(label.ifBlank{"POIPAPER"},color=StudioText,fontSize=20.sp,fontWeight=FontWeight.Bold)
            Text(message.ifBlank{"Твой текст появится здесь"},color=StudioMuted,fontSize=12.sp,maxLines=3)
            if(codeText.isNotBlank()) Text(codeText,color=StudioAccent,fontSize=10.sp,maxLines=3)
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={prefs.label=label.trim();prefs.message=message.trim();prefs.words=words; prefs.codeText=codeText; prefs.density=density;applied=true},shape=RoundedCornerShape(13.dp),colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.24f))) {
                Text("Применить текст",color=StudioText,fontSize=11.sp)
            }
            TextButton(onClick=onEditor){Text("Фото и маски",color=StudioAccent,fontSize=11.sp)}
            TextButton(onClick=onBrush){Text("Neon Brush",color=StudioAccent,fontSize=11.sp)}
        }
        if(applied) Text("Настройки сохранены",color=StudioAccent,fontSize=10.sp)
    }
}
@Composable private fun StudioInput(label:String,value:String,onChange:(String)->Unit,multiline:Boolean=false) {
    Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
        Text(label,color=StudioMuted,fontSize=11.sp)
        BasicTextField(value,onChange,modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.06f)).border(1.dp,StudioLine,RoundedCornerShape(12.dp)).padding(11.dp),singleLine=!multiline,maxLines=if(multiline)5 else 1,textStyle=androidx.compose.ui.text.TextStyle(color=StudioText,fontSize=12.sp,lineHeight=17.sp),decorationBox={inner->if(value.isEmpty())Text("Введите текст…",color=StudioMuted,fontSize=12.sp);inner()})
    }
}
@Composable private fun StudioCharacterAvatar(entry: PoiCharacter, modifier: Modifier = Modifier, compact: Boolean) {
    val hue = entry.hue.takeIf { it.isFinite() }?.let { ((it % 360f) + 360f) % 360f } ?: 220f
    val accent = Color.hsv(hue, .72f, .98f)
    Box(modifier.clip(RoundedCornerShape(if(compact) 9.dp else 18.dp))
        .background(Brush.linearGradient(listOf(Color(0xFF10172C), Color(0xFF241044), Color(0xFF0A2034)))),
        contentAlignment = Alignment.Center) {
        Box(Modifier.align(Alignment.TopEnd).offset(x=18.dp,y=(-18).dp).size(if(compact)58.dp else 130.dp)
            .background(Brush.radialGradient(listOf(accent.copy(alpha=.35f),Color.Transparent)),CircleShape))
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
            Box(Modifier.size(if(compact)34.dp else 76.dp).background(Brush.linearGradient(listOf(accent,Color(0xFF6D4AFF))),CircleShape),
                contentAlignment=Alignment.Center) {
                Text(entry.name.take(1).uppercase(),color=Color.White,fontSize=if(compact)15.sp else 31.sp,fontWeight=FontWeight.Black)
            }
            if(!compact) {
                Spacer(Modifier.height(9.dp))
                Text(entry.name,color=StudioText,fontSize=14.sp,fontWeight=FontWeight.Bold,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text(entry.universe,color=StudioMuted,fontSize=10.sp,maxLines=1)
            }
        }
    }
}
@Composable private fun StudioCharacterLibrary(prefs:Prefs) {
    var universe by rememberSaveable { mutableStateOf("Все") }
    var selected by rememberSaveable { mutableStateOf(prefs.selectedCharacter) }
    var hairStyle by rememberSaveable { mutableIntStateOf(prefs.characterHair.coerceIn(0,3)) }
    var aura by rememberSaveable { mutableFloatStateOf(prefs.characterAura.takeIf { it.isFinite() }?.coerceIn(0f,2f) ?: 1f) }
    var hueShift by rememberSaveable { mutableFloatStateOf(prefs.characterHue.takeIf { it.isFinite() }?.coerceIn(0f,360f) ?: 0f) }
    var query by rememberSaveable { mutableStateOf("") }
    // Cache the filtered catalogue: slider, selection and animation state changes must not
    // repeatedly scan the full catalogue during Compose recomposition.
    val entries = remember(universe, query) {
        CharacterCatalog.all.filter { (universe == "Все" || it.universe == universe) &&
            (query.isBlank() || it.name.contains(query, true) || it.universe.contains(query, true)) }
    }
    val selectedEntry = remember(selected) {
        CharacterCatalog.find(selected) ?: CharacterCatalog.all.firstOrNull() ?: PoiCharacter("fallback", "PoiCopy", "PoiCopy", 220f)
    }
    // Static preview avoids continuous Canvas allocations on low-memory devices.
    StudioCard {
        Text("Character Universe",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("${CharacterCatalog.all.size} героев · ${CharacterCatalog.universes.size} вселенных · оригинальные стилизованные аватары",color=StudioMuted,fontSize=10.sp)
        StudioCharacterAvatar(selectedEntry, Modifier.fillMaxWidth().height(178.dp), compact = false)
        Text(selectedEntry.name,color=StudioText,fontSize=16.sp,fontWeight=FontWeight.Bold)
        Text(selectedEntry.universe,color=StudioMuted,fontSize=10.sp)
        Text("CUSTOM CHARACTER STUDIO",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            listOf("Classic","Spikes","Long","Crown").forEachIndexed { i,name -> FilterChip(hairStyle==i,{hairStyle=i},{Text(name,fontSize=10.sp)}) }
        }
        StudioValue("Сила ауры",aura/2f,{aura=it*2f},StudioAccent,"${aura}×")
        StudioValue("Сдвиг оттенка",hueShift/360f,{hueShift=it*360f},StudioAccent,"${hueShift.toInt()}°")
        Button(onClick={
            prefs.selectedCharacter=selectedEntry.id
            prefs.characterHair=hairStyle
            prefs.characterAura=aura
            prefs.characterHue=hueShift
            prefs.scene=9
            prefs.colorInt=AndroidColor.HSVToColor(floatArrayOf((selectedEntry.hue+hueShift)%360f,.68f,.96f))
        },shape=RoundedCornerShape(13.dp),colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.24f))) {
            Text("Установить персонажа на обои",color=StudioText,fontSize=11.sp)
        }
        BasicTextField(query,{query=it},modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.07f)).padding(11.dp),singleLine=true,textStyle=androidx.compose.ui.text.TextStyle(color=StudioText,fontSize=12.sp),decorationBox={inner->if(query.isEmpty())Text("Поиск персонажа или вселенной…",color=StudioMuted,fontSize=12.sp);inner()})
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            FilterChip(universe=="Все",{universe="Все"},{Text("Все",fontSize=10.sp)})
            CharacterCatalog.universes.forEach { name -> FilterChip(universe==name,{universe=name},{Text(name,fontSize=10.sp)}) }
        }
        Text("КАТАЛОГ · ${entries.size}",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        var visibleCount by rememberSaveable { mutableIntStateOf(6) }
        LaunchedEffect(universe,query) { visibleCount=6 }
        val visibleEntries = remember(entries, visibleCount) { entries.take(visibleCount) }
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(7.dp)) {
            visibleEntries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                    row.forEach { entry ->
                        StudioCharacterTile(entry,selected==entry.id,Modifier.weight(1f)){selected=entry.id;Unit}
                    }
                    repeat(3-row.size){Spacer(Modifier.weight(1f))}
                }
            }
            if(entries.size>visibleCount) {
                OutlinedButton(onClick={visibleCount=(visibleCount+6).coerceAtMost(entries.size)},modifier=Modifier.fillMaxWidth()) {
                    Text("Показать ещё персонажей · ${entries.size-visibleCount}",color=StudioText,fontSize=11.sp)
                }
            }
        }
    }
}
@Composable private fun StudioCharacterTile(entry:PoiCharacter,selected:Boolean,modifier:Modifier=Modifier,onClick:()->Unit) {
    Column(modifier.clip(RoundedCornerShape(13.dp)).background(if(selected)StudioAccent.copy(.15f) else StudioPanel).border(1.dp,if(selected)StudioAccent else StudioLine,RoundedCornerShape(13.dp)).clickable(onClick=onClick).padding(6.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        StudioCharacterAvatar(entry, Modifier.fillMaxWidth().height(74.dp), compact = true)
        Text(entry.name,color=StudioText,fontSize=9.sp,maxLines=1)
        Text(entry.universe,color=StudioMuted,fontSize=8.sp,maxLines=1)
    }
}
@Composable private fun StudioShapeLibrary(prefs:Prefs) {
    val context=LocalContext.current
    var target by rememberSaveable { mutableIntStateOf(0) }
    var shapeA by rememberSaveable { mutableStateOf(prefs.shapeA) }
    var shapeB by rememberSaveable { mutableStateOf(prefs.shapeB) }
    var query by rememberSaveable { mutableStateOf("") }
    var typeIndex by rememberSaveable { mutableIntStateOf(0) }
    var n by rememberSaveable { mutableIntStateOf(ShapeGen.TYPES[0].pDef) }
    var k by rememberSaveable { mutableIntStateOf(ShapeGen.TYPES[0].kDef) }
    var customId by rememberSaveable { mutableStateOf(if(prefs.shapeA.startsWith("g:"))prefs.shapeA else "g:poly:6:0") }
    val selected=if(target==0)shapeA else shapeB
    LaunchedEffect(shapeA,shapeB) { if(shapeA=="b:19"){shapeA="b:0";prefs.shapeA="b:0"};if(shapeB=="b:19"){shapeB="";prefs.shapeB=""} }
    fun selectShape(id:String) {
        if(target==0){shapeA=id;prefs.shapeA=id}else{shapeB=id;prefs.shapeB=id}
    }
    val bitmap=remember(context,selected){if(selected.isBlank())null else Shapes.shapeBitmap(context,selected)}
    DisposableEffect(bitmap){onDispose{if(bitmap!=null&&!bitmap.isRecycled)bitmap.recycle()}}
    val type=ShapeGen.TYPES[typeIndex]
    StudioCard {
        Text("Shape Library",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("22 встроенные формы · 40+ пресетов · генератор параметрических фигур",color=StudioMuted,fontSize=10.sp)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            FilterChip(target==0,{target=0},{Text("Слой A",fontSize=10.sp)})
            FilterChip(target==1,{target=1},{Text("Слой B",fontSize=10.sp)})
            Spacer(Modifier.weight(1f))
            Text(if(selected.isBlank())"Не выбран" else selected,color=StudioAccent,fontSize=10.sp)
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Canvas(Modifier.size(108.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF0D1423))) {
                if(bitmap!=null) drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(bitmap,null,android.graphics.RectF(10f,10f,size.width-10f,size.height-10f),android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(if(selected.startsWith("g:"))ShapeGen.nameOf(selected.removePrefix("g:")) else if(selected.startsWith("b:") && selected!="b:19")Shapes.NAMES.getOrElse(selected.removePrefix("b:").toIntOrNull()?:0){"Фигура"} else "Пользовательская форма",color=StudioText,fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                Text("Форма применяется к текущим живым обоям сразу после выбора.",color=StudioMuted,fontSize=10.sp)
            }
        }
        BasicTextField(query,{query=it},modifier=Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(.07f)).padding(11.dp),singleLine=true,textStyle=androidx.compose.ui.text.TextStyle(color=StudioText,fontSize=12.sp),decorationBox={inner->if(query.isEmpty())Text("Поиск форм и пресетов…",color=StudioMuted,fontSize=12.sp);inner()})
        Text("ВСТРОЕННЫЕ ФОРМЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            Shapes.NAMES.forEachIndexed { i,name -> if(name!="Граната" && name.contains(query,true)) FilterChip(selected=="b:$i",{selectShape("b:$i")},{Text(name,fontSize=10.sp)}) }
        }
        Text("ГОТОВЫЕ ПРЕСЕТЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            ShapeGen.PRESETS.filter{it.first.contains(query,true)}.forEach { (name,spec) ->
                val id="g:$spec"
                FilterChip(selected==id,{selectShape(id)},{Text(name,fontSize=10.sp)})
            }
        }
        Text("КОНСТРУКТОР ФОРМ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            ShapeGen.TYPES.forEachIndexed { i,item ->
                FilterChip(typeIndex==i,{typeIndex=i;n=item.pDef;k=item.kDef;customId="g:${item.key}:${n}:${k}"},{Text(item.name,fontSize=10.sp)})
            }
        }
        if(type.hasN) StudioValue(type.pName,n.toFloat().minus(type.pMin).div((type.pMax-type.pMin).toFloat()),{n=type.pMin+(it*(type.pMax-type.pMin)).toInt();customId="g:${type.key}:${n}:${k}"},StudioAccent,"${n}")
        if(type.hasK) StudioValue(type.kName,k.toFloat().minus(type.kMin).div((type.kMax-type.kMin).toFloat()),{k=type.kMin+(it*(type.kMax-type.kMin)).toInt();customId="g:${type.key}:${n}:${k}"},StudioAccent,"${k}")
        Button(onClick={selectShape(customId)},shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.22f))) {
            Text("Применить форму",color=StudioText,fontSize=11.sp)
        }
        if(target==1 && shapeB.isNotBlank()) TextButton(onClick={shapeB="";prefs.shapeB=""}) { Text("Очистить слой B",color=StudioMuted,fontSize=10.sp) }
    }
}
@Composable private fun StudioShaderLibrary(prefs:Prefs) {
    val context=LocalContext.current
    val previewFx=remember(context,prefs) { AsciiFx(context,prefs) }
    DisposableEffect(previewFx) { onDispose { previewFx.release() } }
    // Pause the shader preview while the Activity is backgrounded; reuse the lifecycle-aware clock.
    val previewTime = rememberStudioMotion(10000L) * 10f
    var asciiOn by rememberSaveable { mutableStateOf(prefs.asciiOn) }
    var asciiMode by rememberSaveable { mutableIntStateOf(prefs.asciiMode) }
    var asciiShader by rememberSaveable { mutableIntStateOf(prefs.asciiShader) }
    var asciiRamp by rememberSaveable { mutableIntStateOf(prefs.asciiRamp) }
    var asciiCols by rememberSaveable { mutableIntStateOf(prefs.asciiCols) }
    var asciiScan by rememberSaveable { mutableFloatStateOf(prefs.asciiScan) }
    var asciiBg by rememberSaveable { mutableFloatStateOf(prefs.asciiBg) }
    var asciiPhotoLabel by rememberSaveable { mutableStateOf(prefs.asciiImg.ifBlank { "Демо-сцена" }) }
    var asciiPhotoBusy by rememberSaveable { mutableStateOf(false) }
    var asciiPhotoMessage by rememberSaveable { mutableStateOf("") }
    var asciiVideoLabel by rememberSaveable { mutableStateOf(prefs.asciiVideo.ifBlank { "Видео не выбрано" }) }
    var asciiVideoBusy by rememberSaveable { mutableStateOf(false) }
    var asciiVideoMessage by rememberSaveable { mutableStateOf("") }
    var asciiVideoSpeed by rememberSaveable { mutableFloatStateOf(prefs.asciiVideoSpeed) }
    var asciiVideoStart by rememberSaveable { mutableFloatStateOf(prefs.asciiVideoStart) }
    var asciiVideoEnd by rememberSaveable { mutableFloatStateOf(prefs.asciiVideoEnd) }
    var asciiVideoPingPong by rememberSaveable { mutableStateOf(prefs.asciiVideoPingPong) }
    val scope = rememberCoroutineScope()
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            asciiPhotoBusy = true
            val saved = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) { ImageStore.save(context, uri) }
            }.getOrNull()
            if (saved != null) {
                prefs.asciiImg = saved
                prefs.asciiVideo = ""
                asciiVideoLabel = "Видео не выбрано"
                prefs.scene = 8
                prefs.asciiOn = true
                prefs.stamp = System.currentTimeMillis()
                asciiOn = true
                asciiPhotoLabel = saved
                asciiPhotoMessage = "Фото сохранено и назначено ASCII-сцене."
            } else {
                asciiPhotoMessage = "Не удалось импортировать фото. Попробуй другое изображение."
            }
            asciiPhotoBusy = false
        }
    }
    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            asciiVideoBusy = true
            val result = runCatching {
                withContext(kotlinx.coroutines.Dispatchers.IO) { VideoStore.save(context, uri) }
            }
            val saved = result.getOrNull()
            if (saved != null) {
                prefs.asciiVideo = saved
                prefs.asciiImg = ""
                asciiPhotoLabel = "Фото не выбрано"
                prefs.scene = 8
                prefs.asciiOn = true
                prefs.stamp = System.currentTimeMillis()
                asciiOn = true
                asciiVideoLabel = saved
                asciiVideoMessage = "Видео сохранено. Оно зациклено и ставится на паузу вместе с обоями."
                asciiPhotoMessage = ""
            } else {
                asciiVideoMessage = result.exceptionOrNull()?.message ?: "Не удалось импортировать видео."
            }
            asciiVideoBusy = false
        }
    }
    StudioCard {
        Text("AGSL / Canvas Shader Engine",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text(if(Build.VERSION.SDK_INT>=33)"RuntimeShader · GPU · Android 13+" else "Canvas fallback · совместимый режим",color=StudioAccent,fontSize=11.sp)
        Canvas(Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(15.dp)).background(Color(0xFF050A12))) {
            val source=previewFx.begin(size.width,size.height)
            source.drawColor(AndroidColor.rgb(5,10,18))
            val glow=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=AndroidColor.rgb(64,230,210);setShadowLayer(22f,0f,0f,color) }
            val x=size.width*(.5f+.28f*kotlin.math.sin(previewTime*.7f))
            source.drawCircle(x,size.height*.48f,size.height*.28f,glow)
            val second=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=AndroidColor.rgb(170,105,255);setShadowLayer(18f,0f,0f,color) }
            source.drawCircle(size.width*(.5f+.25f*kotlin.math.cos(previewTime*.45f)),size.height*.5f,size.height*.2f,second)
            val textPaint=android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color=AndroidColor.WHITE;textSize=22f;typeface=android.graphics.Typeface.create("monospace",android.graphics.Typeface.BOLD) }
            source.drawText("POIPAPER 5.0",size.width*.12f,size.height*.88f,textPaint)
            drawIntoCanvas { previewFx.finish(it.nativeCanvas,size.width,size.height,previewTime) }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("ASCII поверх любой сцены",color=StudioText,fontSize=12.sp)
                Text("Преобразование изображения в символьную графику",color=StudioMuted,fontSize=10.sp)
            }
            Switch(asciiOn,{asciiOn=it;prefs.asciiOn=it})
        }
        Text("ИСТОЧНИК ASCII-СЦЕНЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Фото: ${if (prefs.asciiImg.isBlank()) "не выбрано" else asciiPhotoLabel.takeLast(28)}",color=StudioMuted,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        Text("Видео: ${if (prefs.asciiVideo.isBlank()) "не выбрано" else asciiVideoLabel.takeLast(28)}",color=StudioMuted,fontSize=10.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(
                onClick={photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                enabled=!asciiPhotoBusy && !asciiVideoBusy,
                modifier=Modifier.weight(1f),
                shape=RoundedCornerShape(12.dp),
                colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.22f))
            ) {
                if(asciiPhotoBusy) CircularProgressIndicator(Modifier.size(13.dp),color=StudioAccent,strokeWidth=2.dp)
                else Text("Фото",color=StudioText,fontSize=10.sp)
            }
            Button(
                onClick={videoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))},
                enabled=!asciiPhotoBusy && !asciiVideoBusy,
                modifier=Modifier.weight(1f),
                shape=RoundedCornerShape(12.dp),
                colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.22f))
            ) {
                if(asciiVideoBusy) CircularProgressIndicator(Modifier.size(13.dp),color=StudioAccent,strokeWidth=2.dp)
                else Text("Видео",color=StudioText,fontSize=10.sp)
            }
        }
        if(prefs.asciiImg.isNotBlank() || prefs.asciiVideo.isNotBlank()) {
            TextButton(onClick={
                prefs.asciiImg = ""
                prefs.asciiVideo = ""
                prefs.stamp = System.currentTimeMillis()
                asciiPhotoLabel = "Демо-сцена"
                asciiVideoLabel = "Видео не выбрано"
                asciiPhotoMessage = "Источник сброшен. Используется демо-сцена."
                asciiVideoMessage = ""
            }) { Text("Сбросить источник",color=StudioAccent,fontSize=10.sp) }
        }
        if(asciiPhotoMessage.isNotBlank()) Text(asciiPhotoMessage,color=StudioMuted,fontSize=10.sp)
        if(asciiVideoMessage.isNotBlank()) Text(asciiVideoMessage,color=StudioMuted,fontSize=10.sp)
        if(prefs.asciiVideo.isNotBlank()) {
            Divider(color=StudioLine)
            Text("УПРАВЛЕНИЕ ВИДЕО",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
            StudioValue("Скорость воспроизведения",asciiVideoSpeed,{asciiVideoSpeed=it;prefs.asciiVideoSpeed=it},StudioAccent,"${"%.2f".format(java.util.Locale.US,0.25f+asciiVideoSpeed*1.75f)}×")
            StudioValue("Начало фрагмента",asciiVideoStart,{asciiVideoStart=it.coerceAtMost(asciiVideoEnd-.05f);prefs.asciiVideoStart=asciiVideoStart},StudioAccent,"${(asciiVideoStart*100).toInt()}%")
            StudioValue("Конец фрагмента",asciiVideoEnd,{asciiVideoEnd=it.coerceAtLeast(asciiVideoStart+.05f);prefs.asciiVideoEnd=asciiVideoEnd},StudioAccent,"${(asciiVideoEnd*100).toInt()}%")
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Реверсивная петля (ping-pong)",color=StudioText,fontSize=11.sp,modifier=Modifier.weight(1f))
                Switch(asciiVideoPingPong,{asciiVideoPingPong=it;prefs.asciiVideoPingPong=it})
            }
            Text("Видео декодируется в фоне, воспроизведение останавливается, когда живые обои скрыты.",color=StudioMuted,fontSize=10.sp)
        }
        Text("Режим",color=StudioMuted,fontSize=11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            AsciiFx.MODES.forEachIndexed { i,name -> FilterChip(asciiMode==i,{asciiMode=i;prefs.asciiMode=i},{Text(name,fontSize=10.sp)}) }
        }
        Text("НОВЫЕ ЖИВЫЕ ШЕЙДЕРЫ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Эффекты вдохновлены Liquid Ether, Pixel Blast, Prismatic Burst, Plasma и другими визуальными направлениями.",color=StudioMuted,fontSize=10.sp,lineHeight=14.sp)
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            AsciiFx.SHADER_NAMES.chunked(3).forEach { group ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    group.forEach { name ->
                        val index=AsciiFx.SHADER_NAMES.indexOf(name)
                        FilterChip(
                            selected=asciiShader==index,
                            onClick={asciiShader=index;prefs.asciiShader=index;prefs.stamp=System.currentTimeMillis()},
                            label={Text(name,fontSize=9.sp,maxLines=1)},
                            modifier=Modifier.weight(1f)
                        )
                    }
                    if(group.size<3) repeat(3-group.size){Spacer(Modifier.weight(1f))}
                }
            }
        }
        Text("Символьный набор",color=StudioMuted,fontSize=11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            AsciiFx.RAMP_NAMES.forEachIndexed { i,name -> FilterChip(asciiRamp==i,{asciiRamp=i;prefs.asciiRamp=i},{Text(name,fontSize=10.sp)}) }
        }
        StudioValue("Плотность · ${asciiCols} колонок",(asciiCols-30f)/130f,{asciiCols=30+(it*130f).toInt();prefs.asciiCols=asciiCols},StudioAccent,"${asciiCols}")
        StudioValue("Сканирующая волна",asciiScan,{asciiScan=it;prefs.asciiScan=it},StudioAccent)
        StudioValue("Яркость фона",asciiBg,{asciiBg=it;prefs.asciiBg=it},StudioAccent)
        Text("На Android 13+ применяется AGSL GPU-шейдер. На старых версиях включается Canvas-рендер с меньшей плотностью.",color=StudioMuted,fontSize=10.sp)
    }
}
@Composable private fun StudioSimple(title:String,description:String,onOpen:()->Unit) {
    StudioCard{Text(title,color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold);Text(description,color=StudioMuted,fontSize=12.sp);Button(onClick=onOpen){Text("Открыть холст")};Text("Anime · Manga · Pixel · ASCII · Dither · Glitch · Hologram",color=StudioAccent,fontSize=11.sp)}
}
@Composable private fun StudioCouple(prefs:Prefs) {
    val scenes=listOf(
        "Код-фигура" to 0, "Чёрная дыра" to 1, "Подарок" to 2, "Сердце" to 3,
        "Планета" to 4, "Галактика" to 5, "Матрица" to 6, "3D-модель" to 7,
        "Фото / ASCII" to 8, "Персонаж" to 9, "ASCII Bloom Rose" to 10,
        "ASCII Lakeside" to 11, "Fiber Optics" to 12, "Starburst" to 13,
        "Neon Skill Tree" to 14, "ASCII Torus" to 15, "ASCII Flow Waves" to 16,
        "Cyber Rain" to 17, "Wireframe Terrain" to 18, "Neural Nest" to 19
    )
    var enabled by rememberSaveable { mutableStateOf(prefs.pair) }
    var duration by rememberSaveable { mutableFloatStateOf(prefs.pairDur) }
    var ease by rememberSaveable { mutableIntStateOf(prefs.pairEase) }
    var style by rememberSaveable { mutableIntStateOf(prefs.pairStyle) }
    var lockScene by rememberSaveable { mutableIntStateOf(if(prefs.lockScene >= 0) prefs.lockScene else prefs.scene) }
    var homeScene by rememberSaveable { mutableIntStateOf(prefs.scene) }
    var lockScale by rememberSaveable { mutableFloatStateOf(prefs.lockScale) }
    var lockSpeed by rememberSaveable { mutableFloatStateOf(prefs.lockSpeed) }
    var lockBright by rememberSaveable { mutableFloatStateOf(prefs.lockBright) }
    var lockColorOn by rememberSaveable { mutableStateOf(prefs.lockColorOn) }
    var lockColor by rememberSaveable { mutableIntStateOf(prefs.lockColor) }
    var previewUnlocked by rememberSaveable { mutableStateOf(false) }
    val previewProgress by animateFloatAsState(
        targetValue=if(previewUnlocked) 1f else 0f,
        animationSpec=tween((duration*1000f).toInt().coerceIn(200,4000),easing=FastOutSlowInEasing),
        label="pair-unlock-preview"
    )
    val scope=rememberCoroutineScope()
    StudioCard {
        Text("Парные обои · Lock + Home",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("Две независимые сцены. Экран блокировки и рабочий стол используют собственные фигуры и параметры.",color=StudioMuted,fontSize=10.sp,lineHeight=15.sp)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Включить независимые сцены",color=StudioText,fontSize=12.sp)
                Text("При выключении режима используется обычная сцена рабочего стола.",color=StudioMuted,fontSize=10.sp)
            }
            Switch(enabled,{enabled=it;prefs.pair=it})
        }
        Text("ДВОЙНОЙ ПРЕДПРОСМОТР",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp)) {
            PairPhonePreview(Modifier.weight(1f),"LOCK SCREEN","Экран блокировки",lockScene,if(lockColorOn)lockColor else prefs.colorInt,true,1f-previewProgress*.18f)
            PairPhonePreview(Modifier.weight(1f),"HOME SCREEN","Рабочий стол",homeScene,prefs.colorInt,false,previewProgress)
        }
        Button(
            onClick={
                scope.launch {
                    previewUnlocked=false
                    delay(80)
                    previewUnlocked=true
                }
            },
            modifier=Modifier.fillMaxWidth(),
            shape=RoundedCornerShape(13.dp),
            colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.24f))
        ) { Text("Протестировать разблокировку",color=StudioText,fontSize=11.sp) }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Прогресс перехода",color=StudioMuted,fontSize=10.sp)
            Spacer(Modifier.weight(1f))
            Text((previewProgress*100).toInt().toString()+"%",color=StudioAccent,fontSize=10.sp,fontWeight=FontWeight.Bold)
        }
        LinearProgressIndicator(progress=previewProgress,modifier=Modifier.fillMaxWidth().height(5.dp).clip(CircleShape),color=StudioAccent,trackColor=StudioLine)
        Text("СЦЕНА ЭКРАНА БЛОКИРОВКИ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Выбери отдельную фигуру или эффект для Lock Screen.",color=StudioMuted,fontSize=10.sp)
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            scenes.chunked(2).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    group.forEach { entry ->
                        FilterChip(
                            selected=lockScene==entry.second,
                            onClick={lockScene=entry.second;prefs.lockScene=entry.second;prefs.pair=true;enabled=true},
                            label={Text(entry.first,fontSize=9.sp)},
                            modifier=Modifier.weight(1f)
                        )
                    }
                    if(group.size==1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text("СЦЕНА РАБОЧЕГО СТОЛА",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Эта сцена остаётся основной и используется после разблокировки.",color=StudioMuted,fontSize=10.sp)
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            scenes.chunked(2).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    group.forEach { entry ->
                        FilterChip(
                            selected=homeScene==entry.second,
                            onClick={homeScene=entry.second;prefs.scene=entry.second;prefs.pair=true;enabled=true},
                            label={Text(entry.first,fontSize=9.sp)},
                            modifier=Modifier.weight(1f)
                        )
                    }
                    if(group.size==1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Text("Стиль перехода при разблокировке",color=StudioMuted,fontSize=11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            listOf("Растворение","Морфинг частиц","Сдвиг","Вспышка","Матрица").forEachIndexed { i,name ->
                FilterChip(style==i,{style=i;prefs.pairStyle=i},{Text(name,fontSize=10.sp)})
            }
        }
        Text("Кривая анимации",color=StudioMuted,fontSize=11.sp)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            listOf("Smooth","Ease Out","Elastic","Cut").forEachIndexed { i,name ->
                FilterChip(ease==i,{ease=i;prefs.pairEase=i},{Text(name,fontSize=10.sp)})
            }
        }
        StudioValue("Длительность перехода",(duration-.2f)/3.8f,{duration=.2f+it*3.8f;prefs.pairDur=duration;previewUnlocked=false},StudioAccent,duration.toString()+" s")
        Text("ПАРАМЕТРЫ LOCK SCREEN",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        StudioValue("Масштаб блокировки",lockScale/2f,{lockScale=it*2f;prefs.lockScale=lockScale},StudioAccent)
        StudioValue("Скорость блокировки",lockSpeed/3f,{lockSpeed=it*3f;prefs.lockSpeed=lockSpeed},StudioAccent)
        StudioValue("Яркость блокировки",lockBright,{lockBright=it;prefs.lockBright=lockBright},StudioAccent)
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Отдельный цвет для LOCK",color=StudioMuted,fontSize=11.sp)
            Spacer(Modifier.weight(1f))
            Switch(lockColorOn,{lockColorOn=it;prefs.lockColorOn=it})
        }
        if(lockColorOn) {
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                (Prefs.PALETTE+Prefs.PALETTE2).forEach { colorValue ->
                    Box(Modifier.size(25.dp).clip(CircleShape).background(Color(colorValue)).border(if(lockColor==colorValue)2.dp else 0.dp,Color.White,CircleShape).clickable { lockColor=colorValue;prefs.lockColor=colorValue })
                }
            }
        }
        Text("СИСТЕМНОЕ ПОВЕДЕНИЕ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Text("Сервис проверяет KeyguardManager при старте и включении экрана. ACTION_SCREEN_OFF переводит движок на Lock, ACTION_USER_PRESENT запускает переход на Home. Фактическое разделение зависит от реализации живых обоев на устройстве.",color=StudioMuted,fontSize=10.sp,lineHeight=15.sp)
    }
}

@Composable private fun PairPhonePreview(
    modifier:Modifier,
    title:String,
    subtitle:String,
    scene:Int,
    color:Int,
    isLock:Boolean,
    progress:Float
) {
    val phase = rememberStudioMotion(6000L)
    Column(modifier,verticalArrangement=Arrangement.spacedBy(5.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Text(title,color=StudioText,fontSize=9.sp,fontWeight=FontWeight.Bold)
        Box(
            Modifier.fillMaxWidth().aspectRatio(.53f)
                .clip(RoundedCornerShape(20.dp))
                .background(Color(0xFF202838))
                .border(1.dp,Color.White.copy(.28f),RoundedCornerShape(20.dp))
                .padding(4.dp)
        ) {
            Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp)).background(Color(0xFF080D1C))) {
                Canvas(Modifier.fillMaxSize()) {
                    val shift=Offset(size.width*(.38f+.2f*sin((phase+progress)*6.28f)),size.height*(.4f+.1f*cos((phase+progress)*6.28f)))
                    drawRect(Brush.linearGradient(listOf(Color(0xFF101A3A),Color(0xFF080D1C),Color(0xFF122C3C))))
                    val c=Color(color)
                    drawCircle(Brush.radialGradient(listOf(c.copy(alpha=.78f),c.copy(alpha=.12f),Color.Transparent),shift,size.minDimension*.72f),size.minDimension*.72f,shift)
                    val secondary=if(scene==0) Color(0xFF35D5C2) else Color(0xFF9B8CFF)
                    val p=Offset(size.width*(.7f-.12f*cos((phase+progress)*6.28f)),size.height*.68f)
                    drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha=.55f),Color.Transparent),p,size.minDimension*.42f),size.minDimension*.42f,p)
                    if(scene==0) {
                        val path=Path()
                        val cx=size.width/2f
                        val cy=size.height*.52f
                        for(i in 0..180) {
                            val a=i/180f*PI.toFloat()*8f
                            val r=size.minDimension*(.05f+.28f*i/180f)
                            val x=cx+cos(a)*r
                            val y=cy+sin(a)*r*.8f
                            if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
                        }
                        drawPath(path,c.copy(alpha=.9f),style=Stroke(width=1.5.dp.toPx()))
                    } else {
                        drawCircle(c.copy(alpha=.85f),size.minDimension*.12f,Offset(size.width*.5f,size.height*.52f),style=Stroke(width=1.6.dp.toPx()))
                    }
                }
                Column(Modifier.fillMaxSize().padding(horizontal=8.dp,vertical=8.dp)) {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("9:41",color=Color.White,fontSize=7.sp)
                        Spacer(Modifier.weight(1f))
                        Text("● ▮ ▰",color=Color.White,fontSize=6.sp)
                    }
                    if(isLock) {
                        Spacer(Modifier.height(15.dp))
                        Text("◈",color=Color.White.copy(.9f),fontSize=12.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                        Text("Понедельник",color=Color.White.copy(.8f),fontSize=6.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                        Text("9:41",color=Color.White,fontSize=25.sp,fontWeight=FontWeight.Light,modifier=Modifier.align(Alignment.CenterHorizontally))
                    } else {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
                            listOf("●","◉","▣","✦").forEach { Text(it,color=Color.White,fontSize=10.sp) }
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    if(isLock) Text("Проведи вверх, чтобы открыть",color=Color.White.copy(.7f),fontSize=5.sp,modifier=Modifier.align(Alignment.CenterHorizontally))
                    Box(Modifier.width(35.dp).height(3.dp).clip(CircleShape).background(Color.White.copy(.8f)).align(Alignment.CenterHorizontally))
                }
                Box(Modifier.align(Alignment.TopCenter).padding(top=5.dp).width(43.dp).height(10.dp).clip(CircleShape).background(Color.Black))
            }
        }
        Text(subtitle,color=StudioMuted,fontSize=8.sp)
        Text("Сцена: "+Formats.SCENES.getOrElse(scene) { "Неизвестная" },color=StudioAccent,fontSize=8.sp)
    }
}

@Composable private fun StudioPreview(prefs:Prefs) {
    var modelStyle by rememberSaveable { mutableIntStateOf(prefs.modelStyle) }
    var modelScale by rememberSaveable { mutableFloatStateOf(prefs.modelScale) }
    var modelSpin by rememberSaveable { mutableFloatStateOf(prefs.modelSpin) }
    var modelShine by rememberSaveable { mutableFloatStateOf(prefs.modelShine) }
    var modelLight by rememberSaveable { mutableFloatStateOf(prefs.modelLight) }
    val context=LocalContext.current
    var selectedModel by rememberSaveable { mutableStateOf(prefs.modelId) }
    var models by remember(context) { mutableStateOf(ModelStore.list(context)) }
    var importing by rememberSaveable { mutableStateOf(false) }
    var importMessage by rememberSaveable { mutableStateOf("") }
    val scope=rememberCoroutineScope()
    val importLauncher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri!=null) scope.launch {
            importing=true
            val imported=withContext(kotlinx.coroutines.Dispatchers.IO) { ModelStore.importModel(context,uri) }
            if(imported!=null) {
                models=ModelStore.list(context)
                selectedModel=imported.first
                prefs.modelId=selectedModel
                importMessage="Импортировано: ${imported.second}"
            } else importMessage="Формат не поддерживается или сетка повреждена"
            importing=false
        }
    }
    val model=remember(context,selectedModel,prefs.modelAxis,prefs.quality) { ModelRenderer(context,prefs) }
    DisposableEffect(model) { onDispose { model.release() } }
    var modelReady by remember(model) { mutableStateOf(false) }
    var modelError by remember(model) { mutableStateOf("") }
    LaunchedEffect(model) {
        modelReady=false
        modelError=""
        try {
            withContext(kotlinx.coroutines.Dispatchers.Default) { model.build() }
            modelReady = true
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            // Leaving the page cancels preparation normally; do not turn cancellation into a UI error.
            throw cancelled
        } catch (error: Throwable) {
            modelError = error.message ?: "Не удалось подготовить модель"
            CrashLog.add(context, "3D-предпросмотр модели", error)
        }
    }
    val time = rememberStudioMotion(60000L) * 60f
    StudioCard {
        Text("3D Model Viewer",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
        Text("Настоящий mesh-рендер · вращение и освещение в реальном времени",color=StudioMuted,fontSize=10.sp)
        Text("ВСТРОЕННЫЕ МОДЕЛИ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            Mesh.BUILTIN_NAMES.forEachIndexed { i,name -> FilterChip(selectedModel=="m:$i",{selectedModel="m:$i";prefs.modelId=selectedModel;importMessage=""},{Text(name,fontSize=10.sp)}) }
        }
        if(models.isNotEmpty()) {
            Text("МОИ МОДЕЛИ",color=StudioMuted,fontSize=10.sp,fontWeight=FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                models.forEach { (id,name) -> FilterChip(selectedModel==id,{selectedModel=id;prefs.modelId=id;importMessage=""},{Text(name,fontSize=10.sp)}) }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Button(onClick={importLauncher.launch(arrayOf("*/*"))},enabled=!importing,shape=RoundedCornerShape(12.dp),colors=ButtonDefaults.buttonColors(containerColor=StudioAccent.copy(.22f))) {
                if(importing) CircularProgressIndicator(Modifier.size(14.dp),color=StudioAccent,strokeWidth=2.dp) else Text("Импорт .pm3 / .obj / .stl / .glb",color=StudioText,fontSize=10.sp)
            }
            if(selectedModel.startsWith("f:")) TextButton(onClick={ModelStore.delete(context,selectedModel);models=ModelStore.list(context);selectedModel="m:0";prefs.modelId=selectedModel}) { Text("Удалить модель",color=StudioMuted,fontSize=10.sp) }
        }
        Text("Поддерживаются PM3, OBJ, STL и GLB. Внешние материалы и текстуры пока не отображаются.",color=StudioMuted,fontSize=9.sp)
        if(importMessage.isNotBlank()) Text(importMessage,color=StudioMuted,fontSize=10.sp)
        Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF0D1423)),contentAlignment=Alignment.Center) {
            Canvas(Modifier.matchParentSize().pointerInput(model,modelReady){detectDragGestures{_,dragAmount->if(modelReady)model.swipe(dragAmount.x,dragAmount.y)}}) {
                if(modelReady) drawIntoCanvas { canvas -> model.draw(canvas.nativeCanvas,size.width,size.height,time,.52f) }
            }
            if(!modelReady && modelError.isBlank()) CircularProgressIndicator(color=StudioAccent,strokeWidth=2.dp)
            if(modelError.isNotBlank()) Text("Предпросмотр недоступен: $modelError",color=Color(0xFFFF9A9A),fontSize=10.sp,modifier=Modifier.align(Alignment.BottomCenter).padding(8.dp))
        }
        Text("Проводи пальцем по модели, чтобы вращать её с инерцией.",color=StudioMuted,fontSize=10.sp)
        Text("Стиль модели",color=StudioMuted,fontSize=11.sp)
        val styles=listOf("Объём","Каркас","Голограмма","X-Ray","Стекло","Глина","Пиксели","Точки")
        Column(verticalArrangement=Arrangement.spacedBy(5.dp)) {
            styles.chunked(4).forEach { group ->
                Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    group.forEach { name ->
                        val index=styles.indexOf(name)
                        FilterChip(modelStyle==index,{modelStyle=index;prefs.modelStyle=index},{Text(name,fontSize=9.sp)})
                    }
                }
            }
        }
        StudioValue("Масштаб",modelScale/2f,{modelScale=it*2f;prefs.modelScale=modelScale},StudioAccent,"${modelScale}×")
        StudioValue("Скорость вращения",modelSpin/2f,{modelSpin=it*2f;prefs.modelSpin=modelSpin},StudioAccent,"${modelSpin}×")
        StudioValue("Блеск материала",modelShine,{modelShine=it;prefs.modelShine=it},StudioAccent)
        StudioValue("Сила освещения",modelLight/2f,{modelLight=it*2f;prefs.modelLight=modelLight},StudioAccent)
    }
}
@Composable private fun StudioSettings(dock:String,onDock:(String)->Unit,blur:Float,onBlur:(Float)->Unit,alpha:Float,onAlpha:(Float)->Unit,radius:Float,onRadius:(Float)->Unit,icon:Float,onIcon:(Float)->Unit,hide:Float,onHide:(Float)->Unit,onLayout:()->Unit) {
    Column(verticalArrangement=Arrangement.spacedBy(12.dp)){
        StudioCard{
            Text("UI Customizer",color=StudioText,fontSize=17.sp,fontWeight=FontWeight.Bold)
            Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){listOf("Слева","Справа","Снизу").forEach{FilterChip(dock==it,{onDock(it)},{Text(it,fontSize=10.sp)})}}
            StudioValue("Мягкость стеклянной подложки",blur/30f,{onBlur(it*30f)},StudioAccent,"${blur.toInt()} dp")
            StudioValue("Прозрачность",alpha,onAlpha,StudioAccent)
            StudioValue("Скругление",(radius-8f)/24f,{onRadius(8+it*24)},StudioAccent,"${radius.toInt()} dp")
            StudioValue("Размер иконок",icon/36f,{onIcon(16+it*20)},StudioAccent,"${icon.toInt()} sp")
            StudioValue("Автоскрытие",hide/60f,{onHide(it*60f)},StudioAccent,"${hide.toInt()} сек")
            Button(onClick=onLayout){Text("Разметка сцены")}
        }
        StudioCard{Text("Визуальная система",color=StudioText,fontWeight=FontWeight.Bold);Text("Стеклянные панели, spring-анимации, тактильная отдача и компактный режим просмотра.",color=StudioMuted,fontSize=11.sp)}
    }
}
