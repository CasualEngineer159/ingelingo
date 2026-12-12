package cz.ingelingo.app.ui.practice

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Practice hub featuring SRS Mistake Review and upcoming exam-training modes. */
@Composable
fun PracticeScreen(
    dueMistakesCount: Int,
    totalMistakesCount: Int,
    onStartMistakeReview: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Procvičování",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Cílený trénink problematických jevů a příprava na zkoušku.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Replay,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Opakování chyb (SRS)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = if (dueMistakesCount > 0) {
                            "Máš $dueMistakesCount úloh připravených k zopakování (celkem ve frontě: $totalMistakesCount)."
                        } else if (totalMistakesCount > 0) {
                            "Dnešní fronta chyb je prázdná! Další opakování se naplánují automaticky ($totalMistakesCount ve frontě)."
                        } else {
                            "Zatím nemáš žádné zaznamenané chyby. Jakmile při učení uděláš chybu, uloží se sem k procvičení."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = onStartMistakeReview,
                        enabled = dueMistakesCount > 0,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            if (dueMistakesCount > 0) {
                                "Procvičit chyby ($dueMistakesCount)"
                            } else {
                                "Žádné chyby k opakování"
                            }
                        )
                    }
                }
            }
        }

        item {
            UpcomingPracticeCard(
                icon = Icons.Filled.FitnessCenter,
                title = "Dril silných sloves (Fáze 2)",
                description = "Infinitiv → 2. os. j. č. → préteritum → příčestí minulé + haben/sein ze seznamu 70 silných sloves ke zkoušce."
            )
        }

        item {
            UpcomingPracticeCard(
                icon = Icons.Filled.GraphicEq,
                title = "Poslech, Mluvení a Čtení (Fáze 2)",
                description = "Německé TTS/STT úlohy, převod časů a čtení s porozuměním podle formátu testů."
            )
        }

        item {
            UpcomingPracticeCard(
                icon = Icons.Filled.EditNote,
                title = "Sloh a Ústní zkouška (Fáze 3)",
                description = "Offline šablony a vzory (SMS, pozvánky, brigáda), kartičky Sprechen A2 a volitelně Gemini API hodnocení s vlastním klíčem."
            )
        }
    }
}

@Composable
private fun UpcomingPracticeCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    description: String
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
