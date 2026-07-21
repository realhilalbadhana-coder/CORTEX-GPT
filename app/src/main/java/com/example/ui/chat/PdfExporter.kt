package com.example.ui.chat

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.widget.Toast
import com.example.data.database.ChatMessageEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object PdfExporter {

    fun exportChatToPdf(context: Context, sessionTitle: String, messages: List<ChatMessageEntity>) {
        if (messages.isEmpty()) {
            Toast.makeText(context, "No chat messages to export", Toast.LENGTH_SHORT).show()
            return
        }

        try {
            val pdfDocument = PdfDocument()
            val pageWidth = 595 // Standard A4 Width in PostScript points (72 points/inch)
            val pageHeight = 842 // Standard A4 Height
            val margin = 50
            val maxTextWidth = pageWidth - (margin * 2)
            
            // Set up Paints
            val bgPaint = Paint().apply {
                color = Color.parseColor("#0F172A") // Elegant Dark Slate background
                style = Paint.Style.FILL
            }
            
            val titlePaint = Paint().apply {
                color = Color.parseColor("#38BDF8") // Cyan Header Accent
                textSize = 20f
                isFakeBoldText = true
                isAntiAlias = true
            }

            val subtitlePaint = Paint().apply {
                color = Color.parseColor("#94A3B8")
                textSize = 10f
                isAntiAlias = true
            }

            val textPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                textSize = 11f
                isAntiAlias = true
            }

            val rolePaint = Paint().apply {
                color = Color.parseColor("#F1F5F9")
                textSize = 12f
                isFakeBoldText = true
                isAntiAlias = true
            }

            val dividerPaint = Paint().apply {
                color = Color.parseColor("#334155")
                strokeWidth = 1f
                style = Paint.Style.STROKE
            }

            var pageNumber = 1
            var pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
            var page = pdfDocument.startPage(pageInfo)
            var canvas: Canvas = page.canvas

            // Fill initial background
            canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

            // Draw Header
            var yPosition = 60f
            canvas.drawText("AI Chatbot Export", margin.toFloat(), yPosition, titlePaint)
            yPosition += 20f
            
            val dateStr = SimpleDateFormat("MMMM d, yyyy - hh:mm a", Locale.getDefault()).format(Date())
            canvas.drawText("Topic: $sessionTitle  |  Exported: $dateStr", margin.toFloat(), yPosition, subtitlePaint)
            
            yPosition += 15f
            canvas.drawLine(margin.toFloat(), yPosition, (pageWidth - margin).toFloat(), yPosition, dividerPaint)
            yPosition += 30f

            // Process message rendering with text wrapping & automatic page break
            messages.forEach { msg ->
                val roleLabel = if (msg.role == "user") "● You" else "✦ AI Assistant"
                rolePaint.color = if (msg.role == "user") Color.parseColor("#38BDF8") else Color.parseColor("#818CF8")

                // Ensure space for the sender label
                if (yPosition + 30 > pageHeight - margin) {
                    // Page Break
                    pdfDocument.finishPage(page)
                    pageNumber++
                    pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                    page = pdfDocument.startPage(pageInfo)
                    canvas = page.canvas
                    canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
                    yPosition = 50f
                }

                canvas.drawText(roleLabel, margin.toFloat(), yPosition, rolePaint)
                yPosition += 18f

                // If document was attached, print its detail
                if (msg.docName != null) {
                    val docText = "Attached file: [${msg.docName}]"
                    val wrappedDoc = wrapText(docText, textPaint, maxTextWidth)
                    wrappedDoc.forEach { line ->
                        if (yPosition + 20 > pageHeight - margin) {
                            pdfDocument.finishPage(page)
                            pageNumber++
                            pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                            page = pdfDocument.startPage(pageInfo)
                            canvas = page.canvas
                            canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
                            yPosition = 50f
                        }
                        canvas.drawText(line, (margin + 10).toFloat(), yPosition, subtitlePaint)
                        yPosition += 15f
                    }
                }

                // Wrap and draw message text
                val wrappedLines = wrapText(msg.text, textPaint, maxTextWidth)
                wrappedLines.forEach { line ->
                    if (yPosition + 20 > pageHeight - margin) {
                        pdfDocument.finishPage(page)
                        pageNumber++
                        pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
                        page = pdfDocument.startPage(pageInfo)
                        canvas = page.canvas
                        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)
                        yPosition = 50f
                    }
                    canvas.drawText(line, margin.toFloat(), yPosition, textPaint)
                    yPosition += 16f
                }

                // Spacing after message
                yPosition += 16f
                canvas.drawLine(margin.toFloat(), yPosition, (pageWidth - margin).toFloat(), yPosition, dividerPaint)
                yPosition += 25f
            }

            pdfDocument.finishPage(page)

            // Save PDF into Public Downloads folder (Scoped Storage safe)
            val downloadsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
            if (!downloadsDir.exists()) {
                downloadsDir.mkdirs()
            }
            
            val fileName = "AI_Chat_${System.currentTimeMillis()}.pdf"
            val file = File(downloadsDir, fileName)
            val outputStream = FileOutputStream(file)
            pdfDocument.writeTo(outputStream)
            outputStream.flush()
            outputStream.close()
            pdfDocument.close()

            Toast.makeText(context, "Exported successfully: ${file.absolutePath}", Toast.LENGTH_LONG).show()
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(context, "Export failed: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    // Wrap long lines dynamically based on Paint metrics
    private fun wrapText(text: String, paint: Paint, maxWidth: Int): List<String> {
        val wrappedLines = mutableListOf<String>()
        val paragraphLines = text.split("\n")
        
        for (rawLine in paragraphLines) {
            val words = rawLine.split(" ")
            var currentLine = ""
            
            for (word in words) {
                val testLine = if (currentLine.isEmpty()) word else "$currentLine $word"
                val testWidth = paint.measureText(testLine)
                if (testWidth <= maxWidth) {
                    currentLine = testLine
                } else {
                    if (currentLine.isNotEmpty()) {
                        wrappedLines.add(currentLine)
                    }
                    currentLine = word
                }
            }
            if (currentLine.isNotEmpty()) {
                wrappedLines.add(currentLine)
            }
        }
        return wrappedLines
    }
}
