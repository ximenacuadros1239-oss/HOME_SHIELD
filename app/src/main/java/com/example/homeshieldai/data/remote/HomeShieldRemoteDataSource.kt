package com.example.homeshieldai.data.remote

import com.example.homeshieldai.data.auth.FirebaseTokenProvider
import com.example.homeshieldai.data.auth.SinSesionException
import com.example.homeshieldai.data.auth.TokenNoDisponibleException
import com.example.homeshieldai.data.remote.model.HomeShieldResponse
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLException

class HomeShieldRemoteDataSource(
    private val api: HomeShieldApi = RetrofitClient.api,
    private val tokenProvider: FirebaseTokenProvider =
        FirebaseTokenProvider()
) {

    suspend fun obtenerDatos(): ApiResult<HomeShieldResponse> {

        return try {

            val respuesta = try {

                val token = tokenProvider.obtenerToken()

                api.obtenerDatos("Bearer $token")

            } catch (e: HttpException) {

                if (e.code() != 401) throw e

                // Renovar el token y reintentar una sola vez
                val nuevoToken = tokenProvider.obtenerToken(
                    forzarRenovacion = true
                )

                api.obtenerDatos("Bearer $nuevoToken")
            }

            when {
                !respuesta.success -> ApiResult.Error(
                    TipoError.ERROR_SERVIDOR,
                    "El servidor no pudo procesar la solicitud"
                )

                !respuesta.disponible || respuesta.datos == null ->
                    ApiResult.Error(
                        TipoError.SIN_DATOS,
                        "No hay mediciones disponibles"
                    )

                else -> ApiResult.Success(respuesta)
            }

        } catch (e: CancellationException) {
            throw e

        } catch (e: SinSesionException) {
            ApiResult.Error(
                TipoError.SIN_SESION,
                "Inicia sesión para continuar"
            )

        } catch (e: TokenNoDisponibleException) {
            ApiResult.Error(
                TipoError.NO_AUTENTICADO,
                "No se pudo verificar tu sesión"
            )

        } catch (e: FirebaseNetworkException) {
            ApiResult.Error(
                TipoError.SIN_CONEXION,
                "No se pudo conectar con Firebase"
            )

        } catch (e: FirebaseAuthException) {
            ApiResult.Error(
                TipoError.NO_AUTENTICADO,
                "No se pudo validar tu sesión"
            )

        } catch (e: HttpException) {
            when (e.code()) {
                401 -> ApiResult.Error(
                    TipoError.NO_AUTENTICADO,
                    "Tu sesión no pudo ser validada",
                    401
                )

                403 -> ApiResult.Error(
                    TipoError.NO_AUTORIZADO,
                    "No tienes acceso a Home Shield",
                    403
                )

                else -> ApiResult.Error(
                    TipoError.ERROR_SERVIDOR,
                    "Error al consultar el servidor",
                    e.code()
                )
            }

        } catch (e: SSLException) {
            ApiResult.Error(
                TipoError.ERROR_SSL,
                "No se pudo establecer una conexión segura"
            )

        } catch (e: SocketTimeoutException) {
            ApiResult.Error(
                TipoError.TIEMPO_AGOTADO,
                "El servidor tardó demasiado en responder"
            )

        } catch (e: IOException) {
            ApiResult.Error(
                TipoError.SIN_CONEXION,
                "Verifica tu conexión a Internet"
            )

        } catch (e: Exception) {
            ApiResult.Error(
                TipoError.DESCONOCIDO,
                "Ocurrió un error inesperado"
            )
        }
    }
}
