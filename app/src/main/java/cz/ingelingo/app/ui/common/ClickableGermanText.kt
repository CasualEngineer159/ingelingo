package cz.ingelingo.app.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.SlowMotionVideo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.model.LexiconEntry

private val germanWordRegex = Regex("[A-Za-zÀ-žß]+")
private val newWordHighlightColor = Color(0xFF7E22CE)
private val newWordBgColor = Color(0xFFF3E8FF)

/**
 * Displays German text where individual words can be tapped to open the progressive lexicon lookup
 * (when [enabled] is true — disabled inside tents and test-out) and newly introduced words in
 * [newWordSurfaceKeys] / [lookupWord] matching [newWordIds] are highlighted in purple (ZPD rule).
 */
@Composable
fun ClickableGermanText(
    text: String,
    enabled: Boolean,
    newWordIds: List<String>,
    lookupWord: (String) -> LexiconEntry?,
    onWordClick: (String, LexiconEntry?) -> Unit,
    modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = MaterialTheme.colorScheme.onSurface
) {
    val newIdsSet = remember(newWordIds) { newWordIds.toSet() }
    val annotated = remember(text, enabled, newIdsSet) {
        buildAnnotatedString {
            var cursor = 0
            for (match in germanWordRegex.findAll(text)) {
                val start = match.range.first
                val end = match.range.last + 1
                if (start > cursor) {
                    append(text.substring(cursor, start))
                }
                val token = match.value
                val entry = lookupWord(token)
                val isNew = entry != null && newIdsSet.contains(entry.id)

                val spanStyle = when {
                    isNew -> SpanStyle(
                        color = newWordHighlightColor,
                        background = newWordBgColor,
                        fontWeight = FontWeight.Bold,
                        textDecoration = if (enabled) TextDecoration.Underline else TextDecoration.None
                    )
                    enabled && entry != null -> SpanStyle(
                        color = color,
                        textDecoration = TextDecoration.Underline
                    )
                    else -> SpanStyle()
                }

                if (enabled) {
                    val link = LinkAnnotation.Clickable(
                        tag = token,
                        styles = TextLinkStyles(style = spanStyle)
                    ) {
                        onWordClick(token, entry)
                    }
                    withLink(link) {
                        append(token)
                    }
                } else {
                    withStyle(spanStyle) {
                        append(token)
                    }
                }
                cursor = end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }

    Text(
        text = annotated,
        style = style.copy(color = color),
        modifier = modifier
    )
}

/**
 * Bottom sheet showing translation, TTS playback (1.0x / 0.7x), and morphological details unlocked
 * progressively up to [highestReachedLesson].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LexiconLookupSheet(
    tappedToken: String,
    entry: LexiconEntry?,
    highestReachedLesson: Int,
    onSpeak: (String, Float) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (entry == null) {
                Text(
                    text = tappedToken,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Toto slovo zatím nemá podrobný záznam v lexikonu.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FilledTonalButton(onClick = { onSpeak(tappedToken, 1.0f) }) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Přehrát výslovnost")
                }
            } else {
                val showArticleAndPlural = highestReachedLesson >= 2 &&
                    entry.partOfSpeech.contains("podstatné jméno", ignoreCase = true)
                val headerWord = buildString {
                    if (showArticleAndPlural && !entry.article.isNullOrBlank()) {
                        append(entry.article).append(' ')
                    }
                    append(entry.lemma)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headerWord,
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append(entry.partOfSpeech)
                                if (showArticleAndPlural && !entry.plural.isNullOrBlank()) {
                                    append(" · mn. č. ${entry.plural}")
                                }
                                append(" · L${entry.introducedInLesson}")
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "Úroveň L$highestReachedLesson",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = entry.translationCs,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(14.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { onSpeak(entry.lemma, 1.0f) }) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Vyslovit")
                    }
                    OutlinedButton(onClick = { onSpeak(entry.lemma, 0.7f) }) {
                        Icon(Icons.Filled.SlowMotionVideo, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pomalu 0.7×")
                    }
                }

                val unlockedRows = entry.morphology.filter { it.minLesson <= highestReachedLesson }
                val lockedCount = entry.morphology.size - unlockedRows.size
                if (unlockedRows.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Gramatické tvary",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold
                    )
                    unlockedRows.forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = row.labelCs,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(0.42f)
                            )
                            Text(
                                text = row.value,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(0.58f)
                            )
                        }
                    }
                }
                if (lockedCount > 0) {
                    Text(
                        text = "+ $lockedCount dalších pokročilých tvarů se odemkne v dalších lekcích.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}
