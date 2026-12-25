package com.mera.assistant;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class ExistingFeaturesTest {
    @Test
    public void parsesSingleEnglishNumber() {
        assertEquals(Collections.singletonList(7), ListenService.numbers("seven"));
    }

    @Test
    public void combinesEnglishTensAndOnes() {
        assertEquals(Collections.singletonList(25), ListenService.numbers("twenty five"));
    }

    @Test
    public void ignoresNonNumberWordsAndKeepsSeparateNumbers() {
        assertEquals(Arrays.asList(2, 8), ListenService.numbers("alarm at two and eight"));
    }

    @Test
    public void returnsNoNumbersWhenPhraseHasNoSupportedNumber() {
        assertEquals(Collections.emptyList(), ListenService.numbers("set an alarm"));
    }
}
