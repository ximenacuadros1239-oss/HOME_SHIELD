package com.example.homeshieldai.data.auth

class SinSesionException : Exception(
    "No hay un usuario autenticado"
)

class TokenNoDisponibleException : Exception(
    "No se pudo obtener el token de Firebase"
)
