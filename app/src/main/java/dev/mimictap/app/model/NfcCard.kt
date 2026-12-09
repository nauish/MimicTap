package dev.mimictap.app.model

import java.util.UUID

data class NfcCard(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val uidHex: String,
    val muteTypeF: Boolean = false,
    val face: CardFaceStyle = CardFaceStyle(),
    val sortOrder: Int = 0,
    val createdAtMillis: Long = System.currentTimeMillis(),
)
