package com.example.homeshieldai

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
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
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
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

// ---------------------------------------------------------------- datos

data class DispWidget(val id: Int, val nombre: String, val encendido: Boolean)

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
        lista.put(JSONObject().put("id", it.id).put("n", it.nombre).put("on", it.encendido))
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
        .apply()
}

fun leerDatosWidget(context: Context): DatosWidget {
    val p = prefs(context)
    val disp = runCatching {
        val arr = JSONArray(p.getString("disp", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            DispWidget(o.getInt("id"), o.getString("n"), o.getBoolean("on"))
        }
    }.getOrDefault(emptyList())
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

// ---------------------------------------------------------------- acciones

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
            disp.encendido -> {                       // apagar: un solo toque
                encolarComando(context, "toggle", id, false)
                marcar(false)
                limpiarArmado(context)
            }
            d.armadoId == id && ahora - d.armadoTs < VENTANA_CONFIRMAR_MS -> {   // 2.º toque
                encolarComando(context, "toggle", id, true)
                marcar(true)
                limpiarArmado(context)
            }
            else -> guardarArmado(context, id, ahora)  // 1.er toque: pedir confirmación
        }
        HomeShieldWidget().updateAll(context)
    }
}

class ApagarTodoAccion : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val d = leerDatosWidget(context)
        if (d.estado == 1) return
        encolarComando(context, "todo_off")
        guardarDatosWidget(context, d.copy(dispositivos = d.dispositivos.map { it.copy(encendido = false) }))
        limpiarArmado(context)
        HomeShieldWidget().updateAll(context)
    }
}

class RefrescarAccion : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        limpiarArmado(context)
        HomeShieldWidget().updateAll(context)
    }
}

// ---------------------------------------------------------------- widget

class HomeShieldWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(
        setOf(
            DpSize(110.dp, 110.dp),
            DpSize(250.dp, 110.dp),
            DpSize(250.dp, 200.dp)
        )
    )

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val datos = leerDatosWidget(context)
        provideContent { ContenidoWidget(datos) }
    }
}

class HomeShieldWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HomeShieldWidget()
}

private fun cp(c: Color) = ColorProvider(day = c, night = c)

/** Cada destino lleva su propia «acción» para que Android no mezcle los PendingIntent. */
private fun abrir(context: Context, destino: String): Action = actionStartActivity(
    Intent(context, MainActivity::class.java).apply {
        action = "com.example.homeshieldai.ABRIR_${destino.uppercase()}"
        putExtra("destino", destino)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }
)

