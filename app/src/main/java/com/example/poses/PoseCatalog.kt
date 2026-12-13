package com.example.poses

enum class PoseCategory(val displayName: String) {
    STANDING("Standing"),
    SITTING("Sitting"),
    CANDID("Candid"),
    COUPLE("Couple"),
    SELFIE("Selfie"),
    URBAN("Urban"),
    BEACH("Beach")
}

data class Pt(val x: Float, val y: Float)

/**
 * Normalized 0..1 articulated figure vector blueprint for semi-transparent line-art pose guides.
 */
data class PoseFigure(
    val headCenter: Pt,
    val headRadius: Float,
    val headTiltDeg: Float = 0f,
    val neck: Pt,
    val shoulderL: Pt,
    val shoulderR: Pt,
    val elbowL: Pt,
    val handL: Pt,
    val elbowR: Pt,
    val handR: Pt,
    val waist: Pt,
    val hipL: Pt,
    val hipR: Pt,
    val kneeL: Pt? = null,
    val footL: Pt? = null,
    val kneeR: Pt? = null,
    val footR: Pt? = null
)

data class PoseGuideLine(
    val start: Pt,
    val end: Pt,
    val dashed: Boolean = true
)

data class PoseGuide(
    val id: String,
    val title: String,
    val category: PoseCategory,
    val figures: List<PoseFigure>,
    val propLines: List<PoseGuideLine> = emptyList()
)

/**
 * Procedural + curated catalog of 210 distinct poses (30 per category across all 7 categories).
 */
object PoseCatalog {

    val allPoses: List<PoseGuide> by lazy {
        buildList {
            addAll(buildStandingPoses())
            addAll(buildSittingPoses())
            addAll(buildCandidPoses())
            addAll(buildCouplePoses())
            addAll(buildSelfiePoses())
            addAll(buildUrbanPoses())
            addAll(buildBeachPoses())
        }
    }

    fun posesByCategory(category: PoseCategory): List<PoseGuide> =
        allPoses.filter { it.category == category }

    fun findById(id: String?): PoseGuide? = allPoses.firstOrNull { it.id == id }

    private fun standingFigure(
        cx: Float = 0.50f,
        topY: Float = 0.16f,
        scale: Float = 1.0f,
        headTilt: Float = 0f,
        shoulderShift: Float = 0f,
        armL: Pair<Pt, Pt>,
        armR: Pair<Pt, Pt>,
        hipShift: Float = 0f,
        kneeLOff: Pt = Pt(-0.07f, 0.48f),
        footLOff: Pt = Pt(-0.08f, 0.72f),
        kneeROff: Pt = Pt(0.07f, 0.48f),
        footROff: Pt = Pt(0.08f, 0.72f)
    ): PoseFigure {
        fun p(dx: Float, dy: Float) = Pt((cx + dx * scale).coerceIn(0.06f, 0.94f), (topY + dy * scale).coerceIn(0.06f, 0.95f))
        return PoseFigure(
            headCenter = p(shoulderShift * 0.4f, 0.055f),
            headRadius = 0.052f * scale,
            headTiltDeg = headTilt,
            neck = p(shoulderShift * 0.35f, 0.12f),
            shoulderL = p(-0.11f + shoulderShift, 0.155f),
            shoulderR = p(0.11f + shoulderShift, 0.155f),
            elbowL = p(armL.first.x, armL.first.y),
            handL = p(armL.second.x, armL.second.y),
            elbowR = p(armR.first.x, armR.first.y),
            handR = p(armR.second.x, armR.second.y),
            waist = p(hipShift * 0.5f, 0.31f),
            hipL = p(-0.085f + hipShift, 0.37f),
            hipR = p(0.085f + hipShift, 0.37f),
            kneeL = p(kneeLOff.x + hipShift, kneeLOff.y + 0.08f),
            footL = p(footLOff.x + hipShift, footLOff.y + 0.06f),
            kneeR = p(kneeROff.x + hipShift, kneeROff.y + 0.08f),
            footR = p(footROff.x + hipShift, footROff.y + 0.06f)
        )
    }

