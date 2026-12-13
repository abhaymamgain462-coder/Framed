package com.example.ui.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.PhotoRecord
import com.example.ui.components.ThinBackArrowIcon
import com.example.ui.components.ThinPlusFrameIcon
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlassSurface
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MachinedGraphite
import com.example.ui.theme.MutedSteel
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver
import java.io.File

/**
 * Screen 3: Library Contact Sheet
 * Pure black (#000000) background, tight symmetrical 3-column grid with thin 3dp black gutters,
 * barely-rounded 3dp corners, and zero heavy card chrome — letting photography shine edge-to-edge.
 */
@Composable
fun LibraryScreen(
    photos: List<PhotoRecord>,
    onBack: () -> Unit,
    onOpenPhoto: (Long) -> Unit,
    onImportPhotoUri: (Uri) -> Unit
) {
    BackHandler { onBack() }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onImportPhotoUri(uri)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Obsidian)
            .navigationBarsPadding()
    ) {
        // Whisper-quiet Top Contact Sheet Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    color = GlassSurface,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, GlassHighlight),
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack)
                        .testTag("library_back_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        ThinBackArrowIcon(
                            tint = CrispWhite,
                            contentDescription = "Back to camera",
                            size = 18.dp
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = stringResource(R.string.library_title),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        color = CrispWhite
                    )
                    Text(
                        text = "${photos.size} FRAMES",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        letterSpacing = 0.9.sp,
                        color = MutedSteel
                    )
                }
            }

            Surface(
                color = GlassSurface,
                shape = RoundedCornerShape(100.dp),
                border = BorderStroke(1.dp, GlassHighlight),
                modifier = Modifier
                    .clip(RoundedCornerShape(100.dp))
                    .clickable {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    }
                    .testTag("library_import_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ThinPlusFrameIcon(
                        tint = CrispWhite,
                        contentDescription = stringResource(R.string.library_import),
                        size = 15.dp
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.library_import),
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Normal,
                        fontSize = 12.sp,
                        color = CrispWhite
                    )
                }
            }
        }

        if (photos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(36.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ThinPlusFrameIcon(
                        tint = MutedSteel,
                        contentDescription = null,
                        size = 34.dp
                    )
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "no frames yet",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = CrispWhite
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "capture a shot or import a photo to develop in the lab.",
                        fontFamily = InterFontFamily,
                        fontSize = 13.sp,
                        color = WarmSilver,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(22.dp))
                    Surface(
                        color = ReticleGold,
                        shape = RoundedCornerShape(100.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(100.dp))
                            .clickable {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                            .testTag("library_empty_import_button")
                    ) {
                        Text(
                            text = "Import Photo",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp,
                            color = Obsidian,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        } else {
            // Pure Contact Sheet 3-Column Grid: tight 3dp pure black gutters, 3dp subtle corners, zero card chrome
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(horizontal = 3.dp, vertical = 3.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(photos, key = { it.id }) { photo ->
                    ContactSheetTile(
                        photo = photo,
                        onClick = { onOpenPhoto(photo.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactSheetTile(
    photo: PhotoRecord,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(3.dp))
            .background(MachinedGraphite)
            .clickable(onClick = onClick)
            .testTag("library_photo_${photo.id}")
    ) {
        AsyncImage(
            model = File(photo.thumbnailPath),
            contentDescription = photo.aiLabel ?: "Captured frame",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