@Composable
private fun ContenidoWidget(d: DatosWidget) {
    val context = LocalContext.current
    val tam = LocalSize.current
    val ancho = tam.width >= 250.dp
    val alto = tam.height >= 180.dp
    val ahora = System.currentTimeMillis()
    val hora = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(d.ts))

    val sinDatos = d.ts == 0L
    val emergencia = !sinDatos && d.estado == 2
    val sinConexion = !sinDatos && d.estado == 1
    val viejo = !sinDatos && ahora - d.ts > 15 * 60_000L
    val bloqueado = emergencia || sinConexion

    val titulo: String
    val subtitulo: String
    val fondo: Int
    when {
        sinDatos -> {
            titulo = "Home Shield AI"; subtitulo = "Abre la app para ver tu casa"
            fondo = R.drawable.widget_fondo_neutro
        }
        emergencia -> {
            titulo = "PELIGRO"; subtitulo = "Corte de emergencia"
            fondo = R.drawable.widget_fondo_peligro
        }
        sinConexion -> {
            titulo = "Sin conexión"; subtitulo = "Revisa el Wi-Fi del módulo"
            fondo = R.drawable.widget_fondo_aviso
        }
        viejo -> {
            titulo = "Sin actualizar"; subtitulo = "Última lectura a las $hora"
            fondo = R.drawable.widget_fondo_aviso
        }
        else -> {
            titulo = if (ancho) "Casa protegida" else "Protegida"
            subtitulo = "Todo en orden · $hora"
            fondo = R.drawable.widget_fondo_ok
        }
    }

    val blanco = cp(Color.White)
    val suave = cp(Color(0xCCFFFFFF))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(fondo))
            .padding(12.dp)
    ) {
        // ---- Cabecera
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (ancho) {
                Image(
                    ImageProvider(R.drawable.ic_w_shield), null,
                    GlanceModifier.size(26.dp), colorFilter = ColorFilter.tint(blanco)
                )
                Spacer(GlanceModifier.width(8.dp))
            }
            Column(
                GlanceModifier.defaultWeight()
                    .clickable(abrir(context, if (emergencia) "alertas" else "inicio"))
            ) {
                Text(
                    titulo,
                    style = TextStyle(
                        color = blanco, fontSize = if (ancho) 17.sp else 14.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    maxLines = 1
                )
                if (ancho) Text(subtitulo, style = TextStyle(color = suave, fontSize = 12.sp), maxLines = 1)
            }
            if (ancho) {
                Image(
                    ImageProvider(R.drawable.ic_w_refresh), "Actualizar",
                    GlanceModifier.size(30.dp).padding(5.dp)
                        .clickable(actionRunCallback<RefrescarAccion>()),
                    colorFilter = ColorFilter.tint(suave)
                )
            }
        }

        if (sinDatos) return@Column

        // ---- Métricas
        Spacer(GlanceModifier.height(8.dp))
        Row(GlanceModifier.fillMaxWidth()) {
            Pastilla(
                "Consumo", "%.0f W".format(Locale.US, d.potencia),
                GlanceModifier.defaultWeight().clickable(abrir(context, "consumo"))
            )
            if (ancho) {
                Spacer(GlanceModifier.width(6.dp))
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
        }

        if (!alto) return@Column

        // ---- Presupuesto
        if (d.presupuesto > 0f) {
            val razon = d.gastoMes / d.presupuesto
            Spacer(GlanceModifier.height(10.dp))
            Column(GlanceModifier.fillMaxWidth().clickable(abrir(context, "consumo"))) {
                Row(GlanceModifier.fillMaxWidth()) {
                    Text(
                        "Presupuesto del mes",
                        GlanceModifier.defaultWeight(),
                        style = TextStyle(color = blanco, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        "%.0f %%".format(Locale.US, razon * 100),
                        style = TextStyle(color = blanco, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    )
                }
                Spacer(GlanceModifier.height(4.dp))
                LinearProgressIndicator(
                    progress = razon.coerceIn(0f, 1f),
                    modifier = GlanceModifier.fillMaxWidth(),
                    color = cp(Color.White),
                    backgroundColor = cp(Color(0x33FFFFFF))
                )
                Spacer(GlanceModifier.height(3.dp))
                Text(
                    if (razon >= 1f) "Te pasaste S/ %.2f".format(Locale.US, d.gastoMes - d.presupuesto)
                    else "Te quedan S/ %.2f de S/ %.0f".format(
                        Locale.US, d.presupuesto - d.gastoMes, d.presupuesto
                    ),
                    style = TextStyle(color = suave, fontSize = 11.sp)
                )
            }
        }

        // ---- Dispositivos
        Spacer(GlanceModifier.height(10.dp))
        if (emergencia) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Dispositivos apagados por seguridad",
                    GlanceModifier.defaultWeight(),
                    style = TextStyle(color = blanco, fontSize = 12.sp)
                )
                Boton("Ver alerta", R.drawable.widget_boton, abrir(context, "alertas"))
            }
        } else {
            val hayEncendidos = d.dispositivos.any { it.encendido }
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Dispositivos",
                    GlanceModifier.defaultWeight(),
                    style = TextStyle(color = blanco, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                )
                if (hayEncendidos && !bloqueado) {
                    Boton("Apagar todo", R.drawable.widget_boton_peligro,
                        actionRunCallback<ApagarTodoAccion>())
                }
            }
            Spacer(GlanceModifier.height(4.dp))
            if (d.dispositivos.isEmpty()) {
                Text("Aún no hay dispositivos", style = TextStyle(color = suave, fontSize = 11.sp))
            }
            d.dispositivos.take(3).forEach { disp ->
                val armado = d.armadoId == disp.id && ahora - d.armadoTs < VENTANA_CONFIRMAR_MS
                FilaDisp(disp, armado, bloqueado)
                Spacer(GlanceModifier.height(4.dp))
            }
            if (d.dispositivos.size > 3) {
                Text(
                    "+${d.dispositivos.size - 3} más · ver en la app",
                    GlanceModifier.clickable(abrir(context, "control")),
                    style = TextStyle(color = suave, fontSize = 11.sp)
                )
            }
        }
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
            style = TextStyle(color = cp(Color.White), fontSize = 15.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(
            etiqueta,
            style = TextStyle(color = cp(Color(0xCCFFFFFF)), fontSize = 10.sp),
            maxLines = 1
        )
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
        style = TextStyle(color = cp(Color.White), fontSize = 12.sp, fontWeight = FontWeight.Bold)
    )
}

@Composable
private fun FilaDisp(d: DispWidget, armado: Boolean, bloqueado: Boolean) {
    val fondo = when {
        armado -> R.drawable.widget_fila_armado
        d.encendido -> R.drawable.widget_fila_on
        else -> R.drawable.widget_fila_off
    }
    val estado = when {
        armado -> "¿Encender? Toca otra vez"
        d.encendido -> "Encendido"
        else -> "Apagado"
    }
    var mod = GlanceModifier
        .fillMaxWidth()
        .background(ImageProvider(fondo))
        .padding(horizontal = 10.dp, vertical = 7.dp)
    if (!bloqueado) {
        mod = mod.clickable(
            actionRunCallback<AlternarDispositivoAccion>(actionParametersOf(ClaveDispositivo to d.id))
        )
    }
    Row(modifier = mod, verticalAlignment = Alignment.CenterVertically) {
        Image(
            ImageProvider(R.drawable.ic_w_power), null,
            GlanceModifier.size(18.dp),
            colorFilter = ColorFilter.tint(cp(if (d.encendido) Color.White else Color(0x99FFFFFF)))
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            d.nombre,
            GlanceModifier.defaultWeight(),
            style = TextStyle(color = cp(Color.White), fontSize = 13.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
        Text(estado, style = TextStyle(color = cp(Color(0xCCFFFFFF)), fontSize = 11.sp), maxLines = 1)
    }
}