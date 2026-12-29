package com.movtery.zalithlauncher.utils.stringutils

class SortStrings {
    companion object {
        @JvmStatic
        fun compareChar(thisName: String, otherName: String): Int {
            val firstLength = thisName.length
            val secondLength = otherName.length

            //遍历两个字符串的字符
            for (i in 0 until minOf(firstLength, secondLength)) {
                val firstChar = thisName[i].lowercaseChar()
                val secondChar = otherName[i].lowercaseChar()

                val compare = firstChar.compareTo(secondChar)
                if (compare != 0) {
                    return compare
                }
            }

            return firstLength.compareTo(secondLength)
        }

        /**
         * [FCL JavaManageDialog.kt](https://github.com/FCL-Team/FoldCraftLauncher/blob/47aa35e/FCL/src/main/java/com/mio/ui/dialog/JavaManageDialog.kt#L196-L204)
         */
        @JvmStatic
        fun compareClassVersions(thisName: String, otherName: String): Int {
            var firstStart = 0
            var secondStart = 0
            var firstHasPart = true
            var secondHasPart = true

            while (firstHasPart || secondHasPart) {
                val firstEnd = if (firstHasPart) {
                    thisName.indexOf('.', firstStart).let { if (it == -1) thisName.length else it }
                } else {
                    firstStart
                }
                val secondEnd = if (secondHasPart) {
                    otherName.indexOf('.', secondStart).let { if (it == -1) otherName.length else it }
                } else {
                    secondStart
                }

                val firstPart = if (firstHasPart) {
                    parseVersionPart(thisName, firstStart, firstEnd)
                } else {
                    0
                }
                val secondPart = if (secondHasPart) {
                    parseVersionPart(otherName, secondStart, secondEnd)
                } else {
                    0
                }

                if (firstPart != secondPart) return firstPart.compareTo(secondPart)

                firstHasPart = firstHasPart && firstEnd < thisName.length
                secondHasPart = secondHasPart && secondEnd < otherName.length
                firstStart = firstEnd + 1
                secondStart = secondEnd + 1
            }

            return 0
        }

        private fun parseVersionPart(value: String, start: Int, end: Int): Int {
            if (start >= end) return 0

            var index = start
            val negative = value[index] == '-'
            if (negative || value[index] == '+') index++
            if (index >= end) return 0

            val limit = if (negative) Int.MIN_VALUE else -Int.MAX_VALUE
            val multiplyLimit = limit / 10
            var result = 0

            while (index < end) {
                val digit = value[index].digitToIntOrNull() ?: return 0
                if (result < multiplyLimit) return 0

                result *= 10
                if (result < limit + digit) return 0

                result -= digit
                index++
            }

            return if (negative) result else -result
        }
    }
}
