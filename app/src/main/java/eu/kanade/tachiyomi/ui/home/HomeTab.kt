package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation3.runtime.result.LocalResultEventBus
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.binding
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import dev.zacsweers.metrox.viewmodel.metroViewModel
import eu.kanade.presentation.manga.components.MangaCover
import eu.kanade.tachiyomi.ui.main.MainActivity
import eu.kanade.tachiyomi.ui.reader.ReaderActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import logcat.LogPriority
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import kotlin.time.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.updates.interactor.GetUpdates
import tachiyomi.domain.updates.model.UpdatesWithRelations
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlin.time.Clock
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource

@Composable
fun HomeTab() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val resultBus = LocalResultEventBus.current
    val viewModel = metroViewModel<HomeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val readingMangaIds = buildSet {
        state.readingItem?.manga?.id?.let(::add)
        state.recentlyRead.take(4).forEach { add(it.mangaId) }
    }
    val recentlyRead = state.recentlyRead
        .filterNot { it.mangaId == state.readingItem?.manga?.id }
        .take(4)
    val readingUpdates = state.readingUpdates
        .filterNot { it.mangaId in readingMangaIds }
        .take(4)

    Scaffold { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(MR.strings.home),
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = stringResource(MR.strings.home_subtitle),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = stringResource(MR.strings.home_continue_reading),
                style = MaterialTheme.typography.titleLarge,
            )

            when {
                state.isLoading -> CircularProgressIndicator()
                state.hasError -> Text(stringResource(MR.strings.home_loading_error))
                state.readingItem != null -> {
                    val item = requireNotNull(state.readingItem)
                    Card {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            MangaCover.Book(
                                data = item.manga.asMangaCover(),
                                modifier = Modifier.width(104.dp),
                                contentDescription = item.manga.title,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = item.manga.title,
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = item.chapter.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Button(
                                    onClick = {
                                        context.startActivity(
                                            ReaderActivity.newIntent(
                                                context,
                                                item.chapter.mangaId,
                                                item.chapter.id,
                                            ),
                                        )
                                    },
                                ) {
                                    Text(stringResource(MR.strings.home_continue))
                                }
                            }
                        }
                    }
                }
                else -> Text(stringResource(MR.strings.home_no_reading))
            }

            if (recentlyRead.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(MR.strings.home_recently_read),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = { resultBus.sendResult(result = TabEvent.History) }) {
                        Text(stringResource(MR.strings.home_see_all))
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = recentlyRead,
                        key = { it.mangaId },
                    ) { item ->
                        Column(
                            modifier = Modifier.width(104.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MangaCover.Book(
                                data = item.coverData,
                                contentDescription = item.title,
                                onClick = { navigator.push(MangaRoute(item.mangaId)) },
                            )
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }

            if (readingUpdates.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(MR.strings.home_reading_updates),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    TextButton(onClick = { resultBus.sendResult(result = TabEvent.Updates) }) {
                        Text(stringResource(MR.strings.home_see_all))
                    }
                }
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(
                        items = readingUpdates,
                        key = { it.mangaId },
                    ) { item ->
                        Column(
                            modifier = Modifier.width(112.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            MangaCover.Book(
                                data = item.coverData,
                                contentDescription = item.mangaTitle,
                                onClick = { navigator.push(MangaRoute(item.mangaId)) },
                            )
                            Text(
                                text = item.mangaTitle,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                            )
                            Text(
                                text = item.chapterName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
            }
        }
    }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refresh()
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.isLoading) {
        if (!state.isLoading) {
            (context as? MainActivity)?.ready = true
        }
    }
    ReportDrawnWhen { !state.isLoading }
}

@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class HomeViewModel(
    private val getNextChapters: GetNextChapters,
    private val getManga: GetManga,
    private val getHistory: GetHistory,
    private val getUpdates: GetUpdates,
) : ViewModel() {

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private var refreshJob: Job? = null

    init {
        viewModelScope.launch {
            getHistory.subscribeRecentlyRead()
                .catch { logcat(LogPriority.ERROR, it) }
                .collect { history ->
                    _state.update { it.copy(recentlyRead = history) }
                }
        }
        viewModelScope.launch {
            getUpdates.subscribeHomeUpdates(
                after = Clock.System.now().minus(30, DateTimeUnit.DAY, TimeZone.currentSystemDefault()),
            )
                .catch { logcat(LogPriority.ERROR, it) }
                .collect { updates ->
                    _state.update { it.copy(readingUpdates = updates) }
                }
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, hasError = false, readingItem = null) }
            try {
                val chapter = getNextChapters.await(onlyUnread = false).firstOrNull()
                val manga = chapter?.let { getManga.await(it.mangaId) }
                _state.update {
                    it.copy(
                        isLoading = false,
                        readingItem = if (chapter != null && manga != null) ReadingItem(manga, chapter) else null,
                    )
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (_: Exception) {
                _state.update { it.copy(isLoading = false, hasError = true) }
            }
        }
    }

    data class ReadingItem(
        val manga: Manga,
        val chapter: Chapter,
    )

    data class State(
        val isLoading: Boolean = true,
        val readingItem: ReadingItem? = null,
        val hasError: Boolean = false,
        val recentlyRead: List<HistoryWithRelations> = emptyList(),
        val readingUpdates: List<UpdatesWithRelations> = emptyList(),
    )
}
