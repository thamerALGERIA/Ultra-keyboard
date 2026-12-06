// SPDX-License-Identifier: Apache-2.0
package helium314.keyboard.latin.pinyin

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PinyinDictionaryTest {
    @Test
    fun findsCommonCharactersAndPhrasesInThePackagedDictionary() {
        assertEquals("你", dictionary.candidates("ni").first())
        assertEquals("你好", dictionary.candidates("nihao").first())
        assertEquals("今天", dictionary.candidates("JIN TIAN").first())
        assertTrue("绿色" in dictionary.candidates("lüse"))
        assertEquals(dictionary.candidates("lvse"), dictionary.candidates("lu:se"))
    }

    @Test
    fun convertsMultipleWordsWithoutAnExactPhraseMatch() {
        assertTrue("你好北京" in dictionary.candidates("nihaobeijing"))
    }

    @Test
    fun explicitSyllableBoundariesExcludeIncompatibleHomophones() {
        assertTrue("先" in dictionary.candidates("xian"))
        assertTrue("西安" in dictionary.candidates("xi'an"))
        assertFalse("先" in dictionary.candidates("xi'an"))
        assertEquals(dictionary.candidates("xi'an"), dictionary.candidates("xi’an"))
    }

    @Test
    fun candidateLimitsAndUnsupportedInputHavePredictableResults() {
        val matches = dictionary.candidates("nihao")
        assertEquals(matches.distinct(), matches)
        assertEquals(matches.take(2), dictionary.candidates("nihao", 2))
        assertTrue(dictionary.candidates("nihao", 0).isEmpty())
        assertTrue(dictionary.candidates("n1").isEmpty())
        assertTrue(dictionary.candidates("z".repeat(49)).isEmpty())
        assertTrue(dictionary.candidates("").isEmpty())
    }

    private companion object {
        val dictionary by lazy {
            val asset = "src/main/assets/pinyin/pinyin_simp.dict.yaml"
            val file = File(asset).takeIf(File::isFile) ?: File("app", asset)
            file.bufferedReader().use(PinyinDictionary::read)
        }
    }
}
