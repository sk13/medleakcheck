package org.medleakcheck.record.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Persona(
    val id: String,
    val name: String,
    val insuranceId: String = "",
    val age: Int = 0,
    val city: String = "",
    val blurb: String = "",
    val tags: List<String> = emptyList(),
)

@Serializable
data class Patient(
    val id: String,
    val insuranceId: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val name: String = "",
    val sex: String = "",
    val birthDate: String = "",
    val age: Int = 0,
    val street: String = "",
    val postalCode: String = "",
    val city: String = "",
    val state: String = "",
    val email: String = "",
    val phone: String = "",
    val insurer: String = "",
)

@Serializable
data class AuthToken(val token: String, val patient: Patient)

@Serializable
data class DemoLoginRequest(val patientId: String)
