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
import androidx.compose.material.icons.automirrored.filled.TrendingUp

data class Periodo(
    val nombre: String,
    val tituloGrafico: String,
    val etiquetas: List<String>,
    val valores: List<Double>
)

val periodos = listOf(
    Periodo("Día", "Gasto por horas (S/)",
        listOf("0h", "4h", "8h", "12h", "16h", "20h"),
        listOf(0.1, 0.2, 0.4, 0.6, 0.5, 0.3)),
    Periodo("Semana", "Gasto diario (S/)",
        listOf("Lun", "Mar", "Mié", "Jue", "Vie", "Sáb", "Dom"),
        listOf(1.8, 2.0, 2.4, 2.1, 1.7, 2.9, 2.3)),
    Periodo("Mes", "Gasto semanal (S/)",
        listOf("Sem 1", "Sem 2", "Sem 3", "Sem 4"),
        listOf(15.9, 16.4, 16.1, 16.6))
)

private fun soles(v: Float) = "S/ " + "%.2f".format(Locale.US, v)

@Composable
fun PantallaConsumo(estado: EstadoSistema) {
    if (estado.modoDemostracion) {
        PantallaConsumoDemo(estado)
    } else {
        PantallaConsumoServidor(estado)
    }
}

@Composable
private fun PantallaConsumoDemo(estado: EstadoSistema) {
    var seleccionado by remember { mutableIntStateOf(2) }
    val periodo = periodos[seleccionado]

    val gasto = when (seleccionado) {
        0 -> estado.gastoHoy.toDouble()
        1 -> estado.gastoMes * 7.0 / 30.0
        else -> estado.gastoMes.toDouble()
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
            MiniDato(Icons.Filled.CalendarMonth, "S/ 1.95", "Ayer", Modifier.weight(1f))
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
                "Estimación con tu consumo medido. Tu recibo puede incluir otros cargos.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextoSecundario
            )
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
private fun PantallaConsumoServidor(estado: EstadoSistema) {

    var seleccionado by remember { mutableIntStateOf(2) }

    val energia = estado.energiaAcumuladaServidor
    val costo = estado.costoAcumuladoServidor

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CabeceraPantalla(
            "Consumo",
            "El ahorro de tu hogar",
            estado
        )

        IndicadorSincronizacion(estado)

        Pestanas(seleccionado) {
            seleccionado = it
        }

        DialPresupuestoPendiente(estado.presupuesto.toDouble())

        // Mediciones eléctricas
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniDato(
                Icons.Filled.Bolt,
                if (estado.potenciaDisponible)
                    "%.0f W".format(Locale.US, estado.potencia)
                else "-- W",
                "Potencia est.",
                Modifier.weight(1f)
            )

            MiniDato(
                Icons.Filled.ElectricMeter,
                if (estado.voltajeDisponible)
                    "%.1f V".format(Locale.US, estado.voltaje)
                else "-- V",
                "Voltaje est.",
                Modifier.weight(1f)
            )

            MiniDato(
                Icons.Filled.ElectricalServices,
                if (estado.corrienteDisponible)
                    "%.2f A".format(Locale.US, estado.corriente)
                else "-- A",
                "Corriente est.",
                Modifier.weight(1f)
            )
        }

        // Valores acumulados
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniDato(
                Icons.Filled.Bolt,
                energia?.let {
                    "%.3f kWh".format(Locale.US, it)
                } ?: "-- kWh",
                "Energía estimada",
                Modifier.weight(1f)
            )

            MiniDato(
                Icons.Filled.Payments,
                costo?.let {
                    "S/ %.2f".format(Locale.US, it)
                } ?: "S/ --",
                "Costo acumulado est.",
                Modifier.weight(1f)
            )
        }

        // Historial pendiente de sincronización
        TarjetaVidrio(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                periodos[seleccionado].tituloGrafico,
                style = MaterialTheme.typography.titleMedium
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Filled.BarChart,
                    contentDescription = null,
                    tint = TextoSecundario,
                    modifier = Modifier.size(38.dp)
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    "Historial aún no disponible",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextoSecundario
                )
            }
        }

        TarjetaPrediccionConsumo(estado)

        // Información de tarifa
        TarjetaVidrio(
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "Detalle del costo estimado",
                style = MaterialTheme.typography.titleMedium
            )

            Spacer(Modifier.height(8.dp))

            FilaCosto(
                "Energía acumulada",
                energia?.let {
                    "%.3f kWh".format(Locale.US, it)
                } ?: "Sin datos"
            )

            FilaCosto(
                "Tarifa configurada",
                "S/ %.3f/kWh".format(
                    Locale.US,
                    estado.tarifa
                )
            )

            FilaCosto(
                "Cargo fijo",
                soles(estado.cargoFijo)
            )

            FilaCosto(
                "Alumbrado público",
                soles(estado.alumbrado)
            )

            FilaCosto(
                "IGV configurado",
                "%.0f %%".format(
                    Locale.US,
                    estado.igv * 100
                )
            )

            HorizontalDivider(
                color = Borde,
                modifier = Modifier.padding(vertical = 8.dp)
            )

            FilaCosto(
                "Costo de energía según tu tarifa",
                energia?.let {
                    "S/ %.2f".format(
                        Locale.US,
                        it * estado.tarifa
                    )
                } ?: "S/ --"
            )

            Spacer(Modifier.height(6.dp))

            Text(
                "El costo corresponde a la energía acumulada " +
                        "disponible, no al total de tu recibo mensual.",
                style = MaterialTheme.typography.bodySmall,
                color = TextoSecundario
            )
        }

        if (!estado.tarifaConfigurada) {
            Text(
                "Configura tu tarifa en Ajustes para obtener " +
                        "estimaciones personalizadas.",
                style = MaterialTheme.typography.bodyMedium,
                color = Ambar,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun DialPresupuestoPendiente(limite: Double) {

    val colorPista = SuperficieAlta

    Box(
        modifier = Modifier.size(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier.fillMaxSize()
        ) {
            val grosor = 18.dp.toPx()

            val arco = Size(
                size.width - grosor,
                size.height - grosor
            )

            val origen = Offset(
                grosor / 2,
                grosor / 2
            )

            drawArc(
                color = colorPista,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = origen,
                size = arco,
                style = Stroke(width = grosor)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Filled.AccountBalanceWallet,
                contentDescription = null,
                tint = Menta
            )

            Text(
                "S/ --",
                style = MaterialTheme.typography.displayLarge
                    .copy(fontSize = 34.sp)
            )

            Text(
                "de S/ %.2f".format(Locale.US, limite),
                style = MaterialTheme.typography.bodyLarge,
                color = TextoSecundario
            )
        }
    }

    Text(
        "Presupuesto mensual configurado",
        style = MaterialTheme.typography.labelLarge,
        color = Menta
    )

    Text(
        "Pendiente de sincronizar el gasto mensual",
        style = MaterialTheme.typography.bodyMedium,
        color = TextoSecundario
    )
}

@Composable
private fun TarjetaPrediccionConsumo(estado: EstadoSistema) {

    val prediccion = estado.prediccionServidor

    fun energiaValida(valor: Double?): Double? {
        return valor?.takeIf {
            it.isFinite() && it >= 0.0
        }
    }

    fun formatoEnergia(valor: Double?): String {
        return energiaValida(valor)?.let {
            "%.3f kWh".format(Locale.US, it)
        } ?: "Sin datos"
    }

    fun formatoCosto(valor: Double?): String {
        return energiaValida(valor)?.let {
            val costo = it * estado.tarifa

            if (costo.isFinite() && costo >= 0.0)
                "S/ %.2f".format(Locale.US, costo)
            else "Sin datos"
        } ?: "Sin datos"
    }

    TarjetaVidrio(
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.AutoMirrored.Filled.TrendingUp,
                contentDescription = null,
                tint = Menta
            )

            Spacer(Modifier.width(8.dp))

            Text(
                "Proyección de consumo",
                style = MaterialTheme.typography.titleMedium
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            "Regresión lineal",
            style = MaterialTheme.typography.bodySmall,
            color = TextoSecundario
        )

        Spacer(Modifier.height(12.dp))

        if (prediccion == null) {
            Text(
                "Esperando resultados del modelo predictivo.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextoSecundario
            )
        } else {

            Text(
                "Consumo proyectado",
                style = MaterialTheme.typography.labelLarge,
                color = Menta
            )

            FilaCosto(
                "Por hora",
                formatoEnergia(prediccion.consumoHora)
            )

            FilaCosto(
                "Por día",
                formatoEnergia(prediccion.consumoDia)
            )

            FilaCosto(
                "Por mes",
                formatoEnergia(prediccion.consumoMes)
            )

            HorizontalDivider(
                color = Borde,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            Text(
                "Costo proyectado",
                style = MaterialTheme.typography.labelLarge,
                color = Menta
            )

            FilaCosto(
                "Por hora",
                formatoCosto(prediccion.consumoHora)
            )

            FilaCosto(
                "Por día",
                formatoCosto(prediccion.consumoDia)
            )

            FilaCosto(
                "Por mes",
                formatoCosto(prediccion.consumoMes)
            )

            HorizontalDivider(
                color = Borde,
                modifier = Modifier.padding(vertical = 10.dp)
            )

            prediccion.muestras?.let {
                FilaCosto(
                    "Muestras del modelo",
                    it.toString()
                )
            }

            prediccion.r2
                ?.takeIf { it.isFinite() }
                ?.let {
                    FilaCosto(
                        "Coeficiente R²",
                        "%.3f".format(Locale.US, it)
                    )
                }

            prediccion.fecha?.let { fecha ->

                val fechaFormateada = runCatching {
                    formatoFecha(
                        java.time.Instant.parse(fecha)
                            .toEpochMilli()
                    )
                }.getOrDefault("Fecha no disponible")

                FilaCosto(
                    "Último análisis",
                    fechaFormateada
                )
            }

            if (estado.datosHistoricos ||
                !estado.dispositivoConectado
            ) {
                Spacer(Modifier.height(8.dp))

                Text(
                    "Última proyección disponible",
                    style = MaterialTheme.typography.bodySmall,
                    color = Ambar
                )
            }

            Spacer(Modifier.height(8.dp))

            Text(
                "Las proyecciones son estimaciones basadas " +
                        "en el modelo predictivo. Los costos no " +
                        "incluyen cargos adicionales del recibo.",
                style = MaterialTheme.typography.bodySmall,
                color = TextoSecundario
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
fun DialPresupuesto(gasto: Double, limite: Double) {
    val porcentaje = (gasto / limite).toFloat().coerceIn(0f, 1f)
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
                "S/ " + "%.2f".format(Locale.US, gasto),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 34.sp)
            )
            Text(
                "de S/ " + "%.2f".format(Locale.US, limite),
                style = MaterialTheme.typography.bodyLarge,
                color = TextoSecundario
            )
        }
    }
    val restante = limite - gasto
    Text(
        if (restante >= 0)
            "Te quedan S/ %.2f de tu presupuesto".format(Locale.US, restante)
        else
            "Superaste tu presupuesto por S/ %.2f".format(Locale.US, -restante),
        style = MaterialTheme.typography.labelLarge,
        color = colorFin
    )
    Text(
        "Usaste el ${(gasto / limite * 100).toInt()} % de lo que planeaste gastar",
        style = MaterialTheme.typography.bodyMedium,
        color = TextoSecundario
    )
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
fun GraficoBarras(titulo: String, etiquetas: List<String>, valores: List<Double>) {
    val maximo = valores.max()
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
                        "%.1f".format(Locale.US, v),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 11.sp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .width(18.dp)
                            .height((90 * (v / maximo)).dp)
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