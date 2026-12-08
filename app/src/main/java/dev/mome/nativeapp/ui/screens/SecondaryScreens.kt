package dev.mome.nativeapp.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import dev.mome.nativeapp.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import dev.mome.nativeapp.Movie
import dev.mome.nativeapp.ProviderContentRef

@Composable
internal fun WatchlistScreen(movies: List<Movie>, providers: List<ProviderContentRef>,
    onMovie: (Movie) -> Unit, onProvider: (ProviderContentRef) -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
        PageHeader("Watchlist")
        if (movies.isEmpty() && providers.isEmpty()) {
            LibraryEmptyState(R.drawable.watch_bookmark, "Your watchlist is empty",
                "Save a movie or show from its details page.", Modifier.fillMaxSize())
        } else {
            LazyVerticalGrid(GridCells.Adaptive(100.dp), modifier = Modifier.springEdge(),
                contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (movies.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("Movies and shows", style = MaterialTheme.typography.titleMedium) }
                items(movies, key = { "catalog:${it.id}" }) { movie ->
                    PosterCard(movie.title, movie.poster, Modifier.fillMaxWidth()) { onMovie(movie) }
                }
            }
            if (providers.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { Text("From providers", style = MaterialTheme.typography.titleMedium) }
                items(providers, key = { "provider:${it.provider.value}:${it.link}" }) { ref ->
                    Column {
                        PosterCard(ref.title, ref.image, Modifier.fillMaxWidth()) { onProvider(ref) }
                        Text(ref.provider.displayName, style = MaterialTheme.typography.labelMedium, color = MomeMuted)
                    }
                }
            }
            }
        }
    }
}

@Composable
internal fun MovieGrid(movies: List<Movie>, onSelect: (Movie) -> Unit) {
    LazyVerticalGrid(GridCells.Adaptive(100.dp), modifier = Modifier.springEdge(),
        contentPadding = PaddingValues(18.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(movies, key = { it.id }) { movie ->
            Column {
                PosterCard(movie.title, movie.poster, Modifier.fillMaxWidth()) { onSelect(movie) }
                if (movie.rating.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp),
                    ) {
                        MomeIcon("star", size = 11.dp, color = Color(0xFFFFC107))
                        Text(movie.rating, style = MaterialTheme.typography.labelMedium, color = MomeMuted)
                    }
                }
            }
        }
    }
}
