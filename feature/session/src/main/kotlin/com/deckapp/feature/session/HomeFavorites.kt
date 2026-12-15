package com.deckapp.feature.session

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.deckapp.core.domain.usecase.HomeFavorite
import com.deckapp.core.domain.usecase.HomeFavoriteKind
import com.deckapp.core.model.Session

@Composable
internal fun HomeFavorites(favorites: List<HomeFavorite>, session: Session?, onOpen: (HomeFavorite) -> Unit, onUse: (HomeFavorite, Long) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Favoritos", style = MaterialTheme.typography.titleMedium)
        if (favorites.isEmpty()) {
            Text("Marcá un mazo con la estrella o fijá una tabla o referencia para encontrarla acá.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(favorites, key = { "${it.kind}:${it.id}" }) { favorite ->
                    OutlinedCard(onClick = { onOpen(favorite) }, modifier = Modifier.width(210.dp)) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(when (favorite.kind) {
                                HomeFavoriteKind.DECK -> Icons.Default.Style
                                HomeFavoriteKind.RANDOM_TABLE -> Icons.Default.Casino
                                HomeFavoriteKind.REFERENCE_TABLE -> Icons.Default.TableChart
                                HomeFavoriteKind.RULE -> Icons.Default.Description
                            }, null, tint = MaterialTheme.colorScheme.primary)
                            Text(favorite.title, style = MaterialTheme.typography.titleSmall, minLines = 2, maxLines = 3)
                            Text(favorite.subtitle, style = MaterialTheme.typography.labelSmall)
                            if (session != null) {
                                TextButton(onClick = { onUse(favorite, session.id) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                                    Text("Usar en «${session.name}»", maxLines = 2)
                                }
                            } else {
                                TextButton(onClick = { onOpen(favorite) }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Abrir") }
                            }
                        }
                    }
                }
            }
        }
    }
}
