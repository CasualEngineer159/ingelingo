package cz.ingelingo.app.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.LessonMeta
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.ui.learn.mountain3d.Mountain3DNode

/**
 * Slide-up bottom overview sheet for the currently viewed lesson in close-up mode.
 * Acts both as a quick summary of achieved tiers and a direct subchapter/tent launcher.
 */
@Composable
fun LessonOverviewDrawer(
    lessonNumber: Int,
    totalLessons: Int,
    lessonMeta: LessonMeta?,
    lessonContent: LessonContent?,
    lessonNodes: List<Mountain3DNode>,
    progress: DashboardProgress,
    expandFraction: Float,
    collapsedHeight: Dp,
    expandedHeight: Dp,
    onToggleExpand: () -> Unit,
    onDragDeltaPx: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onSelectNode: (Mountain3DNode) -> Unit,
    onStartTestOut: ((LessonContent) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val fraction = expandFraction.coerceIn(0f, 1f)
    val currentHeight = collapsedHeight + (expandedHeight - collapsedHeight) * fraction
    val sortedNodes = lessonNodes.sortedBy { it.globalIndex }
    val completedCount = sortedNodes.count { (progress.subchapterTiers[it.subchapterId] ?: 0) >= 1 }
    val isLessonUnlocked = lessonMeta?.let { progress.unlockedLessonIds.contains(it.id) } ?: false

    val dragState = rememberDraggableState { delta ->
        onDragDeltaPx(delta)
    }

    Surface(
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f),
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(currentHeight)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .draggable(
                        state = dragState,
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> onDragEnd(velocity) }
                    )
                    .clickable { onToggleExpand() }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 36.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.36f))
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Lekce $lessonNumber/$totalLessons · ${lessonMeta?.titleDe ?: "Lekce $lessonNumber"}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val titleCs = lessonMeta?.titleCs.orEmpty()
                        val subtitle = if (isLessonUnlocked || lessonContent != null || completedCount > 0) {
                            listOfNotNull(
                                titleCs.takeIf { it.isNotBlank() },
                                "$completedCount/5 splněno"
                            ).joinToString(" · ")
                        } else {
                            listOfNotNull(
                                "Zatím zamčeno",
                                titleCs.takeIf { it.isNotBlank() }
                            ).joinToString(" · ")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Icon(
                        imageVector = if (fraction > 0.5f) {
                            Icons.Filled.KeyboardArrowDown
                        } else {
                            Icons.Filled.KeyboardArrowUp
                        },
                        contentDescription = if (fraction > 0.5f) {
                            "Sbalit přehled lekce"
                        } else {
                            "Rozbalit přehled lekce"
                        },
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (fraction > 0.04f) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val canTestOut = lessonContent != null && ProgressionRules.canTestOutLesson(
                        lessonId = lessonContent.id,
                        subchapterIds = lessonContent.subchapters.map { it.id },
                        unlockedLessonIds = progress.unlockedLessonIds,
                        subchapterTiers = progress.subchapterTiers
                    )
                    if (lessonContent != null &&
                        canTestOut &&
                        onStartTestOut != null
                    ) {
                        OutlinedButton(
                            onClick = { onStartTestOut(lessonContent) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(
                                imageVector = Icons.Filled.SkipNext,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Přeskočit Lekci $lessonNumber testem (odemkne Bronz)")
                        }
                    }

                    sortedNodes.forEach { node ->
                        val subchapter = lessonContent?.subchapters?.firstOrNull { it.id == node.subchapterId }
                        val tier = progress.subchapterTiers[node.subchapterId] ?: 0
                        val isSubUnlocked = progress.unlockedSubchapterIds.contains(node.subchapterId)
                        val isDecayed = progress.decayedTents.any { it.subchapterId == node.subchapterId }

                        val badgeColor = when {
                            tier >= 3 -> Color(0xFFEAB308)
                            tier == 2 -> Color(0xFF64748B)
                            tier == 1 -> Color(0xFFD97706)
                            isSubUnlocked -> Color(0xFF0284C7)
                            else -> Color(0xFF94A3B8)
                        }
                        val (statusText, statusBg, statusFg) = when {
                            isDecayed -> Triple("Odrolené zlato !", Color(0xFFFEF3C7), Color(0xFF92400E))
                            tier >= 3 -> Triple("Zlato", Color(0xFFFEF08A), Color(0xFF78350F))
                            tier == 2 -> Triple("Stříbro", Color(0xFFE2E8F0), Color(0xFF1E293B))
                            tier == 1 -> Triple("Bronz", Color(0xFFFED7AA), Color(0xFF7C2D12))
                            isSubUnlocked -> Triple("Odemčeno", Color(0xFFE0F2FE), Color(0xFF075985))
                            else -> Triple("Zamčeno", Color(0xFFF1F5F9), Color(0xFF64748B))
                        }

                        OutlinedCard(
                            onClick = { onSelectNode(node) },
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (isSubUnlocked || tier > 0) {
                                    MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = badgeColor
                                ) {
                                    Text(
                                        text = if (node.isPlateau) {
                                            "Stan"
                                        } else {
                                            "${node.lessonNumber}${node.subchapterCode}"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = subchapter?.titleDe ?: node.titleDe,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = subchapter?.titleCs ?: if (node.isPlateau) {
                                            "Závěrečný test lekce · ${node.altitudeMeters} m"
                                        } else {
                                            "Nadmořská výška ${node.altitudeMeters} m"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = statusBg
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (!isSubUnlocked && tier == 0 && !isDecayed) {
                                            Icon(
                                                imageVector = Icons.Filled.Lock,
                                                contentDescription = null,
                                                tint = statusFg,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                        Text(
                                            text = statusText,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = statusFg
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (lessonContent == null && lessonMeta != null) {
                        Text(
                            text = "Gramatika: ${lessonMeta.grammarSummaryCs}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp, bottom = 6.dp)
                        )
                    }
                }
            }
        }
    }
}
