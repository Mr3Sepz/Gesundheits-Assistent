package io.github.mr3sepz.gesundheit.core

import kotlin.math.*

/** Deutschland, moderate ESC-Risikoregion. Cholesterin in mmol/l, Blutdruck in mmHg.
 * Zahlen aus den Supplementen ehab309, ehab312, ehad260 und zwae174 (Tabellen 3–5).
 * Rückgabewert in Prozent. Rechnen auf der Log-Hazard-Skala vermeidet Auslöschung.
 */
data class RiskInputs(val age:Int, val male:Boolean, val smoking:Boolean, val systolic:Double,
                      val total:Double, val hdl:Double) {
    private val smoke = if(smoking) 1.0 else 0.0
    private val a = (age-60)/5.0
    private val b = (systolic-120)/20
    private val t = total-6
    private val h = (hdl-1.3)/0.5
    private fun probability(s:Double, lp:Double, offset:Double, scale:Double) =
        -expm1(-exp(offset + scale*(ln(-ln(s))+lp)))

    private fun score(lp:Double) = 100 * if(male) probability(.9605,lp,-.1565,.8009)
        else probability(.9776,lp,-.3143,.7701)

    fun score2():Double {
        require(age in 40..69)
        return score(if(male)
            .3742*a + (.6012-.0755*a)*smoke + (.2777-.0255*a)*b + (.1458-.0281*a)*t + (-.2698+.0426*a)*h
        else
            .4648*a + (.7744-.1088*a)*smoke + (.3131-.0277*a)*b + (.1002-.0226*a)*t + (-.2606+.0613*a)*h)
    }

    fun older():Double {
        require(age in 70..89)
        val y = age-73.0
        val p = systolic-150
        val c = hdl-1.4
        return 100 * if(male) probability(.7576,
            .0634*y + (.3524-.0247*y)*smoke + (.0094-.0005*y)*p + (.085+.0073*y)*t + (-.3564+.0091*y)*c - .0929,.01,1.25)
        else probability(.8082,
            .0789*y + (.4921-.0255*y)*smoke + (.0102-.0004*y)*p + (.0605-.0009*y)*t + (-.304+.0154*y)*c - .229,-.10,1.10)
    }

    fun diabetes(diagnosis:Int, mmolMol:Double, egfr:Double):Double {
        require(age in 40..69 && diagnosis in 0..age && egfr>0 && mmolMol>0)
        val d = (diagnosis-50)/5.0
        val g = (ln(egfr)-4.5)/.15
        val v = (mmolMol-31)/9.34
        return score(if(male)
            .5368*a + (.4774-.0672*a)*smoke + (.1322-.0268*a)*b + .6457-.0983*a +
            (.1102-.0181*a)*t + (-.1087+.0095*a)*h - .0998*d + (.0955-.0134*a)*v +
            (-.0591+.0115*a)*g + .0058*g*g
        else
            .6624*a + (.6139-.1122*a)*smoke + (.1421-.0167*a)*b + .8096-.1272*a +
            (.1127-.0200*a)*t + (-.1568+.0186*a)*h - .118*d + (.1173-.0196*a)*v +
            (-.064+.0169*a)*g + .0062*g*g)
    }

    fun lifetime():Double {
        require(age in 35..79)
        var free = 1.0
        var risk = 0.0
        for(year in age until 80) {
            val y = (year-60)/5.0
            val i = year-35
            val cv = if(male) probability(survival[0][i],
                .0977*y+(.6425-.063*y)*smoke+(.2894-.0373*y)*b+(.1521-.0291*y)*t+(-.2744+.0424*y)*h,-.8411,.8303)
            else probability(survival[1][i],
                .119*y+(.8202-.1001*y)*smoke+(.3358-.0509*y)*b+(.1019-.0299*y)*t+(-.2457+.041*y)*h,-1.1887,.759)
            val other = if(male) probability(survival[2][i],
                -.0081*y+(.7987-.0682*y)*smoke+(.0745-.0371*y)*b+(-.0878-.0007*y)*t+(.0979-.0245*y)*h,.2261,1.1082)
            else probability(survival[3][i],
                -.1035*y+(.7806-.0154*y)*smoke+(.058-.0187*y)*b+(-.0461-.0174*y)*t+(-.0524+.0143*y)*h,1.2425,1.2582)
            risk += free*cv
            free *= (1-cv-other).coerceAtLeast(0.0)
        }
        return risk*100
    }
    companion object {
        // Jährliche Grundüberlebensraten ab 35, zuerst CVD m/w, dann sonstige Todesursachen m/w.
        private val survival = arrayOf(
        doubleArrayOf(0.99905,0.99912,0.99915,0.99912,0.99906,0.99897,0.99886,0.99873,0.99859,0.99837,0.99810,0.99782,0.99757,0.99739,0.99724,0.99710,0.99697,0.99683,0.99666,0.99647,0.99626,0.99604,0.99585,0.99568,0.99554,0.99541,0.99527,0.99511,0.99488,0.99455,0.99415,0.99370,0.99323,0.99278,0.99232,0.99184,0.99131,0.99072,0.99005,0.98926,0.98836,0.98734,0.98621,0.98497,0.98359),
        doubleArrayOf(0.99975,0.99970,0.99964,0.99957,0.99951,0.99944,0.99936,0.99929,0.99921,0.99912,0.99902,0.99893,0.99885,0.99879,0.99875,0.99871,0.99867,0.99862,0.99856,0.99847,0.99836,0.99824,0.99812,0.99801,0.99790,0.99778,0.99766,0.99752,0.99737,0.99720,0.99701,0.99680,0.99656,0.99631,0.99602,0.99570,0.99533,0.99490,0.99438,0.99373,0.99294,0.99202,0.99100,0.98988,0.98857),
        doubleArrayOf(0.99921,0.99923,0.99922,0.99920,0.99916,0.99911,0.99906,0.99899,0.99892,0.99884,0.99874,0.99862,0.99850,0.99835,0.99818,0.99799,0.99777,0.99754,0.99731,0.99705,0.99678,0.99649,0.99617,0.99581,0.99539,0.99492,0.99442,0.99390,0.99337,0.99284,0.99227,0.99166,0.99097,0.99019,0.98929,0.98826,0.98712,0.98586,0.98450,0.98299,0.98130,0.97939,0.97722,0.97473,0.97170),
        doubleArrayOf(0.99964,0.99960,0.99955,0.99950,0.99945,0.99939,0.99934,0.99928,0.99921,0.99915,0.99909,0.99902,0.99894,0.99885,0.99873,0.99859,0.99843,0.99827,0.99810,0.99792,0.99772,0.99752,0.99730,0.99708,0.99686,0.99662,0.99637,0.99609,0.99576,0.99537,0.99492,0.99443,0.99391,0.99335,0.99277,0.99213,0.99142,0.99062,0.98970,0.98865,0.98742,0.98603,0.98445,0.98264,0.98044)
        )
    }
}
