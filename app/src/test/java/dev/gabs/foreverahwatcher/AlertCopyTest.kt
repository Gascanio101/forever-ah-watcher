package dev.gabs.foreverahwatcher

import dev.gabs.foreverahwatcher.domain.TriggerMode
import dev.gabs.foreverahwatcher.domain.buildAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlertCopyTest {
    @Test
    fun notificationNamesPriceCountHoursAndTheEstimate() {
        val alert = buildAlert(
            itemName = "Linen Cloth",
            mode = TriggerMode.BUY,
            currentCopper = 20,
            targetCopper = 25,
            matchUnits = 1240,
            consecutiveHours = 3,
            soldLabel = "Est. sold ~40 last hour (listings disappeared with ≥2h left)",
            houseLabel = "EU · PvP · Alliance Auction House (#110)",
        )
        assertEquals("Linen Cloth · Buy target", alert.title)
        assertTrue(alert.text.contains("Now 20c · target 25c"))
        assertTrue(alert.text.contains("1,240 items at or below target"))
        assertTrue(alert.text.contains("At target: 3h"))
        assertTrue(alert.text.contains("Est. sold ~40"))
        assertTrue(alert.text.contains("EU · PvP · Alliance Auction House (#110)"))
    }
}
