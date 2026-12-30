package ios.silv.gembrowse

import androidx.paging.PagingSource
import androidx.paging.PagingState

/** A spot in the newest-first list, ordered by (visitedAt, visitId). */
data class VisitKey(val visitedAt: Long, val visitId: Long)

private fun VisitRow.key() = VisitKey(visitedAt, visitId)

/**
 * Loads in both directions from any point. The key passed to Refresh and Append is
 * an exclusive upper bound; the key passed to Prepend is an exclusive lower bound.
 */
class VisitPagingSource(
    private val dao: HistoryDao,
    private val query: String,
) : PagingSource<VisitKey, VisitRow>() {

    override suspend fun load(params: LoadParams<VisitKey>): LoadResult<VisitKey, VisitRow> =
        try {
            val key = params.key
            val size = params.loadSize
            when (params) {
                is LoadParams.Prepend -> {
                    val rows = dao.visitsNewer(query, key!!.visitedAt, key.visitId, size).asReversed()
                    LoadResult.Page(
                        data = rows,
                        prevKey = rows.firstOrNull()?.key().takeIf { rows.size == size },
                        nextKey = rows.lastOrNull()?.key(),
                    )
                }

                else -> {
                    var from = key ?: LATEST
                    var rows = dao.visitsOlder(query, from.visitedAt, from.visitId, size)
                    // everything at or below the key was deleted: fall back to the newest
                    if (rows.isEmpty() && params is LoadParams.Refresh && key != null) {
                        from = LATEST
                        rows = dao.visitsOlder(query, from.visitedAt, from.visitId, size)
                    }
                    LoadResult.Page(
                        data = rows,
                        prevKey = rows.firstOrNull()?.key().takeIf { from != LATEST },
                        nextKey = rows.lastOrNull()?.key().takeIf { rows.size == size },
                    )
                }
            }
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            LoadResult.Error(e)
        }

    override fun getRefreshKey(state: PagingState<VisitKey, VisitRow>): VisitKey? {
        val anchor = state.anchorPosition ?: return null
        val row = state.closestItemToPosition(anchor) ?: return null
        // + 1 so the anchor row itself is included
        return VisitKey(row.visitedAt, row.visitId + 1)
    }

    private companion object {
        val LATEST = VisitKey(Long.MAX_VALUE, Long.MAX_VALUE)
    }
}