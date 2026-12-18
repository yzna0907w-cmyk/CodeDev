package com.yznacodedev

import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class CodeCompletionEngineTest {
    @Test
    fun suggestsConsoleMembersFromMemberAccess() {
        val result = completionSuggestions("console.lo", 10, CodeLanguage.JAVASCRIPT)
        assertTrue(result.contains("log"))
    }

    @Test
    fun suggestsIdentifiersAlreadyDeclaredInTheProject() {
        val code = "const playerHealth = 100;\nplayerH"
        val result = completionSuggestions(code, code.length, CodeLanguage.JAVASCRIPT)
        assertTrue(result.contains("playerHealth"))
    }

    @Test
    fun suggestsHtmlAttributesInsideAnOpeningTag() {
        val code = "<button cla"
        val result = completionSuggestions(code, code.length, CodeLanguage.HTML)
        assertTrue(result.contains("class"))
    }

    @Test
    fun suggestsCssValuesAfterAPropertyColon() {
        val code = "button { display: fl"
        val result = completionSuggestions(code, code.length, CodeLanguage.CSS)
        assertTrue(result.contains("flex"))
    }

    @Test
    fun suggestsCppStandardLibraryMembers() {
        val code = "std::vec"
        val result = completionSuggestions(code, code.length, CodeLanguage.CPP)
        assertTrue(result.contains("vector"))
    }

    @Test
    fun suppressesSuggestionsInsideComments() {
        val code = "// console.lo"
        val result = completionSuggestions(code, code.length, CodeLanguage.JAVASCRIPT)
        assertTrue(result.isEmpty())
    }

    @Test
    fun suppressesSuggestionsInsideStrings() {
        val code = "const text = \"console.lo"
        val result = completionSuggestions(code, code.length, CodeLanguage.JAVASCRIPT)
        assertFalse(result.contains("log"))
        assertTrue(result.isEmpty())
    }
}