    private fun sittingFigure(
        cx: Float = 0.50f,
        topY: Float = 0.22f,
        scale: Float = 0.96f,
        headTilt: Float = 0f,
        leanX: Float = 0f,
        armL: Pair<Pt, Pt>,
        armR: Pair<Pt, Pt>,
        legSpread: Float = 0.08f,
        crossed: Boolean = false
    ): PoseFigure {
        fun p(dx: Float, dy: Float) = Pt((cx + dx * scale).coerceIn(0.06f, 0.94f), (topY + dy * scale).coerceIn(0.06f, 0.95f))
        val kneeL = if (crossed) Pt(0.03f, 0.44f) else Pt(-0.10f - legSpread * 0.4f, 0.45f)
        val footL = if (crossed) Pt(0.11f, 0.65f) else Pt(-0.09f - legSpread * 0.2f, 0.66f)
        val kneeR = if (crossed) Pt(-0.03f, 0.47f) else Pt(0.10f + legSpread * 0.4f, 0.45f)
        val footR = if (crossed) Pt(-0.06f, 0.67f) else Pt(0.09f + legSpread * 0.2f, 0.66f)
        return PoseFigure(
            headCenter = p(leanX, 0.055f),
            headRadius = 0.054f * scale,
            headTiltDeg = headTilt,
            neck = p(leanX * 0.85f, 0.12f),
            shoulderL = p(-0.115f + leanX * 0.7f, 0.16f),
            shoulderR = p(0.115f + leanX * 0.7f, 0.16f),
            elbowL = p(armL.first.x, armL.first.y),
            handL = p(armL.second.x, armL.second.y),
            elbowR = p(armR.first.x, armR.first.y),
            handR = p(armR.second.x, armR.second.y),
            waist = p(leanX * 0.35f, 0.32f),
            hipL = p(-0.09f, 0.39f),
            hipR = p(0.09f, 0.39f),
            kneeL = p(kneeL.x, kneeL.y),
            footL = p(footL.x, footL.y),
            kneeR = p(kneeR.x, kneeR.y),
            footR = p(footR.x, footR.y)
        )
    }

    private fun selfieFigure(
        cx: Float = 0.50f,
        topY: Float = 0.18f,
        headTilt: Float = 0f,
        shoulderTilt: Float = 0f,
        handNearFaceL: Boolean = false,
        handNearFaceR: Boolean = false,
        cameraArmSide: Int = 1 // -1 left, 1 right, 0 both relaxed
    ): PoseFigure {
        val s = 1.35f
        fun p(dx: Float, dy: Float) = Pt((cx + dx * s).coerceIn(0.05f, 0.95f), (topY + dy * s).coerceIn(0.08f, 0.96f))
        val lElbow = when {
            handNearFaceL -> Pt(-0.19f, 0.34f)
            cameraArmSide == -1 -> Pt(-0.22f, 0.38f)
            else -> Pt(-0.20f, 0.42f)
        }
        val lHand = when {
            handNearFaceL -> Pt(-0.07f, 0.17f)
            cameraArmSide == -1 -> Pt(-0.14f, 0.48f)
            else -> Pt(-0.15f, 0.54f)
        }
        val rElbow = when {
            handNearFaceR -> Pt(0.19f, 0.34f)
            cameraArmSide == 1 -> Pt(0.22f, 0.38f)
            else -> Pt(0.20f, 0.42f)
        }
        val rHand = when {
            handNearFaceR -> Pt(0.07f, 0.17f)
            cameraArmSide == 1 -> Pt(0.14f, 0.48f)
            else -> Pt(0.15f, 0.54f)
        }
        return PoseFigure(
            headCenter = p(shoulderTilt * 0.3f, 0.10f),
            headRadius = 0.105f,
            headTiltDeg = headTilt,
            neck = p(shoulderTilt * 0.2f, 0.21f),
            shoulderL = p(-0.17f, 0.27f - shoulderTilt * 0.35f),
            shoulderR = p(0.17f, 0.27f + shoulderTilt * 0.35f),
            elbowL = p(lElbow.x, lElbow.y),
            handL = p(lHand.x, lHand.y),
            elbowR = p(rElbow.x, rElbow.y),
            handR = p(rHand.x, rHand.y),
            waist = p(0f, 0.49f),
            hipL = p(-0.14f, 0.56f),
            hipR = p(0.14f, 0.56f)
        )
    }

