package com.deniscerri.ytdl.browser.model

data class SelectionFilters(
    val mediaKind: MediaKind = MediaKind.ALL,
    val query: String = "",
    val minDurationSeconds: Long = 0,
    val onlySupported: Boolean = true
)

data class SelectionState(
    val selectedIds: Set<String> = emptySet(),
    val filters: SelectionFilters = SelectionFilters()
) {
    fun isSelected(id: String): Boolean = selectedIds.contains(id)

    fun toggle(id: String): SelectionState {
        val next = if (selectedIds.contains(id)) selectedIds - id else selectedIds + id
        return copy(selectedIds = next)
    }

    fun selectAll(items: List<DetectedMedia>): SelectionState {
        val filtered = filterItems(items).filter { !it.isProtected }
        return copy(selectedIds = filtered.map { it.id }.toSet())
    }

    fun clear(): SelectionState = copy(selectedIds = emptySet())

    fun invert(items: List<DetectedMedia>): SelectionState {
        val eligible = filterItems(items).filter { !it.isProtected }.map { it.id }.toSet()
        val inverted = eligible - selectedIds
        return copy(selectedIds = inverted)
    }

    fun filterItems(items: List<DetectedMedia>): List<DetectedMedia> {
        return items.filter { item ->
            val matchKind = filters.mediaKind == MediaKind.ALL || item.mediaKind == filters.mediaKind
            val matchQuery = filters.query.isBlank() || item.title.contains(filters.query, ignoreCase = true)
            val matchDuration = (item.durationSeconds ?: 0) >= filters.minDurationSeconds
            val matchSupported = !filters.onlySupported || !item.isProtected
            matchKind && matchQuery && matchDuration && matchSupported
        }
    }
}

