package org.skepsun.kototoro.discover.ui.category

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.dp
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.search.discovery.DiscoveryFormat
import org.skepsun.kototoro.search.ui.compose.AvailableEditions
import android.os.Bundle
import androidx.activity.viewModels
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dagger.hilt.android.AndroidEntryPoint
import org.skepsun.kototoro.R
import org.skepsun.kototoro.core.nav.AppRouter
import org.skepsun.kototoro.core.nav.router
import org.skepsun.kototoro.core.ui.BaseComposeActivity
import org.skepsun.kototoro.core.ui.adaptive.TvTextButton
import org.skepsun.kototoro.core.ui.adaptive.tvIconButtonRing
import org.skepsun.kototoro.core.ui.buttons.IconButton
import org.skepsun.kototoro.core.ui.search.CatalogFilterSheet
import org.skepsun.kototoro.filter.ui.FilterCoordinator
import org.skepsun.kototoro.parsers.model.ContentState
import org.skepsun.kototoro.scrobbling.common.domain.model.ScrobblerService
import org.skepsun.kototoro.tracking.discovery.domain.isTrackingDateDrivenCategory

@AndroidEntryPoint
class DiscoverCategoryActivity : BaseComposeActivity(), FilterCoordinator.Owner {
    private val viewModel by viewModels<DiscoverCategoryViewModel>()

