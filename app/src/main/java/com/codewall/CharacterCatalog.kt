package com.codewall

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

data class PoiCharacter(val id:String,val universe:String,val name:String,val hue:Float)

object CharacterCatalog {
    private fun group(key:String,universe:String,hue:Float,names:String)=names.split("|").mapIndexed { i,name ->
        PoiCharacter("$key:$i",universe,name.trim(),(hue+i*31f)%360f)
    }
    val all:List<PoiCharacter> = listOf(
        group("one-piece","One Piece",198f,"Monkey D. Luffy|Roronoa Zoro|Nami|Sanji|Nico Robin|Tony Tony Chopper|Portgas D. Ace|Trafalgar Law|Shanks"),
        group("naruto","Naruto",28f,"Naruto Uzumaki|Sasuke Uchiha|Sakura Haruno|Kakashi Hatake|Hinata Hyuga|Shikamaru Nara|Itachi Uchiha|Gaara|Minato Namikaze"),
        group("bleach","Bleach",218f,"Ichigo Kurosaki|Rukia Kuchiki|Renji Abarai|Byakuya Kuchiki|Toshiro Hitsugaya|Kenpachi Zaraki|Kisuke Urahara|Yoruichi Shihouin|Orihime Inoue"),
        group("demon-slayer","Demon Slayer",8f,"Tanjiro Kamado|Nezuko Kamado|Zenitsu Agatsuma|Inosuke Hashibira|Giyu Tomioka|Shinobu Kocho|Kyojuro Rengoku|Mitsuri Kanroji|Muichiro Tokito"),
        group("jujutsu","Jujutsu Kaisen",268f,"Yuji Itadori|Megumi Fushiguro|Nobara Kugisaki|Satoru Gojo|Maki Zenin|Yuta Okkotsu|Kento Nanami|Suguru Geto|Toji Fushiguro"),
        group("hero-academia","My Hero Academia",175f,"Izuku Midoriya|Katsuki Bakugo|Shoto Todoroki|Ochaco Uraraka|Tenya Iida|All Might|Shota Aizawa|Hawks|Mirko"),
        group("hunter","Hunter × Hunter",52f,"Gon Freecss|Killua Zoldyck|Kurapika|Leorio|Hisoka|Chrollo Lucilfer|Biscuit Krueger|Meruem|Komugi"),
        group("fullmetal","Fullmetal Alchemist",34f,"Edward Elric|Alphonse Elric|Winry Rockbell|Roy Mustang|Riza Hawkeye|Scar|Ling Yao|Greed|Olivier Armstrong"),
        group("attack-titan","Attack on Titan",202f,"Eren Yeager|Mikasa Ackerman|Armin Arlert|Levi Ackerman|Erwin Smith|Hange Zoe|Sasha Blouse|Reiner Braun|Annie Leonhart"),
        group("chainsaw","Chainsaw Man",350f,"Denji|Power|Aki Hayakawa|Makima|Kobeni Higashiyama|Himeno|Kishibe|Reze|Asa Mitaka"),
        group("solo-leveling","Solo Leveling",230f,"Sung Jinwoo|Cha Hae-In|Yoo Jinho|Go Gunhee|Igris|Beru|Bellion|Esil Radiru|Sung Il-Hwan"),
        group("mob","Mob Psycho 100",285f,"Shigeo Kageyama|Arataka Reigen|Ritsu Kageyama|Teruki Hanazawa|Dimple|Tome Kurata|Sho Suzuki|Katsuya Serizawa|Tsubomi Takane"),
        group("vinland","Vinland Saga",36f,"Thorfinn|Askeladd|Canute|Thors|Einar|Gudrid|Leif Erikson|Hild|Thorkell"),
        group("jojo","JoJo's Bizarre Adventure",315f,"Jonathan Joestar|Joseph Joestar|Jotaro Kujo|Josuke Higashikata|Giorno Giovanna|Jolyne Cujoh|Bruno Bucciarati|Dio Brando|Yoshikage Kira"),
        group("tokyo-ghoul","Tokyo Ghoul",0f,"Ken Kaneki|Touka Kirishima|Hideyoshi Nagachika|Juuzou Suzuya|Kishou Arima|Eto Yoshimura|Nishiki Nishio|Hinami Fueguchi|Uta"),
        group("rezero","Re:Zero",300f,"Subaru Natsuki|Emilia|Rem|Ram|Beatrice|Roswaal L. Mathers|Otto Suwen|Garfiel Tinsel|Crusch Karsten"),
        group("fate","Fate",245f,"Artoria Pendragon|Rin Tohsaka|Archer|Shirou Emiya|Sakura Matou|Rider|Illyasviel von Einzbern|Gilgamesh|Cu Chulainn"),
        group("evangelion","Neon Genesis Evangelion",320f,"Shinji Ikari|Rei Ayanami|Asuka Langley|Misato Katsuragi|Kaworu Nagisa|Gendo Ikari|Ritsuko Akagi|Mari Makinami|Toji Suzuhara"),
        group("death-note","Death Note",190f,"Light Yagami|L Lawliet|Misa Amane|Near|Mello|Ryuk|Rem|Soichiro Yagami|Touta Matsuda"),
        group("code-geass","Code Geass",265f,"Lelouch Lamperouge|Suzaku Kururugi|C.C.|Kallen Stadtfeld|Nunnally Lamperouge|Shirley Fenette|Jeremiah Gottwald|Rolo Lamperouge|Euphemia li Britannia"),
        group("spy-family","Spy × Family",48f,"Loid Forger|Yor Forger|Anya Forger|Bond Forger|Damian Desmond|Becky Blackbell|Franky Franklin|Fiona Frost|Sylvia Sherwood"),
        group("cyberpunk","Cyberpunk: Edgerunners",185f,"David Martinez|Lucy Kushinada|Rebecca|Maine|Kiwi|Dorio|Pilar|Falco|V"),
        group("frieren","Frieren: Beyond Journey's End",155f,"Frieren|Fern|Stark|Himmel|Heiter|Eisen|Sein|Übel|Denken")
    ).flatten()
    val universes=all.map{it.universe}.distinct()
    fun find(id:String):PoiCharacter?=all.firstOrNull{it.id==id}
}