    private val armVariations: List<Pair<Pair<Pt, Pt>, Pair<Pt, Pt>>> = listOf(
        (Pt(-0.16f, 0.27f) to Pt(-0.10f, 0.38f)) to (Pt(0.16f, 0.27f) to Pt(0.10f, 0.38f)), // Hands in pockets
        (Pt(-0.19f, 0.25f) to Pt(-0.10f, 0.35f)) to (Pt(0.14f, 0.29f) to Pt(0.13f, 0.44f)), // One hip pop
        (Pt(-0.15f, 0.27f) to Pt(0.06f, 0.27f)) to (Pt(0.15f, 0.27f) to Pt(-0.06f, 0.28f)), // Arms crossed
        (Pt(-0.18f, 0.22f) to Pt(-0.07f, 0.09f)) to (Pt(0.15f, 0.29f) to Pt(0.12f, 0.43f)), // Hair tuck left
        (Pt(-0.14f, 0.29f) to Pt(-0.12f, 0.43f)) to (Pt(0.18f, 0.22f) to Pt(0.07f, 0.09f)), // Hair tuck right
        (Pt(-0.17f, 0.25f) to Pt(-0.05f, 0.14f)) to (Pt(0.16f, 0.28f) to Pt(0.09f, 0.37f)), // Collar adjust
        (Pt(-0.21f, 0.22f) to Pt(-0.16f, 0.09f)) to (Pt(0.21f, 0.22f) to Pt(0.16f, 0.09f)), // Hands behind head
        (Pt(-0.14f, 0.28f) to Pt(-0.13f, 0.44f)) to (Pt(0.14f, 0.28f) to Pt(0.13f, 0.44f)), // Relaxed editorial
        (Pt(-0.18f, 0.26f) to Pt(-0.09f, 0.19f)) to (Pt(0.17f, 0.28f) to Pt(0.11f, 0.40f)), // Jacket lapel grip
        (Pt(-0.16f, 0.29f) to Pt(-0.03f, 0.37f)) to (Pt(0.16f, 0.29f) to Pt(0.03f, 0.37f))  // Hands clasped front
    )

    private fun buildStandingPoses(): List<PoseGuide> {
        val titles = listOf(
            "Editorial Straight", "Weight Shift Left", "Weight Shift Right", "Hands in Pockets",
            "Over-Shoulder Glance", "Crossed Arms Power", "Hair Tuck Soft", "Collar Frame",
            "Wide Stance Bold", "Crossed Ankle Lean", "Wall Shoulder Rest", "One Knee Forward",
            "Coat Drape Classic", "Chin Up Minimal", "Back Turn Lookback", "S-Curve Silhouette",
            "Pocket Thumb Hook", "Hands Behind Head", "Side Profile Tall", "Stepping Forward",
            "Relaxed Editorial", "Wrist Watch Check", "Three-Quarter Turn", "Sunglass Touch",
            "Low Angle Hero", "Soft Clasped Hands", "Asymmetric Lean", "Framed Doorway",
            "Jacket Lapel Hold", "Golden Hour Pause"
        )
        return titles.mapIndexed { i, title ->
            val arms = armVariations[i % armVariations.size]
            val shift = ((i % 5) - 2) * 0.022f
            val tilt = ((i % 7) - 3) * 3.5f
            val wide = (i % 3) * 0.03f
            val crossedAnkle = i % 4 == 1
            val fig = standingFigure(
                cx = 0.50f + ((i % 3) - 1) * 0.02f,
                topY = 0.12f + (i % 3) * 0.015f,
                scale = 0.96f,
                headTilt = tilt,
                shoulderShift = shift,
                armL = arms.first,
                armR = arms.second,
                hipShift = -shift * 1.1f,
                kneeLOff = Pt(-0.065f - wide, 0.48f),
                footLOff = Pt(if (crossedAnkle) 0.03f else -0.075f - wide, 0.72f),
                kneeROff = Pt(0.065f + wide * 0.5f, 0.47f + (i % 2) * 0.02f),
                footROff = Pt(0.075f + wide * 0.6f, 0.72f)
            )
            val props = if (i == 10 || i == 27) {
                listOf(PoseGuideLine(Pt(0.22f, 0.10f), Pt(0.22f, 0.90f)))
            } else emptyList()
            PoseGuide("standing_${i + 1}", title, PoseCategory.STANDING, listOf(fig), props)
        }
    }

