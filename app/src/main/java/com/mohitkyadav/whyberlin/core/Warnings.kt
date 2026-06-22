package com.mohitkyadav.whyberlin.core

// Service-warning extraction (mirrors Warnings.swift §12). Only type=="warning"
// remarks are surfaced; HTML-stripped, whitespace-collapsed, de-duplicated, and
// the useless "Information." placeholder dropped. Text stays upstream German.

object Warnings {
    private val tagRegex = Regex("</?[^>]+>")
    private val wsRegex = Regex("\\s+")

    fun extract(departures: List<Departure>): List<String> {
        val seen = HashSet<String>()
        val result = ArrayList<String>()
        for (dep in departures) {
            for (remark in dep.remarks.orEmpty()) {
                if (remark.type != "warning") continue
                val primary = cleanHtml(remark.text ?: "")
                val text = primary.ifEmpty { cleanHtml(remark.summary ?: "") }
                if (text.isEmpty() || text == "Information.") continue
                if (seen.add(text)) result.add(text)
            }
        }
        return result
    }

    fun cleanHtml(input: String): String =
        input.replace(tagRegex, " ").replace(wsRegex, " ").trim()
}
