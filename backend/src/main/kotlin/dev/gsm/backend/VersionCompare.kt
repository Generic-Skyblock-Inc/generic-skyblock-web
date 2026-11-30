package dev.gsm.backend

object VersionCompare : Comparator<String> {
    private const val number = "(0|[1-9][0-9]*)"
    private const val identifier = "[0-9A-Za-z-]+"
    private val pattern = Regex("""v?$number\.$number\.$number(?:-($identifier(?:\.$identifier)*))?(?:\+$identifier(?:\.$identifier)*)?""")

    fun isValid(value: String): Boolean {
        val match = pattern.matchEntire(value) ?: return false
        return match.groupValues[4].split('.').none {
            it.length > 1 && it.startsWith('0') && it.all(Char::isDigit)
        }
    }

    override fun compare(a: String, b: String): Int {
        require(isValid(a) && isValid(b))
        val left = pattern.matchEntire(a)!!.groupValues
        val right = pattern.matchEntire(b)!!.groupValues
        for (index in 1..3) {
            val comparison = compareNumbers(left[index], right[index])
            if (comparison != 0) return comparison
        }
        val stable = left[4].isEmpty().compareTo(right[4].isEmpty())
        if (stable != 0) return stable
        val x = left[4].split('.')
        val y = right[4].split('.')
        for (index in 0 until minOf(x.size, y.size)) {
            val first = x[index]
            val second = y[index]
            val numeric = first.all(Char::isDigit)
            val otherNumeric = second.all(Char::isDigit)
            val comparison = when {
                numeric && otherNumeric -> compareNumbers(first, second)
                numeric -> -1
                otherNumeric -> 1
                else -> first.compareTo(second)
            }
            if (comparison != 0) return comparison
        }
        return x.size.compareTo(y.size)
    }

    private fun compareNumbers(a: String, b: String) =
        if (a.length == b.length) a.compareTo(b) else a.length.compareTo(b.length)
}
