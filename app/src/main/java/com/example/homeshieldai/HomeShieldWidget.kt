package com.example.homeshieldai

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ================================================================ datos

data class DispWidget(
    val id: Int,
    val nombre: String,
    val encendido: Boolean,
    val tipo: String = "OTRO"
)

/** estado: 0 = protegida, 1 = sin conexión, 2 = emergencia */
data class DatosWidget(
    val estado: Int = 0,
    val potencia: Float = 0f,
    val gastoHoy: Float = 0f,
    val tempTablero: Float = 0f,
    val hogar: String = "",
    val ts: Long = 0L,
    val gastoMes: Float = 0f,
    val presupuesto: Float = 0f,
    val dispositivos: List<DispWidget> = emptyList(),
    val historial: List<Float> = emptyList(),
    val armadoId: Int = -1,
    val armadoTs: Long = 0L
)

data class Comando(val tipo: String, val id: Int, val encender: Boolean)

private const val ARCHIVO = "widget"
private const val VENTANA_CONFIRMAR_MS = 6_000L

private fun prefs(c: Context) = c.getSharedPreferences(ARCHIVO, Context.MODE_PRIVATE)

fun guardarDatosWidget(context: Context, d: DatosWidget) {
    val lista = JSONArray()
    d.dispositivos.forEach {
        lista.put(
            JSONObject().put("id", it.id).put("n", it.nombre)
                .put("on", it.encendido).put("t", it.tipo)
        )
    }
    prefs(context).edit()
        .putInt("estado", d.estado)
        .putFloat("potencia", d.potencia)
        .putFloat("gasto", d.gastoHoy)
        .putFloat("tablero", d.tempTablero)
        .putString("hogar", d.hogar)
        .putLong("ts", d.ts)
        .putFloat("gastoMes", d.gastoMes)
        .putFloat("presupuesto", d.presupuesto)
        .putString("disp", lista.toString())
        .putString("hist", d.historial.joinToString(","))
        .apply()
}

fun leerDatosWidget(context: Context): DatosWidget {
    val p = prefs(context)
    val disp = runCatching {
        val arr = JSONArray(p.getString("disp", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DispWidget(o.getInt("id"), o.getString("n"), o.getBoolean("on"), o.optString("t", "OTRO"))
        }
    }.getOrDefault(emptyList())
    val hist = (p.getString("hist", "") ?: "").split(",").mapNotNull { it.toFloatOrNull() }
    return DatosWidget(
        estado = p.getInt("estado", 0),
        potencia = p.getFloat("potencia", 0f),
        gastoHoy = p.getFloat("gasto", 0f),
        tempTablero = p.getFloat("tablero", 0f),
        hogar = p.getString("hogar", "") ?: "",
        ts = p.getLong("ts", 0L),
        gastoMes = p.getFloat("gastoMes", 0f),
        presupuesto = p.getFloat("presupuesto", 0f),
        dispositivos = disp,
        historial = hist,
        armadoId = p.getInt("armadoId", -1),
        armadoTs = p.getLong("armadoTs", 0L)
    )
}

private fun guardarArmado(c: Context, id: Int, ts: Long) {
    prefs(c).edit().putInt("armadoId", id).putLong("armadoTs", ts).apply()
}

private fun limpiarArmado(c: Context) = guardarArmado(c, -1, 0L)

private fun encolarComando(c: Context, tipo: String, id: Int = -1, encender: Boolean = false) {
    synchronized(ARCHIVO) {
        val p = prefs(c)
        val arr = JSONArray(p.getString("cmds", "[]"))
        arr.put(JSONObject().put("t", tipo).put("id", id).put("on", encender))
        p.edit().putString("cmds", arr.toString()).apply()
    }
}

/** La app llama esto en cada ciclo: devuelve las órdenes que dejó el widget y las borra. */
fun tomarComandos(c: Context): List<Comando> = synchronized(ARCHIVO) {
    val p = prefs(c)
    val arr = runCatching { JSONArray(p.getString("cmds", "[]")) }.getOrDefault(JSONArray())
    if (arr.length() == 0) return emptyList()
    p.edit().putString("cmds", "[]").apply()
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        Comando(o.getString("t"), o.getInt("id"), o.getBoolean("on"))
    }
}

