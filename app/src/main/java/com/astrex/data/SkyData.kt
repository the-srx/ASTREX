package com.astrex.data

import android.content.Context

/** Reads the three CSV files from app/src/main/assets. */
object SkyData {
    private fun readLines(ctx: Context, file: String): List<String> =
        ctx.assets.open(file).bufferedReader().use { it.readLines() }

    fun load(ctx: Context): SkyCatalog = CatalogParser.build(
        readLines(ctx, "stars.csv"),
        readLines(ctx, "constellations.csv"),
        readLines(ctx, "constellation_names.csv")
    )
}