object CharacterArt {
    fun draw(c:Canvas,w:Float,h:Float,t:Float,id:String,baseColor:Int,hairStyleOverride:Int=-1,auraStrength:Float=1f,hueShift:Float=0f) {
        if(w<=0f||h<=0f)return
        val entry=CharacterCatalog.find(id)
        val seed=id.hashCode()
        val safeHueShift=hueShift.takeIf { it.isFinite() }?.coerceIn(-360f,360f) ?: 0f
        val safeAura=auraStrength.takeIf { it.isFinite() }?.coerceIn(0f,2f) ?: 1f
        val hue=(((entry?.hue ?: 190f)+safeHueShift)%360f+360f)%360f
        val accent=Color.HSVToColor(floatArrayOf(hue,.78f,.98f))
        val second=Color.HSVToColor(floatArrayOf((hue+145f)%360f,.68f,.9f))
        val baseHsv=FloatArray(3);Color.colorToHSV(baseColor,baseHsv)
        val glow=Color.HSVToColor(floatArrayOf((hue+baseHsv[0]*.12f)%360f,.72f,.95f))
        val cx=w*.5f;val cy=h*.46f;val unit=min(w,h)
        val headR=unit*.19f
        val p=Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader=RadialGradient(cx,cy,unit*.78f,intArrayOf(0xFF182A49.toInt(),0xFF0A1120.toInt(),Color.BLACK),null,Shader.TileMode.CLAMP)
        c.drawRect(0f,0f,w,h,p);p.shader=null
        p.style=Paint.Style.STROKE;p.strokeWidth=unit*.006f;p.color=glow;p.alpha=(95f*safeAura).toInt()
        for(i in 0..2)c.drawCircle(cx,cy,unit*(.25f+i*.105f)+sin(t*1.1f+i)*unit*.008f,p)
        p.style=Paint.Style.FILL
        for(i in 0 until 24){
            val a=i*2.39996f+t*(.08f+(i%3)*.025f)
            val r=unit*(.27f+(i%5)*.065f)
            p.color=if(i%2==0)accent else second;p.alpha=((65+(i%4)*25)*safeAura).toInt().coerceIn(0,255)
            c.drawCircle(cx+cos(a)*r,cy+sin(a)*r,unit*(.003f+(i%3)*.002f),p)
        }
        p.alpha=255
        val body=Path()
        body.moveTo(cx-unit*.28f,h*.93f)
        body.quadTo(cx-unit*.34f,h*.72f,cx-unit*.22f,h*.66f)
        body.quadTo(cx,h*.59f,cx+unit*.22f,h*.66f)
        body.quadTo(cx+unit*.34f,h*.72f,cx+unit*.28f,h*.93f)
        body.close()
        p.color=second;c.drawPath(body,p)
        p.color=accent
        val collar=Path();collar.moveTo(cx-unit*.1f,h*.67f);collar.lineTo(cx,h*.79f);collar.lineTo(cx+unit*.1f,h*.67f);collar.close();c.drawPath(collar,p)
        p.color=0xFFFFD8C2.toInt()
        c.drawRoundRect(RectF(cx-headR*.3f,cy+headR*.62f,cx+headR*.3f,cy+headR*1.35f),headR*.16f,headR*.16f,p)
        p.color=0xFFFFD9C7.toInt()
        c.drawOval(RectF(cx-headR*.76f,cy-headR,cx+headR*.76f,cy+headR*1.02f),p)
        val hairStyle=if(hairStyleOverride in 0..3)hairStyleOverride else abs(seed)%4
        p.color=Color.HSVToColor(floatArrayOf((hue+((seed ushr 4)%55))%360f,.42f,.18f))
        val hair=Path()
        hair.moveTo(cx-headR*.8f,cy-headR*.1f)
        when(hairStyle){
            0->{hair.lineTo(cx-headR*.95f,cy-headR*.95f);hair.lineTo(cx-headR*.2f,cy-headR*1.45f);hair.lineTo(cx+headR*.2f,cy-headR*1.15f);hair.lineTo(cx+headR*.85f,cy-headR*1.38f);hair.lineTo(cx+headR*.95f,cy-headR*.05f)}
            1->{hair.lineTo(cx-headR*.9f,cy-headR*1.2f);hair.quadTo(cx,cy-headR*1.55f,cx+headR*.9f,cy-headR*1.2f);hair.lineTo(cx+headR*.9f,cy)}
            2->{hair.lineTo(cx-headR*.82f,cy-headR*1.2f);hair.lineTo(cx,cy-headR*1.32f);hair.lineTo(cx+headR*.9f,cy-headR*.8f);hair.lineTo(cx+headR*.9f,cy+headR*.05f)}
            else->{hair.lineTo(cx-headR*.9f,cy-headR*.7f);hair.lineTo(cx-headR*.45f,cy-headR*1.45f);hair.lineTo(cx+headR*.25f,cy-headR*1.1f);hair.lineTo(cx+headR*.8f,cy-headR*1.35f);hair.lineTo(cx+headR*.92f,cy-headR*.1f)}
        }
        hair.close();c.drawPath(hair,p)
        p.color=0xFF252638.toInt()
        c.drawOval(RectF(cx-headR*.52f,cy-headR*.05f,cx-headR*.12f,cy+headR*.12f),p)
        c.drawOval(RectF(cx+headR*.12f,cy-headR*.05f,cx+headR*.52f,cy+headR*.12f),p)
        p.color=Color.WHITE
        c.drawCircle(cx-headR*.3f,cy+headR*.015f,headR*.045f,p);c.drawCircle(cx+headR*.3f,cy+headR*.015f,headR*.045f,p)
        p.color=0xFFB96F72.toInt();p.strokeWidth=unit*.003f
        c.drawLine(cx,cy+headR*.16f,cx+headR*.025f,cy+headR*.26f,p)
        p.color=accent
        when(hairStyle){
            0->c.drawCircle(cx+headR*.86f,cy-headR*.68f,headR*.16f,p)
            1->c.drawCircle(cx-headR*.88f,cy-headR*.68f,headR*.13f,p)
            2->c.drawRect(cx-headR*1.05f,cy-headR*.82f,cx-headR*.78f,cy-headR*.28f,p)
            else->c.drawCircle(cx,cy-headR*1.35f,headR*.12f,p)
        }
        p.color=0xCCFFFFFF.toInt();p.textAlign=Paint.Align.CENTER;p.typeface=android.graphics.Typeface.create("sans-serif-medium",android.graphics.Typeface.BOLD);p.textSize=unit*.045f
        c.drawText((entry?.name ?: "PoiPaper").take(26),cx,h*.965f,p)
        p.color=glow;p.alpha=190;p.textSize=unit*.022f
        c.drawText((entry?.universe ?: "ORIGINAL AVATAR").uppercase().take(30),cx,h*.99f,p)
    }
}
