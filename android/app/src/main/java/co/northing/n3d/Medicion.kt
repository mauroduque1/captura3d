package co.northing.n3d

import com.google.ar.core.Anchor
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.TrackingState
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Modo PRO · Plano: el usuario apunta la mira al pie de cada pared/esquina y toca "Punto".
 * Cada punto es un ancla de ARCore (se corrige sola cuando ARCore afina el mapa).
 * Corre en el hilo de OpenGL; la interfaz solo deja pedidos (flags) y recibe instantáneas.
 */
class Medicion(private val avisar: (Estado) -> Unit) {

    /** trazos: por trazo, coordenadas planas x,y (metros, vista desde arriba) */
    data class Estado(
        val trazos: List<FloatArray>, val cerrados: List<Boolean>,
        val apuntado: FloatArray?, val distVivo: Float?, val puntos: Int, val area: Float
    )

    private class Trazo { val anclas = mutableListOf<Anchor>(); var cerrado = false }

    private val trazos = mutableListOf(Trazo())
    @Volatile var pedirPunto = false
    @Volatile var pedirCerrar = false
    @Volatile var pedirNuevo = false
    @Volatile var pedirDeshacer = false
    @Volatile var pedirBorrar = false
    @Volatile var pedirDxf: ((String) -> Unit)? = null
    private var ultimoAviso = 0L

    fun procesar(frame: Frame, cx: Float, cy: Float) {
        if (frame.camera.trackingState != TrackingState.TRACKING) return
        val hit = try { mejor(frame.hitTest(cx, cy)) } catch (e: Exception) { null }
        val actual = trazos.last()

        if (pedirPunto) {
            pedirPunto = false
            if (hit != null) {
                if (actual.cerrado) trazos.add(Trazo())
                try { trazos.last().anclas.add(hit.createAnchor()) } catch (_: Exception) {}
            }
        }
        if (pedirCerrar) { pedirCerrar = false; if (actual.anclas.size >= 3) actual.cerrado = true }
        if (pedirNuevo) { pedirNuevo = false; if (actual.anclas.isNotEmpty()) trazos.add(Trazo()) }
        if (pedirDeshacer) {
            pedirDeshacer = false
            val t = trazos.last()
            when {
                t.cerrado -> t.cerrado = false
                t.anclas.isNotEmpty() -> t.anclas.removeAt(t.anclas.size - 1).detach()
                trazos.size > 1 -> trazos.removeAt(trazos.size - 1)
            }
        }
        if (pedirBorrar) {
            pedirBorrar = false
            trazos.forEach { t -> t.anclas.forEach { it.detach() } }
            trazos.clear(); trazos.add(Trazo())
        }
        pedirDxf?.let { cb -> pedirDxf = null; cb(dxf()) }

        val ahora = System.currentTimeMillis()
        if (ahora - ultimoAviso < 100) return
        ultimoAviso = ahora
        val ap = hit?.hitPose?.let { floatArrayOf(it.tx(), -it.tz()) }
        val ult = trazos.last().anclas.lastOrNull()?.pose
        val vivo = if (hit != null && ult != null && !trazos.last().cerrado) {
            val p = hit.hitPose
            val dx = p.tx() - ult.tx(); val dz = p.tz() - ult.tz()
            sqrt(dx * dx + dz * dz)
        } else null
        avisar(Estado(
            trazos.map { t -> FloatArray(t.anclas.size * 2) { i -> val p = t.anclas[i / 2].pose; if (i % 2 == 0) p.tx() else -p.tz() } },
            trazos.map { it.cerrado }, ap, vivo, trazos.sumOf { it.anclas.size }, areaTotal()
        ))
    }

    /** Prioriza profundidad real, luego planos detectados, luego puntos de textura. */
    private fun mejor(hits: List<HitResult>): HitResult? =
        hits.firstOrNull { it.trackable is DepthPoint }
            ?: hits.firstOrNull { val t = it.trackable; t is Plane && t.isPoseInPolygon(it.hitPose) }
            ?: hits.firstOrNull { val t = it.trackable; t is Point && t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL }

    private fun areaTotal(): Float = trazos.filter { it.cerrado }.sumOf { t ->
        var s = 0.0
        val n = t.anclas.size
        for (i in 0 until n) {
            val a = t.anclas[i].pose; val b = t.anclas[(i + 1) % n].pose
            s += a.tx() * (-b.tz()) - b.tx() * (-a.tz())
        }
        abs(s / 2)
    }.toFloat()

    /** DXF R12 en metros: X = este, Y = norte (vista en planta), Z = altura. Capas MUROS, COTAS, PUNTOS. */
    private fun dxf(): String {
        val sb = StringBuilder()
        fun g(c: Int, v: Any) { sb.append(c).append('\n').append(v).append('\n') }
        fun f(v: Float) = "%.4f".format(java.util.Locale.US, v)
        g(0, "SECTION"); g(2, "ENTITIES")
        for (t in trazos) {
            val pts = t.anclas.map { val p = it.pose; floatArrayOf(p.tx(), -p.tz(), p.ty()) }
            pts.forEach { p -> g(0, "POINT"); g(8, "PUNTOS"); g(10, f(p[0])); g(20, f(p[1])); g(30, f(p[2])) }
            val segs = if (t.cerrado) pts.size else pts.size - 1
            for (i in 0 until segs) {
                val a = pts[i]; val b = pts[(i + 1) % pts.size]
                g(0, "LINE"); g(8, "MUROS")
                g(10, f(a[0])); g(20, f(a[1])); g(30, f(a[2])); g(11, f(b[0])); g(21, f(b[1])); g(31, f(b[2]))
                val dx = b[0] - a[0]; val dy = b[1] - a[1]
                val l = sqrt(dx * dx + dy * dy)
                val ang = Math.toDegrees(kotlin.math.atan2(dy.toDouble(), dx.toDouble())).toFloat()
                g(0, "TEXT"); g(8, "COTAS")
                g(10, f((a[0] + b[0]) / 2)); g(20, f((a[1] + b[1]) / 2)); g(30, f((a[2] + b[2]) / 2))
                g(40, "0.10"); g(1, "%.2f m".format(java.util.Locale.US, l))
                g(50, f(if (ang > 90 || ang < -90) ang + 180 else ang))
            }
        }
        g(0, "ENDSEC"); g(0, "EOF")
        return sb.toString()
    }
}
