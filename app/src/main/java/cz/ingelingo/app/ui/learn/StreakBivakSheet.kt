package cz.ingelingo.app.ui.learn

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MilitaryTech
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.repository.DashboardProgress
import cz.ingelingo.app.data.repository.DateHelper
import cz.ingelingo.app.domain.ProgressionRules
import cz.ingelingo.app.ui.theme.StreakColor

/**
 * Bottom sheet displaying current streak, climber rank & milestone badges,
 * Bivak freeze tokens, and a 14-day calendar to schedule planned Bivak days ahead.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StreakBivakSheet(
    progress: DashboardProgress,
    bivakTokens: Int,
    dailyXpGoal: Int,
    onTogglePlannedBivak: (dateIso: String) -> Unit,
    onDismiss: () -> Unit
) {
    val upcomingDays = remember(progress.todayIso) {
        (0..13).map { offset ->
            val iso = DateHelper.addDaysIso(progress.todayIso, offset)
            offset to iso
        }
    }
    val milestones = listOf(7 to "Alpinista", 14 to "Horský vůdce", 30 to "Mistr hřebenů", 60 to "Legenda Alp", 100 to "Král vrcholu")

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = StreakColor,
                        modifier = Modifier.size(32.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "${progress.currentStreak} dní série",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Denní cíl: ${progress.todayXp} / $dailyXpGoal XP",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.MilitaryTech,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = progress.climberRank.titleCs,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                milestones.forEach { (days, title) ->
                    val reached = progress.currentStreak >= days
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (reached) Color(0xFFFEF3C7) else MaterialTheme.colorScheme.surfaceVariant,
                        border = if (reached) BorderStroke(1.dp, Color(0xFFD97706)) else null
                    ) {
                        Text(
                            text = "${days}d · $title",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (reached) FontWeight.Bold else FontWeight.Normal,
                            color = if (reached) Color(0xFF92400E) else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.AcUnit,
                        contentDescription = null,
                        tint = Color(0xFF0284C7)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Bivaky (zmrazení série)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFFE0F2FE)
                ) {
                    Text(
                        text = "$bivakTokens / ${ProgressionRules.MAX_BIVAK_TOKENS}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF0369A1),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "Klepnutím na budoucí den si naplánuješ Bivak — série se v ten den nepřeruší ani nepřičte. (+1 Bivak každých 7 dní série; při zapomenutí 1 den nouzově zachrání volný Bivak.)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                upcomingDays.forEach { (offset, iso) ->
                    val isToday = offset == 0
                    val isActiveToday = isToday && progress.activeGoalDates.contains(iso)
                    val isBivak = progress.bivakDates.contains(iso)
                    val shortLabel = iso.substring(5) // MM-DD
                    FilterChip(
                        selected = isBivak || isActiveToday,
                        onClick = {
                            if (!isToday) {
                                onTogglePlannedBivak(iso)
                            }
                        },
                        enabled = !isToday && (isBivak || bivakTokens > 0),
                        leadingIcon = when {
                            isActiveToday -> {
                                { Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            }
                            isBivak -> {
                                { Icon(Icons.Filled.AcUnit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            }
                            else -> null
                        },
                        label = {
                            Text(if (isToday) "Dnes ($shortLabel)" else shortLabel)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
