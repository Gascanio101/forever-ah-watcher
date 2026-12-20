package dev.gabs.foreverahwatcher.data

import dev.gabs.foreverahwatcher.data.api.asArr
import dev.gabs.foreverahwatcher.data.api.asObj
import dev.gabs.foreverahwatcher.data.api.longOrNull
import dev.gabs.foreverahwatcher.data.api.stringOrNull
import dev.gabs.foreverahwatcher.domain.AuctionLot
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

object LotCodec {
    fun encode(lots: List<AuctionLot>): String {
        val array = buildJsonArray {
            for (lot in lots) {
                add(buildJsonObject {
                    lot.unitBuyout?.let { put("u", it) }
                    put("q", lot.quantity)
                    put("c", lot.count)
                    lot.timeLeft?.let { put("t", it) }
                })
            }
        }
        return array.toString()
    }

    fun decode(json: String?): List<AuctionLot> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val array = Json.parseToJsonElement(json).asArr() ?: return emptyList()
            array.mapNotNull { row ->
                val obj = row.asObj() ?: return@mapNotNull null
                AuctionLot(
                    unitBuyout = obj.longOrNull("u"),
                    quantity = obj.longOrNull("q")?.toInt() ?: 0,
                    count = obj.longOrNull("c")?.toInt() ?: 1,
                    timeLeft = obj.stringOrNull("t"),
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
