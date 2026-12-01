package com.example.homeshieldai.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.homeshieldai.data.remote.ApiResult
import com.example.homeshieldai.data.remote.TipoError
import com.example.homeshieldai.data.repository.HomeShieldRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

class HomeShieldViewModel(
    private val repository: HomeShieldRepository =
        HomeShieldRepository()
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        HomeShieldUiState()
    )

    val uiState: StateFlow<HomeShieldUiState> =
        _uiState.asStateFlow()

    private var consultaJob: Job? = null

    private var monitoreoJob: Job? = null

    private companion object {
        const val INTERVALO_ACTUALIZACION = 5000L
    }

    fun cargarDatos() {

        if (consultaJob?.isActive == true) return

        consultaJob = viewModelScope.launch {

            _uiState.update {
                it.copy(
                    isLoading = !it.tieneDatos,
                    isRefreshing = it.tieneDatos,
                    error = null,
                    tipoError = null
                )
            }

            when (val resultado = repository.obtenerDatos()) {

                is ApiResult.Success -> {

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            respuesta = resultado.data,
                            error = null,
                            tipoError = null,
                            ultimaConsulta =
                                System.currentTimeMillis()
                        )
                    }
                }

                is ApiResult.Error -> {

                    val errorAutenticacion =
                        resultado.tipo == TipoError.SIN_SESION ||
                                resultado.tipo == TipoError.NO_AUTENTICADO ||
                                resultado.tipo == TipoError.NO_AUTORIZADO

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            isRefreshing = false,
                            respuesta = if (errorAutenticacion)
                                null else it.respuesta,
                            ultimaConsulta = if (errorAutenticacion)
                                null else it.ultimaConsulta,
                            error = resultado.mensaje,
                            tipoError = resultado.tipo
                        )
                    }
                }
            }
        }
    }

    fun reintentar() {
        cargarDatos()
    }

    fun limpiarEstado() {

        detenerMonitoreo()

        _uiState.value = HomeShieldUiState()
    }

    fun iniciarMonitoreo() {

        if (monitoreoJob?.isActive == true) return

        monitoreoJob = viewModelScope.launch {

            while (isActive) {

                cargarDatos()

                consultaJob?.join()

                val tipoError = _uiState.value.tipoError

                if (
                    tipoError == TipoError.SIN_SESION ||
                    tipoError == TipoError.NO_AUTENTICADO ||
                    tipoError == TipoError.NO_AUTORIZADO
                ) {
                    break
                }

                delay(INTERVALO_ACTUALIZACION)
            }
        }
    }

    fun detenerMonitoreo() {

        monitoreoJob?.cancel()
        monitoreoJob = null

        consultaJob?.cancel()
        consultaJob = null

        _uiState.update {
            it.copy(
                isLoading = false,
                isRefreshing = false
            )
        }
    }
}
