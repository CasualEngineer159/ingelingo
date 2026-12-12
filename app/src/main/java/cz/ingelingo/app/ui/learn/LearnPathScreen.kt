package cz.ingelingo.app.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.model.CourseCatalog
import cz.ingelingo.app.data.model.LessonContent
import cz.ingelingo.app.data.model.LessonMeta
import cz.ingelingo.app.data.model.SubchapterContent
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.ui.theme.StreakColor
import cz.ingelingo.app.ui.theme.XpColor

/** Main Duolingo-style winding path screen showing Lessons 1–16 and daily progress. */
@Composable
fun LearnPathScreen(
    catalog: CourseCatalog,
    loadedLessons: Map<String, LessonContent>,
    progress: DashboardProgress,
    dailyXpGoal: Int,
    onStartSubchapter: (LessonContent, SubchapterContent) -> Unit,
    onStartTestOut: (LessonContent) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            DashboardHeaderCard(
                progress = progress,
                dailyXpGoal = dailyXpGoal
            )
        }

        items(catalog.lessons, key = { it.id }) { meta ->
            val content = loadedLessons[meta.id]
            if (meta.available && content != null) {
                AvailableLessonSection(
                    meta = meta,
                    content = content,
                    progress = progress,
                    onStartSubchapter = { sub -> onStartSubchapter(content, sub) },
                    onStartTestOut = { onStartTestOut(content) }
                )
            } else {
                UpcomingLessonCard(meta = meta)
            }
        }

        item {
            TechnicalVocabPreviewCard()
        }
    }
}

@Composable
private fun DashboardHeaderCard(
    progress: DashboardProgress,
    dailyXpGoal: Int
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = "Denní série",
                        tint = StreakColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${progress.currentStreak} d. série",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = "Celkem XP",
                        tint = XpColor
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "${progress.totalXp} XP",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            val safeGoal = dailyXpGoal.coerceAtLeast(1)
            val goalProgress = (progress.todayXp.toFloat() / safeGoal.toFloat()).coerceIn(0f, 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Denní cíl",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${progress.todayXp} / $safeGoal XP",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { goalProgress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
        }
    }
}

@Composable
private fun AvailableLessonSection(
    meta: LessonMeta,
    content: LessonContent,
    progress: DashboardProgress,
    onStartSubchapter: (SubchapterContent) -> Unit,
    onStartTestOut: () -> Unit
) {
    val isLessonUnlocked = progress.unlockedLessonIds.contains(content.id)
    val completedCount = content.subchapters.count {
        (progress.subchapterProgress[it.id]?.completedCount ?: 0) > 0
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = if (isLessonUnlocked) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "Lekce ${content.number} · ${content.level}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Text(
                    text = "$completedCount / ${content.subchapters.size} hotovo",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = content.titleDe,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = content.titleCs,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = meta.grammarSummaryCs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )

            if (!isLessonUnlocked) {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onStartTestOut,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Filled.SkipNext,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Přeskočit rozřazovacím testem")
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            val offsets = listOf(-40, 0, 40, 0, -40)
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                content.subchapters.forEachIndexed { index, sub ->
                    val isCompleted = (progress.subchapterProgress[sub.id]?.completedCount ?: 0) > 0
                    val isUnlocked = progress.unlockedSubchapterIds.contains(sub.id)
                    val offsetX = offsets.getOrElse(index) { 0 }.dp

                    if (index > 0) {
                        Box(
                            modifier = Modifier
                                .width(3.dp)
                                .height(18.dp)
                                .background(
                                    if (isUnlocked) {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                        )
                    }

                    SubchapterPathNode(
                        subchapter = sub,
                        isCompleted = isCompleted,
                        isUnlocked = isUnlocked,
                        offsetX = offsetX,
                        onClick = { if (isUnlocked) onStartSubchapter(sub) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SubchapterPathNode(
    subchapter: SubchapterContent,
    isCompleted: Boolean,
    isUnlocked: Boolean,
    offsetX: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit
) {
    val nodeBg: Color
    val nodeContent: Color
    when {
        isCompleted -> {
            nodeBg = MaterialTheme.colorScheme.primary
            nodeContent = MaterialTheme.colorScheme.onPrimary
        }
        isUnlocked -> {
            nodeBg = MaterialTheme.colorScheme.primaryContainer
            nodeContent = MaterialTheme.colorScheme.onPrimaryContainer
        }
        else -> {
            nodeBg = MaterialTheme.colorScheme.surfaceVariant
            nodeContent = MaterialTheme.colorScheme.onSurfaceVariant
        }
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = isUnlocked, onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 8.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset(x = offsetX / 4)
                .size(56.dp)
                .clip(CircleShape)
                .background(nodeBg)
        ) {
            if (isCompleted) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Dokončeno",
                    tint = nodeContent
                )
            } else if (isUnlocked) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "Spustit",
                    tint = nodeContent
                )
            } else {
                Icon(
                    imageVector = Icons.Filled.Lock,
                    contentDescription = "Zamčeno",
                    tint = nodeContent
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${subchapter.code}: ${subchapter.titleDe}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = if (isUnlocked) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = subchapter.titleCs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = if (isUnlocked) 1f else 0.45f)
        ) {
            Text(
                text = "+${subchapter.xpReward} XP",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onTertiaryContainer,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun UpcomingLessonCard(meta: LessonMeta) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Lekce ${meta.number} · ${meta.level}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                AssistChip(
                    onClick = {},
                    enabled = false,
                    label = { Text("Připravujeme") }
                )
            }
            Text(
                text = "${meta.titleDe} — ${meta.titleCs}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = meta.grammarSummaryCs,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun TechnicalVocabPreviewCard() {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Build,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = "Odborná lexika pro strojaře (Fáze 2)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Geometrie, matematické operace, nářadí, automobil, stroje a počítač k ústní zkoušce.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
