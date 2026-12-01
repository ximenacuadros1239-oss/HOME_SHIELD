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
            ?: throw IllegalStateException(
                "No hay un usuario autenticado"
            )

        val resultado = usuario
            .getIdToken(forzarRenovacion)
            .await()

        return resultado.token
            ?: throw IllegalStateException(
                "No se pudo obtener el token de Firebase"
            )
    }
}
