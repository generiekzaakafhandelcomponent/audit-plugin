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

package com.ritense.valtimoplugins.audit.activity

import com.ritense.valtimoplugins.audit.BaseTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class InspectionSessionsTest : BaseTest() {
    private var now = Instant.parse("2026-01-01T10:00:00Z")
    private val clock =
        object : Clock() {
            override fun getZone() = ZoneOffset.UTC

            override fun withZone(zone: ZoneId?) = this

            override fun instant() = now
        }
    private val sessions = InspectionSessions(Duration.ofMinutes(30), clock, maxEntries = 2)

    @Test
    fun `should open an inspection on the first request but not on later ones within the window`() {
        assertThat(sessions.touch("a", "case-1")).isTrue()
        now = now.plusSeconds(60 * 29)
        assertThat(sessions.touch("a", "case-1")).isFalse()
        assertThat(sessions.touch("b", "case-1")).isTrue()
    }

    @Test
    fun `should slide the window with each request and expire it after inactivity`() {
        sessions.touch("a", "case-1")
        now = now.plusSeconds(60 * 31)
        assertThat(sessions.touch("a", "case-1")).isTrue()
    }

    @Test
    fun `should drop the oldest sessions beyond the limit`() {
        sessions.touch("a", "case-1")
        sessions.touch("a", "case-2")
        sessions.touch("a", "case-3")
        assertThat(sessions.touch("a", "case-1")).isTrue()
    }
}