    private fun buildSittingPoses(): List<PoseGuide> {
        val titles = listOf(
            "Café Table Lean", "Crossed Leg Classic", "Stairs Cascade", "Bench Relaxed",
            "Stool Diagonal", "Chin on Palm", "Floor Lotus Casual", "Armrest Perch",
            "Window Sill Gaze", "Forward Elbows Knee", "Side Saddle Neat", "Curbside Street Sit",
            "Coffee Cup Hold", "Book in Lap", "Backrest Recline", "Ankle Over Knee",
            "Low Wall Perch", "Studio Box Sit", "One Knee Up", "Balcony Edge",
            "Lounge Chair Slouch", "Minimal Cube Sit", "Hands on Knees", "Over-Chair Turn",
            "Steps Wide Spread", "Gallery Bench Rest", "Soft Slant Sit", "Park Bench Side",
            "Counter Stool Twist", "Editorial Floor Sit"
        )
        return titles.mapIndexed { i, title ->
            val arms = armVariations[(i + 2) % armVariations.size]
            val lean = ((i % 5) - 2) * 0.035f
            val crossed = i % 2 == 1
            val fig = sittingFigure(
                cx = 0.50f,
                topY = 0.19f + (i % 3) * 0.015f,
                headTilt = ((i % 5) - 2) * 4f,
                leanX = lean,
                armL = arms.first,
                armR = arms.second,
                legSpread = 0.04f + (i % 4) * 0.025f,
                crossed = crossed
            )
            val benchY = 0.57f + (i % 3) * 0.015f
            PoseGuide(
                id = "sitting_${i + 1}",
                title = title,
                category = PoseCategory.SITTING,
                figures = listOf(fig),
                propLines = listOf(PoseGuideLine(Pt(0.16f, benchY), Pt(0.84f, benchY)))
            )
        }
    }

    private fun buildCandidPoses(): List<PoseGuide> {
        val titles = listOf(
            "Mid-Stride Lookback", "Genuine Laugh Turn", "Fixing Hair Motion", "Walking Away Glance",
            "Sipping Coffee Walk", "Checking Phone Stroll", "Coat Swing Spin", "Sun Shield Hand",
            "Sidewalk Cross Step", "Tucking Scarf", "Browsing Window", "Playful Shoulder Shrug",
            "Skipping Step Joy", "Bag Strap Adjust", "Turning Corner", "Looking Up Skyward",
            "Tie / Collar Fix", "Natural Mid-Sentence", "Pocket Reach Walk", "Breeze Hair Catch",
            "Cafe Door Push", "Holding Bouquet", "Checking Watch Hurry", "Soft Downward Smile",
            "Step Off Curb", "Twirl Dress Flow", "Adjusting Shades", "Staircase Ascent",
            "Leaning In Laugh", "Golden Light Drift"
        )
        return titles.mapIndexed { i, title ->
            val dir = if (i % 2 == 0) 1f else -1f
            val arms = armVariations[(i + 4) % armVariations.size]
            val fig = standingFigure(
                cx = 0.48f + dir * 0.04f,
                topY = 0.14f,
                scale = 0.94f,
                headTilt = dir * (5f + (i % 3) * 3f),
                shoulderShift = dir * 0.04f,
                armL = arms.first,
                armR = arms.second,
                hipShift = -dir * 0.025f,
                kneeLOff = Pt(-0.09f * dir, 0.46f),
                footLOff = Pt(-0.14f * dir, 0.71f),
                kneeROff = Pt(0.08f * dir, 0.50f),
                footROff = Pt(0.13f * dir, 0.74f)
            )
            PoseGuide("candid_${i + 1}", title, PoseCategory.CANDID, listOf(fig))
        }
    }