suspend fun actualizarWidgets(context: Context) {
    HomeShieldWidget().updateAll(context)
    ConsumoWidget().updateAll(context)
    ControlWidget().updateAll(context)
}

// ================================================================ acciones

val ClaveDispositivo = ActionParameters.Key<Int>("dispositivo")

class AlternarDispositivoAccion : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[ClaveDispositivo] ?: return
        val d = leerDatosWidget(context)
        if (d.estado != 0) return // emergencia o sin conexión: no se mandan órdenes
        val disp = d.dispositivos.firstOrNull { it.id == id } ?: return
        val ahora = System.currentTimeMillis()

        fun marcar(encendido: Boolean) = guardarDatosWidget(
            context,
            d.copy(dispositivos = d.dispositivos.map {
                if (it.id == id) it.copy(encendido = encendido) else it
            })
        )

        when {
            disp.encendido -> {                        // apagar: un solo toque
                encolarComando(context, "toggle", id, false)
                marcar(false)
                limpiarArmado(context)
            }
            d.armadoId == id && ahora - d.armadoTs < VENTANA_CONFIRMAR_MS -> {   // 2.º toque
                encolarComando(context, "toggle", id, true)
                marcar(true)
                limpiarArmado(context)
            }
            else -> guardarArmado(context, id, ahora)   // 1.er toque: pedir confirmación
        }
        actualizarWidgets(context)
    }
}

class ApagarTodoAccion : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val d = leerDatosWidget(context)
        if (d.estado == 1) return
        encolarComando(context, "todo_off")
        guardarDatosWidget(context, d.copy(dispositivos = d.dispositivos.map { it.copy(encendido = false) }))
        limpiarArmado(context)
        actualizarWidgets(context)
    }
}

class RefrescarAccion : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        limpiarArmado(context)
        actualizarWidgets(context)
    }
}

// ================================================================ utilidades

private fun cp(c: Color) = ColorProvider(day = c, night = c)

private val BLANCO get() = cp(Color.White)
private val SUAVE get() = cp(Color(0xCCFFFFFF))

private fun emoji(tipo: String) = when (tipo) {
    "ESTUFA" -> "🔥"
    "TERMA" -> "🚿"
    "VENTILADOR" -> "🌀"
    "LUZ" -> "💡"
    "TV" -> "📺"
    "REFRIGERADORA" -> "🧊"
    "COMPUTADORA" -> "💻"
    "CARGADOR" -> "🔌"
    else -> "⚡"
}

private fun colorRazon(r: Float): Int = when {
    r >= 1f -> 0xFFFF6B6B.toInt()
    r >= 0.8f -> 0xFFFFC947.toInt()
    else -> 0xFF7FF0DC.toInt()
}

/** Cada destino lleva su propia «acción» para que Android no mezcle los PendingIntent. */
private fun abrir(context: Context, destino: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        action = "com.example.homeshieldai.ABRIR_${destino.uppercase()}"
        putExtra("destino", destino)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
)

private fun bitmapAnillo(px: Int, progreso: Float, color: Int): Bitmap {
    val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    val g = px * 0.13f
    val r = RectF(g / 2, g / 2, px - g / 2, px - g / 2)
    val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = g
        strokeCap = Paint.Cap.ROUND
    }
    p.color = 0x33FFFFFF
    c.drawArc(r, 0f, 360f, false, p)
    val barrido = 360f * progreso.coerceIn(0f, 1f)
    if (barrido > 2f) {
        p.color = color
        c.drawArc(r, -90f, barrido, false, p)
    }
    return bmp
}

private fun bitmapLinea(w: Int, h: Int, valores: List<Float>): Bitmap {
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    if (valores.size < 2) return bmp
    val c = Canvas(bmp)
    val min = valores.min()
    val max = valores.max()
    val rango = (max - min).coerceAtLeast(1f)
    val pad = h * 0.14f
    val dx = w.toFloat() / (valores.size - 1)
    fun y(v: Float) = h - pad - (v - min) / rango * (h - 2 * pad)

    val linea = Path().apply {
        moveTo(0f, y(valores[0]))
        for (i in 1 until valores.size) lineTo(i * dx, y(valores[i]))
    }
    val relleno = Path(linea).apply {
        lineTo(w.toFloat(), h.toFloat())
        lineTo(0f, h.toFloat())
        close()
    }
    val pr = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0x66FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
    }
    c.drawPath(relleno, pr)
    val pl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = h * 0.045f
        color = 0xFFFFFFFF.toInt()
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    c.drawPath(linea, pl)
    val pt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt() }
    c.drawCircle((valores.size - 1) * dx - h * 0.04f, y(valores.last()), h * 0.07f, pt)
    return bmp
}

