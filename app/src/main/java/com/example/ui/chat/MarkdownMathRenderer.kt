package com.example.ui.chat

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun RenderResponseText(
    text: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    
    SelectionContainer(modifier = modifier) {
        Column {
            // Split by triple backticks for code blocks
            val parts = text.split("```")
            parts.forEachIndexed { index, part ->
                if (index % 2 == 1) {
                    // This is a Code Block
                    val lines = part.trim().split("\n")
                    val language = if (lines.isNotEmpty() && lines[0].length < 15 && !lines[0].contains(" ")) {
                        lines[0]
                    } else {
                        "code"
                    }
                    val codeContent = if (language != "code" && lines.size > 1) {
                        lines.drop(1).joinToString("\n")
                    } else {
                        part.trim()
                    }
                    CodeBlockCard(language = language, code = codeContent, context = context)
                    Spacer(modifier = Modifier.height(10.dp))
                } else {
                    // Parse text paragraphs, inline code, headers, bullet lists, block and inline math
                    val paragraphs = part.split("\n\n")
                    paragraphs.forEach { para ->
                        if (para.trim().isNotEmpty()) {
                            RenderParagraph(para.trim())
                            Spacer(modifier = Modifier.height(10.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RenderParagraph(para: String) {
    when {
        // Heading 1, 2, 3
        para.startsWith("# ") -> {
            Text(
                text = para.removePrefix("# "),
                style = TextStyle(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                ),
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
        para.startsWith("## ") -> {
            Text(
                text = para.removePrefix("## "),
                style = TextStyle(
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFF1F5F9)
                ),
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
        para.startsWith("### ") -> {
            Text(
                text = para.removePrefix("### "),
                style = TextStyle(
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFE2E8F0)
                ),
                modifier = Modifier.padding(vertical = 4.dp)
            )
        }
        // Bullet Point
        para.startsWith("- ") || para.startsWith("* ") -> {
            val listItems = para.split(Regex("\\n[-*]\\s"))
            listItems.forEach { item ->
                val cleanItem = item.replace(Regex("^[-*]\\s"), "")
                Row(modifier = Modifier.padding(start = 8.dp, top = 2.dp, bottom = 2.dp)) {
                    Text(
                        text = "•",
                        color = Color(0xFF38BDF8), // Cyan Accent
                        fontSize = 16.sp,
                        modifier = Modifier.padding(end = 8.dp)
                    )
                    Text(
                        text = buildMarkdownAndMathString(cleanItem),
                        style = TextStyle(fontSize = 15.sp, color = Color(0xFFCBD5E1), lineHeight = 22.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
        // Block math $$ ... $$
        para.startsWith("$$") && para.endsWith("$$") -> {
            val mathContent = para.trim().removeSurrounding("$$").trim()
            MathBlockCard(mathContent)
        }
        // Multi-line lines (check for inline block equations inside text)
        else -> {
            // Check if there are internal block formulas $$ inside paragraph
            if (para.contains("$$")) {
                val blockParts = para.split("$$")
                blockParts.forEachIndexed { i, blockPart ->
                    if (i % 2 == 1) {
                        MathBlockCard(blockPart.trim())
                    } else if (blockPart.isNotEmpty()) {
                        Text(
                            text = buildMarkdownAndMathString(blockPart),
                            style = TextStyle(fontSize = 15.sp, color = Color(0xFFCBD5E1), lineHeight = 22.sp)
                        )
                    }
                }
            } else {
                Text(
                    text = buildMarkdownAndMathString(para),
                    style = TextStyle(fontSize = 15.sp, color = Color(0xFFCBD5E1), lineHeight = 22.sp)
                )
            }
        }
    }
}

@Composable
fun CodeBlockCard(language: String, code: String, context: Context) {
    var copied by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF0F172A) // Dark slate background
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column {
            // Topbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF1E293B))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.lowercase(),
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.weight(1f))
                IconButton(
                    onClick = {
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val clip = ClipData.newPlainText("Copied Code", code)
                        clipboard.setPrimaryClip(clip)
                        copied = true
                        Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
                            copied = false
                        }, 2000)
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Default.Check else Icons.Default.ContentCopy,
                        contentDescription = "Copy code",
                        tint = if (copied) Color(0xFF4ADE80) else Color(0xFF94A3B8),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            // Code Content
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = code,
                    style = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        color = Color(0xFFE2E8F0),
                        lineHeight = 18.sp
                    )
                )
            }
        }
    }
}

@Composable
fun MathBlockCard(formula: String) {
    Card(
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF1E293B)
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "∫  [ LaTeX Equation ]  ∂",
                color = Color(0xFF38BDF8),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = formula,
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 15.sp,
                    fontStyle = FontStyle.Italic,
                    color = Color(0xFFF1F5F9),
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

// Built-in Markdown text highlighting helper
fun buildMarkdownAndMathString(raw: String): AnnotatedString {
    return buildAnnotatedString {
        var cursor = 0
        val regex = Regex("(\\*\\*.*?\\*\\*|`.*?`|\\$.*?\\$)")
        val matches = regex.findAll(raw)

        for (match in matches) {
            val matchRange = match.range
            // Append plain text leading to the match
            if (matchRange.first > cursor) {
                append(raw.substring(cursor, matchRange.first))
            }

            val matchText = match.value
            when {
                // Bold: **text**
                matchText.startsWith("**") && matchText.endsWith("**") -> {
                    val content = matchText.substring(2, matchText.length - 2)
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White))
                    append(content)
                    pop()
                }
                // Inline Code: `code`
                matchText.startsWith("`") && matchText.endsWith("`") -> {
                    val content = matchText.substring(1, matchText.length - 1)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            background = Color(0xFF1E293B),
                            color = Color(0xFFF43F5E),
                            fontSize = 13.sp
                        )
                    )
                    append(" $content ")
                    pop()
                }
                // Inline Math: $math$
                matchText.startsWith("$") && matchText.endsWith("$") -> {
                    val content = matchText.substring(1, matchText.length - 1)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontStyle = FontStyle.Italic,
                            color = Color(0xFF38BDF8), // Cyan math accent
                            fontWeight = FontWeight.SemiBold
                        )
                    )
                    append(content)
                    pop()
                }
            }
            cursor = matchRange.last + 1
        }

        if (cursor < raw.length) {
            append(raw.substring(cursor))
        }
    }
}
