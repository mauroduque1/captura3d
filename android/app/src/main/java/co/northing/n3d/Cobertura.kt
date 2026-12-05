package co.northing.n3d

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import kotlin.math.max

/**
 * Dos vistas (tocar para cambiar):
 *  Radar: 24 direcciones × 3 alturas (interior = mirando abajo, medio = al frente, exterior = arriba).
 *         Gris = falta, ámbar = 1 foto, verde = cubierto.
 *  Planta: recorrido visto desde arriba; cada punto es una foto con su dirección, el punto blanco eres tú.
 */
class Cobertura(ctx: Context) : View(ctx) {
    private var datos = IntArray(Captura.SECTORES * 3)
    private var ruta = FloatArray(0)
    private var actual: FloatArray? = null
    var planta = false
        private set

    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88000000.toInt() }
    private val texto = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textAlign = Paint.Align.CENTER }
    private val relleno = Paint(Paint.ANTI_ALIAS_FLAG)

    init { setOnClickListener { planta = !planta; invalidate() } }

    fun actualizar(c: IntArray, r: FloatArray, a: FloatArray?) { datos = c; ruta = r; actual = a; invalidate() }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f; val cy = height / 2f; val r = minOf(cx, cy)
        canvas.drawCircle(cx, cy, r, fondo)
        texto.textSize = r * 0.16f
        if (planta) dibujarPlanta(canvas, cx, cy, r) else dibujarRadar(canvas, cx, cy, r)
        canvas.drawText(if (planta) "Planta" else "Radar", cx, cy + r * 0.06f + (if (planta) r * 0.8f else 0f), texto)
    }

    private fun dibujarRadar(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val ancho = r * 0.26f
        p.strokeWidth = ancho * 0.85f
        val paso = 360f / Captura.SECTORES
        for (anillo in 0..2) {
            val rad = r * 0.28f + ancho * anillo + ancho / 2
            val caja = RectF(cx - rad, cy - rad, cx + rad, cy + rad)
            for (s in 0 until Captura.SECTORES) {
                val n = datos[anillo * Captura.SECTORES + s]
                p.color = when { n == 0 -> 0x55FFFFFF; n == 1 -> 0xFFE0A030.toInt(); else -> 0xFF2FB37A.toInt() }
                canvas.drawArc(caja, -90f + s * paso + 1f, paso - 2f, false, p)
            }
        }
    }

    private fun dibujarPlanta(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        val n = ruta.size / 4
        val a = actual
        if (n == 0 && a == null) return
        // Encuadre: centrado en el recorrido, escala para que todo quepa (mínimo 3 m de ancho)
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE; var minZ = Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        fun incluir(x: Float, z: Float) { minX = minOf(minX, x); maxX = maxOf(maxX, x); minZ = minOf(minZ, z); maxZ = maxOf(maxZ, z) }
        for (i in 0 until n) incluir(ruta[i * 4], ruta[i * 4 + 1])
        if (a != null) incluir(a[0], a[1])
        val mx = (minX + maxX) / 2; val mz = (minZ + maxZ) / 2
        val esc = r * 0.7f / max(1.5f, max(maxX - minX, maxZ - minZ) / 2)
        fun px(x: Float) = cx + (x - mx) * esc
        fun pz(z: Float) = cy + (z - mz) * esc

        p.strokeWidth = r * 0.025f; p.color = 0x88FFFFFF.toInt()
        val camino = Path()
        for (i in 0 until n) { val x = px(ruta[i * 4]); val z = pz(ruta[i * 4 + 1]); if (i == 0) camino.moveTo(x, z) else camino.lineTo(x, z) }
        canvas.drawPath(camino, p)
        p.color = 0xFF2FB37A.toInt(); relleno.color = 0xFF2FB37A.toInt()
        for (i in 0 until n) {
            val x = px(ruta[i * 4]); val z = pz(ruta[i * 4 + 1])
            canvas.drawLine(x, z, x + ruta[i * 4 + 2] * r * 0.12f, z + ruta[i * 4 + 3] * r * 0.12f, p)
            canvas.drawCircle(x, z, r * 0.035f, relleno)
        }
        if (a != null) {
            relleno.color = 0xFFFFFFFF.toInt(); p.color = 0xFFFFFFFF.toInt(); p.strokeWidth = r * 0.04f
            val x = px(a[0]); val z = pz(a[1])
            canvas.drawLine(x, z, x + a[2] * r * 0.2f, z + a[3] * r * 0.2f, p)
            canvas.drawCircle(x, z, r * 0.06f, relleno)
        }
    }
}
