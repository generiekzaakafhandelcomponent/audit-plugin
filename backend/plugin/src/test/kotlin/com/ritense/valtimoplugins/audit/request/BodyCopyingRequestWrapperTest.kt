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

import com.ritense.valtimoplugins.audit.BaseTest
import jakarta.servlet.ReadListener
import jakarta.servlet.ServletInputStream
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletRequest
import java.io.IOException

class BodyCopyingRequestWrapperTest : BaseTest() {
    @Test
    fun `should copy a JSON body and still give the handler all of it`() {
        val wrapped = BodyCopyingRequestWrapper.wrap(json("""{"id":"1"}"""), 16) as BodyCopyingRequestWrapper

        assertThat(String(wrapped.body.content)).isEqualTo("""{"id":"1"}""")
        assertThat(wrapped.body.overflowed).isFalse()
        assertThat(wrapped.reader.readText()).isEqualTo("""{"id":"1"}""")
    }

    @Test
    fun `should flag a body over the cap but never truncate it for the handler`() {
        val wrapped = BodyCopyingRequestWrapper.wrap(json("0123456789"), 4) as BodyCopyingRequestWrapper

        assertThat(wrapped.body.overflowed).isTrue()
        assertThat(String(wrapped.inputStream.readAllBytes())).isEqualTo("0123456789")
    }

    @Test
    fun `should leave a body that is not JSON alone`() {
        val request = MockHttpServletRequest("POST", "/upload").apply { contentType = "multipart/form-data" }

        assertThat(BodyCopyingRequestWrapper.wrap(request, 16)).isSameAs(request)
    }

    @Test
    fun `should replay what was read and then the read error, as the request itself would`() {
        val broken = IOException("connection reset")
        val request =
            object : MockHttpServletRequest("POST", "/api/v1/test") {
                override fun getInputStream(): ServletInputStream = FailingInputStream("""{"na""".toByteArray(), broken)
            }.apply { contentType = "application/json" }

        val wrapped = BodyCopyingRequestWrapper.wrap(request, 16) as BodyCopyingRequestWrapper

        // The copy is incomplete: the contract must not read it as the body.
        assertThat(wrapped.body.overflowed).isTrue()
        val input = wrapped.inputStream
        assertThat(String(input.readNBytes(4))).isEqualTo("""{"na""")
        assertThat(input.isFinished).isFalse()
        assertThatThrownBy { input.read() }.isSameAs(broken)
    }

    @Test
    fun `should leave a request alone whose stream cannot be opened`() {
        val request =
            object : MockHttpServletRequest("POST", "/api/v1/test") {
                override fun getInputStream(): ServletInputStream =
                    throw IllegalStateException("getReader() was called")
            }.apply { contentType = "application/json" }

        assertThat(BodyCopyingRequestWrapper.wrap(request, 16)).isSameAs(request)
    }

    /** Gives [content], then fails with [failure]. */
    private class FailingInputStream(
        private val content: ByteArray,
        private val failure: IOException,
    ) : ServletInputStream() {
        private var position = 0

        override fun read(): Int = if (position < content.size) content[position++].toInt() else throw failure

        override fun isFinished() = false

        override fun isReady() = true

        override fun setReadListener(listener: ReadListener) = Unit
    }

    private fun json(body: String) =
        MockHttpServletRequest("POST", "/api/v1/test").apply {
            contentType = "application/json"
            setContent(body.toByteArray())
        }
}
