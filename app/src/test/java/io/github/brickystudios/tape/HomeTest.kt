package io.github.brickystudios.tape

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeTest {
    @Test fun `nothing stored gives the six main blocks on, mood and voices off`() {
        assertEquals(Block.DEFAULT, Block.read(null))
        assertEquals(Block.DEFAULT, Block.read(""))
        assertEquals(listOf(Block.PORTFOLIO, Block.STOCKS, Block.MARKETS, Block.IMPORTANT, Block.HOT, Block.DATES), Block.DEFAULT.filter { it.second }.map { it.first })
        assertEquals(listOf(Block.MOOD to false, Block.VOICES to false), Block.DEFAULT.takeLast(2))
    }

    @Test fun `stored order and switches stay, unknown names drop, missing blocks join at the end`() {
        assertEquals(
            listOf(
                Block.MOOD to true, Block.PORTFOLIO to false, Block.STOCKS to true,
                Block.MARKETS to true, Block.IMPORTANT to true, Block.HOT to true, Block.DATES to true, Block.VOICES to false,
            ),
            Block.read("MOOD,-PORTFOLIO,NEWSLETTER,STOCKS,-STOCKS"),
        )
    }

    @Test fun `a block moves one place, not past either end`() {
        val moodUp = Block.move(Block.DEFAULT, Block.MOOD, -1)
        assertEquals(listOf(Block.MOOD, Block.DATES, Block.VOICES), moodUp.takeLast(3).map { it.first })
        assertEquals(Block.DEFAULT, Block.move(moodUp, Block.MOOD, 1))
        assertEquals(Block.DEFAULT, Block.move(Block.DEFAULT, Block.PORTFOLIO, -1))
        assertEquals(Block.DEFAULT, Block.move(Block.DEFAULT, Block.VOICES, 1))
        assertEquals(Block.MOOD to false, moodUp[5]) // its switch moves with it
    }
}
