package com.tangem.common

import com.google.common.truth.Truth.assertThat
import com.tangem.common.core.CardIdDisplayFormat
import org.junit.Test

internal class CardIdSuffixTest {

    @Test
    fun `GIVEN full formatted card id WHEN suffix of formatted THEN last 4 digits`() {
        // Arrange
        val formattedCardId = CardIdFormatter(CardIdDisplayFormat.Full).getFormattedCardId(TWIN_1_CARD_ID)!!

        // Act
        val actual = cardIdSuffixOfFormatted(formattedCardId)

        // Assert
        assertThat(actual).isEqualTo("9015")
    }

    @Test
    fun `GIVEN last luhn 4 formatted card id WHEN suffix of formatted THEN 4 digits before luhn`() {
        // Arrange
        val formattedCardId =
            CardIdFormatter(CardIdDisplayFormat.LastLuhn(numbers = 4)).getFormattedCardId(TWIN_1_CARD_ID)!!

        // Act
        val actual = cardIdSuffixOfFormatted(formattedCardId)

        // Assert
        assertThat(actual).isEqualTo("0901")
    }

    @Test
    fun `GIVEN last luhn 8 formatted card id WHEN suffix of formatted THEN last 4 digits without space`() {
        // Arrange
        val formattedCardId =
            CardIdFormatter(CardIdDisplayFormat.LastLuhn(numbers = 8)).getFormattedCardId(TWIN_1_CARD_ID)!!

        // Act
        val actual = cardIdSuffixOfFormatted(formattedCardId)

        // Assert
        assertThat(actual).isEqualTo("0901")
    }

    private companion object {
        const val TWIN_1_CARD_ID = "CB61000000009015"
    }
}