package com.example.homeshieldai.data.remote

sealed interface ApiResult<out T> {

    data class Success<T>(
        val data: T
    ) : ApiResult<T>

    data class Error(
        val tipo: TipoError,
        val mensaje: String,
        val codigo: Int? = null
    ) : ApiResult<Nothing>
}

enum class TipoError {
    SIN_SESION,
    NO_AUTENTICADO,
    NO_AUTORIZADO,
    SIN_CONEXION,
    TIEMPO_AGOTADO,
    ERROR_SSL,
    ERROR_SERVIDOR,
    SIN_DATOS,
    DESCONOCIDO
}
