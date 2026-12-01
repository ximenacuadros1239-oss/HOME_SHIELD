package com.example.homeshieldai.data.auth

import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.tasks.await

class FirebaseTokenProvider(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance()
) {

    suspend fun obtenerToken(
        forzarRenovacion: Boolean = false
    ): String {

        val usuario = auth.currentUser
            ?: throw SinSesionException()

        val resultado = usuario
            .getIdToken(forzarRenovacion)
            .await()

        return resultado.token
            ?: throw TokenNoDisponibleException()
    }
}
