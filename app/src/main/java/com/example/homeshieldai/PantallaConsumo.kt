package com.example.homeshieldai

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.homeshieldai.ui.theme.*
import java.util.Locale
import java.time.LocalDate
import java.time.ZoneId

data class Periodo(
    val nombre: String,
    val tituloGrafico: String,
    val etiquetas: List<String>,
    val valores: List<Double?>
)

val periodos = listOf(
    Periodo(
        "Día",
        "Gasto por horas (S/)",
        listOf("0h", "4h", "8h", "12h", "16h", "20h"),
        emptyList()
    ),
    Periodo(
        "Semana",
        "Gasto diario (S/)",
        emptyList(),
        emptyList()
    ),
    Periodo(
        "Mes",
        "Gasto semanal (S/)",
        emptyList(),
        emptyList()
    )
)

private fun soles(v: Float) = "S/ " + "%.2f".format(Locale.US, v)

private fun obtenerPeriodo(
    seleccionado: Int,
    estado: EstadoSistema
): Periodo {

    val hoy = LocalDate.now(
        ZoneId.of("America/Lima")
    )

    fun calcularCosto(energia: Double?): Double? {
        return energia?.let {
            it * estado.tarifa * (1 + estado.igv)
        }
    }

    val historial = estado.historialConsumo.toList()

    return when (seleccionado) {

        0 -> {
            val horas = listOf(0, 4, 8, 12, 16, 20)

            periodos[0].copy(
                valores = horas.map { hora ->
                    calcularCosto(
                        estado.historialPorHoras
                            .find { it.hora == hora }
                            ?.energia
                    )
                }
            )
        }

        1 -> {
            val fechas = (6 downTo 0).map {
                hoy.minusDays(it.toLong())
            }

            periodos[1].copy(
                etiquetas = fechas.map {
                    "${it.dayOfMonth}/${it.monthValue}"
                },
                valores = fechas.map { fecha ->
                    calcularCosto(
                        historial.find {
                            it.fecha == fecha.toString()
                        }?.energia
                    )
                }
            )
        }

        else -> {
            val semanas = (1..5).map { semana ->
                historial.filter { registro ->
                    val fecha = runCatching {
                        LocalDate.parse(registro.fecha)
                    }.getOrNull()

                    fecha != null &&
                            fecha.year == hoy.year &&
                            fecha.month == hoy.month &&
                            !fecha.isAfter(hoy) &&
                            ((fecha.dayOfMonth - 1) / 7 + 1) == semana
                }
            }

            periodos[2].copy(
                etiquetas = (1..5).map { "Sem $it" },
                valores = semanas.map { registros ->
                    val energias = registros.mapNotNull {
                        it.energia
                    }

                    if (energias.isEmpty()) null
                    else calcularCosto(energias.sum())
                }
            )
        }
    }
}

@Composable
fun PantallaConsumo(estado: EstadoSistema) {
    var seleccionado by remember { mutableIntStateOf(2) }
    val periodo = obtenerPeriodo(seleccionado, estado)

    val gasto = when (seleccionado) {
        0 -> estado.gastoHoy.toDouble()
            .takeIf { estado.estadisticasDisponibles }

        1 -> estado.gastoSemana?.toDouble()

        else -> estado.gastoMes.toDouble()
            .takeIf { estado.estadisticasDisponibles }
    }
    val limite = when (seleccionado) {
        0 -> estado.presupuesto / 30.0
        1 -> estado.presupuesto * 7.0 / 30.0
        else -> estado.presupuesto.toDouble()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CabeceraPantalla("Consumo", "El ahorro de tu hogar", estado)
        Pestanas(seleccionado) { seleccionado = it }
        DialPresupuesto(gasto, limite)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MiniDato(Icons.Filled.Bolt, "%.1f kWh".format(Locale.US, estado.energiaMes),
                "Este mes", Modifier.weight(1f))
            MiniDato(Icons.Filled.CalendarToday, soles(estado.gastoHoy), "Hoy", Modifier.weight(1f))
            MiniDato(
                Icons.Filled.CalendarMonth,
                estado.gastoAyer?.let { soles(it) } ?: "—",
                "Ayer",
                Modifier.weight(1f)
            )
        }

        GraficoBarras(periodo.tituloGrafico, periodo.etiquetas, periodo.valores)

        // ----- Detalle del costo del mes -----
        TarjetaVidrio(modifier = Modifier.fillMaxWidth()) {
            Text("Detalle del costo del mes", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val energia = estado.costoEnergia(estado.energiaMes)
            val subtotal = energia + estado.cargoFijo + estado.alumbrado
            FilaCosto(
                "Energía (%.1f kWh × S/ %.3f)".format(Locale.US, estado.energiaMes, estado.tarifa),
                soles(energia)
            )
            FilaCosto("Cargo fijo", soles(estado.cargoFijo))
            FilaCosto("Alumbrado público", soles(estado.alumbrado))
            FilaCosto("IGV (%.0f %%)".format(Locale.US, estado.igv * 100), soles(subtotal * estado.igv))
            HorizontalDivider(color = Borde, modifier = Modifier.padding(vertical = 8.dp))
            Row {
                Text("Total estimado", style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f))
                Text(soles(estado.gastoMes), style = MaterialTheme.typography.titleMedium, color = Menta)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "Estimación basada en el consumo simulado registrado y tu tarifa eléctrica.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextoSecundario
            )
            HorizontalDivider(
                color = Borde,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    Icons.Filled.TrendingUp,
                    contentDescription = null,
                    tint = Menta
                )

                Text(
                    "Proyección inteligente",
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Spacer(Modifier.height(8.dp))

            val prediccion = estado.resultadoPrediccion
            val consumoProyectado = prediccion?.consumoMes

            if (consumoProyectado != null) {

                val costoProyectado =
                    consumoProyectado * estado.tarifa *
                            (1 + estado.igv)

                FilaCosto(
                    "Consumo en 30 días",
                    "%.2f kWh".format(Locale.US, consumoProyectado)
                )

                FilaCosto(
                    "Costo de energía proyectado",
                    "S/ %.2f".format(Locale.US, costoProyectado)
                )

                Spacer(Modifier.height(6.dp))

                Text(
                    "Proyección mediante regresión lineal basada " +
                            "en el historial de consumo simulado. " +
                            "No incluye cargos fijos.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario
                )

                if (!estado.dispositivoConectado) {
                    Text(
                        "Última proyección recibida",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Ambar
                    )
                }

            } else {
                Text(
                    "Proyección no disponible",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario
                )
            }
        }

        // ----- Tarifa -----
        if (!estado.tarifaConfigurada) {
            Text(
                "Configura tu tarifa en Ajustes para ver un costo más exacto.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ambar,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun FilaCosto(concepto: String, valor: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(concepto, style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f))
        Text(valor, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Pestanas(seleccionado: Int, onSeleccionar: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(50))
            .background(Superficie)
            .padding(4.dp)
    ) {
        periodos.forEachIndexed { i, p ->
            val activa = i == seleccionado
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (activa) Menta else Superficie)
                    .clickable { onSeleccionar(i) }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    p.nombre,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (activa) Fondo else TextoPrincipal
                )
            }
        }
    }
}

