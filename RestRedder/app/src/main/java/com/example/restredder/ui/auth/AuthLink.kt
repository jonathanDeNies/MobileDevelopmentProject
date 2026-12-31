package com.example.restredder.ui.auth

import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle

/**
 * One line with a question and a link, e.g. "Already have an account? Log in".
 * The whole line can be tapped; only the link is underlined, so it's clear without the color.
 */
@Composable
internal fun AuthLink(question: String, link: String, onClick: () -> Unit, enabled: Boolean = true) {
    val colors = MaterialTheme.colorScheme
    // Unspecified: follows the button's own color for "disabled".
    val linkColor = if (enabled) colors.primary else Color.Unspecified
    TextButton(
        onClick = onClick,
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = colors.onSurface)
    ) {
        Text(
            text = buildAnnotatedString {
                append(question)
                append(" ")
                withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                    append(link)
                }
            },
            textAlign = TextAlign.Center
        )
    }
}
