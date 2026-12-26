package com.aninetbox.android.domain.usecase

import com.aninetbox.android.data.repository.ContentRepository
import com.aninetbox.android.data.repository.LibraryRepository
import com.aninetbox.android.domain.model.Content
import com.aninetbox.android.domain.model.Filters
import kotlinx.coroutines.flow.first

/** Popular titles in the genres the user watches most, excluding what they already watched. */
class RecommendationsUseCase(private val content: ContentRepository, private val library: LibraryRepository) {
    suspend operator fun invoke(): List<Content> {
        val history = library.history.first()
        val top = history.flatMap { it.genres.split(",") }.filter { it.isNotBlank() }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.take(2).map { it.key }
        if (top.isEmpty()) return emptyList()
        val seen = history.map { it.contentId }.toSet()
        return content.browse(Filters(), 1, genres = top).items.filter { it.id !in seen }.take(15)
    }
}
