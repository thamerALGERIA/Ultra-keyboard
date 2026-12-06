// SPDX-License-Identifier: Apache-2.0
package helium314.keyboard.latin.pinyin

import android.content.Context

class PinyinEngine(context: Context) {
    private val assets = context.applicationContext.assets
    private val dictionary by lazy {
        assets.open("pinyin/pinyin_simp.dict.yaml").bufferedReader().use(PinyinDictionary::read)
    }

    /** Call on a worker thread. The first lookup loads the bundled dictionary. */
    fun candidates(input: String, limit: Int = 8): List<String> =
        dictionary.candidates(input, limit)
}