    private fun buildCouplePoses(): List<PoseGuide> {
        val titles = listOf(
            "Forehead Touch Close", "Walking Hand-in-Hand", "Back Hug Warmth", "Shoulder Rest Lean",
            "Cheek Kiss Candid", "Spin & Catch", "Mirroring Stance", "Sitting Side-by-Side",
            "Whisper in Ear", "Facing Each Other", "Lead Me Forward", "Piggyback Playful",
            "Arm-in-Arm Stroll", "Nose-to-Nose Soft", "Wrap Around Waist", "Seated Head on Lap",
            "Look Away Together", "Editorial Back-to-Back", "Holding Hands Spin", "Coat Share Cozy",
            "Forehead Kiss Tall", "Bench Cuddle", "Crosswalk Duo Stride", "Sunset Silhouette",
            "Playful Chin Tilt", "Standing Embrace", "Cafe Table Across", "Shoulder Peek",
            "Dip & Smile", "Quiet Horizon Watch"
        )
        return titles.mapIndexed { i, title ->
            val spacing = if (i % 3 == 0) 0.14f else if (i % 3 == 1) 0.19f else 0.23f
            val tallerLeft = i % 2 == 0
            val leftFig = standingFigure(
                cx = 0.50f - spacing * 0.5f,
                topY = if (tallerLeft) 0.14f else 0.18f,
                scale = if (tallerLeft) 0.90f else 0.85f,
                headTilt = 4f + (i % 3) * 2f,
                shoulderShift = 0.02f,
                armL = Pt(-0.14f, 0.28f) to Pt(-0.10f, 0.40f),
                armR = Pt(0.13f, 0.27f) to Pt(0.18f, 0.34f),
                hipShift = 0.015f
            )
            val rightFig = standingFigure(
                cx = 0.50f + spacing * 0.5f,
                topY = if (tallerLeft) 0.18f else 0.14f,
                scale = if (tallerLeft) 0.85f else 0.90f,
                headTilt = -4f - (i % 3) * 2f,
                shoulderShift = -0.02f,
                armL = Pt(-0.13f, 0.27f) to Pt(-0.18f, 0.34f),
                armR = Pt(0.14f, 0.28f) to Pt(0.10f, 0.40f),
                hipShift = -0.015f
            )
            PoseGuide("couple_${i + 1}", title, PoseCategory.COUPLE, listOf(leftFig, rightFig))
        }
    }

    private fun buildSelfiePoses(): List<PoseGuide> {
        val titles = listOf(
            "Golden Cheek Light", "Chin Rest Soft", "Three-Quarter Glow", "Mirror Phone High",
            "Peace Sign Playful", "Collarbone Angle", "Sunglass Peek", "Hair Sweep Framing",
            "Over-Shoulder Mirror", "High Angle Soft", "Minimal Straight Gaze", "Coffee Cup Frame",
            "Hand on Temple", "Window Light Profile", "Cozy Sweater Chin", "Jawline Accent",
            "Ear Tuck Minimal", "Sunlit Car Selfie", "Hat Brim Tilt", "Lip Gloss Touch",
            "Close Editorial Crop", "Soft Head Tilt Left", "Soft Head Tilt Right", "Mirror Fit Check",
            "Two-Hand Face Frame", "Shoulder Pop Close", "Calm Eye Contact", "Backlit Halo",
            "Natural Morning Look", "Vintage Flash Vibe"
        )
        return titles.mapIndexed { i, title ->
            val fig = selfieFigure(
                cx = 0.50f + ((i % 3) - 1) * 0.03f,
                topY = 0.16f + (i % 3) * 0.02f,
                headTilt = ((i % 7) - 3) * 4f,
                shoulderTilt = ((i % 5) - 2) * 0.03f,
                handNearFaceL = i % 3 == 1,
                handNearFaceR = i % 4 == 2,
                cameraArmSide = if (i % 2 == 0) 1 else -1
            )
            val frameArc = listOf(
                PoseGuideLine(Pt(0.14f, 0.10f), Pt(0.86f, 0.10f), dashed = true)
            )
            PoseGuide("selfie_${i + 1}", title, PoseCategory.SELFIE, listOf(fig), frameArc)
        }
    }

