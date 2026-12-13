package com.example.ui.lab

import android.graphics.Bitmap
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.EditRecipe
import com.example.data.model.ExifMetadata
import com.example.data.model.FilmPresets
import com.example.data.model.FrameStyle
import com.example.filmlab.FilmAgslShader
import com.example.filmlab.FilmLabProcessor
import com.example.ui.components.ThinCheckIcon
import com.example.ui.components.ThinExportIcon
import com.example.ui.components.ThinShareIcon
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DateStampOrange
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import com.example.viewmodel.FilmLabUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Screen 2: Develop / Film Lab (Editor)
 * - Pure #000000 background with zero top clutter (photo fills top ~60% as hero print)
 * - Flat 4-Tab plain-text bar in the middle: Looks | Adjust | Effects | Frames
 * - Lower-middle tool tray (real developed Look cards / fine-tick ruler sliders / compact Frame pills)
 * - Anchored bottom action bar: Left understated Delete ghost pill (+ Export/Share), Right bold yellow ✓ Save pill
 */
@Composable
fun FilmLabScreen(
    state: FilmLabUiState,
    onSelectLook: (String) -> Unit,
    onUpdateRecipe: ((EditRecipe) -> EditRecipe) -> Unit,
    onCompareOriginal: (Boolean) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    onShare: (preferInstagram: Boolean) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    var selectedTab by remember { mutableIntStateOf(0) } // 0 Looks, 1 Adjust, 2 Effects, 3 Frames

    // On API < 33, render software preview bitmap reactively
    var fallbackRenderedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val useAgslGpu = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    if (!useAgslGpu) {
        LaunchedEffect(state.previewBitmap, state.recipe, state.isComparingOriginal) {
            val src = state.previewBitmap ?: return@LaunchedEffect
            if (state.isComparingOriginal) {
                fallbackRenderedBitmap = src
            } else {
                val processed = withContext(Dispatchers.Default) {
                    FilmLabProcessor.applyFilmRecipe(src, state.recipe)
                }
                fallbackRenderedBitmap = processed
            }
        }
    }

    // Generate miniature real developed Look preview thumbnails asynchronously for the Looks carousel
    var smallSourceThumb by remember { mutableStateOf<Bitmap?>(null) }
    var lookThumbnails by remember { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    LaunchedEffect(state.previewBitmap) {
        val src = state.previewBitmap ?: return@LaunchedEffect
        val mini = withContext(Dispatchers.Default) {
            val scale = 128f / maxOf(src.width, src.height).coerceAtLeast(1)
            val tw = (src.width * scale).toInt().coerceAtLeast(48)
            val th = (src.height * scale).toInt().coerceAtLeast(48)
            Bitmap.createScaledBitmap(src, tw, th, true)
        }
        smallSourceThumb = mini
        val generated = LinkedHashMap<String, Bitmap>(FilmPresets.allLooks.size)
        withContext(Dispatchers.Default) {
            for (preset in FilmPresets.allLooks) {
                generated[preset.id] = if (preset.id.equals("Original", ignoreCase = true)) {
                    mini
                } else {
                    FilmLabProcessor.applyFilmRecipe(mini, preset.recipeBuilder(""))
                }
            }
        }
        lookThumbnails = generated
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // HERO PHOTO AREA (~60% of screen, zero top clutter, pure black margins; hold photo to compare original)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 18.dp)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            onCompareOriginal(true)
                            tryAwaitRelease()
                            onCompareOriginal(false)
                        }
                    )
                }
                .testTag("lab_compare_button"),
            contentAlignment = Alignment.Center
        ) {
            val bmp = if (useAgslGpu) state.previewBitmap else (fallbackRenderedBitmap ?: state.previewBitmap)
            if (bmp != null && state.photo != null) {
                LiveFramedPhotoPreview(
                    bitmap = bmp,
                    recipe = state.recipe,
                    exif = state.photo.exif,
                    useAgslGpu = useAgslGpu && !state.isComparingOriginal
                )
            } else {
                CircularProgressIndicator(color = ReticleGold, strokeWidth = 1.8.dp)
            }

            if (state.isComparingOriginal) {
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = 6.dp)
                ) {
                    Text(
                        text = "ORIGINAL",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 1.sp,
                        color = CrispWhite,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (state.isBusy) {
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, GlassHighlight)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(color = ReticleGold, strokeWidth = 1.6.dp, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "developing print…",
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            color = CrispWhite
                        )
                    }
                }
            }
        }

        // MIDDLE: Flat, Minimal 4-Tab Plain Text Bar (Looks  Adjust  Effects  Frames — no icons, no boxes)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            PlainLabTab(
                label = stringResource(R.string.lab_tab_looks),
                selected = selectedTab == 0,
                onClick = { selectedTab = 0 },
                testTag = "lab_tab_looks"
            )
            PlainLabTab(
                label = stringResource(R.string.lab_tab_adjust),
                selected = selectedTab == 1,
                onClick = { selectedTab = 1 },
                testTag = "lab_tab_adjust"
            )
            PlainLabTab(
                label = stringResource(R.string.lab_tab_effects),
                selected = selectedTab == 2,
                onClick = { selectedTab = 2 },
                testTag = "lab_tab_effects"
            )
            PlainLabTab(
                label = stringResource(R.string.lab_tab_frames),
                selected = selectedTab == 3,
                onClick = { selectedTab = 3 },
                testTag = "lab_tab_frames"
            )
        }

        // LOWER MIDDLE: Tool Tray
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Obsidian)
        ) {
            when (selectedTab) {
                0 -> LooksTabContent(
                    activeLookId = state.recipe.lookId,
                    lookThumbnails = lookThumbnails,
                    fallbackThumb = smallSourceThumb,
                    onSelectLook = onSelectLook
                )
                1 -> AdjustTabContent(
                    recipe = state.recipe,
                    onUpdateRecipe = onUpdateRecipe
                )
                2 -> EffectsTabContent(
                    recipe = state.recipe,
                    onUpdateRecipe = onUpdateRecipe
                )
                3 -> FramesTabContent(
                    recipe = state.recipe,
                    exif = state.photo?.exif ?: ExifMetadata(),
                    onUpdateRecipe = onUpdateRecipe
                )
            }
        }

        // BOTTOM ACTION BAR: Left understated Delete ghost pill (+ Export/Share), Right bold solid yellow ✓ Save
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = GlassSurface,
                    shape = RoundedCornerShape(100.dp),
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .clip(RoundedCornerShape(100.dp))
                        .clickable(enabled = !state.isBusy, onClick = onDelete)
                        .testTag("lab_delete_button")
                ) {
                    Text(
                        text = stringResource(R.string.lab_delete),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 13.sp,
                        color = WarmSilver,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }

                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !state.isBusy, onClick = onExport)
                        .testTag("lab_export_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ThinExportIcon(
                            tint = CrispWhite,
                            contentDescription = stringResource(R.string.lab_export),
                            size = 17.dp
                        )
                    }
                }

                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(enabled = !state.isBusy, onClick = { onShare(true) })
                        .testTag("lab_share_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ThinShareIcon(
                            tint = CrispWhite,
                            contentDescription = stringResource(R.string.lab_share),
                            size = 17.dp
                        )
                    }
                }
            }

            // Bold Kodak Yellow ✓ Save pill
            Surface(
                color = ReticleGold,
                shape = RoundedCornerShape(100.dp),
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .clickable(enabled = !state.isBusy, onClick = onSave)
                    .testTag("lab_save_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThinCheckIcon(
                        tint = Obsidian,
                        contentDescription = stringResource(R.string.lab_save),
                        size = 14.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.lab_save),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Obsidian
                    )
                }
            }
        }
    }
}

