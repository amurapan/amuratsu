package org.skepsun.kototoro.search.ui.compose

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import org.skepsun.kototoro.home.data.PopularCatalog
import org.skepsun.kototoro.home.data.PopularCatalogPreview
import org.skepsun.kototoro.home.data.PopularCatalogRepository

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class SearchHomeViewModel @Inject constructor(repository: PopularCatalogRepository) : ViewModel() {
    private val refresh = MutableStateFlow(0)

    val recommendations = combine(PopularCatalog.entries.map { catalog ->
        refresh.flatMapLatest { repository.preview(catalog, refresh = it != 0) }
            .onStart { emit(PopularCatalogPreview()) }
    }) { previews ->
        PopularCatalog.entries.zip(previews.toList()).toMap()
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        PopularCatalog.entries.associateWith { PopularCatalogPreview() },
    )

    fun retry() = refresh.update { it + 1 }
}
