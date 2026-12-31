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
import jakarta.servlet.WriteListener

/** Writes through to [delegate] and records every byte in [copy]. */
class TeeOutputStream(
    private val delegate: ServletOutputStream,
    private val copy: BoundedCopy,
) : ServletOutputStream() {
    override fun write(b: Int) {
        delegate.write(b)
        copy.record(byteArrayOf(b.toByte()), 0, 1)
    }

    override fun write(
        b: ByteArray,
        off: Int,
        len: Int,
    ) {
        delegate.write(b, off, len)
        copy.record(b, off, len)
    }

    override fun flush() = delegate.flush()

    override fun close() = delegate.close()

    override fun isReady(): Boolean = delegate.isReady

    override fun setWriteListener(listener: WriteListener) = delegate.setWriteListener(listener)
}
