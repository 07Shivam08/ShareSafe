package com.sharesafe.app.domain.detectors

import com.sharesafe.app.domain.model.DetectionSource
import com.sharesafe.app.domain.model.SensitiveType
import com.sharesafe.app.domain.model.TextMatch
import com.sharesafe.app.domain.text.TextIndex

/**
 * UPI virtual payment address: handle@psp, where psp is a known UPI handle. If the part after '@'
 * continues with ".something" it is an email domain, not a UPI ID, and is left to [EmailDetector].
 */
class UpiIdDetector : TextDetector {

    override val region: Region? = Region.IN

    private val pattern = Regex("(?<![A-Za-z0-9._\\-@])([A-Za-z0-9][A-Za-z0-9._\\-]{1,255})@([A-Za-z]{2,64})(?![A-Za-z0-9@]|\\.[A-Za-z0-9])")

    override fun detect(index: TextIndex): List<TextMatch> =
        pattern.findAll(index.text).mapNotNull { m ->
            val psp = m.groupValues[2].lowercase()
            if (psp !in HANDLES) return@mapNotNull null
            TextMatch(m.range.first, m.range.last + 1, SensitiveType.UPI_ID, DetectionSource.FORMAT, "UPI ID · known handle '@$psp'")
        }.toList()

    companion object {
        val HANDLES: Set<String> = setOf(
            "ybl", "ibl", "axl", "okaxis", "oksbi", "okhdfcbank", "okicici", "okbizaxis", "okbizicici",
            "paytm", "ptyes", "ptaxis", "pthdfc", "ptsbi", "upi", "apl", "yapl", "rapl", "axisbank", "axisb",
            "sbi", "hdfcbank", "hdfc", "icici", "kotak", "kmbl", "yesbank", "yesbankltd", "idfcbank", "idfcfirst",
            "idfc", "freecharge", "ikwik", "airtel", "airtelpaymentsbank", "jio", "jiopay", "fbl", "federal",
            "barodampay", "barodapay", "cnrb", "pnb", "unionbank", "unionbankofindia", "uboi", "indus",
            "indusind", "aubank", "dbs", "hsbc", "sc", "citi", "citigold", "abfspay", "waaxis", "wahdfcbank",
            "wasbi", "waicici", "superyes", "naviaxis", "goaxb", "timecosmos", "slc", "pingpay", "rbl",
            "ezeepay", "boi", "mahb", "cbin", "centralbank", "cboi", "iob", "indianbank", "indbank", "ucobank",
            "uco", "psb", "kvb", "karurvysyabank", "kbl", "tjsb", "equitas", "ujjivan", "esaf", "dlb", "jkb",
            "csbpay", "csbcash", "fam", "postbank", "ippb", "bandhan", "allbank", "andb", "obc", "vijb",
            "mobikwik", "amazonpay", "amazon", "apay", "nsdl", "pockets", "zoicici", "zoaxis",
            "ratn", "dcb", "hdfcbankjd", "kaypay", "lime", "nsdlpbma", "pinelabs", "purz", "tapicici",
            "trans", "yescred", "yespay", "rajgovhdfcbank", "abcdicici", "axisbiz", "eazypay", "icicipay",
        )
    }
}
