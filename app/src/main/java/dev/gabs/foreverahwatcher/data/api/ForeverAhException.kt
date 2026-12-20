package dev.gabs.foreverahwatcher.data.api

class ForeverAhException(
    message: String,
    val retryable: Boolean = false,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * Text for a failed request. Certificate failures name the certificate problem
 * instead of an empty result list. Other messages stay as the server sent them.
 */
fun describeFailure(error: Throwable): String {
    val chain = generateSequence(error) { it.cause }.take(8).toList()
    if (chain.any { it.isTlsFailure() }) {
        return "Couldn't verify the security certificate. Check the phone's date and time, then try again."
    }
    val message = chain.filterIsInstance<ForeverAhException>().firstOrNull()?.message
        ?: error.message
    val text = message?.trim().orEmpty()
    if (text.isBlank()) return "Couldn't reach Forever AH."
    return text
}

private fun Throwable.isTlsFailure(): Boolean {
    val name = javaClass.name
    return name.contains("SSL") || name.contains("CertPath") || name.contains("CertificateException")
}
