package com.example.data.mapbox

import com.example.BuildConfig

object MapboxConfig {
    private const val PLACEHOLDER = "MAPBOX_PUBLIC_TOKEN_DEFAULT_VALUE"
    const val LIGHT_STYLE_ID = "streets-v12"
    const val DARK_STYLE_ID = "navigation-night-v1"
    const val TILE_SIZE_PX = 512

    val publicToken: String
        get() = BuildConfig.MAPBOX_PUBLIC_TOKEN.trim()

    val isConfigured: Boolean
        get() {
            val token = publicToken
            return token.isNotEmpty() && token != PLACEHOLDER && token.startsWith("pk.")
        }

    fun tileUrl(z: Int, x: Int, y: Int, darkTheme: Boolean): String {
        val styleId = if (darkTheme) DARK_STYLE_ID else LIGHT_STYLE_ID
        return "https://api.mapbox.com/styles/v1/mapbox/$styleId/tiles/$TILE_SIZE_PX/$z/$x/$y@2x?access_token=$publicToken"
    }
}
