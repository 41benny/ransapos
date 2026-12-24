package id.ransapos.pos

object PosConfig {
    const val DEFAULT_SERVER_URL = "https://ransapos.web.id"

    fun normalizeServerUrl(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return DEFAULT_SERVER_URL

        val withScheme = if (
            trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val schemeEnd = trimmed.indexOf("://")
            val scheme = trimmed.substring(0, schemeEnd).lowercase()
            "$scheme${trimmed.substring(schemeEnd)}"
        } else {
            val hostPart = trimmed.substringBefore('/').substringBefore(':').lowercase()
            val isLocal = hostPart == "localhost" ||
                hostPart.startsWith("192.168.") ||
                hostPart.startsWith("10.") ||
                hostPart.startsWith("127.") ||
                hostPart.endsWith(".test") ||
                hostPart.endsWith(".local")
            val scheme = if (isLocal) "http" else "https"
            "$scheme://$trimmed"
        }

        val schemeEnd = withScheme.indexOf("://") + 3
        val pathStart = withScheme.indexOf('/', startIndex = schemeEnd)
        val cleaned = if (pathStart == -1) {
            withScheme
        } else {
            val authority = withScheme.substring(0, pathStart)
            var path = withScheme.substring(pathStart).trimEnd('/')
            val posIndex = path.indexOf("/pos", ignoreCase = true)
            if (posIndex >= 0 && (posIndex + 4 == path.length || path[posIndex + 4] == '/')) {
                path = path.substring(0, posIndex)
            }
            "$authority$path"
        }

        return cleaned.trimEnd('/').ifEmpty { DEFAULT_SERVER_URL }
    }
}
