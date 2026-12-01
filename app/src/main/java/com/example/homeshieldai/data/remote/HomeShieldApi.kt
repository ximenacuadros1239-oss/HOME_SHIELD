package com.example.homeshieldai.data.remote

import com.example.homeshieldai.data.remote.model.HomeShieldResponse
import retrofit2.http.GET
import retrofit2.http.Header

interface HomeShieldApi {

    @GET("api/homeshield/datos")
    suspend fun obtenerDatos(
        @Header("Authorization") authorization: String
    ): HomeShieldResponse
}