private class Vista(
    val sinDatos: Boolean,
    val emergencia: Boolean,
    val sinConexion: Boolean,
    val viejo: Boolean,
    val titulo: String,
    val subtitulo: String,
    val emoji: String,
    val fondo: Int,
    val hora: String
) {
    val bloqueado get() = emergencia || sinConexion
    val problema get() = emergencia || sinConexion || viejo
}

private fun vista(d: DatosWidget, fondoNormal: Int, tituloOk: String, emojiOk: String): Vista {
    val sinDatos = d.ts == 0L
    val hora = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(d.ts))
    val viejo = !sinDatos && System.currentTimeMillis() - d.ts > 15 * 60_000L
    return when {
        sinDatos -> Vista(true, false, false, false, "Home Shield AI",
            "Abre la app para ver tu casa", "🏠", R.drawable.widget_fondo_neutro, hora)
        d.estado == 2 -> Vista(false, true, false, false, "PELIGRO",
            "Corte de emergencia", "🚨", R.drawable.widget_fondo_peligro, hora)
        d.estado == 1 -> Vista(false, false, true, false, "Sin conexión",
            "Revisa el Wi-Fi del módulo", "📡", R.drawable.widget_fondo_aviso, hora)
        viejo -> Vista(false, false, false, true, "Sin actualizar",
            "Última lectura a las $hora", "⏳", R.drawable.widget_fondo_aviso, hora)
        else -> Vista(false, false, false, false, tituloOk,
            "Todo en orden · $hora", emojiOk, fondoNormal, hora)
    }
}

