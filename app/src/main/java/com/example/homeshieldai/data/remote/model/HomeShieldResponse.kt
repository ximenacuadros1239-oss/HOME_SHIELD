package com.example.homeshieldai.data.remote.model

// Respuesta principal de la API
data class HomeShieldResponse(
    val success: Boolean = false,
    val disponible: Boolean = false,
    val fecha: String? = null,
    val datos: DatosSensoresDto? = null,
    val anomalias: AnomaliaDto? = null,
    val predicciones: PrediccionDto? = null,
    val estadisticas: EstadisticasConsumoDto? = null,
    val consumoPorHoras: ConsumoPorHorasDto? = null
)

// Mediciones y estado del sistema
data class DatosSensoresDto(
    val ambiente: Double? = null,
    val tablero: Double? = null,
    val voltaje: Double? = null,
    val corriente: Double? = null,
    val potencia: Double? = null,
    val energia: Double? = null,
    val costo: Double? = null,
    val estado: String? = null,
    val rele: String? = null,
    val tarifa: Double? = null,
    val conexion: String? = null,
    val modo: String? = null,
    val alertas: List<AlertaDto>? = null,
    val consumoSimulado: Boolean? = null,
    val ultimaActualizacion: String? = null,
    val alerta: String? = null
)

// Historial de alertas
data class AlertaDto(
    val fecha: String? = null,
    val nivel: String? = null,
    val titulo: String? = null,
    val sensor: String? = null,
    val temperatura: Double? = null
)

// Detección de anomalías mediante Mahalanobis
data class AnomaliaDto(
    val algoritmo: String? = null,
    val estado: String? = null,
    val anomalia: Boolean? = null,
    val ambiente: Double? = null,
    val tablero: Double? = null,
    val distancia: Double? = null,
    val umbral: Double? = null,
    val muestras: Int? = null,
    val mensaje: String? = null,
    val fecha: String? = null
)

// Predicción mediante regresión lineal
data class PrediccionDto(
    val algoritmo: String? = null,
    val modo: String? = null,
    val muestras: Int? = null,
    val r2: Double? = null,
    val tarifa: Double? = null,
    val consumoHora: Double? = null,
    val consumoDia: Double? = null,
    val consumoMes: Double? = null,
    val costoHora: Double? = null,
    val costoDia: Double? = null,
    val costoMes: Double? = null,
    val fecha: String? = null
)

data class EstadisticasConsumoDto(
    val modo: String? = null,
    val fecha: String? = null,
    val energiaHoy: Double? = null,
    val energiaAyer: Double? = null,
    val energiaSemana: Double? = null,
    val energiaMes: Double? = null,
    val diasRegistradosSemana: Int? = null,
    val diasRegistradosMes: Int? = null,
    val historial: List<ConsumoDiarioDto>? = null
)

data class ConsumoDiarioDto(
    val fecha: String? = null,
    val energia: Double? = null,
    val registros: Int? = null
)

data class ConsumoPorHorasDto(
    val fecha: String? = null,
    val modo: String? = null,
    val historial: List<ConsumoHoraDto>? = null
)

data class ConsumoHoraDto(
    val hora: Int? = null,
    val energia: Double? = null,
    val registros: Int? = null
)