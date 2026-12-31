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
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.springframework.mock.web.MockHttpServletResponse

class TeeResponseWrapperTest : BaseTest() {
    @Test
    fun `should write through and keep a copy`() {
        val response = MockHttpServletResponse()
        val wrapper = TeeResponseWrapper(response, 16)
        wrapper.contentType = "application/json"

        wrapper.writer.apply {
            write("""{"id":"1"}""")
            flush()
        }

        assertThat(response.contentAsString).isEqualTo("""{"id":"1"}""")
        assertThat(String(wrapper.content())).isEqualTo("""{"id":"1"}""")
        assertThat(wrapper.overflowed).isFalse()
    }

    @Test
    fun `should stop copying beyond the limit but never truncate the response`() {
        val response = MockHttpServletResponse()
        val wrapper = TeeResponseWrapper(response, 4)
        wrapper.contentType = "application/json"

        wrapper.outputStream.write("0123456789".toByteArray())

        assertThat(response.contentAsString).isEqualTo("0123456789")
        assertThat(wrapper.overflowed).isTrue()
    }

    @Test
    fun `should clear the copy on reset`() {
        val wrapper = TeeResponseWrapper(MockHttpServletResponse(), 4)
        wrapper.contentType = "application/json"
        wrapper.outputStream.write("0123456789".toByteArray())

        wrapper.reset()

        assertThat(wrapper.overflowed).isFalse()
        assertThat(wrapper.content()).isEmpty()
    }

    @Test
    fun `should not copy a response that is not JSON`() {
        val response = MockHttpServletResponse()
        val wrapper = TeeResponseWrapper(response, 16)
        wrapper.contentType = "application/pdf"

        wrapper.outputStream.write("%PDF-1.7".toByteArray())

        assertThat(response.contentAsString).isEqualTo("%PDF-1.7")
        assertThat(wrapper.content()).isEmpty()
    }

    @Test
    fun `should not hold back what is written to the writer without a flush`() {
        val response = MockHttpServletResponse()
        val wrapper = TeeResponseWrapper(response, 16)
        wrapper.contentType = "application/json"

        wrapper.writer.write("""{"id":"1"}""")

        assertThat(response.contentAsString).isEqualTo("""{"id":"1"}""")
        assertThat(String(wrapper.content())).isEqualTo("""{"id":"1"}""")
    }

    @Test
    fun `should drop the partial copy once it overflows`() {
        val wrapper = TeeResponseWrapper(MockHttpServletResponse(), 4)
        wrapper.contentType = "application/json"

        wrapper.outputStream.write("01".toByteArray())
        wrapper.outputStream.write("23456789".toByteArray())

        assertThat(wrapper.overflowed).isTrue()
        assertThat(wrapper.content()).isEmpty()
    }
}
