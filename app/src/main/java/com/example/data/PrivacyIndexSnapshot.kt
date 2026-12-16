package com.example.data

data class PrivacyIndexSnapshot(
    val smartTaggedMediaCount: Int,
    val embeddingCount: Int,
    val subjectClusterCount: Int,
    val ocrIndexedMediaCount: Int,
    val locatedMediaCount: Int
)
