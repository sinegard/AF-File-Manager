package com.affilemanager.app.transfer

import okhttp3.tls.HeldCertificate
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERBitString
import org.bouncycastle.asn1.DERGeneralizedTime
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.DERUTCTime
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.ExtensionsGenerator
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import org.bouncycastle.asn1.x509.Validity
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.ECGenParameterSpec
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale
import java.util.concurrent.TimeUnit

// Avoid a second, locale-dependent formatting pass on old Android providers.
// X.509 requires ASCII UTC with seconds, and a four-digit year from 2050.
private val utc = DateTimeFormatter.ofPattern("uuuuMMddHHmmss'Z'", Locale.ROOT)
    .withDecimalStyle(DecimalStyle.STANDARD).withZone(ZoneOffset.UTC)

private fun validityTime(millis: Long): Time {
    val stamp = utc.format(Instant.ofEpochMilli(millis))
    return if (stamp.take(4).toInt() in 1950..2049) Time(DERUTCTime(stamp.drop(2)))
    else Time(DERGeneralizedTime(stamp))
}

internal fun nearbySessionCertificate(address: String, now: Long = System.currentTimeMillis()): HeldCertificate {
    val keys = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
    val name = X500Name("CN=AF File Manager")
    val algorithm = AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256)
    val extensions = ExtensionsGenerator().apply {
        addExtension(Extension.subjectAlternativeName, true, GeneralNames(GeneralName(GeneralName.iPAddress, address)))
    }
    val body = V3TBSCertificateGenerator().apply {
        setSerialNumber(ASN1Integer(1L)) // each self-signed issuer has a fresh key
        setSignature(algorithm)
        setIssuer(name)
        setSubject(name)
        setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(keys.public.encoded))
        setValidity(Validity(
            validityTime(now - TimeUnit.DAYS.toMillis(1)),
            validityTime(now + TimeUnit.DAYS.toMillis(30)),
        ))
        setExtensions(extensions.generate())
    }.generateTBSCertificate()
    val signature = Signature.getInstance("SHA256withECDSA").run {
        initSign(keys.private)
        update(body.getEncoded("DER"))
        sign()
    }
    val encoded = DERSequence(arrayOf(body, algorithm, DERBitString(signature))).getEncoded("DER")
    val certificate = CertificateFactory.getInstance("X.509").generateCertificate(encoded.inputStream()) as X509Certificate
    return HeldCertificate(keys, certificate)
}
