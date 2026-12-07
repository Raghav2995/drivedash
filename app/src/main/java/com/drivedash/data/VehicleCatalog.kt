package com.drivedash.data

import android.content.Context
import kotlinx.serialization.Serializable

@Serializable data class CatModel(val name: String, val from: Int, val to: Int)
@Serializable data class CatBrand(val name: String, val models: List<CatModel>)
@Serializable data class Catalog(val brands: List<CatBrand> = emptyList())

/**
 * Bundled STARTER list (brand / model / approximate production years for the Indian market).
 * It intentionally contains NO hard-coded mileage figures: optional personal/claimed sliders and a
 * source-labelled public owner-report lookup provide efficiency inputs when available. See README.
 */
object VehicleCatalog {
    fun load(ctx: Context): Catalog = runCatching {
        ctx.assets.open("vehicles.json").bufferedReader().use { AppJson.decodeFromString<Catalog>(it.readText()) }
    }.getOrDefault(Catalog())
}
