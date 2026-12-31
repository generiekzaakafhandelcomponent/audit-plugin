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

import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletRequestWrapper
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.io.UnsupportedEncodingException
import java.nio.charset.Charset

/**
 * Reads up to [limit] bytes of a JSON body before the request is handled, so the contract can see it,
 * and replays them to the handler, followed by the rest of the stream. Other bodies are not touched.
 *
 * When reading the head fails (e.g. the client disconnects), the handler gets the bytes read so far and
 * then that same exception: what it would have got without the copy.
 */
class BodyCopyingRequestWrapper private constructor(
    request: HttpServletRequest,
    private val head: ByteArray,
    private val limit: Int,
    private val readFailure: Exception?,
) : HttpServletRequestWrapper(request) {
    private var stream: ServletInputStream? = null
    private var reader: BufferedReader? = null

    /** The copy of the body: the first [limit] bytes, overflowed when there were more or reading failed. */
    val body = CapturedBody(head.copyOf(minOf(head.size, limit)), head.size > limit || readFailure != null)

    override fun getInputStream(): ServletInputStream {
        check(reader == null) { "getReader() has already been called" }
        return stream ?: ReplayingInputStream(super.getInputStream()).also { stream = it }
    }

    override fun getReader(): BufferedReader {
        reader?.let { return it }
        check(stream == null) { "getInputStream() has already been called" }
        val encoding = characterEncoding ?: Charsets.UTF_8.name()
        // As the container: an unknown encoding is an UnsupportedEncodingException.
        val charset =
            try {
                Charset.forName(encoding)
            } catch (_: IllegalArgumentException) {
                throw UnsupportedEncodingException(encoding)
            }
        return BufferedReader(InputStreamReader(ReplayingInputStream(super.getInputStream()), charset))
            .also { reader = it }
    }

    private inner class ReplayingInputStream(
        private val rest: ServletInputStream,
    ) : ServletInputStream() {
        private var position = 0

        override fun read(): Int {
            if (position < head.size) return head[position++].toInt() and BYTE_MASK
            readFailure?.let { throw it }
            return rest.read()
        }

        override fun read(
            bytes: ByteArray,
            offset: Int,
            length: Int,
        ): Int {
            if (length == 0) return 0
            if (position >= head.size) {
                readFailure?.let { throw it }
                return rest.read(bytes, offset, length)
            }
            val count = minOf(length, head.size - position)
            System.arraycopy(head, position, bytes, offset, count)
            position += count
            return count
        }

        override fun isFinished(): Boolean =
            position >= head.size && readFailure == null && (head.size <= limit || rest.isFinished)

        override fun isReady(): Boolean = position < head.size || rest.isReady

        override fun setReadListener(listener: ReadListener) = rest.setReadListener(listener)
    }

    companion object {
        private const val BYTE_MASK = 0xff
        private const val CHUNK = 8 * 1024

        /**
         * Wraps a request with a JSON body; returns any other request as it is. Never throws: a request
         * whose stream can't be opened is returned as it is, a read failure is replayed to the handler.
         */
        fun wrap(
            request: HttpServletRequest,
            limit: Int,
        ): HttpServletRequest {
            val input =
                try {
                    if (!isJson(request.contentType)) return request
                    request.inputStream ?: return request
                } catch (_: Exception) {
                    // E.g. getReader() was already called: leave the request alone.
                    return request
                }
            val head = ByteArrayOutputStream()
            val failure =
                try {
                    readHead(input, head, limit + 1)
                    null
                } catch (e: Exception) {
                    e
                }
            return BodyCopyingRequestWrapper(request, head.toByteArray(), limit, failure)
        }

        /** Like `readNBytes`, but keeps what was read when the stream fails halfway. */
        private fun readHead(
            input: InputStream,
            head: ByteArrayOutputStream,
            max: Int,
        ) {
            val chunk = ByteArray(minOf(CHUNK, max))
            while (head.size() < max) {
                val count = input.read(chunk, 0, minOf(chunk.size, max - head.size()))
                if (count < 0) return
                head.write(chunk, 0, count)
            }
        }

        fun isJson(contentType: String?): Boolean = contentType?.contains("json", ignoreCase = true) == true
    }
}
