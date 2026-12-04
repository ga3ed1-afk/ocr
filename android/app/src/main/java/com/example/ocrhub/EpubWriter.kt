package com.example.ocrhub

import android.content.ContentResolver
import android.net.Uri
import java.io.BufferedOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

object EpubWriter {
    fun write(resolver: ContentResolver, target: Uri, title: String, text: String) {
        val output = resolver.openOutputStream(target) ?: error("لا يمكن فتح ملف الحفظ")
        ZipOutputStream(BufferedOutputStream(output), StandardCharsets.UTF_8).use { zip ->
            val safeTitle = escape(title.ifBlank { "كتاب مستخرج" })
            val paragraphs = text.replace("\r\n", "\n").split(Regex("\n\s*\n"))
                .filter { it.isNotBlank() }
                .joinToString("\n") { paragraph ->
                    val safe = escape(paragraph.trim()).replace("\n", "<br/>")
                    "<p>$safe</p>"
                }
            val chapter = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="ar" lang="ar" dir="rtl">
<head><title>$safeTitle</title><meta charset="UTF-8"/><link rel="stylesheet" type="text/css" href="style.css"/></head>
<body dir="rtl"><h1>$safeTitle</h1>$paragraphs</body></html>"""
            val css = """body{direction:rtl;text-align:justify;font-family:serif;line-height:1.9;margin:5%;}h1{text-align:center;margin:1em 0 2em;}p{margin:0 0 1em;text-indent:1em;white-space:normal;}"""
            val id = UUID.randomUUID().toString()
            val opf = """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" version="3.0" unique-identifier="bookid" xml:lang="ar" dir="rtl">
<metadata xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:identifier id="bookid">urn:uuid:$id</dc:identifier><dc:title>$safeTitle</dc:title><dc:language>ar</dc:language><meta property="dcterms:modified">2026-12-04T00:00:00Z</meta></metadata>
<manifest><item id="chapter" href="chapter.xhtml" media-type="application/xhtml+xml"/><item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/><item id="style" href="style.css" media-type="text/css"/></manifest>
<spine page-progression-direction="rtl"><itemref idref="chapter"/></spine></package>"""
            val nav = """<?xml version="1.0" encoding="UTF-8"?>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops" xml:lang="ar" lang="ar" dir="rtl"><head><title>الفهرس</title></head><body><nav epub:type="toc" id="toc"><h1>الفهرس</h1><ol><li><a href="chapter.xhtml">$safeTitle</a></li></ol></nav></body></html>"""
            put(zip, "mimetype", "application/epub+zip", stored = true)
            put(zip, "META-INF/container.xml", """<?xml version="1.0" encoding="UTF-8"?><container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container"><rootfiles><rootfile full-path="EPUB/package.opf" media-type="application/oebps-package+xml"/></rootfiles></container>""")
            put(zip, "EPUB/package.opf", opf)
            put(zip, "EPUB/nav.xhtml", nav)
            put(zip, "EPUB/style.css", css)
            put(zip, "EPUB/chapter.xhtml", chapter)
        }
    }

    private fun put(zip: ZipOutputStream, path: String, content: String, stored: Boolean = false) {
        val entry = ZipEntry(path)
        if (stored) {
            val bytes = content.toByteArray(StandardCharsets.UTF_8)
            val crc = java.util.zip.CRC32().apply { update(bytes) }
            entry.method = ZipEntry.STORED
            entry.size = bytes.size.toLong()
            entry.compressedSize = bytes.size.toLong()
            entry.crc = crc.value
        }
        zip.putNextEntry(entry)
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun escape(value: String): String = value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&apos;")
}