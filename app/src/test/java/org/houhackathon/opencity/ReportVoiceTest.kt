/* SPDX-FileCopyrightText: 2026 HouHackathon-CHP
 * SPDX-License-Identifier: Apache-2.0 */
package org.houhackathon.opencity

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ReportVoiceTest {
    @Test fun packagesPcmForVoiceApi() {
        val samples = byteArrayOf(1, 2, 3, 4)
        val wav = pcmWave(samples)
        val header = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
        assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
        assertEquals(40, header.getInt(4))
        assertEquals(1, header.getShort(20).toInt())
        assertEquals(1, header.getShort(22).toInt())
        assertEquals(16000, header.getInt(24))
        assertEquals(16, header.getShort(34).toInt())
        assertEquals(samples.size, header.getInt(40))
        assertArrayEquals(samples, wav.copyOfRange(44, wav.size))
    }

    @Test fun extractsSpokenHouseAndAlleyNumbers() {
        assertEquals("số nhà 94, ngõ 21 đường Trần Phú",
            voiceAddress("Đèn đường hỏng tại số nhà chín mươi tư, ngõ hai mươi mốt đường Trần Phú."))
        assertEquals("số nhà 94, Hoàng Mai", voiceAddress("Sự cố tại số nhà chín tư, Hoàng Mai."))
    }

    @Test fun skipsNonAddresses() {
        assertNull(voiceAddress("Đèn đường hỏng"))
        assertNull(voiceAddress("Có sự cố ở đây."))
    }
}
