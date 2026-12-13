/* Copyright 2025-2026 Eugene Petrenko (mcp@jonnyzzz.com); Copyright 2025-2026 JetBrains. Use of this source code is governed by the Apache 2.0 license. */
package com.jonnyzzz.mcpSteroid.filter

import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.parallel.Isolated
import java.io.ByteArrayOutputStream
import java.util.Locale
import kotlin.test.assertEquals

@Isolated("Temporarily changes the default number format locale")
class ClaudeOutputLocaleTest {
    @Test
    @DisplayName("Claude result statistics keep ASCII digits and decimal points across locales")
    fun statisticsDoNotDependOnLocale() {
        val input = """{"type":"result","cost_usd":0.0123,"total_cost_usd":0.9224,"duration_ms":1200,"num_turns":3}"""
        val expected = "[done] cost=\$0.0123 total=\$0.9224 time=1.2s turns=3"
        val original = Locale.getDefault(Locale.Category.FORMAT)
        try {
            for (locale in listOf(Locale.US, Locale.GERMANY, Locale.forLanguageTag("ru-RU"), Locale.forLanguageTag("ar-EG"))) {
                Locale.setDefault(Locale.Category.FORMAT, locale)
                val output = ByteArrayOutputStream()
                ClaudeOutputFilter().process(input.byteInputStream(), output)
                assertEquals(expected, output.toString(Charsets.UTF_8).trimEnd(), locale.toLanguageTag())
            }
        } finally {
            Locale.setDefault(Locale.Category.FORMAT, original)
        }
    }
}