@Composable
private fun Pastilla(etiqueta: String, valor: String, modifier: GlanceModifier) {
    Column(
        modifier = modifier
            .background(ImageProvider(R.drawable.widget_pastilla))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(
            valor,
            style = TextStyle(color = BLANCO, fontSize = 15.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(etiqueta, style = TextStyle(color = SUAVE, fontSize = 10.sp), maxLines = 1)
    }
}

@Composable
private fun Boton(texto: String, fondo: Int, accion: Action) {
    Text(
        texto,
        GlanceModifier
            .background(ImageProvider(fondo))
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .clickable(accion),
        style = TextStyle(color = BLANCO, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
private fun MensajeSinDatos(modifier: GlanceModifier, v: Vista) {
    Column(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            "${v.emoji} ${v.titulo}",
            style = TextStyle(color = BLANCO, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        )
        Text(v.subtitulo, style = TextStyle(color = SUAVE, fontSize = 12.sp))
    }
}

// ================================================================ widget 1: ESTADO

class HomeShieldWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(110.dp, 110.dp), DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val datos = leerDatosWidget(context)
        provideContent { ContenidoEstado(datos) }
    }
}

class HomeShieldWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HomeShieldWidget()
}

@Composable
private fun ContenidoEstado(d: DatosWidget) {
    val context = LocalContext.current
    val tam = LocalSize.current
    val ancho = tam.width >= 250.dp
    val alto = tam.height >= 180.dp
    val v = vista(d, R.drawable.widget_fondo_ok, "Casa protegida", "🛡️")
    val razon = if (d.presupuesto > 0f) d.gastoMes / d.presupuesto else 0f
    val anillo = bitmapAnillo(300, razon, colorRazon(razon))
    val raiz = GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(v.fondo))
        .padding(12.dp)
        .clickable(abrir(context, if (v.emergencia) "alertas" else "inicio"))

    if (v.sinDatos) {
        MensajeSinDatos(raiz, v)
        return
    }

    if (!ancho) {
        Column(raiz, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${v.emoji} ${if (v.problema) v.titulo else "Protegida"}",
                style = TextStyle(color = BLANCO, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            Spacer(GlanceModifier.height(4.dp))
            Box(GlanceModifier.size(64.dp), contentAlignment = Alignment.Center) {
                Image(ImageProvider(anillo), "Presupuesto usado", GlanceModifier.size(64.dp))
                Text(
                    "%.0f%%".format(Locale.US, razon * 100),
                    style = TextStyle(color = BLANCO, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                )
            }
            Spacer(GlanceModifier.height(3.dp))
            Text(
                "S/ %.2f hoy".format(Locale.US, d.gastoHoy),
                style = TextStyle(color = SUAVE, fontSize = 11.sp), maxLines = 1
            )
        }
        return
    }

    val lado = if (alto) 104.dp else 80.dp
    Row(raiz, verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.size(lado), contentAlignment = Alignment.Center) {
            Image(ImageProvider(anillo), "Presupuesto usado", GlanceModifier.size(lado))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "%.0f%%".format(Locale.US, razon * 100),
                    style = TextStyle(color = BLANCO, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                )
                Text("presupuesto", style = TextStyle(color = SUAVE, fontSize = 9.sp))
            }
        }
        Spacer(GlanceModifier.width(12.dp))
        Column(GlanceModifier.defaultWeight()) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${v.emoji} ${v.titulo}",
                    GlanceModifier.defaultWeight(),
                    style = TextStyle(color = BLANCO, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    "↻",
                    GlanceModifier.padding(4.dp).clickable(actionRunCallback<RefrescarAccion>()),
                    style = TextStyle(color = SUAVE, fontSize = 16.sp)
                )
            }
            Text(
                "%.0f W".format(Locale.US, d.potencia),
                style = TextStyle(color = BLANCO, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Pastilla(
                    "Hoy", "S/ %.2f".format(Locale.US, d.gastoHoy),
                    GlanceModifier.defaultWeight().clickable(abrir(context, "consumo"))
                )
                Spacer(GlanceModifier.width(6.dp))
                Pastilla(
                    "Tablero", "%.1f °C".format(Locale.US, d.tempTablero),
                    GlanceModifier.defaultWeight().clickable(abrir(context, "inicio"))
                )
            }
            if (alto) {
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    if (razon >= 1f) "Te pasaste S/ %.2f".format(Locale.US, d.gastoMes - d.presupuesto)
                    else "Te quedan S/ %.2f de S/ %.0f".format(
                        Locale.US, d.presupuesto - d.gastoMes, d.presupuesto
                    ),
                    style = TextStyle(color = SUAVE, fontSize = 11.sp)
                )
            }
        }
    }
}

// ================================================================ widget 2: CONSUMO

class ConsumoWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val datos = leerDatosWidget(context)
        provideContent { ContenidoConsumo(datos) }
    }
}

class ConsumoWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ConsumoWidget()
}

@Composable
private fun ContenidoConsumo(d: DatosWidget) {
    val context = LocalContext.current
    val alto = LocalSize.current.height >= 180.dp
    val v = vista(d, R.drawable.widget_fondo_consumo, "Consumo en vivo", "⚡")
    val raiz = GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(v.fondo))
        .padding(12.dp)
        .clickable(abrir(context, if (v.emergencia) "alertas" else "consumo"))

    if (v.sinDatos) {
        MensajeSinDatos(raiz, v)
        return
    }

    val razon = if (d.presupuesto > 0f) d.gastoMes / d.presupuesto else 0f
    val grafico = bitmapLinea(600, 240, d.historial)

    Column(raiz) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(
                    if (v.problema) "${v.emoji} ${v.titulo}" else "⚡ Consumo en vivo",
                    style = TextStyle(color = SUAVE, fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Text(
                    "%.0f W".format(Locale.US, d.potencia),
                    style = TextStyle(color = BLANCO, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                )
                Text(
                    "Hoy S/ %.2f".format(Locale.US, d.gastoHoy),
                    style = TextStyle(color = SUAVE, fontSize = 12.sp)
                )
            }
            Image(
                ImageProvider(grafico), "Gráfica de tu consumo reciente",
                GlanceModifier.size(150.dp, 64.dp)
            )
        }
        if (alto) {
            Spacer(GlanceModifier.height(12.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Pastilla("Este mes", "S/ %.2f".format(Locale.US, d.gastoMes), GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                Pastilla("Presupuesto", "%.0f %%".format(Locale.US, razon * 100), GlanceModifier.defaultWeight())
                Spacer(GlanceModifier.width(6.dp))
                Pastilla("Tablero", "%.1f °C".format(Locale.US, d.tempTablero), GlanceModifier.defaultWeight())
            }
        }
    }
}

// ================================================================ widget 3: CONTROL RÁPIDO

class ControlWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(DpSize(250.dp, 110.dp), DpSize(250.dp, 200.dp))
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val datos = leerDatosWidget(context)
        provideContent { ContenidoControl(datos) }
    }
}

class ControlWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ControlWidget()
}

@Composable
private fun ContenidoControl(d: DatosWidget) {
    val context = LocalContext.current
    val alto = LocalSize.current.height >= 180.dp
    val v = vista(d, R.drawable.widget_fondo_control, "Control rápido", "🏠")
    val ahora = System.currentTimeMillis()
    val raiz = GlanceModifier
        .fillMaxSize()
        .background(ImageProvider(v.fondo))
        .padding(12.dp)

    if (v.sinDatos) {
        MensajeSinDatos(raiz.clickable(abrir(context, "inicio")), v)
        return
    }

    Column(raiz) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${v.emoji} ${v.titulo}",
                GlanceModifier.defaultWeight().clickable(abrir(context, if (v.emergencia) "alertas" else "control")),
                style = TextStyle(color = BLANCO, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 1
            )
            when {
                v.emergencia -> Boton("Ver alerta", R.drawable.widget_boton, abrir(context, "alertas"))
                !v.bloqueado && d.dispositivos.any { it.encendido } ->
                    Boton("Apagar todo", R.drawable.widget_boton_peligro, actionRunCallback<ApagarTodoAccion>())
            }
        }
        Spacer(GlanceModifier.height(8.dp))

        if (d.dispositivos.isEmpty()) {
            Text("Aún no hay dispositivos", style = TextStyle(color = SUAVE, fontSize = 12.sp))
        } else {
            d.dispositivos.take(if (alto) 8 else 4).chunked(4).forEach { fila ->
                Row(GlanceModifier.fillMaxWidth()) {
                    fila.forEachIndexed { j, disp ->
                        val armado = d.armadoId == disp.id && ahora - d.armadoTs < VENTANA_CONFIRMAR_MS
                        Ficha(disp, armado, v.bloqueado, alto, GlanceModifier.defaultWeight())
                        if (j < fila.size - 1) Spacer(GlanceModifier.width(8.dp))
                    }
                    repeat(4 - fila.size) {
                        Spacer(GlanceModifier.width(8.dp))
                        Spacer(GlanceModifier.defaultWeight())
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun Ficha(
    d: DispWidget,
    armado: Boolean,
    bloqueado: Boolean,
    grande: Boolean,
    modifier: GlanceModifier
) {
    val encendido = !bloqueado && d.encendido
    val fondo = when {
        bloqueado -> R.drawable.widget_tile_off
        armado -> R.drawable.widget_tile_armado
        encendido -> R.drawable.widget_tile_on
        else -> R.drawable.widget_tile_off
    }
    val oscuro = !bloqueado && (armado || encendido)
    val texto = cp(if (oscuro) Color(0xFF06403F) else Color.White)
    val suave = cp(if (oscuro) Color(0xFF0B5A52) else Color(0xCCFFFFFF))
    val estado = when {
        bloqueado -> "Bloqueado"
        armado -> "¿Seguro?"
        d.encendido -> "Encendido"
        else -> "Apagado"
    }
    var mod = modifier
        .background(ImageProvider(fondo))
        .padding(horizontal = 4.dp, vertical = if (grande) 10.dp else 6.dp)
    if (!bloqueado) {
        mod = mod.clickable(
            actionRunCallback<AlternarDispositivoAccion>(actionParametersOf(ClaveDispositivo to d.id))
        )
    }
    Column(modifier = mod, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji(d.tipo), style = TextStyle(fontSize = if (grande) 26.sp else 22.sp))
        Text(
            d.nombre,
            style = TextStyle(color = texto, fontSize = 11.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(estado, style = TextStyle(color = suave, fontSize = 10.sp), maxLines = 1)
    }
}