    override val filterCoordinator: FilterCoordinator
        get() = viewModel.filterCoordinator

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val serviceName = intent.getStringExtra(AppRouter.KEY_ID) ?: return finish()
        val initialCategoryId = intent.getStringExtra(AppRouter.KEY_KIND) ?: return finish()
        val initialTitleRes = intent.getIntExtra(AppRouter.KEY_TITLE, 0)
        val popularCatalog = intent.getBooleanExtra("popular_catalog", false)
        viewModel.initialize(serviceName, initialCategoryId, popularCatalog)
        setComposeContent {
            val service = remember(serviceName) { ScrobblerService.entries.firstOrNull { it.name == serviceName } }
                ?: return@setComposeContent
            val items by viewModel.content.collectAsStateWithLifecycle(emptyList())
            val loading by viewModel.isLoading.collectAsStateWithLifecycle(false)
            val selectedDate by viewModel.selectedCalendarDateMillis.collectAsStateWithLifecycle()
            val filters by viewModel.catalogFilters.collectAsStateWithLifecycle()
            var categoryId by remember { mutableStateOf(initialCategoryId) }
            var titleRes by remember { mutableStateOf(initialTitleRes) }
            var showSort by remember { mutableStateOf(false) }
            var showDatePicker by remember { mutableStateOf(false) }
            var showCatalogFilters by remember { mutableStateOf(false) }
            var availableOnly by rememberSaveable { mutableStateOf(popularCatalog) }
            val sortOptions = viewModel.getCurrentSortOptions()

            Scaffold(
                topBar = {
                    TopAppBar(
                        title = {
                            Text(
                                if (titleRes != 0) getString(titleRes) else getString(R.string.app_name),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        },
                        navigationIcon = {
                            IconButton(onClick = ::finishAfterTransition, modifier = Modifier.tvIconButtonRing()) {
                                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = null)
                            }
                        },
                        actions = {
                            if (!availableOnly && sortOptions.size > 1) {
                                IconButton(onClick = { showSort = true }, modifier = Modifier.tvIconButtonRing()) {
                                    Icon(Icons.Outlined.Sort, contentDescription = getString(R.string.sort_by))
                                }
                            }
                            if (popularCatalog && !availableOnly) {
                                FilledTonalButton(onClick = { showCatalogFilters = true }) {
                                    Text(getString(if (filters.isNotEmpty()) R.string.catalog_filter_applied else R.string.filter))
                                }
                            } else if (!popularCatalog && !isTrackingDateDrivenCategory(categoryId)) {
                                IconButton(
                                    onClick = { router.showFilterSheet() },
                                    modifier = Modifier.tvIconButtonRing(),
                                ) {
                                    Icon(Icons.Outlined.FilterList, contentDescription = getString(R.string.filter))
                                }
                            }
                        },
                    )
                },
            ) { padding ->
                Column(Modifier.padding(padding)) {
                    if (popularCatalog) {
                        Row(Modifier.padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(availableOnly, { availableOnly = true }, { Text(getString(R.string.available_editions)) })
                            FilterChip(!availableOnly, { availableOnly = false }, { Text(getString(R.string.catalog_all_titles)) })
                        }
                    }
                    if (availableOnly) {
                        val format = if (initialCategoryId == PopularCatalog.ANIME.category)
                            DiscoveryFormat.ANIME else DiscoveryFormat.MANGA
                        LazyColumn(Modifier.padding(horizontal = 12.dp)) {
                            item { AvailableEditions(format, router) }
                        }
                    } else DiscoverCategoryScreen(
                        items = items,
                        isRefreshing = loading,
                        isDateDriven = isTrackingDateDrivenCategory(categoryId),
                        selectedCalendarDateMillis = selectedDate,
                        service = service,
                        onRefresh = viewModel::refresh,
                        onLoadMore = viewModel::loadNextPage,
                        onItemClick = { item, _, _ ->
                            if (viewModel.supportsDetails(service.name)) {
                                router.openTrackingSiteDetails(service, item.manga.id, item.manga.publicUrl, popularCatalog)
                            } else {
                                (item.manga.url ?: item.manga.publicUrl)?.takeIf(String::isNotBlank)?.let(router::openExternalBrowser)
                            }
                        },
                        onDateClick = { showDatePicker = true },
                        onTodayClick = viewModel::selectToday,
                        onDayClick = viewModel::applyDayFilter,
                        modifier = Modifier,
                    )
                }
            }
            if (showCatalogFilters) {
                val statuses = listOf(null, ContentState.ONGOING, ContentState.FINISHED, ContentState.UPCOMING)
                CatalogFilterSheet(
                    statusLabels = listOf(R.string.all, R.string.catalog_status_ongoing,
                        R.string.catalog_status_finished, R.string.catalog_status_upcoming).map(::getString),
                    initialStatusIndex = statuses.indexOf(filters.states.singleOrNull()).coerceAtLeast(0),
                    initialYear = filters.year.takeIf { it > 0 },
                    validYears = 1900..(java.time.LocalDate.now().year + 5),
                    onApply = { index, year ->
                        viewModel.applyCatalogFilters(statuses[index], year)
                        showCatalogFilters = false
                    },
                    onDismiss = { showCatalogFilters = false },
                )
            }
            if (showSort) {
                AlertDialog(
                    onDismissRequest = { showSort = false },
                    title = { Text(getString(R.string.sort_by)) },
                    text = {
                        androidx.compose.foundation.layout.Column {
                            sortOptions.forEach { option ->
                                TvTextButton(onClick = {
                                    viewModel.applySortOption(option.id)?.let {
                                        categoryId = it.targetCategoryId ?: categoryId
                                        titleRes = it.nameResId
                                    }
                                    showSort = false
                                }) {
                                    RadioButton(selected = option.id == viewModel.getSelectedSortOptionId(), onClick = null)
                                    Text(getString(option.nameResId))
                                }
                            }
                        }
                    },
                    confirmButton = {},
                )
            }
            if (showDatePicker) {
                val pickerState = rememberDatePickerState(initialSelectedDateMillis = selectedDate)
                DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TvTextButton(onClick = {
                            pickerState.selectedDateMillis?.let(viewModel::applyDateFilter)
                            showDatePicker = false
                        }) { Text(getString(android.R.string.ok)) }
                    },
                    dismissButton = {
                        TvTextButton(onClick = { showDatePicker = false }) { Text(getString(android.R.string.cancel)) }
                    },
                ) { DatePicker(state = pickerState) }
            }
        }
    }
}
