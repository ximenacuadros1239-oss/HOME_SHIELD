package com.example.homeshieldai.data.remote

import com.example.homeshieldai.data.remote.model.HomeShieldResponse
import retrofit2.http.GET

interface HomeShieldApi {

    @GET("api/homeshield/datos")
    suspend fun obtenerDatos(): HomeShieldResponse

}