@Composable
private fun PlainLabTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String
) {
    Text(
        text = label,
        fontFamily = InterFontFamily,
        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        fontSize = 13.sp,
        color = if (selected) CrispWhite else MutedSteel,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(testTag)
    )
}

@Composable
private fun LiveFramedPhotoPreview(
    bitmap: Bitmap,
    recipe: EditRecipe,
    exif: ExifMetadata,
    useAgslGpu: Boolean
) {
    var imgSize by remember { mutableStateOf(IntSize(512, 512)) }
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    val aspect = (bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1).toFloat()).coerceIn(0.45f, 2.2f)

    val frameBg = when (recipe.frameStyle) {
        FrameStyle.WHITE.id, FrameStyle.SPECS.id -> Color(0xFFFAF9F6)
        FrameStyle.PAPER.id -> Color(0xFFEFE9DD)
        FrameStyle.BLACK.id -> Color(0xFF0A0A0A)
        FrameStyle.NEGATIVE.id -> Color(0xFF100F0E)
        else -> Color.Transparent
    }

    val outerPadH = when (recipe.frameStyle) {
        FrameStyle.PLAIN.id -> 0.dp
        FrameStyle.NEGATIVE.id -> 10.dp
        FrameStyle.PAPER.id -> 20.dp
        else -> 14.dp
    }
    val outerPadTop = when (recipe.frameStyle) {
        FrameStyle.PLAIN.id -> 0.dp
        FrameStyle.NEGATIVE.id -> 24.dp
        FrameStyle.PAPER.id -> 20.dp
        else -> 14.dp
    }
    val outerPadBottom = when (recipe.frameStyle) {
        FrameStyle.PLAIN.id -> 0.dp
        FrameStyle.SPECS.id -> 12.dp
        FrameStyle.NEGATIVE.id -> 24.dp
        FrameStyle.PAPER.id -> 20.dp
        else -> 14.dp
    }

    val gpuModifier = if (useAgslGpu && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Modifier.graphicsLayer {
            renderEffect = FilmAgslShader.buildRenderEffect(
                recipe = recipe,
                widthPx = imgSize.width.toFloat(),
                heightPx = imgSize.height.toFloat()
            ).asComposeRenderEffect()
        }
    } else {
        Modifier
    }

    Surface(
        color = frameBg,
        shape = RoundedCornerShape(if (recipe.frameStyle == FrameStyle.PLAIN.id) 3.dp else 2.dp),
        border = if (recipe.frameStyle == FrameStyle.BLACK.id) BorderStroke(1.dp, HairlineBorder) else null
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(start = outerPadH, end = outerPadH, top = outerPadTop, bottom = outerPadBottom)
        ) {
            if (recipe.frameStyle == FrameStyle.NEGATIVE.id) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    repeat(7) {
                        Box(
                            modifier = Modifier
                                .size(width = 14.dp, height = 9.dp)
                                .clip(RoundedCornerShape(1.5.dp))
                                .background(Color(0xFFECE9E2))
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .aspectRatio(aspect, matchHeightConstraintsFirst = false)
                    .clip(RoundedCornerShape(if (recipe.frameStyle == FrameStyle.PLAIN.id) 3.dp else 1.dp))
                    .onSizeChanged { imgSize = it }
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Film Lab Preview",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(gpuModifier)
                )

                if (recipe.dateStampEnabled) {
                    Text(
                        text = recipe.dateStampText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        letterSpacing = 1.8.sp,
                        color = DateStampOrange,
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 12.dp, bottom = 10.dp)
                    )
                }
            }

            if (recipe.frameStyle == FrameStyle.NEGATIVE.id) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("FRAMED 400", fontFamily = JetBrainsMonoFontFamily, fontSize = 8.sp, color = ReticleGold)
                    Text("24A ▸", fontFamily = JetBrainsMonoFontFamily, fontSize = 8.sp, color = ReticleGold)
                }
            }

            // Editorial Specs EXIF bottom bar
            if (recipe.frameStyle == FrameStyle.SPECS.id) {
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = exif.deviceModel.take(24).uppercase(Locale.US),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp,
                            color = Color(0xFF141414)
                        )
                        Text(
                            text = exif.formattedSpecsLine().uppercase(Locale.US),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 8.sp,
                            letterSpacing = 0.6.sp,
                            color = Color(0xFF707070)
                        )
                    }
                    Text(
                        text = recipe.lookId.uppercase(Locale.US),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 9.sp,
                        letterSpacing = 1.sp,
                        color = Color(0xFF141414)
                    )
                }
            }
        }
    }
}
