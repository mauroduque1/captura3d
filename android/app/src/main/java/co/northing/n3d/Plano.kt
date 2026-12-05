package co.northing.n3d

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View
import kotlin.math.max
import kotlin.math.sqrt

/** Plano en vivo del modo PRO: muros medidos con sus cotas, la mira y el área. */
class Plano(ctx: Context) : View(ctx) {
    private var e: Medicion.Estado? = null
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xAA0F1720.toInt() }
    private val linea = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFFFFFFF.toInt() }
    private val punto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF2FB37A.toInt() }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE0A030.toInt(); textAlign = Paint.Align.CENTER }
    private val guia = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = 0xFFE0A030.toInt() }

    fun actualizar(estado: Medicion.Estado) { e = estado; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        canvas.drawRoundRect(0f, 0f, w, h, 24f, 24f, fondo)
        val est = e ?: return
        val d = resources.displayMetrics.density
        texto.textSize = 11 * d; linea.strokeWidth = 2 * d; guia.strokeWidth = 1.5f * d
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        fun incluir(x: Float, y: Float) { minX = minOf(minX, x); maxX = maxOf(maxX, x); minY = minOf(minY, y); maxY = maxOf(maxY, y) }
        est.trazos.forEach { t -> for (i in t.indices step 2) incluir(t[i], t[i + 1]) }
        est.apuntado?.let { incluir(it[0], it[1]) }
        if (minX == Float.MAX_VALUE) {
            canvas.drawText("Apunta al pie de una pared y toca Punto", w / 2, h / 2, texto); return
        }
        val m = 18 * d
        val esc = minOf((w - 2 * m) / max(2f, maxX - minX), (h - 2 * m) / max(2f, maxY - minY))
        val ox = w / 2 - (minX + maxX) / 2 * esc; val oy = h / 2 + (minY + maxY) / 2 * esc
        fun px(x: Float) = ox + x * esc
        fun py(y: Float) = oy - y * esc   // norte hacia arriba

        est.trazos.forEachIndexed { k, t ->
            val n = t.size / 2
            if (n == 0) return@forEachIndexed
            val segs = if (est.cerrados[k]) n else n - 1
            val camino = Path()
            for (i in 0 until n) { val x = px(t[i * 2]); val y = py(t[i * 2 + 1]); if (i == 0) camino.moveTo(x, y) else camino.lineTo(x, y) }
            if (est.cerrados[k]) camino.close()
            canvas.drawPath(camino, linea)
            for (i in 0 until segs) {
                val a = i * 2; val b = ((i + 1) % n) * 2
                val dx = t[b] - t[a]; val dy = t[b + 1] - t[a + 1]
                canvas.drawText("%.2f".format(sqrt(dx * dx + dy * dy)), px((t[a] + t[b]) / 2), py((t[a + 1] + t[b + 1]) / 2) - 4 * d, texto)
            }
            for (i in 0 until n) canvas.drawCircle(px(t[i * 2]), py(t[i * 2 + 1]), 3.5f * d, punto)
        }
        val ultimo = est.trazos.lastOrNull()?.takeIf { it.size >= 2 && !est.cerrados.last() }
        est.apuntado?.let { a ->
            if (ultimo != null) canvas.drawLine(px(ultimo[ultimo.size - 2]), py(ultimo[ultimo.size - 1]), px(a[0]), py(a[1]), guia)
            canvas.drawCircle(px(a[0]), py(a[1]), 5 * d, guia)
        }
        if (est.area > 0f) canvas.drawText("Área: %.2f m²".format(est.area), w / 2, h - 6 * d, texto)
    }
}
