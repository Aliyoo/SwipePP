package com.example

import androidx.compose.ui.geometry.Offset
import com.example.data.PhotoItemEntity
import com.example.ui.LocationCluster
import com.example.ui.components.ProjectedClusterMeta
import com.example.ui.components.buildVisibleAggregatedPins
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootprintPrintCollisionTest {
    private fun stop(name: String, x: Double, y: Double, count: Int = 1): ProjectedClusterMeta {
        val photos = List(count) {
            PhotoItemEntity(
                id = name.hashCode().toLong() + it, year = 2026, month = 1, day = 1,
                takenAtMillis = it.toLong(), fileSizeBytes = 10, widthPx = 300, heightPx = 450
            )
        }
        return ProjectedClusterMeta(LocationCluster(name, 30.0, 120.0, photos, photos.first(), count, count * 10L), x, y)
    }

    private fun layout(
        stops: List<ProjectedClusterMeta>,
        selected: String? = null,
        budget: Int = 12
    ) = buildVisibleAggregatedPins(
        metas = stops, selectedLocationName = selected, viewportWidthPx = 400f, viewportHeightPx = 500f,
        minSeparationPx = 36f, selectedSeparationPx = 48f, singleHeightPx = 45f,
        groupWidthPx = 64f, groupHeightPx = 73f, maxVisiblePins = budget,
        project = { x, y -> Offset(x.toFloat(), y.toFloat()) }
    )

    @Test fun diagonalPrintsCanIntersectEvenWhenTheirAnchorsAreNotWithinAnOldRadius() {
        val pins = layout(listOf(stop("a", 100.0, 100.0, 3), stop("b", 130.0, 137.0), stop("c", 220.0, 155.0)))
        assertEquals(2, pins.size)
        assertEquals(listOf("a", "b"), pins.first().members.map { it.locationName })
        assertEquals(4, pins.first().totalPhotosCount)
        assertEquals(100f, pins.first().screenX, 0f)
    }

    @Test fun widerStackResolvesItsOwnCollisionWithoutFollowingAnInvisibleChain() {
        val pins = layout(listOf(
            stop("hero", 100.0, 140.0, 8), stop("prior", 145.0, 140.0, 4),
            stop("near", 105.0, 140.0), stop("far", 194.0, 140.0)
        ))
        assertEquals(2, pins.size)
        assertEquals(setOf("hero", "near", "prior"), pins.first().members.map { it.locationName }.toSet())
        assertEquals("far", pins.last().stableKey)
    }

    @Test fun activeAnchorStaysVisibleAndBudgetNeverAbsorbsUnrelatedPlaces() {
        val pins = layout(listOf(
            stop("other", 94.0, 120.0, 12), stop("selected", 100.0, 123.0), stop("far", 300.0, 358.0)
        ), selected = "selected", budget = 1)
        assertEquals("selected", pins.single().stableKey)
        assertTrue(pins.single().isSelected)
        assertEquals(setOf("selected", "other"), pins.single().members.map { it.locationName }.toSet())
    }
}
