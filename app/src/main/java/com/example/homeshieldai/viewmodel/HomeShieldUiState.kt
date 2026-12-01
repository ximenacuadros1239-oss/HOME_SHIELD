package com.example.homeshieldai.viewmodel

import com.example.homeshieldai.data.remote.TipoError
import com.example.homeshieldai.data.remote.model.HomeShieldResponse

data class HomeShieldUiState(

    val isLoading: Boolean = false,

    val isRefreshing: Boolean = false,

    val respuesta: HomeShieldResponse? = null,

    val error: String? = null,

    val tipoError: TipoError? = null,

    val ultimaConsulta: Long? = null

) {

    val tieneDatos: Boolean
        get() = respuesta?.datos != null

    val esp32Conectado: Boolean
        get() = respuesta?.datos?.conexion
            .equals("ONLINE", ignoreCase = true)

    val consumoSimulado: Boolean
        get() = respuesta?.datos?.consumoSimulado == true

    val tieneAnomalia: Boolean
        get() = respuesta?.anomalias?.anomalia == true

    val tienePredicciones: Boolean
        get() = respuesta?.predicciones != null
}