    private fun buildUrbanPoses(): List<PoseGuide> {
        val titles = listOf(
            "Crosswalk Power Stride", "Graffiti Wall Lean", "Subway Pole Grip", "Fire Escape Lookdown",
            "Concrete Steps Sit", "Neon Alley Silhouette", "Bridge Rail Gaze", "Glass Facade Reflection",
            "Street Corner Pivot", "Bike Stand Casual", "Coffee & Newspaper", "Rooftop Edge Hero",
            "Archway Center Frame", "Escalator Glance", "Parking Deck Wide", "Storefront Window",
            "Lamppost Shoulder", "Overpass Leading Line", "Metro Bench Wait", "Skateboard Carry",
            "Hoodie Pocket Walk", "Bollard Perch", "Brick Corner Peek", "Bus Stop Minimal",
            "Rainy Umbrella Hold", "Skyline Backdrop", "Steel Beam Frame", "Downtown Turn",
            "Taxi Hail Gesture", "Midnight Streetlight"
        )
        return titles.mapIndexed { i, title ->
            val arms = armVariations[(i + 5) % armVariations.size]
            val fig = standingFigure(
                cx = 0.50f + ((i % 5) - 2) * 0.03f,
                topY = 0.15f,
                scale = 0.90f,
                headTilt = ((i % 5) - 2) * 3f,
                shoulderShift = ((i % 3) - 1) * 0.03f,
                armL = arms.first,
                armR = arms.second,
                kneeLOff = Pt(-0.08f, 0.48f),
                footLOff = Pt(-0.11f, 0.72f),
                kneeROff = Pt(0.08f, 0.49f),
                footROff = Pt(0.10f, 0.73f)
            )
            val lines = listOf(
                PoseGuideLine(Pt(0.08f, 0.85f), Pt(0.36f, 0.52f)),
                PoseGuideLine(Pt(0.92f, 0.85f), Pt(0.64f, 0.52f))
            )
            PoseGuide("urban_${i + 1}", title, PoseCategory.URBAN, listOf(fig), lines)
        }
    }

    private fun buildBeachPoses(): List<PoseGuide> {
        val titles = listOf(
            "Shoreline Lookback", "Sun Hat Hold", "Sand Sit Knees Up", "Ocean Horizon Gaze",
            "Running Waves Candid", "Towel Lounge Stretch", "Boardwalk Rail Lean", "Palm Tree Frame",
            "Sunset Arms Open", "Barefoot Walk Water", "Windy Hair Sweep", "Surfboard Rest",
            "Dune Top Silhouette", "Shell Pick Bend", "Rock Outcrop Perch", "Golden Backlight",
            "Sarong Breeze Flow", "Shades Lower Peek", "Pier Perspective", "Seated Ocean Watch",
            "Splash Jump Joy", "Beach Chair Relax", "Ankle Deep Pause", "Driftwood Sit",
            "Cliffside Overlook", "Salt Air Stretch", "Twilight Kneel", "Cabana Shade Lean",
            "Tide Line Stride", "Endless Summer Glow"
        )
        return titles.mapIndexed { i, title ->
            val isSeated = i % 4 == 2
            val arms = armVariations[(i + 6) % armVariations.size]
            val fig = if (isSeated) {
                sittingFigure(
                    cx = 0.50f,
                    topY = 0.26f,
                    scale = 0.92f,
                    headTilt = ((i % 5) - 2) * 3.5f,
                    leanX = ((i % 3) - 1) * 0.03f,
                    armL = arms.first,
                    armR = arms.second,
                    crossed = i % 2 == 0
                )
            } else {
                standingFigure(
                    cx = 0.50f + ((i % 3) - 1) * 0.04f,
                    topY = 0.16f,
                    scale = 0.92f,
                    headTilt = ((i % 5) - 2) * 4f,
                    shoulderShift = ((i % 3) - 1) * 0.025f,
                    armL = arms.first,
                    armR = arms.second
                )
            }
            val horizon = listOf(
                PoseGuideLine(Pt(0.06f, 0.62f), Pt(0.94f, 0.62f), dashed = true)
            )
            PoseGuide("beach_${i + 1}", title, PoseCategory.BEACH, listOf(fig), horizon)
        }
    }
}
