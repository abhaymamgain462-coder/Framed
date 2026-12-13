package com.example.ui.camera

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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.poses.PoseCatalog
import com.example.poses.PoseCategory
import com.example.poses.PoseGuide
import com.example.poses.PoseOverlayCanvas
import com.example.ui.theme.CrispWhite
import com.example.ui.theme.DarkroomSurface
import com.example.ui.theme.ElevatedGraphite
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.MachinedGraphite
import com.example.ui.theme.Obsidian
import com.example.ui.theme.ReticleGold
import com.example.ui.theme.WarmSilver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosePickerBottomSheet(
    activePose: PoseGuide?,
    poseOpacity: Float,
    poseFlipped: Boolean,
    onSelectPose: (PoseGuide?) -> Unit,
    onOpacityChange: (Float) -> Unit,
    onToggleFlip: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember { mutableStateOf(activePose?.category ?: PoseCategory.STANDING) }
    var searchQuery by remember { mutableStateOf("") }

    val poses = remember(selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        if (q.isNotEmpty()) {
            PoseCatalog.allPoses.filter {
                it.title.lowercase().contains(q) || it.category.displayName.lowercase().contains(q)
            }
        } else {
            PoseCatalog.posesByCategory(selectedCategory)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = DarkroomSurface,
        contentColor = CrispWhite
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "LIVE POSE GUIDES",
                        style = MaterialTheme.typography.titleMedium,
                        color = CrispWhite
                    )
                    Text(
                        text = "${PoseCatalog.allPoses.size} silhouettes · ${selectedCategory.displayName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmSilver
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (activePose != null) {
                        TextButton(
                            onClick = { onSelectPose(null) },
                            modifier = Modifier.testTag("pose_clear_button")
                        ) {
                            Text("Clear", color = ReticleGold)
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("pose_sheet_close")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close pose picker", tint = WarmSilver)
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Search bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search 210 poses (e.g. cafe, beach, selfie…)", style = MaterialTheme.typography.bodySmall) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = WarmSilver) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = ReticleGold,
                    unfocusedBorderColor = HairlineBorder,
                    focusedContainerColor = MachinedGraphite,
                    unfocusedContainerColor = MachinedGraphite
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("pose_search_input")
            )

            Spacer(Modifier.height(10.dp))

            // Category Pills
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp)
            ) {
                items(PoseCategory.entries) { category ->
                    val selected = category == selectedCategory && searchQuery.isBlank()
                    FilterChip(
                        selected = selected,
                        onClick = {
                            searchQuery = ""
                            selectedCategory = category
                        },
                        label = {
                            Text(
                                text = category.displayName,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ReticleGold,
                            selectedLabelColor = Obsidian,
                            containerColor = MachinedGraphite,
                            labelColor = WarmSilver
                        ),
                        border = null,
                        modifier = Modifier.testTag("pose_cat_${category.name.lowercase()}")
                    )
                }
            }

            // Live Opacity & Flip Controls
            Spacer(Modifier.height(8.dp))
            Surface(
                color = MachinedGraphite,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OPACITY ${(poseOpacity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = WarmSilver,
                        modifier = Modifier.width(86.dp)
                    )
                    Slider(
                        value = poseOpacity,
                        onValueChange = onOpacityChange,
                        valueRange = 0.15f..1.0f,
                        colors = SliderDefaults.colors(
                            thumbColor = ReticleGold,
                            activeTrackColor = ReticleGold,
                            inactiveTrackColor = HairlineBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pose_opacity_slider")
                    )
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = if (poseFlipped) ReticleGold else ElevatedGraphite,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier
                            .clickable(onClick = onToggleFlip)
                            .testTag("pose_flip_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Flip,
                                contentDescription = "Flip pose horizontally",
                                tint = if (poseFlipped) Obsidian else CrispWhite,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "FLIP",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (poseFlipped) Obsidian else CrispWhite
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            // 3-Column Silhouette Grid
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 24.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(poses, key = { it.id }) { pose ->
                    val isSelected = pose.id == activePose?.id
                    Surface(
                        color = MachinedGraphite,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) ReticleGold else HairlineBorder
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelectPose(pose) }
                            .testTag("pose_card_${pose.id}")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(0.76f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Obsidian)
                            ) {
                                PoseOverlayCanvas(
                                    pose = pose,
                                    opacity = 0.88f,
                                    flipHorizontal = poseFlipped,
                                    strokeWidthDp = 1.4f,
                                    accentColor = if (isSelected) ReticleGold else CrispWhite,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(
                                text = pose.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) ReticleGold else CrispWhite,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
