package com.aurism.app

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Builds a plain-text, evidence-only summary for sharing or keeping in notes. */
fun formatIctAnalysisReport(snapshot: IctAnalysisSnapshot, zoneId: ZoneId = ZoneId.of("UTC")): String {
    require(snapshot.availability == AnalysisAvailability.READY) {
        "Only ready analysis snapshots can be exported"
    }
    val timestamp = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm z", Locale.US)
        .withZone(zoneId).format(Instant.ofEpochMilli(snapshot.evaluatedAtEpochMillis))
    return buildString {
        appendLine("AURISM · ICT ANALYSIS REPORT")
        appendLine("${snapshot.symbol} · ${snapshot.timeframe}")
        appendLine("Evaluated: $timestamp")
        appendLine("Status: ${snapshot.availability}")
        appendLine()
        appendLine("STRUCTURE")
        if (snapshot.structureEvents.isEmpty()) {
            appendLine("No qualifying structure event on the latest closed candle.")
        } else snapshot.structureEvents.forEach { event ->
            appendLine("${event.type} · ${event.direction}")
            appendLine("Reference: ${price(event.referencePrice)}")
            appendLine("Close confirmed: ${event.closeConfirmed}")
            appendLine("Displacement confirmed: ${event.displacementConfirmed}")
            appendLine(event.explanation)
            appendLine()
        }
        appendLine("CANDIDATE LIQUIDITY REFERENCES")
        if (snapshot.liquidityReferences.isEmpty()) appendLine("No candidate levels reported.")
        else snapshot.liquidityReferences.forEach { level ->
            appendLine("${level.type}: ${price(level.zone.lowerPrice)}–${price(level.zone.upperPrice)}")
            appendLine(level.sourceDescription)
        }
        if (snapshot.notes.isNotEmpty()) {
            appendLine()
            appendLine("NOTES")
            snapshot.notes.forEach(::appendLine)
        }
        appendLine()
        appendLine("Methodology: simplified AURISM research rules. Candidate liquidity levels are not verified resting orders.")
        appendLine("Educational observations only. Not financial advice or a trade instruction. No execution.")
    }
}

private fun price(value: Double): String = String.format(Locale.US, "%.2f", value)
