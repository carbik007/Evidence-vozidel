package cz.fleetcore.app.vin

object VinOcr {

    private val allowedVin = Regex("[A-HJ-NPR-Z0-9]{17}")

    fun extractVin(text: String): String? {
        // 1) Most reliable: inspect OCR lines individually.
        val lineCandidates = text.lines()
            .flatMap { candidatesFrom(it) }

        lineCandidates.firstOrNull()?.let { return it }

        // 2) OCR may split VIN by spaces/newlines; inspect all text compacted.
        val allCandidates = candidatesFrom(text)
        return allCandidates.firstOrNull()
    }

    private fun candidatesFrom(source: String): List<String> {
        var compact = source.uppercase()
            .replace("VIN", "")
            .replace("VEHICLEIDENTIFICATIONNUMBER", "")
            .filter { it.isLetterOrDigit() }

        // VIN never contains I, O or Q, so these are safe OCR corrections.
        compact = compact
            .replace('O', '0')
            .replace('Q', '0')
            .replace('I', '1')

        if (compact.length < 17) return emptyList()

        val result = mutableListOf<String>()
        for (start in 0..compact.length - 17) {
            val candidate = compact.substring(start, start + 17)
            if (
                allowedVin.matches(candidate) &&
                candidate.toSet().size >= 5 &&
                candidate.any(Char::isDigit) &&
                candidate.any(Char::isLetter)
            ) {
                result += candidate
            }
        }
        return result
    }
}
