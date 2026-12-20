package dev.gabs.foreverahwatcher.data.network

import java.io.InputStream
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import okhttp3.OkHttpClient

/** PEM certificates from an InputStream. Closes nothing; the caller owns the stream. */
fun x509Certificates(pem: InputStream): List<X509Certificate> {
    val factory = CertificateFactory.getInstance("X.509")
    return factory.generateCertificates(pem).map { it as X509Certificate }
}

fun systemTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().single()
}

/** Trust manager whose only anchors are [anchors]. Used when the system store rejects Root YE. */
fun trustManagerFor(anchors: List<X509Certificate>): X509TrustManager {
    require(anchors.isNotEmpty()) { "No trust anchors" }
    val keyStore = KeyStore.getInstance(KeyStore.getDefaultType())
    keyStore.load(null, null)
    anchors.forEachIndexed { index, certificate ->
        keyStore.setCertificateEntry("anchor-$index", certificate)
    }
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(keyStore)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().single()
}

/**
 * Try the platform trust store first. If it cannot build a path, try the bundled
 * ISRG roots. A certificate that both reject is still rejected. Hostname
 * verification stays with OkHttp.
 */
fun trustManagerPreferring(primary: X509TrustManager, fallback: X509TrustManager): X509TrustManager {
    return object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {
            checkEither(chain, authType, primary::checkClientTrusted, fallback::checkClientTrusted)
        }

        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
            checkEither(chain, authType, primary::checkServerTrusted, fallback::checkServerTrusted)
        }

        override fun getAcceptedIssuers(): Array<X509Certificate> {
            return (primary.acceptedIssuers.asList() + fallback.acceptedIssuers.asList()).toTypedArray()
        }
    }
}

private fun checkEither(
    chain: Array<X509Certificate>,
    authType: String,
    primary: (Array<X509Certificate>, String) -> Unit,
    fallback: (Array<X509Certificate>, String) -> Unit,
) {
    try {
        primary(chain, authType)
    } catch (primaryError: CertificateException) {
        try {
            fallback(chain, authType)
        } catch (fallbackError: CertificateException) {
            primaryError.addSuppressed(fallbackError)
            throw primaryError
        }
    }
}

fun OkHttpClient.Builder.trustSystemAnd(anchors: List<X509Certificate>): OkHttpClient.Builder {
    val trustManager = trustManagerPreferring(systemTrustManager(), trustManagerFor(anchors))
    val context = SSLContext.getInstance("TLS")
    context.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
    sslSocketFactory(context.socketFactory, trustManager)
    return this
}
