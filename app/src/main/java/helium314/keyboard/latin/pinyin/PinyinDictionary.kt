// SPDX-License-Identifier: Apache-2.0
package helium314.keyboard.latin.pinyin

import java.io.BufferedReader
import kotlin.math.ln

internal class PinyinDictionary private constructor(
    private val words: Map<String, List<Word>>,
    private val longestSpelling: Int,
) {
    fun candidates(input: String, limit: Int = 8): List<String> {
        val count = limit.coerceIn(0, MAX_CANDIDATES)
        if (count == 0 || input.length > MAX_INPUT_LENGTH * 2) return emptyList()

        val query = Spelling.parse(input.trim().lowercase().replace('ü', 'v').replace("u:", "v"))
            ?: return emptyList()
        val suffixes = Array(query.letters.length + 1) { emptyList<Match>() }
        suffixes[query.letters.length] = listOf(Match("", 0.0))

        // At each position retain only the best ways to convert the rest of the input.
        for (start in query.letters.lastIndex downTo 0) {
            val found = mutableMapOf<String, Double>()
            val lastEnd = minOf(query.letters.length, start + longestSpelling)
            for (end in start + 1..lastEnd) {
                val tails = suffixes[end]
                if (tails.isEmpty()) continue
                val options = words[query.letters.substring(start, end)] ?: continue
                val breaks = query.breaksInside(start, end)
                val matches = options.asSequence()
                    .filter { (it.breaks and breaks) == breaks }
                    .take(count)
                    .toList()
                if (matches.isEmpty()) continue

                // Compare homophones by corpus weight and prefer fewer dictionary words.
                val bestWeight = matches.first().logWeight
                for (word in matches) {
                    val score = word.logWeight - bestWeight - WORD_COST
                    for (tail in tails) {
                        val text = word.text + tail.text
                        val totalScore = score + tail.score
                        if (totalScore > (found[text] ?: Double.NEGATIVE_INFINITY)) {
                            found[text] = totalScore
                        }
                    }
                }
            }
            suffixes[start] = found.map { (text, score) -> Match(text, score) }
                .sortedWith(MATCH_ORDER)
                .take(count)
        }
        return suffixes[0].map { it.text }
    }

    private data class Match(val text: String, val score: Double)

    private data class Word(val text: String, val breaks: Long, val logWeight: Double)

    private data class Spelling(val letters: String, val breaks: Long) {
        fun breaksInside(start: Int, end: Int): Long {
            val internalPositions = (1L shl (end - start)) - 2L
            return (breaks ushr start) and internalPositions
        }

        companion object {
            fun parse(input: String): Spelling? {
                val letters = StringBuilder()
                var breaks = 0L
                for (character in input) {
                    when (character) {
                        in 'a'..'z' -> {
                            if (letters.length == MAX_INPUT_LENGTH) return null
                            letters.append(character)
                        }
                        ' ', '\'', '’' -> {
                            if (letters.isEmpty()) return null
                            breaks = breaks or (1L shl letters.length)
                        }
                        else -> return null
                    }
                }
                if (letters.isEmpty()) return null
                return Spelling(letters.toString(), breaks)
            }
        }
    }

    companion object {
        private const val MAX_INPUT_LENGTH = 48
        private const val MAX_CANDIDATES = 24
        private const val WORD_COST = 2.0
        private val MATCH_ORDER = compareByDescending<Match> { it.score }.thenBy { it.text }

        fun read(reader: BufferedReader): PinyinDictionary {
            val words = mutableMapOf<String, MutableList<Word>>()
            var longestSpelling = 0
            for (line in reader.lineSequence().dropWhile { it != "..." }.drop(1)) {
                val fields = line.split('\t', limit = 3)
                if (fields.size != 3 || fields[0].isEmpty()) continue
                val spelling = Spelling.parse(fields[1]) ?: continue
                val weight = fields[2].toIntOrNull()?.takeIf { it >= 0 } ?: continue
                val word = Word(fields[0], spelling.breaks, ln(weight.toDouble() + 1.0))
                words.getOrPut(spelling.letters) { mutableListOf() }.add(word)
                longestSpelling = maxOf(longestSpelling, spelling.letters.length)
            }
            for (entries in words.values) entries.sortByDescending { it.logWeight }
            return PinyinDictionary(words, longestSpelling)
        }
    }
}
