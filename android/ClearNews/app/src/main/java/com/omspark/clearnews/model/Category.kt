package com.omspark.clearnews.model

import kotlinx.serialization.Serializable

/** A tab. The first is "all", named Today; the second is "latest". */
@Serializable
data class Category(
    val id: String,
    val name: String,
)

const val TODAY = "all"
const val LATEST = "latest"
