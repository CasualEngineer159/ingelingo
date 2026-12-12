package cz.ingelingo.app.ui.reference

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cz.ingelingo.app.data.model.GrammarSection
import cz.ingelingo.app.data.model.VocabItem
import cz.ingelingo.app.ui.theme.ArticleDasColor
import cz.ingelingo.app.ui.theme.ArticleDerColor
import cz.ingelingo.app.ui.theme.ArticleDieColor

/** Reference tab switching between searchable Dictionary and Czech Grammar overview. */
@Composable
fun ReferenceScreen(
    vocabulary: List<VocabItem>,
    grammarSections: List<GrammarSection>,
    onSpeakGerman: (String) -> Unit,
    onOpenGrammar: (GrammarSection) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by remember { mutableIntStateOf(0) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
            ) {
                Text("Slovník")
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
            ) {
                Text("Gramatika")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (selectedSegment == 0) {
            DictionaryContent(
                vocabulary = vocabulary,
                onSpeakGerman = onSpeakGerman
            )
        } else {
            GrammarListContent(
                sections = grammarSections,
                onOpenGrammar = onOpenGrammar
            )
        }
    }
}

@Composable
private fun DictionaryContent(
    vocabulary: List<VocabItem>,
    onSpeakGerman: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var lessonFilter by remember { mutableStateOf<Int?>(null) }

    val availableLessons = remember(vocabulary) {
        vocabulary.map { it.lessonNumber }.distinct().sorted()
    }

    val filtered = remember(vocabulary, query, lessonFilter) {
        val trimmed = query.trim().lowercase()
        vocabulary.filter { item ->
            val matchesLesson = lessonFilter == null || item.lessonNumber == lessonFilter
            val matchesQuery = trimmed.isEmpty() ||
                item.german.lowercase().contains(trimmed) ||
                item.czech.lowercase().contains(trimmed) ||
                (item.article?.lowercase()?.contains(trimmed) == true)
            matchesLesson && matchesQuery
        }
    }

    OutlinedTextField(
        value = query,
        onValueChange = { query = it },
        singleLine = true,
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
        placeholder = { Text("Hledat německy nebo česky…") },
        modifier = Modifier.fillMaxWidth()
    )

    Spacer(modifier = Modifier.height(8.dp))

    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = lessonFilter == null,
            onClick = { lessonFilter = null },
            label = { Text("Vše (${vocabulary.size})") }
        )
        availableLessons.forEach { num ->
            FilterChip(
                selected = lessonFilter == num,
                onClick = { lessonFilter = if (lessonFilter == num) null else num },
                label = { Text("Lekce $num") }
            )
        }
    }

    Spacer(modifier = Modifier.height(8.dp))

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(filtered, key = { it.id }) { item ->
            VocabCard(item = item, onSpeak = {
                val spoken = listOfNotNull(item.article, item.german).joinToString(" ")
                onSpeakGerman(spoken)
            })
        }
    }
}

@Composable
private fun VocabCard(
    item: VocabItem,
    onSpeak: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!item.article.isNullOrBlank()) {
                        val color = when (item.article) {
                            "der" -> ArticleDerColor
                            "die" -> ArticleDieColor
                            "das" -> ArticleDasColor
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Text(
                            text = "${item.article} ",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = color
                        )
                    }
                    Text(
                        text = item.german + (item.plural?.let { ", $it" } ?: ""),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
                Text(
                    text = item.czech,
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "L${item.lessonNumber}·${item.subchapterCode} · ${item.partOfSpeech}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!item.exampleDe.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${item.exampleDe} (${item.exampleCs.orEmpty()})",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onSpeak) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                    contentDescription = "Přehrát výslovnost"
                )
            }
        }
    }
}

@Composable
private fun GrammarListContent(
    sections: List<GrammarSection>,
    onOpenGrammar: (GrammarSection) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        items(sections, key = { it.id }) { section ->
            Card(
                onClick = { onOpenGrammar(section) },
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Text(
                            text = "Lekce ${section.lessonNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = section.titleCs,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = section.summaryCs,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