@Composable
fun DialPresupuesto(gasto: Double?, limite: Double) {
    val porcentaje = if (gasto != null && limite > 0) {
        (gasto / limite).toFloat().coerceIn(0f, 1f)
    } else {
        0f
    }
    val animado by animateFloatAsState(porcentaje, tween(800), label = "dial")
    val colorPista = SuperficieAlta
    val colorFin = if (porcentaje >= 1f) Peligro else if (porcentaje >= 0.85f) Ambar else Menta
    val colorInicio = colorFin.copy(alpha = 0.45f)

    Box(modifier = Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val grosor = 18.dp.toPx()
            val arco = Size(size.width - grosor, size.height - grosor)
            val origen = Offset(grosor / 2, grosor / 2)
            drawArc(
                color = colorPista, startAngle = -90f, sweepAngle = 360f,
                useCenter = false, topLeft = origen, size = arco,
                style = Stroke(width = grosor)
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(colorInicio, colorFin)),
                startAngle = -90f, sweepAngle = 360f * animado,
                useCenter = false, topLeft = origen, size = arco,
                style = Stroke(width = grosor, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(Icons.Filled.AccountBalanceWallet, null, tint = Menta)
            Text(
                gasto?.let {
                    "S/ " + "%.2f".format(Locale.US, it)
                } ?: "—",
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 34.sp)
            )
            Text(
                "de S/ " + "%.2f".format(Locale.US, limite),
                style = MaterialTheme.typography.bodyLarge,
                color = TextoSecundario
            )
        }
    }
    if (gasto != null && limite > 0) {
        val restante = limite - gasto

        Text(
            if (restante >= 0)
                "Te quedan S/ %.2f de tu presupuesto"
                    .format(Locale.US, restante)
            else
                "Superaste tu presupuesto por S/ %.2f"
                    .format(Locale.US, -restante),
            style = MaterialTheme.typography.labelLarge,
            color = colorFin
        )

        Text(
            "Usaste el ${(gasto / limite * 100).toInt()} % de lo que planeaste gastar",
            style = MaterialTheme.typography.bodyMedium,
            color = TextoSecundario
        )
    } else {
        Text(
            "Información no disponible",
            style = MaterialTheme.typography.labelLarge,
            color = TextoSecundario
        )
    }
}

@Composable
fun MiniDato(icono: ImageVector, valor: String, etiqueta: String, modifier: Modifier = Modifier) {
    TarjetaVidrio(modifier = modifier) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Icon(icono, null, tint = Menta)
        }
        Spacer(Modifier.height(6.dp))
        Text(
            valor, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.titleMedium
        )
        Text(
            etiqueta, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = TextoSecundario
        )
    }
}

@Composable
fun GraficoBarras(
    titulo: String,
    etiquetas: List<String>,
    valores: List<Double?>
) {
    val maximo = (
            valores.filterNotNull().maxOrNull() ?: 0.0
            ).coerceAtLeast(0.000001)
    TarjetaVidrio(modifier = Modifier.fillMaxWidth()) {
        Text(titulo, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(150.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom
        ) {
            valores.forEachIndexed { i, v ->
                Column(
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        v?.let { "%.2f".format(Locale.US, it) } ?: "—",
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height((90 * ((v ?: 0.0) / maximo)).dp)
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(Brush.verticalGradient(listOf(Menta, MentaOscuro)))
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        etiquetas[i],
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp),
                        color = TextoSecundario
                    )
                }
            }
        }
    }
}