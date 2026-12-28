package eu.kanade.tachiyomi.ui.home

import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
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
import androidx.navigation3.runtime.result.LocalResultEventBus
import kotlinx.coroutines.launch
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import logcat.LogPriority
import mihon.core.navigation.LocalNavigator
import mihon.core.navigation.MangaRoute
import tachiyomi.core.common.util.system.logcat
import tachiyomi.domain.chapter.model.Chapter
import tachiyomi.domain.history.interactor.GetHistory
import tachiyomi.domain.history.interactor.GetNextChapters
import tachiyomi.domain.history.model.HistoryWithRelations
import tachiyomi.domain.homefeedback.model.HomeFeedback
import tachiyomi.domain.homefeedback.model.HomeFeedbackPreference
import tachiyomi.domain.homefeedback.model.HomeFeedbackWriteResult
import tachiyomi.domain.homefeedback.repository.HomeFeedbackRepository
import tachiyomi.domain.manga.interactor.GetManga
import tachiyomi.domain.manga.model.Manga
import tachiyomi.domain.manga.model.asMangaCover
import tachiyomi.domain.updates.interactor.GetUpdates
import tachiyomi.domain.updates.model.UpdatesWithRelations
import tachiyomi.i18n.MR
import tachiyomi.presentation.core.components.material.Scaffold
import tachiyomi.presentation.core.i18n.stringResource
import kotlin.time.Clock

