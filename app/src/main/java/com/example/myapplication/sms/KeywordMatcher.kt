package com.example.myapplication.sms

fun matchKeywords(body: String, keywords: List<String>): List<String> {
    if (body.isBlank()) return emptyList()
    return keywords.asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() && body.contains(it, ignoreCase = true) }
        .distinctBy { it.lowercase() }
        .toList()
}
