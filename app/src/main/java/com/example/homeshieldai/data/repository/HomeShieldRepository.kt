package com.example.homeshieldai.data.repository

import com.example.homeshieldai.data.remote.ApiResult
import com.example.homeshieldai.data.remote.HomeShieldRemoteDataSource
import com.example.homeshieldai.data.remote.model.HomeShieldResponse

class HomeShieldRepository(
    private val remoteDataSource: HomeShieldRemoteDataSource =
        HomeShieldRemoteDataSource()
) {

    suspend fun obtenerDatos(): ApiResult<HomeShieldResponse> {
        return remoteDataSource.obtenerDatos()
    }
}