@Composable
fun HomeTab() {
    val context = LocalContext.current
    val navigator = LocalNavigator.current
    val resultBus = LocalResultEventBus.current
    val viewModel = metroViewModel<HomeViewModel>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val visibleReadingItem = state.readingItem?.takeUnless {
        state.feedbackByMangaId[it.manga.id]?.hidden == true
    }
    val recentlyRead = state.recentlyRead
        .filterNot { it.mangaId == state.readingItem?.manga?.id }
        .filterNot { state.feedbackByMangaId[it.mangaId]?.hidden == true }
        .take(4)
    val readingMangaIds = buildSet {
        state.readingItem?.manga?.id?.let(::add)
        recentlyRead.forEach { add(it.mangaId) }
    }
    val readingUpdates = state.readingUpdates
        .filterNot { it.mangaId in readingMangaIds }
        .filterNot { state.feedbackByMangaId[it.mangaId]?.hidden == true }
        .take(4)

    YomiraHomeTheme {
        Scaffold { contentPadding ->
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(contentPadding)
                        .padding(horizontal = 20.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(28.dp),
                ) {
                    HomeIntroduction()

                    state.feedbackNotice?.let { notice ->
                        HomeMessageCard(
                            message = stringResource(
                                when (notice) {
                                    HomeViewModel.FeedbackNotice.IncognitoBlocked ->
                                        MR.strings.home_feedback_incognito_blocked
                                    HomeViewModel.FeedbackNotice.EntryMissing ->
                                        MR.strings.home_feedback_entry_missing
                                    HomeViewModel.FeedbackNotice.Failed ->
                                        MR.strings.home_feedback_save_failed
                                },
                            ),
                        )
                    }

                    // Deliberately honest until a real recommendation provider is integrated.
                    HomePersonalPickPlaceholder()

                    if (visibleReadingItem != null || state.readingItem == null || state.isLoading || state.hasError) {
                        HomeSection(
                            title = stringResource(MR.strings.home_continue_reading),
                        ) {
                            when {
                                visibleReadingItem != null -> {
                                    val item = visibleReadingItem
                                    ContinueReadingCard(
                                        item = item,
                                        onContinue = {
                                            context.startActivity(
                                                ReaderActivity.newIntent(
                                                    context,
                                                    item.chapter.mangaId,
                                                    item.chapter.id,
                                                ),
                                            )
                                        },
                                        feedback = state.feedbackByMangaId[item.manga.id],
                                        onPreference = {
                                            viewModel.setPreference(item.manga.id, it)
                                        },
                                        onAlreadyRead = {
                                            viewModel.setAlreadyRead(
                                                item.manga.id,
                                                !(state.feedbackByMangaId[item.manga.id]?.alreadyRead ?: false),
                                            )
                                        },
                                        onHidden = { viewModel.setHidden(item.manga.id, true) },
                                    )
                                    if (state.hasError) {
                                        HomeMessageCard(
                                            message = stringResource(MR.strings.home_refresh_error),
                                        )
                                    }
                                }
                                state.isLoading -> HomeLoadingState()
                                state.hasError -> HomeMessageCard(
                                    message = stringResource(MR.strings.home_loading_error),
                                )
                                else -> HomeMessageCard(
                                    message = stringResource(MR.strings.home_no_reading),
                                )
                            }
                        }
                    }

                    if (recentlyRead.isNotEmpty()) {
                        HomeSection(
                            title = stringResource(MR.strings.home_recently_read),
                            onSeeAll = { resultBus.sendResult(result = TabEvent.History) },
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = recentlyRead,
                                    key = { it.mangaId },
                                ) { item ->
                                    HomeShelfCard(
                                        title = item.title,
                                        feedback = state.feedbackByMangaId[item.mangaId],
                                        onPreference = {
                                            viewModel.setPreference(item.mangaId, it)
                                        },
                                        onAlreadyRead = {
                                            viewModel.setAlreadyRead(
                                                item.mangaId,
                                                !(state.feedbackByMangaId[item.mangaId]?.alreadyRead ?: false),
                                            )
                                        },
                                        onHidden = { viewModel.setHidden(item.mangaId, true) },
                                        cover = {
                                            MangaCover.Book(
                                                data = item.coverData,
                                                contentDescription = item.title,
                                                onClick = { navigator.push(MangaRoute(item.mangaId)) },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (readingUpdates.isNotEmpty()) {
                        HomeSection(
                            title = stringResource(MR.strings.home_reading_updates),
                            onSeeAll = { resultBus.sendResult(result = TabEvent.Updates) },
                        ) {
                            LazyRow(
                                contentPadding = PaddingValues(end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = readingUpdates,
                                    key = { it.chapterId },
                                ) { item ->
                                    HomeShelfCard(
                                        title = item.mangaTitle,
                                        subtitle = item.chapterName,
                                        feedback = state.feedbackByMangaId[item.mangaId],
                                        onPreference = {
                                            viewModel.setPreference(item.mangaId, it)
                                        },
                                        onAlreadyRead = {
                                            viewModel.setAlreadyRead(
                                                item.mangaId,
                                                !(state.feedbackByMangaId[item.mangaId]?.alreadyRead ?: false),
                                            )
                                        },
                                        onHidden = { viewModel.setHidden(item.mangaId, true) },
                                        cover = {
                                            MangaCover.Book(
                                                data = item.coverData,
                                                contentDescription = item.mangaTitle,
                                                onClick = { navigator.push(MangaRoute(item.mangaId)) },
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    if (state.hiddenFeedback.isNotEmpty()) {
                        HomeSection(title = stringResource(MR.strings.home_feedback_hidden_section)) {
                            LazyRow(
                                contentPadding = PaddingValues(end = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                items(
                                    items = state.hiddenFeedback,
                                    key = { it.manga.id },
                                ) { item ->
                                    HomeShelfCard(
                                        title = item.manga.title,
                                        feedback = item.feedback,
                                        onPreference = {
                                            viewModel.setPreference(item.manga.id, it)
                                        },
                                        onAlreadyRead = {
                                            viewModel.setAlreadyRead(item.manga.id, !item.feedback.alreadyRead)
                                        },
                                        onHidden = { viewModel.setHidden(item.manga.id, false) },
                                        cover = {
                                            MangaCover.Book(
                                                data = item.manga.asMangaCover(),
                                                contentDescription = item.manga.title,
                                                onClick = { navigator.push(MangaRoute(item.manga.id)) },
                                            )
                                        },
                                    )
                                }
                            }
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

@Composable
private fun HomeIntroduction() {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(
            text = "YOMIRA",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
            letterSpacing = 2.2.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = stringResource(MR.strings.home),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Text(
            text = stringResource(MR.strings.home_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomePersonalPickPlaceholder() {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = stringResource(MR.strings.home_picked_for_you),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface,
            ),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 116.dp, height = 164.dp)
                        .padding(1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = "✦",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(MR.strings.home_personal_pick_empty_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(MR.strings.home_personal_pick_empty_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HomeSection(
    title: String,
    onSeeAll: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (onSeeAll != null) {
                TextButton(
                    onClick = onSeeAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = stringResource(MR.strings.home_see_all),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        content()
    }
}

@Composable
private fun ContinueReadingCard(
    item: HomeViewModel.ReadingItem,
    onContinue: () -> Unit,
    feedback: HomeFeedback?,
    onPreference: (HomeFeedbackPreference) -> Unit,
    onAlreadyRead: () -> Unit,
    onHidden: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MangaCover.Book(
                data = item.manga.asMangaCover(),
                modifier = Modifier.width(112.dp),
                contentDescription = item.manga.title,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = item.manga.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = item.chapter.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                HomeFeedbackMenu(
                    feedback = feedback,
                    onPreference = onPreference,
                    onAlreadyRead = onAlreadyRead,
                    onHidden = onHidden,
                )
                Button(
                    onClick = onContinue,
                    shape = RoundedCornerShape(14.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                ) {
                    Text(stringResource(MR.strings.home_continue))
                }
            }
        }
    }
}

@Composable
private fun HomeShelfCard(
    title: String,
    subtitle: String? = null,
    feedback: HomeFeedback? = null,
    onPreference: (HomeFeedbackPreference) -> Unit = {},
    onAlreadyRead: () -> Unit = {},
    onHidden: () -> Unit = {},
    cover: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.width(112.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        cover()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            HomeFeedbackMenu(feedback, onPreference, onAlreadyRead, onHidden)
        }
        if (subtitle != null) {
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun HomeFeedbackMenu(
    feedback: HomeFeedback?,
    onPreference: (HomeFeedbackPreference) -> Unit,
    onAlreadyRead: () -> Unit,
    onHidden: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val menuDescription = stringResource(MR.strings.action_menu)
    Box {
        IconButton(
            modifier = Modifier.semantics { contentDescription = menuDescription },
            onClick = { expanded = true },
        ) {
            Text("⋮", style = MaterialTheme.typography.titleLarge)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = {
                    Text(
                        (if (feedback?.preference == HomeFeedbackPreference.MORE_LIKE_THIS) "✓ " else "") +
                            stringResource(MR.strings.home_feedback_more_like_this),
                    )
                },
                onClick = {
                    expanded = false
                    onPreference(
                        if (feedback?.preference == HomeFeedbackPreference.MORE_LIKE_THIS) {
                            HomeFeedbackPreference.NEUTRAL
                        } else {
                            HomeFeedbackPreference.MORE_LIKE_THIS
                        },
                    )
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        (if (feedback?.preference == HomeFeedbackPreference.NOT_INTERESTED) "✓ " else "") +
                            stringResource(MR.strings.home_feedback_not_interested),
                    )
                },
                onClick = {
                    expanded = false
                    onPreference(
                        if (feedback?.preference == HomeFeedbackPreference.NOT_INTERESTED) {
                            HomeFeedbackPreference.NEUTRAL
                        } else {
                            HomeFeedbackPreference.NOT_INTERESTED
                        },
                    )
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (feedback?.alreadyRead == true) {
                                MR.strings.home_feedback_mark_unread
                            } else {
                                MR.strings.home_feedback_already_read
                            },
                        ),
                    )
                },
                onClick = {
                    expanded = false
                    onAlreadyRead()
                },
            )
            DropdownMenuItem(
                text = {
                    Text(
                        stringResource(
                            if (feedback?.hidden == true) {
                                MR.strings.home_feedback_show
                            } else {
                                MR.strings.home_feedback_hide
                            },
                        ),
                    )
                },
                onClick = {
                    expanded = false
                    onHidden()
                },
            )
        }
    }
}

@Composable
private fun HomeMessageCard(message: String) {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = message,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HomeLoadingState() {
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = MaterialTheme.colorScheme.primary,
                strokeWidth = 2.dp,
            )
        }
    }
}

/**
 * Home shelf actions resolve projection IDs back to the current Manga row before writing.
 * The repository remains the only feedback store and owns exact source-entry identity.
 */
@Inject
@ViewModelKey
@ContributesIntoMap(AppScope::class, binding = binding<ViewModel>())
class HomeViewModel(
    private val getNextChapters: GetNextChapters,
    private val getManga: GetManga,
    private val getHistory: GetHistory,
    private val getUpdates: GetUpdates,
    private val homeFeedbackRepository: HomeFeedbackRepository,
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

    fun setPreference(mangaId: Long, preference: HomeFeedbackPreference) {
        updateFeedback(mangaId) { target ->
            homeFeedbackRepository.setPreference(
                target.sourceId,
                target.remoteUrl,
                preference,
                Clock.System.now().toEpochMilliseconds(),
            )
        }
    }

    fun setAlreadyRead(mangaId: Long, alreadyRead: Boolean) {
        updateFeedback(mangaId) { target ->
            homeFeedbackRepository.setAlreadyRead(
                target.sourceId,
                target.remoteUrl,
                alreadyRead,
                Clock.System.now().toEpochMilliseconds(),
            )
        }
    }

    fun setHidden(mangaId: Long, hidden: Boolean) {
        updateFeedback(mangaId) { target ->
            homeFeedbackRepository.setHidden(
                target.sourceId,
                target.remoteUrl,
                hidden,
                Clock.System.now().toEpochMilliseconds(),
            )
        }
    }

    private fun updateFeedback(
        mangaId: Long,
        write: suspend (HomeFeedbackTarget) -> HomeFeedbackWriteResult,
    ) {
        viewModelScope.launch {
            try {
                val manga = getManga.await(mangaId)
                if (manga == null) {
                    _state.update { it.copy(feedbackNotice = FeedbackNotice.EntryMissing) }
                    return@launch
                }
                when (write(manga.toHomeFeedbackTarget())) {
                    HomeFeedbackWriteResult.Saved,
                    HomeFeedbackWriteResult.NoChange,
                    -> _state.update { it.copy(feedbackNotice = null) }
                    HomeFeedbackWriteResult.IncognitoBlocked ->
                        _state.update { it.copy(feedbackNotice = FeedbackNotice.IncognitoBlocked) }
                    HomeFeedbackWriteResult.SourceEntryMissing ->
                        _state.update { it.copy(feedbackNotice = FeedbackNotice.EntryMissing) }
                }
                refreshFeedback()
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                logcat(LogPriority.ERROR, exception)
                _state.update { it.copy(feedbackNotice = FeedbackNotice.Failed) }
            }
        }
    }

    private suspend fun refreshFeedback() {
        try {
            val records = homeFeedbackRepository.getAll()
            val attached = records.mapNotNull { record ->
                record.attachedMangaId?.let { it to record }
            }.toMap()
            val hidden = records.filter { it.hidden && it.attachedMangaId != null }.mapNotNull { record ->
                try {
                    getManga.await(requireNotNull(record.attachedMangaId))?.let { manga ->
                        HiddenFeedbackItem(manga, record)
                    }
                } catch (exception: CancellationException) {
                    throw exception
                } catch (exception: Exception) {
                    logcat(LogPriority.ERROR, exception)
                    null
                }
            }
            _state.update { it.copy(feedbackByMangaId = attached, hiddenFeedback = hidden) }
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            logcat(LogPriority.ERROR, exception)
        }
    }

    fun refresh() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, hasError = false) }
            try {
                refreshFeedback()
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

    data class HiddenFeedbackItem(
        val manga: Manga,
        val feedback: HomeFeedback,
    )

    enum class FeedbackNotice {
        IncognitoBlocked,
        EntryMissing,
        Failed,
    }

    data class State(
        val isLoading: Boolean = true,
        val readingItem: ReadingItem? = null,
        val hasError: Boolean = false,
        val recentlyRead: List<HistoryWithRelations> = emptyList(),
        val readingUpdates: List<UpdatesWithRelations> = emptyList(),
        val feedbackByMangaId: Map<Long, HomeFeedback> = emptyMap(),
        val hiddenFeedback: List<HiddenFeedbackItem> = emptyList(),
        val feedbackNotice: FeedbackNotice? = null,
    )
}
