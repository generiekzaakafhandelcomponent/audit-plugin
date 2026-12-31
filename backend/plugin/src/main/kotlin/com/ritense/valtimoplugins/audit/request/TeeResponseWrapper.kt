/*
 * Copyright 2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ritense.valtimoplugins.audit.request

import jakarta.servlet.ServletOutputStream
import jakarta.servlet.http.HttpServletResponse
import jakarta.servlet.http.HttpServletResponseWrapper
import java.io.PrintWriter
import java.io.Writer
import java.nio.charset.Charset

/**
 * Writes through to the response and keeps a copy of the first `limit` bytes of a JSON response. Never
 * buffers the response itself, so streaming and large responses are unaffected; downloads and other
 * non-JSON responses are not copied at all.
 */
class TeeResponseWrapper(
    response: HttpServletResponse,
    limit: Int,
) : HttpServletResponseWrapper(response) {
    private val copy = BoundedCopy(limit)
    private var outputStream: ServletOutputStream? = null
    private var writer: PrintWriter? = null

    val overflowed: Boolean get() = copy.overflowed

    fun content(): ByteArray = copy.content()

    fun body() = CapturedBody(content(), overflowed)

    override fun getOutputStream(): ServletOutputStream {
        check(writer == null) { "getWriter() has already been called" }
        return outputStream ?: stream().also { outputStream = it }
    }

    override fun getWriter(): PrintWriter {
        writer?.let { return it }
        check(outputStream == null) { "getOutputStream() has already been called" }
        // The container's own writer, so the container still flushes it at the end of the request.
        val delegate = super.getWriter()
        return (teeWriter(delegate) ?: delegate).also { writer = it }
    }

    /** Null for a non-JSON response; also when the copy can't be made: the response is written all the same. */
    private fun teeWriter(delegate: PrintWriter): PrintWriter? {
        if (!BodyCopyingRequestWrapper.isJson(contentType)) return null
        val charset =
            try {
                Charset.forName(characterEncoding ?: Charsets.UTF_8.name())
            } catch (_: IllegalArgumentException) {
                copy.abandon()
                return null
            }
        return PrintWriter(TeeWriter(delegate, copy, charset))
    }

    // The content type is set before the body is written.
    private fun stream(): ServletOutputStream =
        if (BodyCopyingRequestWrapper.isJson(contentType)) {
            TeeOutputStream(super.getOutputStream(), copy)
        } else {
            super.getOutputStream()
        }

    override fun flushBuffer() {
        writer?.flush()
        super.flushBuffer()
    }

    override fun reset() {
        super.reset()
        copy.clear()
    }

    override fun resetBuffer() {
        super.resetBuffer()
        copy.clear()
    }
}

/** Writes through to [delegate] and records the encoded chars in [copy]. */
private class TeeWriter(
    private val delegate: Writer,
    private val copy: BoundedCopy,
    private val charset: Charset,
) : Writer() {
    override fun write(
        cbuf: CharArray,
        off: Int,
        len: Int,
    ) {
        delegate.write(cbuf, off, len)
        // No encoding once the copy is abandoned: a large response costs nothing extra.
        if (copy.overflowed) return
        val bytes = String(cbuf, off, len).toByteArray(charset)
        copy.record(bytes, 0, bytes.size)
    }

    override fun flush() = delegate.flush()

    override fun close() = delegate.close()
}
