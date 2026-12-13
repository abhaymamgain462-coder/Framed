package com.example.data.model

data class FilmLookPreset(
    val id: String,
    val displayName: String,
    val subtitle: String,
    val accentHex: Long,
    val recipeBuilder: (dateStampText: String) -> EditRecipe
)

object FilmPresets {

    val allLooks: List<FilmLookPreset> = listOf(
        FilmLookPreset(
            id = "Original",
            displayName = "Original",
            subtitle = "Sensor Neutral",
            accentHex = 0xFF9E9EA8
        ) { stamp ->
            EditRecipe(lookId = "Original", dateStampText = stamp)
        },

        FilmLookPreset(
            id = "N1600",
            displayName = "N1600",
            subtitle = "High-ISO Night Stock",
            accentHex = 0xFF4ADE80
        ) { stamp ->
            EditRecipe(
                lookId = "N1600",
                exposure = 0.12f,
                contrast = 0.24f,
                highlights = -0.18f,
                shadows = 0.14f,
                blacks = -0.10f,
                fade = 0.18f,
                temperature = -0.16f,
                tint = 0.14f,
                saturation = -0.08f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 155f, saturation = 0.34f),
                    midtones = GradeWheel(hue = 190f, saturation = 0.12f),
                    highlights = GradeWheel(hue = 42f, saturation = 0.18f)
                ),
                toneCurves = ToneCurves(
                    luma = listOf(0.06f, 0.23f, 0.52f, 0.78f, 0.96f)
                ),
                grainAmount = 0.56f,
                grainSize = 1.85f,
                grainRoughness = 0.72f,
                halation = 0.42f,
                vignette = 0.28f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "P400",
            displayName = "P400",
            subtitle = "Warm Portrait Negative",
            accentHex = 0xFFF5B971
        ) { stamp ->
            EditRecipe(
                lookId = "P400",
                exposure = 0.15f,
                contrast = -0.06f,
                highlights = -0.22f,
                shadows = 0.20f,
                whites = 0.08f,
                fade = 0.12f,
                temperature = 0.18f,
                tint = 0.06f,
                saturation = 0.05f,
                hslChannels = defaultHslChannels().map {
                    when (it.band) {
                        HslColorBand.ORANGE.name -> it.copy(hue = 0.08f, saturation = -0.08f, luminance = 0.14f)
                        HslColorBand.GREEN.name -> it.copy(hue = -0.22f, saturation = -0.24f, luminance = -0.06f)
                        HslColorBand.BLUE.name -> it.copy(hue = -0.10f, saturation = -0.12f, luminance = 0.08f)
                        else -> it
                    }
                },
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 38f, saturation = 0.16f),
                    highlights = GradeWheel(hue = 48f, saturation = 0.22f)
                ),
                grainAmount = 0.26f,
                grainSize = 1.15f,
                grainRoughness = 0.40f,
                glow = 0.18f,
                halation = 0.14f,
                vignette = 0.12f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "RELIC",
            displayName = "RELIC",
            subtitle = "Expired Archival Slide",
            accentHex = 0xFFD99B52
        ) { stamp ->
            EditRecipe(
                lookId = "RELIC",
                exposure = -0.05f,
                contrast = 0.14f,
                highlights = -0.28f,
                shadows = 0.10f,
                fade = 0.34f,
                temperature = 0.32f,
                tint = 0.12f,
                saturation = -0.24f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 28f, saturation = 0.38f),
                    midtones = GradeWheel(hue = 44f, saturation = 0.24f),
                    highlights = GradeWheel(hue = 52f, saturation = 0.28f)
                ),
                toneCurves = ToneCurves(
                    luma = listOf(0.10f, 0.27f, 0.50f, 0.72f, 0.90f)
                ),
                grainAmount = 0.48f,
                grainSize = 1.65f,
                grainRoughness = 0.68f,
                lightLeakStyle = LightLeakStyle.AMBER_BURN.id,
                lightLeakIntensity = 0.22f,
                dustScratches = 0.32f,
                vignette = 0.36f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "MONO",
            displayName = "MONO",
            subtitle = "Silver Gelatin B&W",
            accentHex = 0xFFD4D4DC
        ) { stamp ->
            EditRecipe(
                lookId = "MONO",
                exposure = 0.04f,
                contrast = 0.42f,
                highlights = 0.12f,
                shadows = -0.18f,
                whites = 0.20f,
                blacks = -0.22f,
                fade = 0.08f,
                saturation = -1.0f,
                toneCurves = ToneCurves(
                    luma = listOf(0.02f, 0.19f, 0.51f, 0.81f, 0.99f)
                ),
                grainAmount = 0.42f,
                grainSize = 1.45f,
                grainRoughness = 0.58f,
                vignette = 0.24f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "CLEAN",
            displayName = "CLEAN",
            subtitle = "Editorial Daylight",
            accentHex = 0xFF93C5FD
        ) { stamp ->
            EditRecipe(
                lookId = "CLEAN",
                exposure = 0.10f,
                contrast = 0.08f,
                highlights = -0.14f,
                shadows = 0.18f,
                whites = 0.12f,
                blacks = -0.04f,
                temperature = -0.06f,
                tint = -0.02f,
                saturation = -0.04f,
                grainAmount = 0.08f,
                grainSize = 0.85f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "HARBOR",
            displayName = "HARBOR",
            subtitle = "Coastal Teal & Slate",
            accentHex = 0xFF38BDF8
        ) { stamp ->
            EditRecipe(
                lookId = "HARBOR",
                exposure = -0.04f,
                contrast = 0.16f,
                highlights = -0.16f,
                shadows = 0.12f,
                fade = 0.14f,
                temperature = -0.26f,
                tint = -0.08f,
                saturation = -0.10f,
                hslChannels = defaultHslChannels().map {
                    when (it.band) {
                        HslColorBand.BLUE.name -> it.copy(hue = -0.22f, saturation = 0.14f, luminance = -0.10f)
                        HslColorBand.AQUA.name -> it.copy(hue = 0.10f, saturation = 0.18f)
                        HslColorBand.YELLOW.name -> it.copy(saturation = -0.26f)
                        else -> it
                    }
                },
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 205f, saturation = 0.34f),
                    highlights = GradeWheel(hue = 190f, saturation = 0.12f)
                ),
                grainAmount = 0.24f,
                grainSize = 1.2f,
                vignette = 0.18f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "DUSK",
            displayName = "DUSK",
            subtitle = "Tungsten Twilight Cine",
            accentHex = 0xFFA78BFA
        ) { stamp ->
            EditRecipe(
                lookId = "DUSK",
                exposure = -0.10f,
                contrast = 0.22f,
                highlights = -0.20f,
                shadows = 0.08f,
                fade = 0.16f,
                temperature = -0.20f,
                tint = 0.22f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 248f, saturation = 0.36f),
                    midtones = GradeWheel(hue = 288f, saturation = 0.14f),
                    highlights = GradeWheel(hue = 24f, saturation = 0.30f)
                ),
                grainAmount = 0.32f,
                grainSize = 1.35f,
                halation = 0.52f,
                glow = 0.24f,
                vignette = 0.26f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "JSK",
            displayName = "JSK",
            subtitle = "Tokyo Street Print",
            accentHex = 0xFF34D399
        ) { stamp ->
            EditRecipe(
                lookId = "JSK",
                exposure = 0.06f,
                contrast = 0.18f,
                highlights = -0.12f,
                shadows = 0.16f,
                fade = 0.10f,
                temperature = -0.12f,
                tint = -0.10f,
                saturation = 0.12f,
                hslChannels = defaultHslChannels().map {
                    when (it.band) {
                        HslColorBand.GREEN.name -> it.copy(hue = 0.25f, saturation = 0.16f, luminance = -0.08f)
                        HslColorBand.RED.name -> it.copy(saturation = 0.24f, luminance = -0.06f)
                        HslColorBand.BLUE.name -> it.copy(hue = -0.16f, saturation = 0.12f)
                        else -> it
                    }
                },
                rgbCalibration = RgbCalibration(blueHue = -0.18f, blueSat = 0.16f, greenHue = 0.14f),
                grainAmount = 0.28f,
                grainSize = 1.1f,
                halation = 0.26f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "PRESS",
            displayName = "PRESS",
            subtitle = "400TX Photojournalist",
            accentHex = 0xFFE5E7EB
        ) { stamp ->
            EditRecipe(
                lookId = "PRESS",
                exposure = -0.04f,
                contrast = 0.55f,
                highlights = 0.20f,
                shadows = -0.26f,
                whites = 0.26f,
                blacks = -0.32f,
                fade = 0.04f,
                saturation = -1.0f,
                toneCurves = ToneCurves(
                    luma = listOf(0.0f, 0.16f, 0.48f, 0.84f, 1.0f)
                ),
                grainAmount = 0.64f,
                grainSize = 1.95f,
                grainRoughness = 0.82f,
                vignette = 0.34f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "ALBUM",
            displayName = "ALBUM",
            subtitle = "90s Consumer 200",
            accentHex = 0xFFFBBF24
        ) { stamp ->
            EditRecipe(
                lookId = "ALBUM",
                exposure = 0.08f,
                contrast = 0.06f,
                highlights = -0.18f,
                shadows = 0.22f,
                fade = 0.24f,
                temperature = 0.22f,
                tint = -0.06f,
                saturation = 0.08f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 128f, saturation = 0.18f),
                    highlights = GradeWheel(hue = 46f, saturation = 0.26f)
                ),
                grainAmount = 0.34f,
                grainSize = 1.4f,
                lightLeakStyle = LightLeakStyle.WARM_LEFT.id,
                lightLeakIntensity = 0.18f,
                vignette = 0.16f,
                dateStampEnabled = true,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "AMBER",
            displayName = "AMBER",
            subtitle = "Golden Hour Chromatic",
            accentHex = 0xFFFF8C42
        ) { stamp ->
            EditRecipe(
                lookId = "AMBER",
                exposure = 0.10f,
                contrast = 0.16f,
                highlights = -0.14f,
                shadows = 0.10f,
                fade = 0.10f,
                temperature = 0.42f,
                tint = 0.10f,
                saturation = 0.14f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 18f, saturation = 0.28f),
                    midtones = GradeWheel(hue = 36f, saturation = 0.22f),
                    highlights = GradeWheel(hue = 46f, saturation = 0.34f)
                ),
                grainAmount = 0.22f,
                grainSize = 1.2f,
                halation = 0.48f,
                glow = 0.26f,
                vignette = 0.20f,
                dateStampText = stamp
            )
        },

        FilmLookPreset(
            id = "SILV",
            displayName = "SILV",
            subtitle = "Metallic Cool Chrome",
            accentHex = 0xFFCBD5E1
        ) { stamp ->
            EditRecipe(
                lookId = "SILV",
                exposure = 0.02f,
                contrast = 0.30f,
                highlights = 0.16f,
                shadows = -0.12f,
                whites = 0.18f,
                blacks = -0.14f,
                fade = 0.12f,
                temperature = -0.22f,
                tint = -0.04f,
                saturation = -0.58f,
                colorGrading = ColorGrading(
                    shadows = GradeWheel(hue = 215f, saturation = 0.24f),
                    highlights = GradeWheel(hue = 200f, saturation = 0.14f)
                ),
                grainAmount = 0.30f,
                grainSize = 1.1f,
                glow = 0.12f,
                vignette = 0.22f,
                dateStampText = stamp
            )
        }
    )

    fun recipeForLook(lookId: String, dateStampText: String): EditRecipe {
        val preset = allLooks.firstOrNull { it.id == lookId } ?: allLooks.first()
        return preset.recipeBuilder(dateStampText)
    }
}
