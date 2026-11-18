package com.sharesafe.app.domain.model

/** User-facing groups: one colour, one chip, one toggle each. */
enum class Category(val label: String, val maskLabel: String) {
    CARD("Card", "CARD"),
    ACCOUNT("Account", "ACCOUNT"),
    ID("ID", "ID"),
    NAME("Name", "NAME"),
    OTP("OTP", "OTP"),
    CONTACT("Contact", "CONTACT"),
    ADDRESS("Address", "ADDRESS"),
    FACE("Face", "FACE"),
    QR("QR / code", "CODE"),
    OTHER("Other", "HIDDEN"),
}

/** The precise kind of item. Each belongs to one [Category]. */
enum class SensitiveType(val category: Category, val label: String) {
    CARD_NUMBER(Category.CARD, "Card number"),
    IBAN(Category.ACCOUNT, "IBAN"),
    ROUTING_NUMBER(Category.ACCOUNT, "Routing number"),
    ACCOUNT_NUMBER(Category.ACCOUNT, "Account number"),
    IFSC(Category.ACCOUNT, "IFSC code"),
    UPI_ID(Category.ACCOUNT, "UPI ID"),
    SSN(Category.ID, "Social Security number"),
    AADHAAR(Category.ID, "Aadhaar number"),
    PAN(Category.ID, "PAN"),
    PASSPORT_OR_ID(Category.ID, "Passport / ID number"),
    ID_NUMBER(Category.ID, "ID number"),
    PERSON_NAME(Category.NAME, "Name"),
    OTP(Category.OTP, "One-time code"),
    PHONE(Category.CONTACT, "Phone number"),
    EMAIL(Category.CONTACT, "Email"),
    ADDRESS(Category.ADDRESS, "Address"),
    FACE(Category.FACE, "Face"),
    PAYMENT_QR(Category.QR, "Payment QR code"),
    QR_CODE(Category.QR, "QR code"),
    BARCODE(Category.QR, "Barcode"),
    TRACKING_NUMBER(Category.OTHER, "Tracking number"),
    MONEY(Category.OTHER, "Amount"),
    TRANSACTION_REF(Category.OTHER, "Transaction / reference number"),
    MANUAL(Category.OTHER, "Added by you"),
}

/** Where a detection came from. Ordered from strongest evidence to weakest. */
enum class DetectionSource(val strength: Int) {
    MANUAL(100),
    CHECKSUM(90),
    ML_BARCODE(85),
    ML_FACE(80),
    KEYWORD(70),
    FORMAT(60),
    ML_ENTITY(50),
    LLM(40),
}

enum class Confidence { HIGH, MEDIUM, UNCERTAIN }

/**
 * A regex/checksum hit inside the searchable text built by TextIndex.
 * [start]/[end] are char offsets into TextIndex.text (end exclusive).
 */
data class TextMatch(
    val start: Int,
    val end: Int,
    val type: SensitiveType,
    val source: DetectionSource,
    val reason: String,
    val confidence: Confidence = Confidence.HIGH,
)

/** One thing on the image that may be masked. Coordinates are in full-resolution image pixels. */
data class Detection(
    val id: String,
    val type: SensitiveType,
    val quads: List<Quad>,
    val reasons: List<String>,
    val sources: Set<DetectionSource>,
    val confidence: Confidence,
    val masked: Boolean = true,
    /** Matched text, kept in memory only for the "why" sheet. Never persisted. */
    val text: String? = null,
) {
    val category get() = type.category
    val bounds: Box get() = quads.map { it.bounds }.reduce { a, b -> a.union(b) }
    val strength get() = sources.maxOfOrNull { it.strength } ?: 0
}
